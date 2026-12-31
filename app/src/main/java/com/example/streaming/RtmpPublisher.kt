package com.example.streaming

import com.example.model.DestinationLiveStatus
import com.example.model.StreamSocialPlatform
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

data class RtmpPublishMetadata(
    val width: Int,
    val height: Int,
    val fps: Int,
    val videoBitrateKbps: Int,
    val audioBitrateKbps: Int = 128,
    val stereo: Boolean = true
)

private data class RtmpChunkHeaderState(
    var timestamp: Long = 0L,
    var timestampDelta: Long = 0L,
    var messageLength: Int = 0,
    var messageTypeId: Int = 0,
    var messageStreamId: Int = 0,
    var hasExtendedTs: Boolean = false
)

private data class RtmpMessage(
    val chunkStreamId: Int,
    val timestamp: Long,
    val messageTypeId: Int,
    val messageStreamId: Int,
    val payload: ByteArray
)

class RtmpPublisher(
    private val endpoint: RtmpEndpoint,
    private val connectTimeoutMs: Int = 10_000,
    private val ioTimeoutMs: Int = 12_000
) {
    companion object {
        private const val HANDSHAKE_SIZE = 1536
        private const val OUTBOUND_CHUNK_SIZE = 4096

        private const val MSG_SET_CHUNK_SIZE = 1
        private const val MSG_ABORT = 2
        private const val MSG_ACK = 3
        private const val MSG_USER_CONTROL = 4
        private const val MSG_WINDOW_ACK_SIZE = 5
        private const val MSG_SET_PEER_BANDWIDTH = 6
        private const val MSG_AUDIO = 8
        private const val MSG_VIDEO = 9
        private const val MSG_DATA_AMF0 = 18
        private const val MSG_COMMAND_AMF0 = 20

        private const val CSID_PROTOCOL = 2
        private const val CSID_COMMAND = 3
        private const val CSID_AUDIO = 4
        private const val CSID_VIDEO = 6

        fun testConnection(
            rtmpUrl: String,
            streamKey: String,
            metadata: RtmpPublishMetadata = RtmpPublishMetadata(1280, 720, 30, 3500)
        ): Result<String> {
            val ep = RtmpUrlParser.parse(rtmpUrl, streamKey).getOrElse { return Result.failure(it) }
            val publisher = RtmpPublisher(ep)
            return runCatching {
                publisher.connectAndPublish(metadata)
                publisher.close()
                "Connected & publish verified on ${ep.host}:${ep.port}/${ep.app}"
            }.onFailure {
                publisher.close()
            }
        }
    }

    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: OutputStream? = null
    private val writeLock = Any()

    private var inboundChunkSize = 128
    private var streamId = 1
    private val connected = AtomicBoolean(false)
    private val bytesSentCounter = AtomicLong(0L)
    private val chunkStates = HashMap<Int, RtmpChunkHeaderState>()
    private val chunkAccumulators = HashMap<Int, ByteArrayOutputStream>()

    val totalBytesSent: Long
        get() = bytesSentCounter.get()

    val isConnected: Boolean
        get() = connected.get()

    @Throws(IOException::class)
    fun connectAndPublish(metadata: RtmpPublishMetadata) {
        val rawSocket = Socket()
        rawSocket.tcpNoDelay = true
        rawSocket.soTimeout = ioTimeoutMs
        rawSocket.connect(InetSocketAddress(endpoint.host, endpoint.port), connectTimeoutMs)

        val activeSocket = if (endpoint.useTls) {
            val sslFactory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val ssl = sslFactory.createSocket(rawSocket, endpoint.host, endpoint.port, true) as SSLSocket
            ssl.soTimeout = ioTimeoutMs
            ssl.startHandshake()
            ssl
        } else {
            rawSocket
        }

        socket = activeSocket
        val inStream = BufferedInputStream(activeSocket.getInputStream(), 16 * 1024)
        val outStream = activeSocket.getOutputStream()
        input = inStream
        output = outStream

        performHandshake(inStream, outStream)
        sendSetChunkSize(OUTBOUND_CHUNK_SIZE)

        // 1. RTMP connect
        val connectArgs = mapOf(
            "app" to endpoint.app,
            "type" to "nonprivate",
            "flashVer" to "FMLE/3.0 (compatible; Yuna/1.0)",
            "tcUrl" to endpoint.tcUrl
        )
        sendAmf0Command(
            csid = CSID_COMMAND,
            streamId = 0,
            payload = Amf0Codec.encodeCommand("connect", 1.0, connectArgs)
        )
        awaitCommandResult(transactionId = 1.0, contextLabel = "connect")

        // 2. releaseStream + FCPublish (best-effort; Twitch/YouTube expect these before createStream)
        sendAmf0Command(
            csid = CSID_COMMAND,
            streamId = 0,
            payload = Amf0Codec.encodeCommand("releaseStream", 2.0, null, endpoint.streamName)
        )
        sendAmf0Command(
            csid = CSID_COMMAND,
            streamId = 0,
            payload = Amf0Codec.encodeCommand("FCPublish", 3.0, null, endpoint.streamName)
        )

        // 3. createStream
        sendAmf0Command(
            csid = CSID_COMMAND,
            streamId = 0,
            payload = Amf0Codec.encodeCommand("createStream", 4.0, null)
        )
        val createResult = awaitCommandResult(transactionId = 4.0, contextLabel = "createStream")
        val returnedId = (createResult.getOrNull(3) as? Number)?.toInt()
        streamId = if (returnedId != null && returnedId > 0) returnedId else 1

        // 4. publish
        sendAmf0Command(
            csid = CSID_COMMAND,
            streamId = streamId,
            payload = Amf0Codec.encodeCommand("publish", 0.0, null, endpoint.streamName, "live")
        )
        awaitPublishStart()

        // 5. onMetaData
        val meta = linkedMapOf<String, Any?>(
            "width" to metadata.width.toDouble(),
            "height" to metadata.height.toDouble(),
            "videodatarate" to metadata.videoBitrateKbps.toDouble(),
            "framerate" to metadata.fps.toDouble(),
            "videocodecid" to 7.0,
            "audiodatarate" to metadata.audioBitrateKbps.toDouble(),
            "audiosamplerate" to 44100.0,
            "audiosamplesize" to 16.0,
            "stereo" to metadata.stereo,
            "audiocodecid" to 10.0,
            "encoder" to "Yuna Live Studio"
        )
        writeChunkedMessage(
            csid = CSID_VIDEO,
            timestampMs = 0L,
            msgTypeId = MSG_DATA_AMF0,
            msgStreamId = streamId,
            payload = Amf0Codec.encodeMetadata(meta)
        )
        connected.set(true)
    }

    fun sendVideoFlvTag(tagPayload: ByteArray, timestampMs: Long) {
        if (!connected.get()) return
        writeChunkedMessage(
            csid = CSID_VIDEO,
            timestampMs = timestampMs.coerceAtLeast(0L),
            msgTypeId = MSG_VIDEO,
            msgStreamId = streamId,
            payload = tagPayload
        )
    }

    fun sendAudioFlvTag(tagPayload: ByteArray, timestampMs: Long) {
        if (!connected.get()) return
        writeChunkedMessage(
            csid = CSID_AUDIO,
            timestampMs = timestampMs.coerceAtLeast(0L),
            msgTypeId = MSG_AUDIO,
            msgStreamId = streamId,
            payload = tagPayload
        )
    }

    fun close() {
        val wasConnected = connected.getAndSet(false)
        if (wasConnected) {
            runCatching {
                sendAmf0Command(
                    csid = CSID_COMMAND,
                    streamId = 0,
                    payload = Amf0Codec.encodeCommand("FCUnpublish", 0.0, null, endpoint.streamName)
                )
                sendAmf0Command(
                    csid = CSID_COMMAND,
                    streamId = streamId,
                    payload = Amf0Codec.encodeCommand("deleteStream", 0.0, null, streamId.toDouble())
                )
            }
        }
        runCatching { output?.flush() }
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }

    private fun performHandshake(inStream: InputStream, outStream: OutputStream) {
        val rng = SecureRandom()
        val c0c1 = ByteArray(1 + HANDSHAKE_SIZE)
        c0c1[0] = 0x03 // RTMP v3
        val randomBytes = ByteArray(HANDSHAKE_SIZE - 8)
        rng.nextBytes(randomBytes)
        System.arraycopy(randomBytes, 0, c0c1, 9, randomBytes.size)
        outStream.write(c0c1)
        outStream.flush()

        val s0 = inStream.read()
        if (s0 != 0x03) {
            throw IOException("Unexpected RTMP server version byte: $s0")
        }
        val s1 = readFully(inStream, HANDSHAKE_SIZE)
        readFully(inStream, HANDSHAKE_SIZE) // s2

        outStream.write(s1) // c2 echoes s1
        outStream.flush()
    }

    private fun sendSetChunkSize(chunkSize: Int) {
        val payload = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN).putInt(chunkSize).array()
        writeChunkedMessage(CSID_PROTOCOL, 0L, MSG_SET_CHUNK_SIZE, 0, payload)
    }

    private fun sendAmf0Command(csid: Int, streamId: Int, payload: ByteArray) {
        writeChunkedMessage(csid, 0L, MSG_COMMAND_AMF0, streamId, payload)
    }

    private fun writeChunkedMessage(
        csid: Int,
        timestampMs: Long,
        msgTypeId: Int,
        msgStreamId: Int,
        payload: ByteArray
    ) {
        val out = output ?: throw IOException("RTMP output stream is closed")
        val extTs = timestampMs >= 0xFFFFFFL
        val headerTs = if (extTs) 0xFFFFFFL else timestampMs

        val totalChunks = (payload.size + OUTBOUND_CHUNK_SIZE - 1) / OUTBOUND_CHUNK_SIZE
        val buf = ByteArrayOutputStream(16 + payload.size + totalChunks * 5)

        // fmt = 0 basic + 11-byte message header
        buf.write(csid and 0x3F)
        buf.write(((headerTs shr 16) and 0xFF).toInt())
        buf.write(((headerTs shr 8) and 0xFF).toInt())
        buf.write((headerTs and 0xFF).toInt())

        buf.write((payload.size shr 16) and 0xFF)
        buf.write((payload.size shr 8) and 0xFF)
        buf.write(payload.size and 0xFF)
        buf.write(msgTypeId and 0xFF)

        // msgStreamId in little-endian per RTMP spec
        buf.write(msgStreamId and 0xFF)
        buf.write((msgStreamId shr 8) and 0xFF)
        buf.write((msgStreamId shr 16) and 0xFF)
        buf.write((msgStreamId shr 24) and 0xFF)

        if (extTs) {
            writeUint32BE(buf, timestampMs)
        }

        var offset = 0
        while (offset < payload.size) {
            if (offset > 0) {
                buf.write((3 shl 6) or (csid and 0x3F))
                if (extTs) {
                    writeUint32BE(buf, timestampMs)
                }
            }
            val chunkLen = (payload.size - offset).coerceAtMost(OUTBOUND_CHUNK_SIZE)
            buf.write(payload, offset, chunkLen)
            offset += chunkLen
        }

        val packet = buf.toByteArray()
        synchronized(writeLock) {
            out.write(packet)
            out.flush()
        }
        bytesSentCounter.addAndGet(packet.size.toLong())
    }

    private fun awaitCommandResult(transactionId: Double, contextLabel: String): List<Any?> {
        repeat(32) {
            val msg = readNextMessage()
            if (msg.messageTypeId == MSG_COMMAND_AMF0) {
                val decoded = Amf0Codec.decodeAll(msg.payload)
                val cmdName = decoded.getOrNull(0) as? String
                val txId = (decoded.getOrNull(1) as? Number)?.toDouble()
                if (cmdName == "_error" && (txId == null || txId == transactionId || txId == 0.0)) {
                    throw IOException(extractAmfErrorMessage(decoded, "$contextLabel rejected by server"))
                }
                if (cmdName == "_result" && txId == transactionId) {
                    return decoded
                }
            }
        }
        throw IOException("Timed out waiting for RTMP $contextLabel response from ${endpoint.host}")
    }

    private fun awaitPublishStart() {
        repeat(32) {
            val msg = readNextMessage()
            if (msg.messageTypeId == MSG_COMMAND_AMF0) {
                val decoded = Amf0Codec.decodeAll(msg.payload)
                val cmdName = decoded.getOrNull(0) as? String
                if (cmdName == "_error") {
                    throw IOException(extractAmfErrorMessage(decoded, "Stream publish rejected"))
                }
                if (cmdName == "onStatus") {
                    val info = decoded.getOrNull(3) as? Map<*, *>
                    val level = info?.get("level")?.toString().orEmpty()
                    val code = info?.get("code")?.toString().orEmpty()
                    val desc = info?.get("description")?.toString().orEmpty()
                    if (level.equals("error", ignoreCase = true) ||
                        "Failed" in code || "BadName" in code || "Rejected" in code
                    ) {
                        val reason = desc.ifBlank { code.ifBlank { "Invalid stream key or rejected by server" } }
                        throw IOException(reason)
                    }
                    if (code == "NetStream.Publish.Start" || level.equals("status", ignoreCase = true)) {
                        return
                    }
                }
            }
        }
        throw IOException("Timed out waiting for publish confirmation from ${endpoint.host}")
    }

    private fun extractAmfErrorMessage(decoded: List<Any?>, fallback: String): String {
        val info = decoded.getOrNull(3) as? Map<*, *>
        val desc = info?.get("description")?.toString()?.trim().orEmpty()
        val code = info?.get("code")?.toString()?.trim().orEmpty()
        return when {
            desc.isNotBlank() -> desc
            code.isNotBlank() -> "$fallback ($code)"
            else -> fallback
        }
    }

    private fun readNextMessage(): RtmpMessage {
        val inStream = input ?: throw IOException("RTMP input stream is closed")
        while (true) {
            val firstByte = inStream.read()
            if (firstByte < 0) throw EOFException("RTMP server closed connection")
            val fmt = (firstByte ushr 6) and 0x03
            val rawCsid = firstByte and 0x3F
            val csid = when (rawCsid) {
                0 -> 64 + readByte(inStream)
                1 -> 64 + readByte(inStream) + readByte(inStream) * 256
                else -> rawCsid
            }

            val state = chunkStates.getOrPut(csid) { RtmpChunkHeaderState() }
            when (fmt) {
                0 -> {
                    val ts = readUint24(inStream)
                    state.messageLength = readUint24(inStream)
                    state.messageTypeId = readByte(inStream)
                    state.messageStreamId = readInt32LE(inStream)
                    state.hasExtendedTs = ts == 0xFFFFFF
                    state.timestamp = if (state.hasExtendedTs) readUint32BE(inStream) else ts.toLong()
                    state.timestampDelta = 0L
                }
                1 -> {
                    val delta = readUint24(inStream)
                    state.messageLength = readUint24(inStream)
                    state.messageTypeId = readByte(inStream)
                    state.hasExtendedTs = delta == 0xFFFFFF
                    val resolvedDelta = if (state.hasExtendedTs) readUint32BE(inStream) else delta.toLong()
                    state.timestampDelta = resolvedDelta
                    state.timestamp += resolvedDelta
                }
                2 -> {
                    val delta = readUint24(inStream)
                    state.hasExtendedTs = delta == 0xFFFFFF
                    val resolvedDelta = if (state.hasExtendedTs) readUint32BE(inStream) else delta.toLong()
                    state.timestampDelta = resolvedDelta
                    state.timestamp += resolvedDelta
                }
                3 -> {
                    if (state.hasExtendedTs && chunkAccumulators[csid]?.size() == 0) {
                        readUint32BE(inStream)
                    }
                }
            }

            val acc = chunkAccumulators.getOrPut(csid) { ByteArrayOutputStream(state.messageLength.coerceAtLeast(128)) }
            val remaining = (state.messageLength - acc.size()).coerceAtLeast(0)
            val toRead = remaining.coerceAtMost(inboundChunkSize)
            if (toRead > 0) {
                val chunk = readFully(inStream, toRead)
                acc.write(chunk)
            }

            if (acc.size() >= state.messageLength) {
                val payload = acc.toByteArray()
                chunkAccumulators.remove(csid)
                when (state.messageTypeId) {
                    MSG_SET_CHUNK_SIZE -> if (payload.size >= 4) {
                        inboundChunkSize = (((payload[0].toInt() and 0x7F) shl 24) or
                            ((payload[1].toInt() and 0xFF) shl 16) or
                            ((payload[2].toInt() and 0xFF) shl 8) or
                            (payload[3].toInt() and 0xFF)).coerceIn(128, 65536)
                    }
                    MSG_ABORT -> if (payload.size >= 4) {
                        val abortCsid = ByteBuffer.wrap(payload, 0, 4).order(ByteOrder.BIG_ENDIAN).int
                        chunkAccumulators.remove(abortCsid)
                    }
                    MSG_WINDOW_ACK_SIZE, MSG_SET_PEER_BANDWIDTH, MSG_ACK -> Unit
                    MSG_USER_CONTROL -> if (payload.size >= 6) {
                        val eventType = ((payload[0].toInt() and 0xFF) shl 8) or (payload[1].toInt() and 0xFF)
                        if (eventType == 6) { // PingRequest -> reply PingResponse (7)
                            val pong = payload.copyOfRange(0, 6)
                            pong[0] = 0
                            pong[1] = 7
                            runCatching { writeChunkedMessage(CSID_PROTOCOL, 0L, MSG_USER_CONTROL, 0, pong) }
                        }
                    }
                    else -> {
                        return RtmpMessage(
                            chunkStreamId = csid,
                            timestamp = state.timestamp,
                            messageTypeId = state.messageTypeId,
                            messageStreamId = state.messageStreamId,
                            payload = payload
                        )
                    }
                }
            }
        }
    }

    private fun writeUint32BE(out: ByteArrayOutputStream, value: Long) {
        out.write(((value shr 24) and 0xFF).toInt())
        out.write(((value shr 16) and 0xFF).toInt())
        out.write(((value shr 8) and 0xFF).toInt())
        out.write((value and 0xFF).toInt())
    }

    private fun readByte(inStream: InputStream): Int {
        val b = inStream.read()
        if (b < 0) throw EOFException("Unexpected end of RTMP stream")
        return b
    }

    private fun readUint24(inStream: InputStream): Int =
        (readByte(inStream) shl 16) or (readByte(inStream) shl 8) or readByte(inStream)

    private fun readUint32BE(inStream: InputStream): Long =
        ((readByte(inStream).toLong() and 0xFF) shl 24) or
            ((readByte(inStream).toLong() and 0xFF) shl 16) or
            ((readByte(inStream).toLong() and 0xFF) shl 8) or
            (readByte(inStream).toLong() and 0xFF)

    private fun readInt32LE(inStream: InputStream): Int =
        (readByte(inStream) and 0xFF) or
            ((readByte(inStream) and 0xFF) shl 8) or
            ((readByte(inStream) and 0xFF) shl 16) or
            ((readByte(inStream) and 0xFF) shl 24)

    private fun readFully(inStream: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = inStream.read(buf, offset, count - offset)
            if (read < 0) throw EOFException("Unexpected EOF after $offset/$count bytes")
            offset += read
        }
        return buf
    }
}

data class SimulcastTarget(
    val platform: StreamSocialPlatform,
    val rtmpUrl: String,
    val streamKey: String
)

data class SimulcastTargetState(
    val status: DestinationLiveStatus,
    val detail: String
)

class SimulcastRtmpRelay(
    private val metadata: RtmpPublishMetadata,
    private val onStatusUpdated: (Map<StreamSocialPlatform, SimulcastTargetState>) -> Unit
) {
    private sealed class FramePacket {
        data class VideoConfig(val payload: ByteArray) : FramePacket()
        data class AudioConfig(val payload: ByteArray) : FramePacket()
        data class VideoFrame(val payload: ByteArray, val tsMs: Long, val isKey: Boolean) : FramePacket()
        data class AudioFrame(val payload: ByteArray, val tsMs: Long) : FramePacket()
        data object Stop : FramePacket()
    }

    private inner class Worker(
        val target: SimulcastTarget,
        val endpoint: RtmpEndpoint
    ) {
        val queue = ArrayBlockingQueue<FramePacket>(96)
        val running = AtomicBoolean(true)
        var publisher: RtmpPublisher? = null
        var thread: Thread? = null
    }

    private val workers = mutableListOf<Worker>()
    private val statusMap = ConcurrentHashMap<StreamSocialPlatform, SimulcastTargetState>()
    private val droppedCounter = AtomicLong(0L)
    private val totalSentBytes = AtomicLong(0L)
    private val stopped = AtomicBoolean(false)

    @Volatile
    private var latestVideoHeader: ByteArray? = null

    @Volatile
    private var latestAudioHeader: ByteArray? = null

    val droppedFrames: Int
        get() = droppedCounter.get().toInt()

    val bytesSent: Long
        get() = totalSentBytes.get() + workers.sumOf { it.publisher?.totalBytesSent ?: 0L }

    val liveDestinationCount: Int
        get() = statusMap.values.count { it.status == DestinationLiveStatus.LIVE }

    fun start(targets: List<SimulcastTarget>): Boolean {
        if (targets.isEmpty()) return false
        stopped.set(false)
        targets.forEach { t ->
            val parsed = RtmpUrlParser.parse(t.rtmpUrl, t.streamKey)
            parsed.onSuccess { ep ->
                statusMap[t.platform] = SimulcastTargetState(DestinationLiveStatus.CONNECTING, "Connecting to ${ep.host}…")
                val worker = Worker(t, ep)
                workers.add(worker)
                val thread = Thread({ runWorker(worker) }, "RtmpWorker-${t.platform.id}").apply {
                    isDaemon = true
                    start()
                }
                worker.thread = thread
            }.onFailure { err ->
                statusMap[t.platform] = SimulcastTargetState(
                    DestinationLiveStatus.ERROR,
                    err.message ?: "Invalid RTMP config"
                )
            }
        }
        notifyStatuses()
        return workers.isNotEmpty()
    }

    fun sendVideoConfig(seqHeader: ByteArray) {
        latestVideoHeader = seqHeader
        workers.forEach { offerDroppingOldest(it, FramePacket.VideoConfig(seqHeader), critical = true) }
    }

    fun sendAudioConfig(seqHeader: ByteArray) {
        latestAudioHeader = seqHeader
        workers.forEach { offerDroppingOldest(it, FramePacket.AudioConfig(seqHeader), critical = true) }
    }

    fun sendVideoFrame(tagPayload: ByteArray, tsMs: Long, isKey: Boolean) {
        workers.forEach { offerDroppingOldest(it, FramePacket.VideoFrame(tagPayload, tsMs, isKey), critical = isKey) }
    }

    fun sendAudioFrame(tagPayload: ByteArray, tsMs: Long) {
        workers.forEach { offerDroppingOldest(it, FramePacket.AudioFrame(tagPayload, tsMs), critical = true) }
    }

    fun stop() {
        if (!stopped.compareAndSet(false, true)) return
        workers.forEach { w ->
            w.running.set(false)
            w.queue.clear()
            w.queue.offer(FramePacket.Stop)
        }
        workers.forEach { w ->
            runCatching { w.publisher?.close() }
            runCatching { w.thread?.join(600) }
        }
        workers.clear()
    }

    private fun offerDroppingOldest(worker: Worker, packet: FramePacket, critical: Boolean) {
        if (!worker.running.get()) return
        if (!worker.queue.offer(packet)) {
            if (!critical) {
                droppedCounter.incrementAndGet()
                return
            }
            worker.queue.poll()
            droppedCounter.incrementAndGet()
            worker.queue.offer(packet)
        }
    }

    private fun runWorker(worker: Worker) {
        val pub = RtmpPublisher(worker.endpoint)
        worker.publisher = pub
        try {
            pub.connectAndPublish(metadata)
            statusMap[worker.target.platform] = SimulcastTargetState(
                DestinationLiveStatus.LIVE,
                "Live on ${worker.target.platform.shortName}"
            )
            notifyStatuses()

            latestVideoHeader?.let { pub.sendVideoFlvTag(it, 0L) }
            latestAudioHeader?.let { pub.sendAudioFlvTag(it, 0L) }

            while (worker.running.get() && !stopped.get()) {
                val pkt = worker.queue.take()
                when (pkt) {
                    is FramePacket.VideoConfig -> pub.sendVideoFlvTag(pkt.payload, 0L)
                    is FramePacket.AudioConfig -> pub.sendAudioFlvTag(pkt.payload, 0L)
                    is FramePacket.VideoFrame -> pub.sendVideoFlvTag(pkt.payload, pkt.tsMs)
                    is FramePacket.AudioFrame -> pub.sendAudioFlvTag(pkt.payload, pkt.tsMs)
                    FramePacket.Stop -> break
                }
            }
        } catch (e: Exception) {
            if (worker.running.get() && !stopped.get()) {
                statusMap[worker.target.platform] = SimulcastTargetState(
                    DestinationLiveStatus.ERROR,
                    e.message ?: "Stream connection lost"
                )
                notifyStatuses()
            }
        } finally {
            totalSentBytes.addAndGet(pub.totalBytesSent)
            worker.running.set(false)
            pub.close()
        }
    }

    private fun notifyStatuses() {
        onStatusUpdated(statusMap.toMap())
    }
}

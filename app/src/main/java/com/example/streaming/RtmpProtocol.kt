package com.example.streaming

import java.io.ByteArrayOutputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class RtmpEndpoint(
    val useTls: Boolean,
    val host: String,
    val port: Int,
    val app: String,
    val streamName: String,
    val tcUrl: String
)

object RtmpUrlParser {
    fun parse(rtmpUrl: String, streamKey: String): Result<RtmpEndpoint> {
        val cleanUrl = rtmpUrl.trim()
        val cleanKey = streamKey.trim()
        if (cleanUrl.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter an RTMP or RTMPS server URL."))
        }
        val uri = runCatching { URI(cleanUrl) }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid RTMP URL syntax."))
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "rtmp" && scheme != "rtmps") {
            return Result.failure(IllegalArgumentException("URL must start with rtmp:// or rtmps://."))
        }
        val useTls = scheme == "rtmps"
        val host = uri.host?.trim().orEmpty()
        if (host.isBlank()) {
            return Result.failure(IllegalArgumentException("RTMP URL is missing a server host."))
        }
        val port = if (uri.port > 0) uri.port else if (useTls) 443 else 1935
        val rawPath = uri.rawPath.orEmpty().trim('/')
        val segments = rawPath.split('/').filter { it.isNotBlank() }

        val (app, finalStreamName) = when {
            segments.isEmpty() -> {
                if (cleanKey.isBlank()) {
                    return Result.failure(IllegalArgumentException("Enter your social Stream Key before going live."))
                }
                "live" to cleanKey
            }
            cleanKey.isNotBlank() -> {
                segments.joinToString("/") to cleanKey
            }
            segments.size >= 2 -> {
                segments.first() to segments.drop(1).joinToString("/")
            }
            else -> {
                return Result.failure(IllegalArgumentException("Enter your Stream Key (or include it in the RTMP URL)."))
            }
        }

        val queryPart = uri.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" }.orEmpty()
        val defaultPort = if (useTls) 443 else 1935
        val portSuffix = if (port != defaultPort) ":$port" else ""
        val tcUrl = "$scheme://$host$portSuffix/$app$queryPart"
        val fullStream = if (queryPart.isNotEmpty() && !finalStreamName.contains("?")) {
            finalStreamName
        } else {
            finalStreamName
        }

        return Result.success(
            RtmpEndpoint(
                useTls = useTls,
                host = host,
                port = port,
                app = app,
                streamName = fullStream,
                tcUrl = tcUrl
            )
        )
    }
}

object Amf0Codec {
    private const val MARKER_NUMBER: Byte = 0x00
    private const val MARKER_BOOLEAN: Byte = 0x01
    private const val MARKER_STRING: Byte = 0x02
    private const val MARKER_OBJECT: Byte = 0x03
    private const val MARKER_NULL: Byte = 0x05
    private const val MARKER_ECMA_ARRAY: Byte = 0x08
    private const val MARKER_OBJECT_END: Byte = 0x09

    fun writeString(out: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        out.write(MARKER_STRING.toInt())
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    fun writeRawStringKey(out: ByteArrayOutputStream, key: String) {
        val bytes = key.toByteArray(Charsets.UTF_8)
        out.write((bytes.size shr 8) and 0xFF)
        out.write(bytes.size and 0xFF)
        out.write(bytes)
    }

    fun writeNumber(out: ByteArrayOutputStream, value: Double) {
        out.write(MARKER_NUMBER.toInt())
        val buf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).putDouble(value).array()
        out.write(buf)
    }

    fun writeBoolean(out: ByteArrayOutputStream, value: Boolean) {
        out.write(MARKER_BOOLEAN.toInt())
        out.write(if (value) 1 else 0)
    }

    fun writeNull(out: ByteArrayOutputStream) {
        out.write(MARKER_NULL.toInt())
    }

    fun writeObject(out: ByteArrayOutputStream, props: Map<String, Any?>) {
        out.write(MARKER_OBJECT.toInt())
        writeMapEntries(out, props)
    }

    fun writeEcmaArray(out: ByteArrayOutputStream, props: Map<String, Any?>) {
        out.write(MARKER_ECMA_ARRAY.toInt())
        val count = props.size
        out.write((count shr 24) and 0xFF)
        out.write((count shr 16) and 0xFF)
        out.write((count shr 8) and 0xFF)
        out.write(count and 0xFF)
        writeMapEntries(out, props)
    }

    private fun writeMapEntries(out: ByteArrayOutputStream, props: Map<String, Any?>) {
        props.forEach { (k, v) ->
            writeRawStringKey(out, k)
            writeAny(out, v)
        }
        out.write(0x00)
        out.write(0x00)
        out.write(MARKER_OBJECT_END.toInt())
    }

    fun writeAny(out: ByteArrayOutputStream, value: Any?) {
        when (value) {
            null -> writeNull(out)
            is String -> writeString(out, value)
            is Boolean -> writeBoolean(out, value)
            is Number -> writeNumber(out, value.toDouble())
            is Map<*, *> -> {
                val clean = linkedMapOf<String, Any?>()
                value.forEach { (k, v) -> if (k != null) clean[k.toString()] = v }
                writeObject(out, clean)
            }
            else -> writeString(out, value.toString())
        }
    }

    fun encodeCommand(vararg args: Any?): ByteArray {
        val out = ByteArrayOutputStream()
        args.forEach { writeAny(out, it) }
        return out.toByteArray()
    }

    fun encodeMetadata(props: Map<String, Any?>): ByteArray {
        val out = ByteArrayOutputStream()
        writeString(out, "@setDataFrame")
        writeString(out, "onMetaData")
        writeEcmaArray(out, props)
        return out.toByteArray()
    }

    fun decodeAll(bytes: ByteArray): List<Any?> {
        val reader = Reader(bytes)
        val items = mutableListOf<Any?>()
        while (reader.hasRemaining()) {
            items.add(reader.readAny())
        }
        return items
    }

    private class Reader(private val data: ByteArray) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < data.size

        fun readAny(): Any? {
            if (!hasRemaining()) return null
            val marker = data[pos++].toInt() and 0xFF
            return when (marker) {
                0x00 -> readDouble()
                0x01 -> hasRemaining() && (data[pos++].toInt() != 0)
                0x02 -> readShortString()
                0x03 -> readObject()
                0x05, 0x06 -> null
                0x08 -> {
                    pos = (pos + 4).coerceAtMost(data.size) // ECMA count hint
                    readObject()
                }
                0x0C -> readLongString()
                else -> {
                    pos = data.size
                    null
                }
            }
        }

        private fun readDouble(): Double {
            if (pos + 8 > data.size) {
                pos = data.size
                return 0.0
            }
            val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.BIG_ENDIAN).double
            pos += 8
            return v
        }

        private fun readUint16(): Int {
            if (pos + 2 > data.size) {
                pos = data.size
                return 0
            }
            val v = ((data[pos].toInt() and 0xFF) shl 8) or (data[pos + 1].toInt() and 0xFF)
            pos += 2
            return v
        }

        private fun readShortString(): String {
            val len = readUint16().coerceAtMost(data.size - pos)
            val s = String(data, pos, len, Charsets.UTF_8)
            pos += len
            return s
        }

        private fun readLongString(): String {
            if (pos + 4 > data.size) {
                pos = data.size
                return ""
            }
            val len = (((data[pos].toInt() and 0xFF) shl 24) or
                ((data[pos + 1].toInt() and 0xFF) shl 16) or
                ((data[pos + 2].toInt() and 0xFF) shl 8) or
                (data[pos + 3].toInt() and 0xFF)).coerceIn(0, data.size - pos - 4)
            pos += 4
            val s = String(data, pos, len, Charsets.UTF_8)
            pos += len
            return s
        }

        private fun readObject(): Map<String, Any?> {
            val map = linkedMapOf<String, Any?>()
            while (hasRemaining()) {
                val keyLen = readUint16()
                if (keyLen == 0) {
                    if (hasRemaining() && (data[pos].toInt() and 0xFF) == 0x09) {
                        pos++
                    }
                    break
                }
                val safeLen = keyLen.coerceAtMost(data.size - pos)
                val key = String(data, pos, safeLen, Charsets.UTF_8)
                pos += safeLen
                map[key] = readAny()
            }
            return map
        }
    }
}

object FlvMuxer {
    /**
     * Splits an Annex-B byte stream (00 00 01 or 00 00 00 01) into individual raw NAL units.
     */
    fun extractNalUnits(annexB: ByteArray): List<ByteArray> {
        if (annexB.isEmpty()) return emptyList()
        val nalOffsets = mutableListOf<Pair<Int, Int>>() // startOfPayload to endExclusive
        var i = 0
        var currentStart = -1
        while (i < annexB.size) {
            val startCodeLen = when {
                i + 3 < annexB.size && annexB[i] == 0.toByte() && annexB[i + 1] == 0.toByte() &&
                    annexB[i + 2] == 0.toByte() && annexB[i + 3] == 1.toByte() -> 4
                i + 2 < annexB.size && annexB[i] == 0.toByte() && annexB[i + 1] == 0.toByte() &&
                    annexB[i + 2] == 1.toByte() -> 3
                else -> 0
            }
            if (startCodeLen > 0) {
                if (currentStart >= 0 && i > currentStart) {
                    nalOffsets.add(currentStart to i)
                }
                currentStart = i + startCodeLen
                i += startCodeLen
            } else {
                i++
            }
        }
        if (currentStart >= 0 && annexB.size > currentStart) {
            nalOffsets.add(currentStart to annexB.size)
        }
        if (nalOffsets.isEmpty()) {
            // Already a single raw NALU without Annex-B prefix
            return listOf(annexB)
        }
        return nalOffsets.map { (start, end) -> annexB.copyOfRange(start, end) }
    }

    /**
     * Builds an FLV AVC sequence header from MediaCodec csd-0 / csd-1 buffers.
     */
    fun buildAvcSequenceHeader(csd0: ByteArray, csd1: ByteArray?): ByteArray? {
        val allNals = buildList {
            addAll(extractNalUnits(csd0))
            if (csd1 != null && csd1.isNotEmpty()) {
                addAll(extractNalUnits(csd1))
            }
        }
        val sps = allNals.firstOrNull { (it.firstOrNull()?.toInt()?.and(0x1F) ?: 0) == 7 } ?: return null
        val pps = allNals.firstOrNull { (it.firstOrNull()?.toInt()?.and(0x1F) ?: 0) == 8 } ?: return null
        if (sps.size < 4) return null

        val out = ByteArrayOutputStream()
        // FLV VideoTagHeader: Keyframe(1) | CodecID=AVC(7) => 0x17, AVCPacketType=0 (seq header), CTS=0
        out.write(0x17)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)
        out.write(0x00)

        // AVCDecoderConfigurationRecord
        out.write(0x01) // configurationVersion
        out.write(sps[1].toInt() and 0xFF) // AVCProfileIndication
        out.write(sps[2].toInt() and 0xFF) // profile_compatibility
        out.write(sps[3].toInt() and 0xFF) // AVCLevelIndication
        out.write(0xFF) // lengthSizeMinusOne = 3 (4 bytes)
        out.write(0xE1) // numOfSequenceParameterSets = 1
        out.write((sps.size shr 8) and 0xFF)
        out.write(sps.size and 0xFF)
        out.write(sps)
        out.write(0x01) // numOfPictureParameterSets = 1
        out.write((pps.size shr 8) and 0xFF)
        out.write(pps.size and 0xFF)
        out.write(pps)
        return out.toByteArray()
    }

    /**
     * Converts an H.264 Annex-B encoded video frame into an FLV AVC NALU tag payload.
     */
    fun buildAvcFrameTag(annexBFrame: ByteArray, isKeyFrame: Boolean, ctsMs: Int = 0): ByteArray? {
        val nals = extractNalUnits(annexBFrame).filter { nal ->
            val nalType = nal.firstOrNull()?.toInt()?.and(0x1F) ?: 0
            // Skip SPS/PPS inside frame payload since we already emit AVC sequence headers cleanly
            nalType != 7 && nalType != 8 && nal.isNotEmpty()
        }
        if (nals.isEmpty()) return null

        val out = ByteArrayOutputStream()
        out.write(if (isKeyFrame) 0x17 else 0x27)
        out.write(0x01) // AVC NALU
        out.write((ctsMs shr 16) and 0xFF)
        out.write((ctsMs shr 8) and 0xFF)
        out.write(ctsMs and 0xFF)

        nals.forEach { nal ->
            val len = nal.size
            out.write((len shr 24) and 0xFF)
            out.write((len shr 16) and 0xFF)
            out.write((len shr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(nal)
        }
        return out.toByteArray()
    }

    fun buildAacSequenceHeader(audioSpecificConfig: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + audioSpecificConfig.size)
        out.write(0xAF) // SoundFormat=10(AAC), 44kHz, 16-bit, Stereo
        out.write(0x00) // AAC sequence header
        out.write(audioSpecificConfig)
        return out.toByteArray()
    }

    fun buildAacFrameTag(rawAacFrame: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(2 + rawAacFrame.size)
        out.write(0xAF)
        out.write(0x01) // AAC raw
        out.write(rawAacFrame)
        return out.toByteArray()
    }
}

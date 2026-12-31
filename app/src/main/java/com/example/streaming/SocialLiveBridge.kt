package com.example.streaming

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.model.StreamChatMsg
import com.example.model.StreamSocialPlatform
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.random.Random

data class SocialLaunchOutcome(
    val opened: Boolean,
    val message: String
)

object SocialLiveLauncher {
    fun openSocialAppForLive(context: Context, platform: StreamSocialPlatform): SocialLaunchOutcome {
        val pm = context.packageManager
        for (pkg in platform.appPackages) {
            val launchIntent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val ok = runCatching {
                    context.startActivity(launchIntent)
                    true
                }.getOrDefault(false)
                if (ok) {
                    return SocialLaunchOutcome(
                        opened = true,
                        message = "Opened ${platform.displayName}. Tap Go Live inside the app — Yuna's Stream HUD stays ready."
                    )
                }
            }
        }
        return openDashboardUrl(context, platform)
    }

    fun openDashboardUrl(context: Context, platform: StreamSocialPlatform): SocialLaunchOutcome {
        val url = platform.dashboardUrl.trim()
        if (url.isBlank()) {
            return SocialLaunchOutcome(
                opened = false,
                message = "Enter your custom RTMP server URL & Stream Key above to broadcast."
            )
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return if (ok) {
            SocialLaunchOutcome(
                opened = true,
                message = "Opened ${platform.shortName} Creator Dashboard to grab your Stream Key."
            )
        } else {
            SocialLaunchOutcome(
                opened = false,
                message = "Could not open ${platform.shortName} on this device."
            )
        }
    }
}

/**
 * Pure Kotlin read-only Twitch IRC-over-TLS client (`irc.chat.twitch.tv:6697`)
 * using anonymous `justinfan` login — zero API key or OAuth required to read public stream chat.
 */
class TwitchIrcChatClient(
    private val onMessage: (StreamChatMsg) -> Unit,
    private val onConnectionStateChanged: (connected: Boolean, error: String?) -> Unit
) {
    companion object {
        private const val IRC_HOST = "irc.chat.twitch.tv"
        private const val IRC_PORT = 6697

        fun sanitizeChannel(raw: String): String =
            raw.trim()
                .removePrefix("https://www.twitch.tv/")
                .removePrefix("https://twitch.tv/")
                .removePrefix("http://twitch.tv/")
                .removePrefix("#")
                .removePrefix("@")
                .substringBefore("/")
                .substringBefore("?")
                .trim()
                .lowercase()

        fun parseIrcLine(line: String): StreamChatMsg? {
            if (!line.contains(" PRIVMSG ")) return null
            var displayName: String? = null
            var rest = line
            if (rest.startsWith("@")) {
                val spaceIdx = rest.indexOf(' ')
                if (spaceIdx > 0) {
                    val tags = rest.substring(1, spaceIdx).split(';')
                    tags.forEach { tag ->
                        if (tag.startsWith("display-name=")) {
                            displayName = tag.substringAfter("display-name=").takeIf { it.isNotBlank() }
                        }
                    }
                    rest = rest.substring(spaceIdx + 1)
                }
            }
            val userFromPrefix = if (rest.startsWith(":")) {
                rest.substring(1).substringBefore('!').substringBefore(' ')
            } else {
                "viewer"
            }
            val privIdx = rest.indexOf(" PRIVMSG ")
            if (privIdx < 0) return null
            val afterChannel = rest.substring(privIdx + " PRIVMSG ".length)
            val colonIdx = afterChannel.indexOf(" :")
            if (colonIdx < 0) return null
            val text = afterChannel.substring(colonIdx + 2).trim()
            if (text.isBlank()) return null

            val sender = (displayName ?: userFromPrefix).ifBlank { "viewer" }
            val isQuestion = text.contains('?')
            return StreamChatMsg(
                sender = sender,
                text = text,
                isHighlight = false,
                isQuestion = isQuestion
            )
        }
    }

    private val running = AtomicBoolean(false)
    private var socket: SSLSocket? = null
    private var workerThread: Thread? = null

    fun connect(rawChannel: String) {
        val channel = sanitizeChannel(rawChannel)
        if (channel.isBlank()) return
        disconnect()
        running.set(true)
        workerThread = Thread({
            var activeSocket: SSLSocket? = null
            try {
                val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
                activeSocket = (factory.createSocket(IRC_HOST, IRC_PORT) as SSLSocket).apply {
                    soTimeout = 60_000
                    startHandshake()
                }
                socket = activeSocket
                val writer = BufferedWriter(OutputStreamWriter(activeSocket.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(activeSocket.getInputStream(), Charsets.UTF_8))

                val nick = "justinfan${Random.nextInt(10000, 99999)}"
                writer.write("CAP REQ :twitch.tv/tags\r\n")
                writer.write("PASS SCHMOOPIIE\r\n")
                writer.write("NICK $nick\r\n")
                writer.write("JOIN #$channel\r\n")
                writer.flush()

                onConnectionStateChanged(true, null)

                while (running.get()) {
                    val line = reader.readLine() ?: break
                    if (line.startsWith("PING ")) {
                        val payload = line.removePrefix("PING ")
                        writer.write("PONG $payload\r\n")
                        writer.flush()
                        continue
                    }
                    parseIrcLine(line)?.let(onMessage)
                }
            } catch (e: Exception) {
                if (running.get()) {
                    onConnectionStateChanged(false, e.message ?: "Twitch chat disconnected")
                }
            } finally {
                running.set(false)
                runCatching { activeSocket?.close() }
                socket = null
                onConnectionStateChanged(false, null)
            }
        }, "TwitchIrcChat-$channel").apply {
            isDaemon = true
            start()
        }
    }

    fun disconnect() {
        running.set(false)
        runCatching { socket?.close() }
        socket = null
        runCatching { workerThread?.interrupt() }
        workerThread = null
    }
}

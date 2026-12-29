package com.example.model

import java.net.URI
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONObject

/**
 * Models and pure parsing/validation helpers for Yuna's public GitHub Releases updater.
 * Never uses or embeds a GitHub token.
 */
data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val remoteVersionCode: Int?,
    val apkFileName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256AssetUrl: String?,
    val expectedSha256: String?,
    val releaseNotes: String,
    val htmlUrl: String = ""
)

enum class UpdateDownloadPhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    READY_TO_INSTALL,
    NEEDS_INSTALL_PERMISSION,
    ERROR
}

data class AppUpdateUiState(
    val installedVersionName: String = "",
    val installedVersionCode: Int = 1,
    val configuredRepo: String = "",
    val lastCheckAtMs: Long = 0L,
    val ignoredTag: String = "",
    val isChecking: Boolean = false,
    val statusMessage: String? = null,
    val availableRelease: AppReleaseInfo? = null,
    val showUpdateDialog: Boolean = false,
    val downloadPhase: UpdateDownloadPhase = UpdateDownloadPhase.IDLE,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val verifiedSha256: String? = null,
    val readyApkPath: String? = null,
    val errorMessage: String? = null
) {
    val downloadProgress: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f

    fun formattedLastCheck(): String {
        if (lastCheckAtMs <= 0L) return "Not checked yet"
        val fmt = SimpleDateFormat("MMM d, yyyy · HH:mm", Locale.getDefault())
        return fmt.format(Date(lastCheckAtMs))
    }
}

object AppUpdateParser {

    const val DAILY_CHECK_INTERVAL_MS: Long = 24L * 60L * 60L * 1000L

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    private val SHA256_EXACT_REGEX = Regex("^[0-9a-fA-F]{64}$")
    private val SHA256_FIND_REGEX = Regex("\\b([0-9a-fA-F]{64})\\b")
    private val SHA256_LINE_REGEX = Regex("(?i)sha-?256[^0-9a-f]*([0-9a-f]{64})")
    private val VERSION_CODE_REGEX = Regex("(?i)version\\s*code\\s*[:=]\\s*`?(\\d{1,9})`?")

    private val ALLOWED_GITHUB_HOSTS = setOf(
        "api.github.com",
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun normalizeRepoSlug(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val afterHost = when {
            trimmed.startsWith("https://github.com/", ignoreCase = true) ->
                trimmed.substringAfter("github.com/", "")
            trimmed.startsWith("http://github.com/", ignoreCase = true) ->
                trimmed.substringAfter("github.com/", "")
            else -> trimmed
        }
        val cleaned = afterHost.trim().trim('/')
        val segments = cleaned.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return null
        val repoName = segments[1].removeSuffix(".git")
        val candidate = "${segments[0]}/$repoName"
        return candidate.takeIf { REPO_SLUG_REGEX.matches(it) }
    }

    fun isAllowedGitHubHttpsUrl(rawUrl: String?): Boolean {
        if (rawUrl.isNullOrBlank()) return false
        return runCatching {
            val uri = URI(rawUrl.trim())
            if (!"https".equals(uri.scheme, ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            host in ALLOWED_GITHUB_HOSTS || host.endsWith(".githubusercontent.com")
        }.getOrDefault(false)
    }

    fun isValidSha256(hex: String?): Boolean =
        !hex.isNullOrBlank() && SHA256_EXACT_REGEX.matches(hex.trim())

    fun extractSha256FromText(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val trimmed = text.trim()
        if (trimmed.startsWith("sha256:", ignoreCase = true)) {
            val after = trimmed.substringAfter(':').trim()
            if (SHA256_EXACT_REGEX.matches(after)) return after.lowercase(Locale.US)
        }
        SHA256_LINE_REGEX.find(trimmed)?.let { m ->
            return m.groupValues[1].lowercase(Locale.US)
        }
        SHA256_FIND_REGEX.find(trimmed)?.let { m ->
            return m.groupValues[1].lowercase(Locale.US)
        }
        return null
    }

    fun extractVersionCodeFromNotes(body: String?): Int? {
        if (body.isNullOrBlank()) return null
        return VERSION_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    fun cleanVersionName(tagOrVersion: String): String =
        tagOrVersion.trim().removePrefix("v").removePrefix("V").trim()

    fun compareVersions(first: String, second: String): Int {
        val aParts = parseNumericParts(first)
        val bParts = parseNumericParts(second)
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            val a = aParts.getOrElse(i) { 0 }
            val b = bParts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    private fun parseNumericParts(version: String): List<Int> {
        val cleaned = cleanVersionName(version)
            .substringBefore('-')
            .substringBefore('+')
        return cleaned.split('.').mapNotNull { seg ->
            seg.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        }
    }

    fun isRemoteNewer(
        installedVersionName: String,
        installedVersionCode: Int,
        remoteTag: String,
        remoteVersionCode: Int?
    ): Boolean {
        val cmp = compareVersions(remoteTag, installedVersionName)
        if (cmp > 0) return true
        if (cmp < 0) return false
        return remoteVersionCode != null && remoteVersionCode > installedVersionCode
    }

    fun shouldRunDailyCheck(
        lastCheckAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean = lastCheckAtMs <= 0L || (nowMs - lastCheckAtMs) >= DAILY_CHECK_INTERVAL_MS

    /**
     * Parses a public GitHub `/releases/latest` JSON payload.
     * Returns null inside Result.success if the release is draft/prerelease or lacks a valid APK asset.
     */
    fun parseReleaseJson(json: String): Result<AppReleaseInfo?> = runCatching {
        val obj = JSONObject(json)
        if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
            return@runCatching null
        }
        val tagName = obj.optString("tag_name").trim()
        if (tagName.isBlank()) return@runCatching null
        val body = obj.optString("body").trim()
        val htmlUrl = obj.optString("html_url").trim().takeIf { isAllowedGitHubHttpsUrl(it) }.orEmpty()

        val assets = obj.optJSONArray("assets") ?: return@runCatching null
        var apkName = ""
        var apkUrl = ""
        var apkSize = 0L
        var apkDigestSha: String? = null
        var shaAssetUrl: String? = null

        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            val url = asset.optString("browser_download_url").trim()
            if (!isAllowedGitHubHttpsUrl(url)) continue
            when {
                name.endsWith(".apk", ignoreCase = true) && apkUrl.isBlank() -> {
                    apkName = name
                    apkUrl = url
                    apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                    apkDigestSha = extractSha256FromText(asset.optString("digest"))
                }
                name.endsWith(".sha256", ignoreCase = true) ||
                    name.endsWith(".sha256.txt", ignoreCase = true) -> {
                    shaAssetUrl = url
                }
            }
        }
        if (apkUrl.isBlank()) return@runCatching null

        val bodySha = extractSha256FromText(body)
        val expectedSha = apkDigestSha ?: bodySha
        val remoteVersionCode = extractVersionCodeFromNotes(body)

        AppReleaseInfo(
            tagName = tagName,
            versionName = cleanVersionName(tagName),
            remoteVersionCode = remoteVersionCode,
            apkFileName = apkName,
            apkDownloadUrl = apkUrl,
            apkSizeBytes = apkSize,
            sha256AssetUrl = shaAssetUrl,
            expectedSha256 = expectedSha,
            releaseNotes = body.ifBlank { "No release notes provided." },
            htmlUrl = htmlUrl
        )
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    data class ApkCompatibilityInput(
        val installedPackageName: String,
        val apkPackageName: String?,
        val installedSigningDigests: Set<String>,
        val apkSigningDigests: Set<String>,
        val installedVersionCode: Long,
        val apkVersionCode: Long
    )

    fun verifyApkCompatibility(input: ApkCompatibilityInput): Result<Unit> = runCatching {
        val pkg = input.apkPackageName?.trim().orEmpty()
        require(pkg.isNotEmpty()) {
            "Selected file is not a valid Android APK."
        }
        require(pkg == input.installedPackageName) {
            "Package name mismatch ($pkg) — expected ${input.installedPackageName}. Refused so nothing breaks."
        }
        require(input.installedSigningDigests.isNotEmpty() && input.apkSigningDigests.isNotEmpty()) {
            "Could not verify the APK's signing key — refused to protect your data."
        }
        val normalizedInstalled = input.installedSigningDigests.map { it.lowercase(Locale.US) }.toSet()
        val normalizedApk = input.apkSigningDigests.map { it.lowercase(Locale.US) }.toSet()
        require(normalizedInstalled == normalizedApk) {
            "Signing key does not match the installed Yuna app — refused to protect your settings, memory, and keys."
        }
        require(input.apkVersionCode > input.installedVersionCode) {
            "APK build (${input.apkVersionCode}) is not newer than installed build (${input.installedVersionCode})."
        }
    }
}

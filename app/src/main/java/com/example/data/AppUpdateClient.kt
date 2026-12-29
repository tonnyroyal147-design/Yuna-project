package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.model.AppReleaseInfo
import com.example.model.AppUpdateParser
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * Unauthenticated GitHub Releases & local APK updater with strict HTTPS host allowlisting,
 * streaming APK download progress, SHA-256 integrity verification, package/signing-key/versionCode
 * verification, and least-privilege FileProvider install intent creation.
 * Never embeds or sends a GitHub token.
 */
class AppUpdateClient {

    companion object {
        private const val CONNECT_TIMEOUT_MS = 12_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
        private const val MAX_APK_BYTES = 350L * 1024L * 1024L // 350 MB cap
        private const val UPDATES_DIR_NAME = "updates"
        private const val FINAL_APK_NAME = "yuna-update.apk"
        private const val PART_APK_NAME = "yuna-update.apk.part"
        private const val LOCAL_FINAL_APK_NAME = "yuna-local-update.apk"
        private const val LOCAL_PART_APK_NAME = "yuna-local-update.apk.part"
        private const val USER_AGENT = "Yuna-Android-App"

        fun updatesDirectory(context: Context): File =
            File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }

        fun clearCachedUpdateApks(context: Context) {
            val dir = File(context.cacheDir, UPDATES_DIR_NAME)
            if (dir.exists()) {
                runCatching {
                    dir.listFiles()?.forEach { file ->
                        if (file.isFile) file.delete()
                    }
                }
            }
        }

        fun canInstallUnknownApps(context: Context): Boolean =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.packageManager.canRequestPackageInstalls()
            } else {
                true
            }

        fun buildInstallIntent(context: Context, apkFile: File): Intent {
            val updatesDir = updatesDirectory(context).canonicalFile
            val target = apkFile.canonicalFile
            require(target.path.startsWith(updatesDir.path + File.separator)) {
                "Update APK path is outside the allowed cache directory."
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                target
            )
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun computeFileSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            FileInputStream(file).use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun extractSigningCertSha256(packageInfo: PackageInfo?): Set<String> {
            if (packageInfo == null) return emptySet()
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = packageInfo.signingInfo
                val modern = signingInfo?.apkContentsSigners?.takeIf { it.isNotEmpty() }
                    ?: signingInfo?.signingCertificateHistory?.takeIf { it.isNotEmpty() }
                if (modern != null) {
                    modern
                } else {
                    @Suppress("DEPRECATION")
                    packageInfo.signatures
                }
            } else {
                @Suppress("DEPRECATION")
                packageInfo.signatures
            } ?: return emptySet()

            return signatures.mapNotNull { sig ->
                runCatching {
                    val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    digest.joinToString("") { "%02x".format(it) }.lowercase(Locale.US)
                }.getOrNull()
            }.toSet()
        }

        @Suppress("DEPRECATION")
        private fun getInstalledPackageWithSignatures(context: Context): PackageInfo? {
            val pm = context.packageManager
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES).toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                )
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
        }

        @Suppress("DEPRECATION")
        private fun getArchivePackageWithSignatures(context: Context, apkFile: File): PackageInfo? {
            val pm = context.packageManager
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.PackageInfoFlags.of(
                        (PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES).toLong()
                    )
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }
        }
    }

    data class VerifiedApk(
        val file: File,
        val sha256Hex: String
    )

    data class LocalVerifiedApk(
        val file: File,
        val sha256Hex: String,
        val versionName: String,
        val versionCode: Long,
        val sizeBytes: Long
    )

    suspend fun fetchLatestRelease(repoSlug: String): Result<AppReleaseInfo?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val normalized = AppUpdateParser.normalizeRepoSlug(repoSlug)
                    ?: error("Enter a valid public GitHub repository like owner/repo.")
                val apiUrl = "https://api.github.com/repos/$normalized/releases/latest"
                val conn = openGitHubGet(apiUrl, accept = "application/vnd.github+json")
                try {
                    val code = conn.responseCode
                    if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                        error("No published public release found for $normalized.")
                    }
                    if (code == HttpURLConnection.HTTP_FORBIDDEN) {
                        error("GitHub rate limit reached. Please try again later.")
                    }
                    if (code !in 200..299) {
                        error("Could not check updates (HTTP $code).")
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val parsed = AppUpdateParser.parseReleaseJson(body).getOrThrow() ?: return@runCatching null

                    // Prefer checksum file if present (most explicit asset from our release workflow).
                    val resolvedSha = if (!parsed.sha256AssetUrl.isNullOrBlank()) {
                        fetchChecksumAsset(parsed.sha256AssetUrl) ?: parsed.expectedSha256
                    } else {
                        parsed.expectedSha256
                    }
                    parsed.copy(expectedSha256 = resolvedSha)
                } finally {
                    conn.disconnect()
                }
            }
        }

    suspend fun downloadAndVerifyApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit,
        onVerifying: () -> Unit
    ): Result<VerifiedApk> = withContext(Dispatchers.IO) {
        val updatesDir = updatesDirectory(context).canonicalFile
        val partFile = File(updatesDir, PART_APK_NAME).canonicalFile
        val finalFile = File(updatesDir, FINAL_APK_NAME).canonicalFile

        // Enforce strict path confinement within cache/updates/.
        if (!partFile.path.startsWith(updatesDir.path + File.separator) ||
            !finalFile.path.startsWith(updatesDir.path + File.separator)
        ) {
            return@withContext Result.failure(SecurityException("Invalid update cache path."))
        }

        runCatching {
            val expectedSha = release.expectedSha256?.takeIf { AppUpdateParser.isValidSha256(it) }
                ?: if (!release.sha256AssetUrl.isNullOrBlank()) {
                    fetchChecksumAsset(release.sha256AssetUrl)
                } else {
                    null
                }
            require(!expectedSha.isNullOrBlank() && AppUpdateParser.isValidSha256(expectedSha)) {
                "This release is missing a SHA-256 checksum, so Yuna refused to install it."
            }
            require(AppUpdateParser.isAllowedGitHubHttpsUrl(release.apkDownloadUrl)) {
                "Update download URL must be a trusted GitHub HTTPS address."
            }

            if (partFile.exists()) partFile.delete()
            if (finalFile.exists()) finalFile.delete()

            val conn = openGitHubGet(release.apkDownloadUrl, accept = "application/octet-stream")
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    error("APK download failed (HTTP $code).")
                }
                val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
                if (contentLength > MAX_APK_BYTES) {
                    error("Update APK is unexpectedly large.")
                }

                var downloaded = 0L
                val buffer = ByteArray(32 * 1024)
                var lastReportMs = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            downloaded += read
                            if (downloaded > MAX_APK_BYTES) {
                                error("Update APK exceeded maximum allowed size.")
                            }
                            output.write(buffer, 0, read)
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 80L || downloaded == contentLength) {
                                lastReportMs = now
                                onProgress(downloaded, contentLength)
                            }
                        }
                        output.flush()
                    }
                }
                onProgress(downloaded, if (contentLength > 0L) contentLength else downloaded)
            } finally {
                conn.disconnect()
            }

            coroutineContext.ensureActive()
            onVerifying()

            val actualSha = computeFileSha256(partFile)
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                partFile.delete()
                error("SHA-256 check failed — downloaded file was deleted for safety.")
            }

            verifyMatchingPackageName(context, partFile)

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            VerifiedApk(file = finalFile, sha256Hex = actualSha.lowercase())
        }.onFailure {
            if (partFile.exists()) partFile.delete()
        }
    }

    suspend fun stageVerifiedLocalApk(
        context: Context,
        uri: Uri
    ): Result<LocalVerifiedApk> = withContext(Dispatchers.IO) {
        val updatesDir = updatesDirectory(context).canonicalFile
        val partFile = File(updatesDir, LOCAL_PART_APK_NAME).canonicalFile
        val finalFile = File(updatesDir, LOCAL_FINAL_APK_NAME).canonicalFile
        if (!partFile.path.startsWith(updatesDir.path + File.separator) ||
            !finalFile.path.startsWith(updatesDir.path + File.separator)
        ) {
            return@withContext Result.failure(SecurityException("Invalid update cache path."))
        }

        runCatching {
            if (partFile.exists()) partFile.delete()
            if (finalFile.exists()) finalFile.delete()

            val resolver = context.contentResolver
            val stream = resolver.openInputStream(uri)
                ?: error("Could not read the selected file.")
            var copied = 0L
            val buffer = ByteArray(32 * 1024)
            stream.use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        copied += read
                        if (copied > MAX_APK_BYTES) {
                            error("Selected APK is too large.")
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            if (copied < 1024L) {
                error("Selected file is not a valid APK package.")
            }

            val installedInfo = getInstalledPackageWithSignatures(context)
                ?: error("Could not inspect the installed Yuna package.")
            val apkInfo = getArchivePackageWithSignatures(context, partFile)
                ?: error("Selected file is not a valid Android APK package.")

            val installedDigests = extractSigningCertSha256(installedInfo)
            val apkDigests = extractSigningCertSha256(apkInfo)
            val installedCode = PackageInfoCompat.getLongVersionCode(installedInfo)
            val apkCode = PackageInfoCompat.getLongVersionCode(apkInfo)

            AppUpdateParser.verifyApkCompatibility(
                AppUpdateParser.ApkCompatibilityInput(
                    installedPackageName = context.packageName,
                    apkPackageName = apkInfo.packageName,
                    installedSigningDigests = installedDigests,
                    apkSigningDigests = apkDigests,
                    installedVersionCode = installedCode,
                    apkVersionCode = apkCode
                )
            ).getOrThrow()

            val actualSha = computeFileSha256(partFile).lowercase(Locale.US)
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            LocalVerifiedApk(
                file = finalFile,
                sha256Hex = actualSha,
                versionName = apkInfo.versionName?.trim().takeUnless { it.isNullOrBlank() }
                    ?: apkCode.toString(),
                versionCode = apkCode,
                sizeBytes = finalFile.length()
            )
        }.onFailure {
            if (partFile.exists()) partFile.delete()
        }
    }

    private fun verifyMatchingPackageName(context: Context, apkFile: File) {
        val info = getArchivePackageWithSignatures(context, apkFile)
            ?: error("Downloaded file is not a valid Android APK package.")
        if (info.packageName != context.packageName) {
            apkFile.delete()
            error("APK package ID mismatch — refused to install.")
        }
        val installedInfo = getInstalledPackageWithSignatures(context)
        val installedDigests = extractSigningCertSha256(installedInfo)
        val apkDigests = extractSigningCertSha256(info)
        if (installedDigests.isNotEmpty() && apkDigests.isNotEmpty() && installedDigests != apkDigests) {
            apkFile.delete()
            error("APK signing key mismatch — refused to install.")
        }
    }

    private fun fetchChecksumAsset(shaUrl: String): String? {
        if (!AppUpdateParser.isAllowedGitHubHttpsUrl(shaUrl)) return null
        return runCatching {
            val conn = openGitHubGet(shaUrl, accept = "text/plain")
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText().take(256) }
                AppUpdateParser.extractSha256FromText(text)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun openGitHubGet(initialUrl: String, accept: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECTS) {
            require(AppUpdateParser.isAllowedGitHubHttpsUrl(currentUrl)) {
                "Blocked redirect to non-GitHub or insecure URL."
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", USER_AGENT)
                if (currentUrl.startsWith("https://api.github.com/", ignoreCase = true)) {
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (location.isBlank()) error("Invalid redirect response.")
                val nextUrl = if (location.startsWith("https://", ignoreCase = true) ||
                    location.startsWith("http://", ignoreCase = true)
                ) {
                    location
                } else {
                    URL(URL(currentUrl), location).toString()
                }
                currentUrl = nextUrl
            } else {
                return conn
            }
        }
        error("Too many redirects while contacting GitHub Releases.")
    }
}

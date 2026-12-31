package com.example.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.example.model.CallPlatform

data class SocialCallLaunchResult(
    val opened: Boolean,
    val platform: CallPlatform,
    val resolvedName: String,
    val resolvedTarget: String,
    val relationship: String,
    val statusMessage: String
)

/**
 * Launches real phone & social-app calls using zero dangerous permissions:
 * - Phone: ACTION_DIAL (`tel:`)
 * - WhatsApp / Telegram / Instagram / Viber: scoped deep link with graceful app-launch fallback
 * - Messenger / Signal / Discord / LINE / Zoom / Meet: direct app launch intent
 */
object SocialCallLauncher {

    fun isInstalled(context: Context, platform: CallPlatform): Boolean {
        if (platform == CallPlatform.PHONE) return true
        val pm = context.packageManager
        val pkgs = if (platform == CallPlatform.WHATSAPP) {
            listOf("com.whatsapp", "com.whatsapp.w4b")
        } else {
            listOf(platform.packageName)
        }
        return pkgs.any { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }
    }

    fun placeCall(
        context: Context,
        platform: CallPlatform,
        targetInput: String,
        relationshipInput: String = ""
    ): SocialCallLaunchResult {
        val trimmed = targetInput.trim()
        val matched = CallJournalDocumentStore.findMatchingPerson(context, trimmed)
        val resolvedName = matched?.displayName ?: trimmed.ifBlank { "Contact" }
        val resolvedTarget = when {
            looksLikePhoneOrHandle(trimmed) -> trimmed
            matched != null && matched.phoneOrHandle.isNotBlank() -> matched.phoneOrHandle
            else -> trimmed
        }
        val resolvedRel = relationshipInput.trim().ifBlank { matched?.relationship.orEmpty() }
        val pm = context.packageManager

        val opened = when (platform) {
            CallPlatform.PHONE -> {
                val dialDigits = resolvedTarget.replace(Regex("[^+0-9*#]"), "")
                val uri = if (dialDigits.isNotBlank()) Uri.parse("tel:$dialDigits") else Uri.parse("tel:")
                startSafe(context, Intent(Intent.ACTION_DIAL, uri))
            }
            CallPlatform.WHATSAPP -> {
                val digits = resolvedTarget.filter { it.isDigit() }
                val pkg = firstInstalledPackage(pm, listOf("com.whatsapp", "com.whatsapp.w4b"))
                val deepLink = if (digits.length >= 6) {
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits")).apply {
                        if (pkg != null) setPackage(pkg)
                    }
                } else null
                (deepLink != null && startSafe(context, deepLink)) ||
                    (pkg != null && launchPackage(context, pkg))
            }
            CallPlatform.TELEGRAM -> {
                val clean = resolvedTarget.removePrefix("@").trim()
                val isUsername = clean.isNotBlank() && clean.any { it.isLetter() }
                val deepLink = if (isUsername) {
                    Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=${Uri.encode(clean)}")).apply {
                        setPackage(platform.packageName)
                    }
                } else null
                (deepLink != null && startSafe(context, deepLink)) ||
                    launchPackage(context, platform.packageName)
            }
            CallPlatform.INSTAGRAM -> {
                val clean = resolvedTarget.removePrefix("@").trim()
                val isUsername = clean.isNotBlank() && clean.none { it == ' ' } && clean.any { it.isLetter() }
                val deepLink = if (isUsername) {
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://instagram.com/${Uri.encode(clean)}")).apply {
                        setPackage(platform.packageName)
                    }
                } else null
                (deepLink != null && startSafe(context, deepLink)) ||
                    launchPackage(context, platform.packageName)
            }
            CallPlatform.VIBER -> {
                val digits = resolvedTarget.replace(Regex("[^+0-9]"), "")
                val deepLink = if (digits.length >= 6) {
                    Intent(Intent.ACTION_VIEW, Uri.parse("viber://contact?number=${Uri.encode(digits)}")).apply {
                        setPackage(platform.packageName)
                    }
                } else null
                (deepLink != null && startSafe(context, deepLink)) ||
                    launchPackage(context, platform.packageName)
            }
            CallPlatform.MESSENGER,
            CallPlatform.SIGNAL,
            CallPlatform.DISCORD,
            CallPlatform.LINE,
            CallPlatform.ZOOM,
            CallPlatform.MEET -> {
                launchPackage(context, platform.packageName)
            }
        }

        val statusMessage = if (opened) {
            if (platform == CallPlatform.PHONE) {
                "Opened dialer for $resolvedName — logged to your Call Journal."
            } else {
                "Opened ${platform.displayName} for $resolvedName — tap Call inside ${platform.displayName}. Logged to your Call Journal."
            }
        } else {
            "${platform.displayName} isn't installed on this device. Logged your intent to your Call Journal."
        }

        return SocialCallLaunchResult(
            opened = opened,
            platform = platform,
            resolvedName = resolvedName,
            resolvedTarget = resolvedTarget,
            relationship = resolvedRel,
            statusMessage = statusMessage
        )
    }

    private fun looksLikePhoneOrHandle(raw: String): Boolean {
        val t = raw.trim()
        return t.startsWith("@") || t.startsWith("+") || t.count { it.isDigit() } >= 6
    }

    private fun firstInstalledPackage(pm: PackageManager, candidates: List<String>): String? =
        candidates.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }

    private fun launchPackage(context: Context, packageName: String): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return startSafe(context, launchIntent)
    }

    private fun startSafe(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

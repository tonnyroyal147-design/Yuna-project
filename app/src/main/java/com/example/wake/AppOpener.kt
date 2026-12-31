package com.example.wake

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.service.YunaLedgeAccessibilityService

/** Opens installed apps (or a few well-known websites) when the user says "open ...". */
object AppOpener {

    private val request = Regex(
        "^(?:(?:hey |ok )?yuna )?(?:please )?(?:(?:can|could|will) you )?(?:please )?" +
            "(?:open|launch)(?: up)? (?:the |my )?(.+?)(?: app)?(?: for me)?(?: please)?(?: yuna)?$"
    )

    // These belong to Yuna's own screens, or are too vague to be an app name.
    private val notApps = setOf(
        "game", "games", "mood", "mood tracker", "mood check in",
        "outfit", "outfits", "wardrobe", "closet", "it", "this", "that"
    )

    private val websites = mapOf(
        "google" to "https://www.google.com",
        "youtube" to "https://www.youtube.com",
        "gmail" to "https://mail.google.com",
        "facebook" to "https://www.facebook.com",
        "instagram" to "https://www.instagram.com",
        "tiktok" to "https://www.tiktok.com",
        "github" to "https://github.com"
    )

    /** Expects lowercase text with punctuation already removed. */
    fun requestedName(text: String): String? {
        val name = request.find(text)?.groupValues?.get(1)?.trim() ?: return null
        if (name in notApps || name.split(" ").size > 4) return null
        return name
    }

    /** The label and package of the installed app that matches the spoken name. */
    fun find(context: Context, name: String): Pair<String, String>? {
        val pm = context.packageManager
        val wanted = name.replace(" ", "")
        return runCatching {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(query, 0).map { info ->
                val label = info.loadLabel(pm).toString()
                Triple(label.lowercase().filter { it.isLetterOrDigit() }, label, info.activityInfo.packageName)
            }
            var match = apps.firstOrNull { it.first == wanted }
                ?: apps.firstOrNull { it.first == wanted.removePrefix("google") }
            if (match == null && wanted.length >= 3) {
                match = apps.firstOrNull { it.first.startsWith(wanted) }
                    ?: apps.firstOrNull { it.first.contains(wanted) }
            }
            match?.let { it.second to it.third }
        }.getOrNull()
    }

    /** Launches the exact installed package validated by [find]. */
    fun openPackage(context: Context, packageName: String): Boolean {
        val launcher: Context = YunaLedgeAccessibilityService.instance ?: context
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            launcher.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun open(context: Context, name: String): String {
        // The accessibility helper is allowed to open apps while Yuna is in the background.
        val launcher: Context = YunaLedgeAccessibilityService.instance ?: context
        val pm = context.packageManager
        val wanted = name.replace(" ", "")
        val website = websites[wanted]

        return runCatching {
            val query = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(query, 0).map { info ->
                val label = info.loadLabel(pm).toString()
                Triple(label.lowercase().filter { it.isLetterOrDigit() }, label, info.activityInfo)
            }
            var match = apps.firstOrNull { it.first == wanted }
                ?: apps.firstOrNull { it.first == wanted.removePrefix("google") }
            // Only guess at similar names when there is no website to fall back on.
            if (match == null && website == null && wanted.length >= 3) {
                match = apps.firstOrNull { it.first.startsWith(wanted) }
                    ?: apps.firstOrNull { it.first.contains(wanted) }
            }

            when {
                match != null -> {
                    val intent = Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER)
                        .setClassName(match.third.packageName, match.third.name)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    launcher.startActivity(intent)
                    "Opening ${match.second}."
                }
                website != null -> {
                    launcher.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse(website)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    "Opening $name in your browser."
                }
                else -> "I couldn't find an app called $name on your phone."
            }
        }.getOrElse { "I couldn't open $name on this phone." }
    }
}

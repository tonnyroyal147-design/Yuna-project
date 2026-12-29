package com.example.tools

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import com.example.model.PreparedToolDraft
import java.net.URLEncoder

/**
 * Stage 6: Safe Android tool execution.
 * - Never auto-places calls (uses ACTION_DIAL only).
 * - Never auto-sends emails or SMS (uses ACTION_SENDTO so the user always presses Send).
 * - Creates calendar events via system Calendar insert UI so the user reviews & saves.
 */
object YunaToolsExecutor {

    fun openCalendarInsert(context: Context, draft: PreparedToolDraft.CalendarEvent): Result<String> =
        runCatching {
            val endMs = draft.startMs + (draft.durationMinutes.coerceAtLeast(15) * 60_000L)
            val intent = Intent(Intent.ACTION_INSERT).apply {
                data = CalendarContract.Events.CONTENT_URI
                putExtra(CalendarContract.Events.TITLE, draft.title)
                if (draft.location.isNotBlank()) {
                    putExtra(CalendarContract.Events.EVENT_LOCATION, draft.location)
                }
                if (draft.description.isNotBlank()) {
                    putExtra(CalendarContract.Events.DESCRIPTION, draft.description)
                }
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, draft.startMs)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMs)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            "Opened Calendar draft: \"${draft.title}\". Review and tap Save."
        }

    fun openNavigation(context: Context, destination: String): Result<String> =
        runCatching {
            val encoded = URLEncoder.encode(destination.trim(), "UTF-8")
            val navIntent = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (navIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(navIntent)
            } else {
                context.startActivity(geoIntent)
            }
            "Opened directions to \"$destination\"."
        }

    fun openGoogleMapsSearch(context: Context, placeQuery: String): Result<String> =
        runCatching {
            val encoded = URLEncoder.encode(placeQuery.trim(), "UTF-8")
            val mapsIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val geoIntent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (mapsIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(mapsIntent)
            } else {
                context.startActivity(geoIntent)
            }
            "Opened Google Maps search for \"$placeQuery\"."
        }

    fun openGoogleSearch(context: Context, query: String): Result<String> =
        runCatching {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val searchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$encoded")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(searchIntent)
            "Opened Google Search for \"$query\"."
        }

    fun openAppByName(context: Context, appQuery: String): Result<String> =
        runCatching {
            val target = appQuery.trim().lowercase()
            val pm = context.packageManager
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, 0)
            }
            val best = resolved.firstOrNull {
                it.loadLabel(pm).toString().equals(appQuery.trim(), ignoreCase = true)
            } ?: resolved.firstOrNull {
                it.loadLabel(pm).toString().lowercase().contains(target)
            } ?: error("I couldn't find an app named \"$appQuery\" on this device.")

            val pkg = best.activityInfo.packageName
            val launch = pm.getLaunchIntentForPackage(pkg)
                ?: error("Android didn't allow opening \"$appQuery\".")
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            "Opened ${best.loadLabel(pm)}."
        }

    fun prepareDialCall(context: Context, phoneNumber: String): Result<String> =
        runCatching {
            val cleaned = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
            require(cleaned.isNotBlank()) { "Please enter a phone number to dial." }
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(cleaned)}")).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            "Prepared dialer for $cleaned — you press Call."
        }

    fun prepareSms(context: Context, draft: PreparedToolDraft.Sms): Result<String> =
        runCatching {
            val cleaned = draft.to.filter { it.isDigit() || it == '+' }
            val uri = Uri.parse("smsto:${Uri.encode(cleaned)}")
            val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                putExtra("sms_body", draft.body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            "Prepared text message — review and press Send."
        }

    fun prepareEmail(context: Context, draft: PreparedToolDraft.Email): Result<String> =
        runCatching {
            val uri = Uri.parse("mailto:${Uri.encode(draft.to.trim())}")
            val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                putExtra(Intent.EXTRA_SUBJECT, draft.subject)
                putExtra(Intent.EXTRA_TEXT, draft.body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            "Prepared email draft — review and press Send."
        }

    fun openWebUrl(context: Context, url: String): Result<String> =
        runCatching {
            val safeUrl = url.trim().let {
                if (it.startsWith("https://") || it.startsWith("http://")) it else "https://$it"
            }
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
            "Opened source in browser."
        }
}

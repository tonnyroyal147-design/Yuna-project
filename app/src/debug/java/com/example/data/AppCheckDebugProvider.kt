package com.example.data

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

internal fun installDebugAppCheckProvider(context: Context, intent: Intent?) {
    val debugToken = AppCheckSafeguards.normalizeDebugToken(
        intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
    )
    if (debugToken != null) {
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        if (prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()) {
            Log.d(TAG, "App Check debug token configured for this debug installation.")
        } else {
            Log.e(TAG, "Could not persist the App Check debug token.")
        }
    } else {
        Log.w(TAG, "No valid App Check debug token supplied; the SDK may create a debug token.")
    }

    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
        DebugAppCheckProviderFactory.getInstance()
    )
    Log.d(TAG, "Debug App Check provider installed for debug build.")
}

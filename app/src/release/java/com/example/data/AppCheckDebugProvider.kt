package com.example.data

import android.content.Context
import android.content.Intent

internal fun installDebugAppCheckProvider(
    @Suppress("UNUSED_PARAMETER") context: Context,
    @Suppress("UNUSED_PARAMETER") intent: Intent?
) {
    error("The debug App Check provider is not available in release builds.")
}

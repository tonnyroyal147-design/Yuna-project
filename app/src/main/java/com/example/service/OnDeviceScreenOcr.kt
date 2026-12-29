package com.example.service

import android.graphics.Bitmap
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Stage 5: On-device OCR for screen text recognition using bundled ML Kit Latin recognizer.
 * Runs completely on-device with zero network calls and zero persistent image saving.
 */
object OnDeviceScreenOcr {
    private const val TAG = "OnDeviceScreenOcr"
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeText(bitmap: Bitmap): String {
        if (bitmap.isRecycled) return ""
        return suspendCancellableCoroutine { continuation ->
            try {
                val image = InputImage.fromBitmap(bitmap, 0)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        if (continuation.isActive) {
                            continuation.resume(visionText.text.trim())
                        }
                    }
                    .addOnFailureListener { e ->
                        Log.w(TAG, "OCR recognition error", e)
                        if (continuation.isActive) {
                            continuation.resume("")
                        }
                    }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to create InputImage from bitmap", e)
                if (continuation.isActive) {
                    continuation.resume("")
                }
            }
        }
    }

    /**
     * Extracts a concise summary snippet of key text from the screen for session notes.
     */
    fun summarizeOcrText(fullText: String, maxChars: Int = 180): String {
        if (fullText.isBlank()) return ""
        val clean = fullText.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && it.length > 2 }
            .joinToString(" • ")
        return if (clean.length > maxChars) {
            clean.take(maxChars).trimEnd() + "…"
        } else {
            clean
        }
    }
}

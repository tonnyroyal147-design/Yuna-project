package com.example.animation

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.model.YunaAnimationSet
import kotlin.math.roundToInt

/**
 * Single-set-at-a-time WebP frame loader.
 *
 * Ensures at most ONE animation set is decoded in memory at any point: switching sets
 * immediately recycles every bitmap belonging to the previous set. If a short crossfade is
 * desired, only ONE single transition snapshot bitmap is kept briefly and freed right after.
 */
class YunaAnimFrameLoader(
    private val assets: AssetManager
) {
    private val lock = Any()
    private var loadedSet: YunaAnimationSet? = null
    private var loadedFrames: List<Bitmap> = emptyList()

    var recycledBitmapCount: Int = 0
        private set

    val currentSet: YunaAnimationSet?
        get() = synchronized(lock) { loadedSet }

    val loadedSetCount: Int
        get() = synchronized(lock) { if (loadedFrames.isEmpty()) 0 else 1 }

    val activeBitmapCount: Int
        get() = synchronized(lock) { loadedFrames.count { !it.isRecycled } }

    fun getOrLoadSet(set: YunaAnimationSet): List<Bitmap> {
        synchronized(lock) {
            if (loadedSet == set && loadedFrames.isNotEmpty() && loadedFrames.none { it.isRecycled }) {
                return loadedFrames
            }
            recycleCurrentLocked()
            val decoded = buildList(set.frameCount) {
                for (i in 0 until set.frameCount) {
                    val bmp = decodeFrame(set.assetPathForFrame(i))
                    if (bmp != null) add(bmp)
                }
            }
            if (decoded.isNotEmpty()) {
                loadedSet = set
                loadedFrames = decoded
            }
            return decoded
        }
    }

    fun getFrame(set: YunaAnimationSet, frameIndex: Int): Bitmap? {
        val frames = getOrLoadSet(set)
        if (frames.isEmpty()) return null
        val safeIdx = ((frameIndex % frames.size) + frames.size) % frames.size
        return frames[safeIdx].takeIf { !it.isRecycled }
    }

    /**
     * Copies a lightweight single-frame snapshot before switching sets so callers can crossfade
     * for ~160ms while freeing the full previous set immediately.
     */
    fun copyFrameSnapshot(set: YunaAnimationSet, frameIndex: Int): Bitmap? = synchronized(lock) {
        if (loadedSet != set || loadedFrames.isEmpty()) return@synchronized null
        val safeIdx = ((frameIndex % loadedFrames.size) + loadedFrames.size) % loadedFrames.size
        val src = loadedFrames[safeIdx]
        if (src.isRecycled) return@synchronized null
        val cfg = src.config ?: Bitmap.Config.ARGB_8888
        src.copy(cfg, false)
    }

    private fun decodeFrame(assetPath: String): Bitmap? = runCatching {
        assets.open(assetPath).use { stream ->
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inMutable = false
            }
            BitmapFactory.decodeStream(stream, null, opts)
        }
    }.getOrNull()

    fun release() {
        synchronized(lock) {
            recycleCurrentLocked()
        }
    }

    private fun recycleCurrentLocked() {
        loadedFrames.forEach { bmp ->
            if (!bmp.isRecycled) {
                bmp.recycle()
                recycledBitmapCount++
            }
        }
        loadedFrames = emptyList()
        loadedSet = null
    }
}

/**
 * Pure runtime motion evaluator for Yuna's shared procedural polish:
 * - Natural periodic blinking (skipped automatically when [supportsBlink] is false)
 * - Soft breathing wave
 * - Volume-preserving squash and stretch impulse curve
 * - Fast crossfade interpolation factor
 */
object YunaProceduralMotion {
    const val CROSSFADE_DURATION_MS = 160L
    const val BLINK_CYCLE_SEC = 3.8f
    const val BLINK_DURATION_SEC = 0.14f

    /**
     * Returns 0f when eyes are open, ramping smoothly up to 1f (closed) and back to 0f.
     */
    fun blinkClosureAt(timeSec: Float, supportsBlink: Boolean): Float {
        if (!supportsBlink) return 0f
        val pos = (timeSec % BLINK_CYCLE_SEC)
        if (pos > BLINK_DURATION_SEC) return 0f
        val norm = (pos / BLINK_DURATION_SEC).coerceIn(0f, 1f)
        return kotlin.math.sin(norm * Math.PI).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Volume-preserving X/Y scale pair anchored cleanly at the feet for lively squash & stretch.
     */
    fun squashStretchScale(scaleYDelta: Float): Pair<Float, Float> {
        val sy = (1f + scaleYDelta).coerceIn(0.86f, 1.14f)
        val sx = (1f / kotlin.math.sqrt(sy.toDouble())).toFloat()
        return sx to sy
    }

    fun breathingOffset(timeSec: Float, gain: Float = 1f): Pair<Float, Float> {
        val wave = kotlin.math.sin(timeSec * (2f * Math.PI.toFloat() / 3.4f)) * gain
        val sy = 1f + wave * 0.011f
        val sx = 1f - wave * 0.006f
        return sx to sy
    }

    fun crossfadeProgress(elapsedMs: Long, durationMs: Long = CROSSFADE_DURATION_MS): Float {
        if (durationMs <= 0L) return 1f
        return (elapsedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    fun frameIndexForElapsed(
        elapsedMs: Long,
        set: YunaAnimationSet
    ): Int {
        if (set.frameCount <= 1) return 0
        val rawIdx = (elapsedMs.toDouble() / set.frameDurationMs.toDouble()).roundToInt().coerceAtLeast(0)
        return if (set.looping) {
            rawIdx % set.frameCount
        } else {
            rawIdx.coerceAtMost(set.frameCount - 1)
        }
    }
}

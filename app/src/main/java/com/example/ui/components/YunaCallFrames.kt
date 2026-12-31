package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.model.CameraLensFacing
import kotlin.math.roundToInt

private const val MINI_SCALE = 0.34f

/**
 * Video-call style frames. The camera starts as a small frame over Yuna. Tap it to make it
 * fill the stage while Yuna becomes the small frame; tap her to swap back. The small frame can
 * be dragged anywhere and settles against the nearest side.
 *
 * [stage] stays at the same place in the composition, so the 3D model is not reloaded.
 */
@Composable
fun BoxScope.YunaCallFrames(
    cameraActive: Boolean,
    lensFacing: CameraLensFacing,
    onFlipCamera: () -> Unit,
    onAskCameraView: () -> Unit,
    onStopCamera: () -> Unit,
    stage: @Composable () -> Unit
) {
    val density = LocalDensity.current
    var area by remember { mutableStateOf(IntSize.Zero) }
    var cameraBig by rememberSaveable { mutableStateOf(false) }
    // Where the small frame sits. Starts at the top right, under the title bar.
    var position by remember { mutableStateOf<Offset?>(null) }

    LaunchedEffect(cameraActive) {
        if (!cameraActive) cameraBig = false
    }
    val big = cameraActive && cameraBig

    val margin = with(density) { 10.dp.toPx() }
    val top = with(density) { 62.dp.toPx() }
    val cameraWidth = with(density) { 118.dp.toPx() }
    val cameraHeight = with(density) { 166.dp.toPx() }
    val smallWidth = if (big) area.width * MINI_SCALE else cameraWidth
    val smallHeight = if (big) area.height * MINI_SCALE else cameraHeight

    fun clamp(p: Offset) = Offset(
        p.x.coerceIn(margin, (area.width - smallWidth - margin).coerceAtLeast(margin)),
        p.y.coerceIn(margin, (area.height - smallHeight - margin).coerceAtLeast(margin))
    )

    val spot = clamp(position ?: Offset(area.width.toFloat(), top))

    fun move(delta: Offset) {
        position = clamp((position ?: spot) + delta)
    }

    fun snapToSide() {
        val current = position ?: return
        val toLeft = current.x + smallWidth / 2f < area.width / 2f
        position = clamp(Offset(if (toLeft) 0f else area.width.toFloat(), current.y))
    }

    Box(Modifier.matchParentSize().onSizeChanged { area = it })

    val corner = RoundedCornerShape(22.dp / MINI_SCALE)
    Box(
        modifier = if (big) {
            Modifier
                .fillMaxSize()
                .zIndex(3f)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = MINI_SCALE
                    scaleY = MINI_SCALE
                    translationX = spot.x
                    translationY = spot.y
                    shape = corner
                    clip = true
                }
                .background(Color(0xFF1B1730))
                .border(5.dp, MaterialTheme.colorScheme.primary, corner)
        } else {
            Modifier.fillMaxSize()
        }
    ) {
        stage()
        if (big) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures(onTap = { cameraBig = false }) }
                    .pointerInput(area) {
                        detectDragGestures(onDragEnd = { snapToSide() }) { change, drag ->
                            change.consume()
                            move(drag * MINI_SCALE)
                        }
                    }
            )
        }
    }

    if (cameraActive) {
        Box(
            modifier = if (big) {
                Modifier.matchParentSize().zIndex(1f)
            } else {
                Modifier
                    .offset { IntOffset(spot.x.roundToInt(), spot.y.roundToInt()) }
                    .size(118.dp, 166.dp)
                    .zIndex(2f)
            }
        ) {
            YunaLiveCameraPreview(
                lensFacing = lensFacing,
                onFlipCamera = onFlipCamera,
                onAskCameraView = onAskCameraView,
                onStopCamera = onStopCamera,
                modifier = Modifier.fillMaxSize(),
                gestureModifier = if (big) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(Unit) { detectTapGestures(onTap = { cameraBig = true }) }
                        .pointerInput(area) {
                            detectDragGestures(onDragEnd = { snapToSide() }) { change, drag ->
                                change.consume()
                                move(drag)
                            }
                        }
                }
            )
        }
    }
}

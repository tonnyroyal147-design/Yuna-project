package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.model.CameraLensFacing
import com.example.service.CameraFrameHolder
import java.util.concurrent.Executors

private const val TAG = "YunaLiveCamera"
private const val MAX_FRAME_DIM = 960

/**
 * Compact live front/back CameraX preview card overlaid on Yuna's stage when enabled.
 * Captures at most 1 frame/sec in memory into [CameraFrameHolder] and never writes files to disk.
 */
@Composable
fun YunaLiveCameraPreview(
    lensFacing: CameraLensFacing,
    onFlipCamera: () -> Unit,
    onAskCameraView: () -> Unit,
    onStopCamera: () -> Unit,
    modifier: Modifier = Modifier,
    gestureModifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember(context) {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                ProcessCameraProvider.getInstance(context).get().unbindAll()
            }
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(lensFacing, lifecycleOwner, previewView) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val mainExecutor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        val listener = Runnable {
            runCatching {
                val provider = cameraProviderFuture.get()
                boundProvider = provider
                val selector = if (lensFacing == CameraLensFacing.FRONT) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }

                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { analyzer ->
                        analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                            try {
                                val now = System.currentTimeMillis()
                                if (CameraFrameHolder.shouldCaptureNextFrame(now)) {
                                    imageProxyToScaledBitmap(
                                        imageProxy = imageProxy,
                                        mirrorHorizontally = (lensFacing == CameraLensFacing.FRONT)
                                    )?.let { scaled ->
                                        CameraFrameHolder.updateFrame(scaled, now)
                                    }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Camera frame capture failed", e)
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            }.onFailure { err ->
                Log.w(TAG, "Failed to bind CameraX use cases", err)
            }
        }

        cameraProviderFuture.addListener(listener, mainExecutor)

        onDispose {
            runCatching { boundProvider?.unbindAll() }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF141122),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .width(142.dp)
            .height(200.dp)
            .testTag("live_camera_preview_card")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Tap to swap, drag to move
            Box(Modifier.fillMaxSize().then(gestureModifier))

            // Top badge & close button
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(start = 8.dp, end = 0.dp, top = 2.dp, bottom = 2.dp)
            ) {
                Text(
                    text = if (lensFacing == CameraLensFacing.FRONT) "Front" else "Back",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                IconButton(
                    onClick = onStopCamera,
                    modifier = Modifier.testTag("preview_stop_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.live_cam_stop),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Bottom quick action bar (Flip + Ask)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.50f))
                    .padding(vertical = 2.dp)
            ) {
                IconButton(
                    onClick = onFlipCamera,
                    modifier = Modifier.testTag("preview_flip_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Cameraswitch,
                        contentDescription = stringResource(R.string.live_cam_flip),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onAskCameraView,
                    modifier = Modifier.testTag("preview_ask_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = stringResource(R.string.live_cam_ask),
                        tint = Color(0xFFD0BCFF),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun imageProxyToScaledBitmap(imageProxy: ImageProxy, mirrorHorizontally: Boolean): Bitmap? {
    val raw = runCatching { imageProxy.toBitmap() }.getOrNull() ?: return null
    val rotation = imageProxy.imageInfo.rotationDegrees
    val maxSide = maxOf(raw.width, raw.height).coerceAtLeast(1)
    val scale = if (maxSide > MAX_FRAME_DIM) MAX_FRAME_DIM.toFloat() / maxSide else 1f

    if (rotation == 0 && !mirrorHorizontally && scale >= 0.99f) {
        return raw
    }

    val matrix = Matrix().apply {
        if (rotation != 0) postRotate(rotation.toFloat())
        if (mirrorHorizontally) postScale(-1f, 1f)
        if (scale < 0.99f) postScale(scale, scale)
    }

    return runCatching {
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }.also { result ->
        if (result.getOrNull() !== raw && !raw.isRecycled) {
            raw.recycle()
        }
    }.getOrNull()
}

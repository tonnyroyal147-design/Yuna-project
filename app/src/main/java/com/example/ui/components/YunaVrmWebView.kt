package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.WebViewAssetLoader
import com.example.data.VrmStorageManager
import com.example.model.VrmBridgeCommand
import org.json.JSONObject
import java.io.FileInputStream

private const val VRM_STAGE_URL = "https://appassets.androidplatform.net/assets/yuna_vrm/index.html"
private const val JS_BRIDGE_NAME = "YunaAndroid"

/**
 * Transparent Android WebView hosting Three.js + @pixiv/three-vrm + @pixiv/three-vrm-animation.
 * - Serves bundled assets and app-private saved .vrm models securely via WebViewAssetLoader.
 * - Forwards mood, gaze, lip-sync, bottom inset fraction, and motion commands.
 * - Automatically pauses rendering when lifecycle moves to background/hidden.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YunaVrmWebView(
    lookTargetX: Float,
    lookTargetY: Float,
    voiceVolume: Float,
    moodName: String = "idle",
    bottomInsetFraction: Float = 0f,
    pendingCommand: VrmBridgeCommand?,
    onCommandDispatched: (Long) -> Unit,
    onVrmStatusJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .addPathHandler("/yuna-model/") { path ->
                val safeFile = VrmStorageManager.resolveSafeLocalVrmFile(context, path)
                    ?: return@addPathHandler null
                WebResourceResponse(
                    "application/octet-stream",
                    null,
                    200,
                    "OK",
                    mapOf("Cache-Control" to "no-store"),
                    FileInputStream(safeFile)
                )
            }
            .build()
    }

    val mainHandler = remember { android.os.Handler(android.os.Looper.getMainLooper()) }
    val jsBridge = remember(onVrmStatusJson) {
        object {
            @JavascriptInterface
            fun onStageReady() {
                mainHandler.post { pageReady = true }
            }

            @JavascriptInterface
            fun onVrmStatus(json: String) {
                onVrmStatusJson(json)
            }
        }
    }

    // Pause / resume WebGL rendering loop with lifecycle to save battery when hidden
    DisposableEffect(lifecycleOwner, webViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val wv = webViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    wv.evaluateJavascript("window.YunaStage && window.YunaStage.pause();", null)
                    wv.onPause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    wv.onResume()
                    wv.evaluateJavascript("window.YunaStage && window.YunaStage.resume();", null)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(lookTargetX, lookTargetY, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val nx = lookTargetX.coerceIn(-1f, 1f)
        val ny = (-lookTargetY).coerceIn(-1f, 1f)
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setLookTarget($nx, $ny);", null)
    }

    LaunchedEffect(moodName, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val arg = JSONObject.quote(moodName.lowercase())
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setMood($arg);", null)
    }

    LaunchedEffect(bottomInsetFraction, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val frac = bottomInsetFraction.coerceIn(0f, 0.55f)
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setBottomInsetFraction($frac);", null)
    }

    LaunchedEffect(voiceVolume, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val vol = voiceVolume.coerceIn(0f, 1f)
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setVoiceVolume($vol);", null)
    }

    LaunchedEffect(pendingCommand, pageReady, webViewRef) {
        val cmd = pendingCommand ?: return@LaunchedEffect
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect

        when (cmd) {
            is VrmBridgeCommand.PlayMotion -> {
                val idArg = JSONObject.quote(cmd.motionId)
                wv.evaluateJavascript("window.YunaStage && window.YunaStage.playMotion($idArg);", null)
                onCommandDispatched(cmd.seq)
            }
            is VrmBridgeCommand.ReloadSavedVrm -> {
                wv.evaluateJavascript("window.YunaStage && window.YunaStage.loadSavedVrm();", null)
                onCommandDispatched(cmd.seq)
            }
            is VrmBridgeCommand.LoadVrm -> {
                val fileArg = JSONObject.quote(cmd.fileName)
                val dataArg = JSONObject.quote(cmd.base64)
                wv.evaluateJavascript(
                    "window.YunaStage && window.YunaStage.loadVrmBase64($fileArg, $dataArg);",
                    null
                )
                onCommandDispatched(cmd.seq)
            }
            is VrmBridgeCommand.LoadAnimation -> {
                val motionArg = JSONObject.quote(cmd.motionId)
                val fileArg = JSONObject.quote(cmd.fileName)
                val dataArg = JSONObject.quote(cmd.base64)
                wv.evaluateJavascript(
                    "window.YunaStage && window.YunaStage.loadAnimationBase64($motionArg, $fileArg, $dataArg);",
                    null
                )
                onCommandDispatched(cmd.seq)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                evaluateJavascript("window.YunaStage && window.YunaStage.pause();", null)
                removeJavascriptInterface(JS_BRIDGE_NAME)
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(Color.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    mediaPlaybackRequiresUserGesture = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                }
                addJavascriptInterface(jsBridge, JS_BRIDGE_NAME)
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)

                    override fun onPageFinished(view: WebView, url: String) {
                        view.evaluateJavascript("Boolean(window.YunaStage)") { raw ->
                            if (raw == "true") {
                                pageReady = true
                                view.evaluateJavascript("window.YunaStage && window.YunaStage.getStatus();", null)
                            }
                        }
                    }
                }
                webViewRef = this
                loadUrl(VRM_STAGE_URL)
            }
        }
    )
}

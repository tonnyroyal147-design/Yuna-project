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
import androidx.webkit.WebViewAssetLoader
import com.example.model.VrmBridgeCommand
import org.json.JSONObject

private const val VRM_STAGE_URL = "https://appassets.androidplatform.net/assets/yuna_vrm/index.html"
private const val JS_BRIDGE_NAME = "YunaAndroid"

/**
 * Transparent Android WebView hosting Three.js + @pixiv/three-vrm + @pixiv/three-vrm-animation.
 * Assets are served securely via WebViewAssetLoader with file/content access disabled.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YunaVrmWebView(
    lookTargetX: Float,
    lookTargetY: Float,
    voiceVolume: Float,
    pendingCommand: VrmBridgeCommand?,
    onCommandDispatched: (Long) -> Unit,
    onVrmStatusJson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    val jsBridge = remember(onVrmStatusJson) {
        object {
            @JavascriptInterface
            fun onVrmStatus(json: String) {
                onVrmStatusJson(json)
            }
        }
    }

    // Forward smooth gaze target into the VRM scene
    LaunchedEffect(lookTargetX, lookTargetY, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val nx = lookTargetX.coerceIn(-1f, 1f)
        val ny = (-lookTargetY).coerceIn(-1f, 1f)
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setLookTarget($nx, $ny);", null)
    }

    // Forward live voice volume for 'aa' mouth lip-sync
    LaunchedEffect(voiceVolume, pageReady, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        val vol = voiceVolume.coerceIn(0f, 1f)
        wv.evaluateJavascript("window.YunaStage && window.YunaStage.setVoiceVolume($vol);", null)
    }

    // Dispatch one-shot commands (play motion, load .vrm, load .vrma/.fbx)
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
                        pageReady = true
                        view.evaluateJavascript("window.YunaStage && window.YunaStage.getStatus();", null)
                    }
                }
                webViewRef = this
                loadUrl(VRM_STAGE_URL)
            }
        }
    )
}

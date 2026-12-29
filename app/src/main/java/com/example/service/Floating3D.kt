package com.example.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewAssetLoader
import com.example.data.VrmStorageManager
import com.example.data.YunaPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.FileInputStream

/**
 * A tiny 3D Yuna drawn over the floating 2D one. The 2D view stays underneath (invisible)
 * so tapping, dragging and walking keep working. It removes itself when the 2D view goes away.
 */
class Floating3D(
    private val context: Context,
    private val windowManager: WindowManager,
    private val avatar: View,
    private val avatarParams: WindowManager.LayoutParams
) {
    private val handler = Handler(Looper.getMainLooper())
    private var web: WebView? = null
    private var params: WindowManager.LayoutParams? = null
    private var waited = 0

    private val follow = object : Runnable {
        override fun run() {
            if (!avatar.isAttachedToWindow) {
                // Either not on screen yet, or the 2D Yuna was removed
                if (web != null || waited++ > 100) stop() else handler.postDelayed(this, 32L)
                return
            }
            if (web == null && !create()) return
            val view = web ?: return
            val lp = params ?: return
            if (view.visibility != avatar.visibility) {
                view.visibility = avatar.visibility
                if (avatar.visibility == View.VISIBLE) view.onResume() else view.onPause()
            }
            if (lp.x != avatarParams.x || lp.y != avatarParams.y ||
                lp.width != avatarParams.width || lp.height != avatarParams.height
            ) {
                lp.x = avatarParams.x
                lp.y = avatarParams.y
                lp.width = avatarParams.width
                lp.height = avatarParams.height
                runCatching { windowManager.updateViewLayout(view, lp) }
            }
            handler.postDelayed(this, 32L)
        }
    }

    fun start() {
        if (!VrmStorageManager.hasSavedVrm(context)) return // no 3D model saved
        CoroutineScope(Dispatchers.Main).launch {
            // Respect the "use 2D Yuna" choice
            val prefer2d = runCatching {
                YunaPreferencesRepository(context.applicationContext).storedData.first().prefer2dYuna
            }.getOrDefault(false)
            if (!prefer2d) handler.post(follow)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun create(): Boolean = runCatching {
        val assets = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .addPathHandler("/yuna-model/") { path ->
                VrmStorageManager.resolveSafeLocalVrmFile(context, path)?.let {
                    WebResourceResponse("application/octet-stream", null, FileInputStream(it))
                }
            }
            .build()

        val view = WebView(context)
        view.setBackgroundColor(Color.TRANSPARENT)
        view.settings.javaScriptEnabled = true
        view.settings.allowFileAccess = false
        view.settings.allowContentAccess = false
        view.addJavascriptInterface(object {
            @JavascriptInterface
            fun onVrmStatus(json: String) {
                // Hide the 2D picture only once the 3D model is really on screen
                if (runCatching { JSONObject(json).optBoolean("modelLoaded") }.getOrDefault(false)) {
                    handler.post { avatar.alpha = 0f }
                }
            }
        }, "YunaAndroid")
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView,
                request: WebResourceRequest
            ): WebResourceResponse? = assets.shouldInterceptRequest(request.url)
        }

        val lp = WindowManager.LayoutParams(
            avatarParams.width,
            avatarParams.height,
            avatarParams.type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = avatarParams.gravity
        lp.x = avatarParams.x
        lp.y = avatarParams.y

        windowManager.addView(view, lp)
        web = view
        params = lp
        view.loadUrl("https://appassets.androidplatform.net/assets/yuna_vrm/index.html")
    }.isSuccess

    private fun stop() {
        handler.removeCallbacksAndMessages(null)
        web?.let {
            runCatching { windowManager.removeView(it) }
            it.destroy()
        }
        web = null
        params = null
        avatar.alpha = 1f
    }
}

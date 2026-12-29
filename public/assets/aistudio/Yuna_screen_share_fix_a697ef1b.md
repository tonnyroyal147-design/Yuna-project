# Yuna screen share fix

Apply every change below exactly to the current project. Each change shows the code to FIND and the code to REPLACE it WITH.
Keep all other code, including the in-app updater. If a FIND block doesn't match, adapt it carefully without removing newer features, and tell me.
Then build, fix any errors, and report what changed.

## File: `app/src/main/java/com/example/MainActivity.kt`

### Change 1
FIND:
```kotlin
import com.example.model.OutreachEmailDraft
import com.example.service.FloatingYunaService
import com.example.service.FloatingYunaStateHolder
import com.example.ui.YunaScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
```
REPLACE WITH:
```kotlin
import com.example.model.OutreachEmailDraft
import com.example.service.FloatingYunaService
import com.example.service.FloatingYunaStateHolder
import com.example.service.ScreenFrameHolder
import com.example.ui.YunaScreen
import com.example.ui.theme.YunaTheme
import com.example.viewmodel.YunaViewModel
```

### Change 2
FIND:
```kotlin
                }
            }

            val readScreenSeq by viewModel.readScreenRequestSeq.collectAsStateWithLifecycle()
            LaunchedEffect(readScreenSeq) {
                if (readScreenSeq > 0L) {
```
REPLACE WITH:
```kotlin
                }
            }

            // Continuous screen share (the share button). The launcher above stays one-shot.
            val screenShareLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val data = result.data
                if (result.resultCode == Activity.RESULT_OK && data != null) {
                    viewModel.startScreenShare(result.resultCode, data)
                    if (!FloatingYunaService.hasOverlayAccess(this@MainActivity)) {
                        showFloatingAccessDialog()
                    }
                } else {
                    viewModel.showSnack(getString(R.string.screen_share_cancelled))
                }
            }

            val readScreenSeq by viewModel.readScreenRequestSeq.collectAsStateWithLifecycle()
            LaunchedEffect(readScreenSeq) {
                if (readScreenSeq > 0L) {
```

### Change 3
FIND:
```kotlin
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ ->
                launchScreenCapturePrompt(screenCaptureLauncher)
            }

            val reminderNotifLauncher = rememberLauncherForActivityResult(
```
REPLACE WITH:
```kotlin
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ ->
                launchScreenCapturePrompt(screenShareLauncher)
            }

            val reminderNotifLauncher = rememberLauncherForActivityResult(
```

### Change 4
FIND:
```kotlin
            val overlayPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { _ ->
                if (Settings.canDrawOverlays(this@MainActivity)) {
                    FloatingYunaService.start(this@MainActivity)
                } else {
                    viewModel.showSnack(getString(R.string.floating_permission_needed))
```
REPLACE WITH:
```kotlin
            val overlayPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { _ ->
                if (FloatingYunaService.hasOverlayAccess(this@MainActivity)) {
                    FloatingYunaService.start(this@MainActivity)
                } else {
                    viewModel.showSnack(getString(R.string.floating_permission_needed))
```

### Change 5
FIND:
```kotlin
                                return@YunaScreen
                            }
                        }
                        launchScreenCapturePrompt(screenCaptureLauncher)
                    },
                    onStopScreenShare = viewModel::stopScreenShare,
                    onAskAboutScreen = viewModel::askAboutScreen,
```
REPLACE WITH:
```kotlin
                                return@YunaScreen
                            }
                        }
                        launchScreenCapturePrompt(screenShareLauncher)
                    },
                    onStopScreenShare = viewModel::stopScreenShare,
                    onAskAboutScreen = viewModel::askAboutScreen,
```

### Change 6
FIND:
```kotlin
            viewModel.showSnack("Floating Yuna closed.")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.floating_permission_explain_title)
                .setMessage(R.string.floating_permission_explain_body)
```
REPLACE WITH:
```kotlin
            viewModel.showSnack("Floating Yuna closed.")
            return
        }
        if (!FloatingYunaService.hasOverlayAccess(this)) {
            val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            if (activityManager?.isLowRamDevice == true) {
                showFloatingAccessDialog()
                return
            }
            android.app.AlertDialog.Builder(this)
                .setTitle(R.string.floating_permission_explain_title)
                .setMessage(R.string.floating_permission_explain_body)
```

### Change 7
FIND:
```kotlin
                    )
                    runCatching { overlayPermissionLauncher.launch(intent) }
                }
                .setNegativeButton(R.string.floating_permission_cancel, null)
                .show()
            return
```
REPLACE WITH:
```kotlin
                    )
                    runCatching { overlayPermissionLauncher.launch(intent) }
                }
                .setNeutralButton(R.string.floating_use_accessibility) { _, _ ->
                    showFloatingAccessDialog()
                }
                .setNegativeButton(R.string.floating_permission_cancel, null)
                .show()
            return
```

### Change 8
FIND:
```kotlin
        viewModel.showSnack("Yuna is now floating! Switch apps anytime.")
    }

    private fun requestPinYunaWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(this)
```
REPLACE WITH:
```kotlin
        viewModel.showSnack("Yuna is now floating! Switch apps anytime.")
    }

    private fun showFloatingAccessDialog() {
        android.app.AlertDialog.Builder(this)
            .setTitle(R.string.floating_a11y_title)
            .setMessage(R.string.floating_a11y_body)
            .setPositiveButton(R.string.floating_permission_continue) { _, _ ->
                runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            }
            .setNegativeButton(R.string.floating_permission_cancel, null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Coming back from Settings while sharing: show the floating ball now.
        if (ScreenFrameHolder.isSharing.value &&
            !FloatingYunaStateHolder.state.value.isRunning &&
            FloatingYunaService.hasOverlayAccess(this)
        ) {
            FloatingYunaService.start(this)
        }
    }

    private fun requestPinYunaWidget() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appWidgetManager = AppWidgetManager.getInstance(this)
```

### Change 9
FIND:
```kotlin
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            viewModel.showSnack("Open your phone Settings → Accessibility → Yuna Ledge Detector.")
        }
    }

```
REPLACE WITH:
```kotlin
        runCatching {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }.onFailure {
            viewModel.showSnack("Open your phone Settings → Accessibility → Yuna Floating Helper.")
        }
    }

```

## File: `app/src/main/java/com/example/service/FloatingOverlayControls.kt`

### Change 10
FIND:
```kotlin
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainRouter
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
```
REPLACE WITH:
```kotlin
import com.example.data.YunaAiRepository
import com.example.data.YunaPreferencesRepository
import com.example.model.AiBrainRouter
import com.example.model.AiFeatureCapability
import com.example.model.AiProvider
import com.example.model.AiTaskSlot
import com.example.model.BrainRouteDecision
```

### Change 11
FIND:
```kotlin
        val safeHistory = if (isLocked) emptyList() else stored.messages.takeLast(6)
        val aiModels = stored.aiModels
        val isOnline = DeviceActionExecutor.isOnline(context)
        val decision = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = isOnline,
            startedOfflineInAuto = stored.startedOfflineInAuto,
            hasImageAttachment = false,
            requestedCapabilities = emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )

        return when (decision) {
            is BrainRouteDecision.Blocked -> decision.message
            is BrainRouteDecision.AskOnlineConfirmation -> {
```
REPLACE WITH:
```kotlin
        val safeHistory = if (isLocked) emptyList() else stored.messages.takeLast(6)
        val aiModels = stored.aiModels
        val isOnline = DeviceActionExecutor.isOnline(context)
        fun route(withImage: Boolean) = AiBrainRouter.resolveRoute(
            aiModels = aiModels,
            taskSlot = AiTaskSlot.QUICK_CHAT,
            isOnline = isOnline,
            startedOfflineInAuto = stored.startedOfflineInAuto,
            hasImageAttachment = withImage,
            requestedCapabilities = if (withImage) listOf(AiFeatureCapability.IMAGES) else emptyList(),
            allowOnlineOnce = false,
            forceGemini = false,
            forceOnDevice = false
        )

        // While I am sharing, a typed message carries the latest screen frame (never when locked).
        var frame = if (!isLocked && ScreenFrameHolder.isSharing.value) {
            runCatching { ScreenFrameHolder.getLatestFrameCopy() }.getOrNull()
        } else {
            null
        }
        var screenNote = ""
        var decision = route(withImage = frame != null)
        if (frame != null && decision !is BrainRouteDecision.ExecuteCloud) {
            frame = null
            decision = route(withImage = false)
            screenNote = "\n(I couldn't use your screen with the current model or mode.)"
        }

        return when (decision) {
            is BrainRouteDecision.Blocked -> decision.message
            is BrainRouteDecision.AskOnlineConfirmation -> {
```

### Change 12
FIND:
```kotlin
                        context.getString(AiProvider.ON_DEVICE.labelRes),
                        aiModels.onDevice.fileName.ifBlank { AiProvider.ON_DEVICE.defaultQuickModel }
                    )
                    "$clean\n— $badge"
                } catch (_: Exception) {
                    "I couldn't run your on-device model right now. Open Yuna to check it."
                } finally {
```
REPLACE WITH:
```kotlin
                        context.getString(AiProvider.ON_DEVICE.labelRes),
                        aiModels.onDevice.fileName.ifBlank { AiProvider.ON_DEVICE.defaultQuickModel }
                    )
                    "$clean$screenNote\n— $badge"
                } catch (_: Exception) {
                    "I couldn't run your on-device model right now. Open Yuna to check it."
                } finally {
```

### Change 13
FIND:
```kotlin
                            userMessage = message,
                            mode = stored.selectedMode,
                            memory = safeMemory,
                            screenFrame = null,
                            onPartial = {}
                        )
                        res.rawText to res.usedModel
```
REPLACE WITH:
```kotlin
                            userMessage = message,
                            mode = stored.selectedMode,
                            memory = safeMemory,
                            screenFrame = frame,
                            onPartial = {}
                        )
                        res.rawText to res.usedModel
```

### Change 14
FIND:
```kotlin
                            memory = safeMemory,
                            history = safeHistory,
                            userMessage = message,
                            screenFrame = null
                        )
                        out to model
                    }
```
REPLACE WITH:
```kotlin
                            memory = safeMemory,
                            history = safeHistory,
                            userMessage = message,
                            screenFrame = frame
                        )
                        out to model
                    }
```

### Change 15
FIND:
```kotlin
                            context.getString(provider.labelRes),
                            actualModel
                        )
                        "$clean\n— $badge"
                    }
                }.getOrElse {
                    "Couldn't reach ${context.getString(provider.labelRes)} right now."
```
REPLACE WITH:
```kotlin
                            context.getString(provider.labelRes),
                            actualModel
                        )
                        "$clean$screenNote\n— $badge"
                    }
                }.getOrElse {
                    "Couldn't reach ${context.getString(provider.labelRes)} right now."
```

## File: `app/src/main/java/com/example/service/FloatingYunaService.kt`

### Change 16
FIND:
```kotlin
        private const val BALL_VERTICAL_MARGIN_DP = 36f
        private const val BALL_AVOID_PADDING_DP = 6f

        fun start(context: Context) {
            val intent = Intent(context, FloatingYunaService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
```
REPLACE WITH:
```kotlin
        private const val BALL_VERTICAL_MARGIN_DP = 36f
        private const val BALL_AVOID_PADDING_DP = 6f

        /** True when we may draw over other apps, by either permission. */
        fun hasOverlayAccess(context: Context): Boolean =
            Settings.canDrawOverlays(context) || YunaLedgeAccessibilityService.instance != null

        fun start(context: Context) {
            if (!hasOverlayAccess(context)) return
            val intent = Intent(context, FloatingYunaService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
```

### Change 17
FIND:
```kotlin
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var avatarView: FloatingYunaView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var keyboardButtonView: YunaBallView? = null
```
REPLACE WITH:
```kotlin
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val handler = Handler(Looper.getMainLooper())

    private var useAccessibilityOverlay = false

    private var avatarView: FloatingYunaView? = null
    private var avatarParams: WindowManager.LayoutParams? = null
    private var keyboardButtonView: YunaBallView? = null
```

### Change 18
FIND:
```kotlin
            }
        }

        if (!Settings.canDrawOverlays(this)) {
            FloatingYunaStateHolder.update { it.copy(isRunning = false) }
            stopSelf()
            return START_NOT_STICKY
        }

        val initialSnap = FloatingYunaStateHolder.state.value
        ballOnRightEdge = initialSnap.ballOnRightEdge
        ballPosYFraction = initialSnap.ballPosYFraction
```
REPLACE WITH:
```kotlin
            }
        }

        if (!hasOverlayAccess(this)) {
            // A foreground start must still post its notification, or Android kills the app.
            startForegroundCompat(buildNotification())
            FloatingYunaStateHolder.update { it.copy(isRunning = false) }
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        if (avatarView == null) {
            val accessibility = YunaLedgeAccessibilityService.instance
            useAccessibilityOverlay = !Settings.canDrawOverlays(this) && accessibility != null
            // Accessibility windows must be added through the accessibility service's WindowManager.
            val host: Context = if (useAccessibilityOverlay) accessibility!! else this
            windowManager = host.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        }

        val initialSnap = FloatingYunaStateHolder.state.value
        ballOnRightEdge = initialSnap.ballOnRightEdge
        ballPosYFraction = initialSnap.ballPosYFraction
```

### Change 19
FIND:
```kotlin
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        }
        chatOverlayView = overlay
        runCatching { windowManager.addView(overlay, lp) }
        bar.input.requestFocus()
```
REPLACE WITH:
```kotlin
        )
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            if (useAccessibilityOverlay) {
                WindowManager.LayoutParams.WRAP_CONTENT
            } else {
                WindowManager.LayoutParams.MATCH_PARENT
            },
            overlayWindowType(),
            if (useAccessibilityOverlay) {
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            } else {
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            },
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
        }
        if (useAccessibilityOverlay) {
            lp.y = dp(36f)
            overlay.setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_OUTSIDE) {
                    removeChatBarView()
                    true
                } else {
                    false
                }
            }
        }
        chatOverlayView = overlay
        runCatching { windowManager.addView(overlay, lp) }
        bar.input.requestFocus()
```

### Change 20
FIND:
```kotlin
    }

    private fun overlayWindowType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
```
REPLACE WITH:
```kotlin
    }

    private fun overlayWindowType(): Int =
        if (useAccessibilityOverlay) {
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
```

## File: `app/src/main/java/com/example/service/YunaLedgeAccessibilityService.kt`

### Change 21
FIND:
```kotlin
class YunaLedgeAccessibilityService : AccessibilityService() {

    companion object {
        private const val MAX_VISITED_NODES = 120
        private const val MAX_TREE_DEPTH = 10
        private const val MIN_SCAN_INTERVAL_MS = 220L
```
REPLACE WITH:
```kotlin
class YunaLedgeAccessibilityService : AccessibilityService() {

    companion object {
        /** Set while connected, so Yuna can draw an accessibility overlay on low-memory phones. */
        @Volatile
        var instance: YunaLedgeAccessibilityService? = null
            private set

        private const val MAX_VISITED_NODES = 120
        private const val MAX_TREE_DEPTH = 10
        private const val MIN_SCAN_INTERVAL_MS = 220L
```

### Change 22
FIND:
```kotlin

    override fun onServiceConnected() {
        super.onServiceConnected()
        ScreenLedgeHolder.setServiceConnected(true)
        refreshLedgesIfActive()
    }
```
REPLACE WITH:
```kotlin

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        if (ScreenFrameHolder.isSharing.value) {
            runCatching { FloatingYunaService.start(this) }
        }
        ScreenLedgeHolder.setServiceConnected(true)
        refreshLedgesIfActive()
    }
```

### Change 23
FIND:
```kotlin
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        ScreenLedgeHolder.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        ScreenLedgeHolder.setServiceConnected(false)
        super.onDestroy()
    }
```
REPLACE WITH:
```kotlin
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        if (!android.provider.Settings.canDrawOverlays(this)) FloatingYunaService.stop(this)
        ScreenLedgeHolder.setServiceConnected(false)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        ScreenLedgeHolder.setServiceConnected(false)
        super.onDestroy()
    }
```

## File: `app/src/main/java/com/example/viewmodel/YunaViewModel.kt`

### Change 24
FIND:
```kotlin
        showSnack("Microphone permission is needed for voice chat.")
    }

    fun startScreenShare(resultCode: Int, data: Intent) {
        val state = _uiState.value
        if (state.aiModels.privateModeEnabled || state.aiModels.brainMode == AiBrainMode.OFFLINE) {
```
REPLACE WITH:
```kotlin
        showSnack("Microphone permission is needed for voice chat.")
    }

    /** So stopping the share also closes a floating Yuna that only the share opened. */
    private var floatingStartedByShare = false

    fun startScreenShare(resultCode: Int, data: Intent) {
        val state = _uiState.value
        if (state.aiModels.privateModeEnabled || state.aiModels.brainMode == AiBrainMode.OFFLINE) {
```

### Change 25
FIND:
```kotlin
            return
        }
        ScreenCaptureService.start(getApplication(), resultCode, data)
        FloatingYunaService.start(getApplication())
        FloatingYunaService.setTempHiddenForCapture(getApplication(), false)
        _uiState.update {
```
REPLACE WITH:
```kotlin
            return
        }
        ScreenCaptureService.start(getApplication(), resultCode, data)
        floatingStartedByShare = !FloatingYunaStateHolder.state.value.isRunning
        FloatingYunaService.start(getApplication())
        FloatingYunaService.setTempHiddenForCapture(getApplication(), false)
        _uiState.update {
```

### Change 26
FIND:
```kotlin

    fun stopScreenShare() {
        ScreenCaptureService.stop(getApplication())
        _uiState.update {
            it.copy(
                isSharingScreen = false,
```
REPLACE WITH:
```kotlin

    fun stopScreenShare() {
        ScreenCaptureService.stop(getApplication())
        if (floatingStartedByShare) {
            floatingStartedByShare = false
            FloatingYunaService.stop(getApplication())
        }
        _uiState.update {
            it.copy(
                isSharingScreen = false,
```

## File: `app/src/main/res/values/strings.xml`

### Change 27
FIND:
```xml
    <string name="floating_chibi_mode_desc">Shrink Yuna into a compact, cute chibi silhouette while floating.</string>
    <string name="floating_edge_climb_title">Climb buttons &amp; icons</string>
    <string name="floating_edge_climb_note">Off by default. Uses a read-only Accessibility Service solely to read visible button and icon positions as ledges—never taps, types, or stores anything. When off, Yuna climbs screen edges only.</string>
    <string name="floating_ledge_service_label">Yuna Ledge Detector</string>
    <string name="floating_ledge_service_desc">Reads only the positions of visible buttons and icons so floating Yuna can climb and sit on them. Never taps, types, reads text, or stores anything.</string>
    <string name="floating_ledge_status_on">Ledge service active</string>
    <string name="floating_ledge_status_needed">Enable \"Yuna Ledge Detector\" in Accessibility settings</string>
    <string name="floating_open_accessibility">Open Accessibility settings</string>
    <string name="floating_read_screen_action">Read my screen</string>
    <string name="floating_keyboard_cd">Type to Yuna</string>
```
REPLACE WITH:
```xml
    <string name="floating_chibi_mode_desc">Shrink Yuna into a compact, cute chibi silhouette while floating.</string>
    <string name="floating_edge_climb_title">Climb buttons &amp; icons</string>
    <string name="floating_edge_climb_note">Off by default. Uses a read-only Accessibility Service solely to read visible button and icon positions as ledges—never taps, types, or stores anything. When off, Yuna climbs screen edges only.</string>
    <string name="floating_ledge_service_label">Yuna Floating Helper</string>
    <string name="floating_ledge_service_desc">Lets floating Yuna and her typing button appear over other apps. If you also turn on climbing, it reads only the positions of buttons and icons. It never taps, types, reads text or stores anything.</string>
    <string name="floating_ledge_status_on">Ledge service active</string>
    <string name="floating_ledge_status_needed">Enable \"Yuna Floating Helper\" in Accessibility settings</string>
    <string name="floating_open_accessibility">Open Accessibility settings</string>
    <string name="floating_read_screen_action">Read my screen</string>
    <string name="floating_keyboard_cd">Type to Yuna</string>
```

### Change 28
FIND:
```xml
    <string name="permission_not_now">Not now</string>
    <string name="anim_sets_2d_label">2D Animation Sets (26 WebP sets)</string>
    <string name="anim_sets_clear_preview">Auto</string>
</resources>
```
REPLACE WITH:
```xml
    <string name="permission_not_now">Not now</string>
    <string name="anim_sets_2d_label">2D Animation Sets (26 WebP sets)</string>
    <string name="anim_sets_clear_preview">Auto</string>
    <string name="floating_use_accessibility">Use Accessibility</string>
    <string name="floating_a11y_title">Float Yuna with Accessibility</string>
    <string name="floating_a11y_body">Turn on \"Yuna Floating Helper\" in Accessibility settings so her button can appear over other apps. If Android says Restricted setting, open Settings, Apps, Yuna, tap the three dots and Allow restricted settings.</string>
</resources>
```

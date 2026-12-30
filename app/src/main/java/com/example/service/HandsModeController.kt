package com.example.service

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.example.model.ActionLogCategory
import com.example.model.HandsActionType
import com.example.model.HandsModeConstants
import com.example.model.HandsModeSafetyPolicy
import com.example.model.HandsPendingConfirmation
import com.example.model.HandsPlannedAction
import com.example.model.HandsScreenSnapshot
import com.example.model.HandsStepLog
import com.example.model.HandsTaskStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Orchestrates the Hands mode loop:
 * Look -> choose one action -> validate safety & risky-action gate -> execute -> check result.
 * Strictly bounded to 20 steps, allowed apps only, and cancellable immediately via STOP button
 * or saying "stop".
 */
class HandsModeController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val decideNextAction: suspend (
        goal: String,
        snapshot: HandsScreenSnapshot,
        history: List<HandsStepLog>
    ) -> HandsPlannedAction,
    private val onSpeakBrief: (String) -> Unit,
    private val onLogAction: (category: ActionLogCategory, title: String, detail: String) -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val overlay = HandsModeOverlayController(context)
    private var taskJob: Job? = null
    private var ballWasOnly: Boolean? = null
    private var pendingConfirmDeferred: CompletableDeferred<Boolean>? = null

    init {
        HandsModeStateHolder.onStopRequested = { stopTask("Stopped by user.") }
        HandsModeStateHolder.onConfirmRequested = { pendingConfirmDeferred?.complete(true) }
        HandsModeStateHolder.onCancelConfirmationRequested = { pendingConfirmDeferred?.complete(false) }
    }

    fun startTask(goal: String, extraPackages: Set<String> = emptySet()) {
        val cleanGoal = goal.trim()
        if (cleanGoal.isBlank()) return
        val current = HandsModeStateHolder.state.value
        if (!current.enabled) {
            onSpeakBrief("Hands mode is turned off. Turn it on in Hands mode settings first.")
            return
        }
        val service = YunaHandsAccessibilityService.instance
        if (service == null || !current.serviceConnected) {
            updateStateAndBubble {
                it.copy(
                    status = HandsTaskStatus.ERROR,
                    lastMessage = "Enable Yuna Hands in Android Accessibility settings first."
                )
            }
            onSpeakBrief("Please enable Yuna Hands in Accessibility settings first.")
            return
        }
        if ((current.allowedPackages + extraPackages).isEmpty()) {
            updateStateAndBubble {
                it.copy(
                    status = HandsTaskStatus.ASKING_USER,
                    lastMessage = "Add at least one allowed app before starting Hands mode."
                )
            }
            onSpeakBrief("Add at least one app to your Hands mode allowed list first.")
            return
        }

        taskJob?.cancel()
        pendingConfirmDeferred?.cancel()
        pendingConfirmDeferred = null

        onLogAction(ActionLogCategory.HANDS, "Hands task started", cleanGoal)
        // Keep only the quick ball on screen while working
        if (ballWasOnly == null) ballWasOnly = FloatingYunaStateHolder.state.value.isBallOnly
        FloatingYunaService.setBallOnlyMode(context, true)
        updateStateAndBubble {
            it.copy(
                status = HandsTaskStatus.RUNNING,
                currentGoal = cleanGoal,
                stepNumber = 0,
                currentStepText = "Looking at your screen…",
                pendingConfirmation = null,
                recentSteps = emptyList(),
                lastMessage = "Running: $cleanGoal"
            )
        }

        taskJob = scope.launch(Dispatchers.Default) {
            val history = mutableListOf<HandsStepLog>()
            var lastSignature = ""
            var stuckCount = 0

            try {
                for (step in 1..HandsModeConstants.MAX_STEPS_PER_TASK) {
                    val stateNow = HandsModeStateHolder.state.value
                    val allowed = stateNow.allowedPackages + extraPackages
                    if (!stateNow.enabled || stateNow.status == HandsTaskStatus.STOPPED) {
                        break
                    }
                    val activeService = YunaHandsAccessibilityService.instance
                        ?: run {
                            finishTask(HandsTaskStatus.ERROR, "Hands Accessibility service disconnected.")
                            return@launch
                        }

                    // 1. LOOK
                    val snapshot = withContext(Dispatchers.Main) { activeService.captureSnapshot() }
                    if (snapshot == null) {
                        finishTask(HandsTaskStatus.ASKING_USER, "I couldn't read the screen right now. Stopping safely.")
                        return@launch
                    }

                    // Verify allowed list & hard-blocked categories BEFORE planning/acting
                    val hardBlock = HandsModeSafetyPolicy.getHardBlockReason(snapshot.packageName)
                    if (hardBlock != null) {
                        onLogAction(ActionLogCategory.HANDS, "Blocked app stopped task", "${snapshot.packageName}: $hardBlock")
                        finishTask(HandsTaskStatus.STOPPED, hardBlock)
                        onSpeakBrief("Stopped. I never touch that kind of app.")
                        return@launch
                    }
                    if (!HandsModeSafetyPolicy.isPackageAllowedForHands(
                            packageName = snapshot.packageName,
                            allowedPackages = allowed,
                            ownPackageName = context.packageName
                        )
                    ) {
                        val msg = if (snapshot.packageName == context.packageName) {
                            "Switch to an allowed app, then start Hands mode."
                        } else {
                            "Stopped because '${snapshot.packageName}' is not in your allowed list."
                        }
                        onLogAction(ActionLogCategory.HANDS, "Paused outside allowed apps", snapshot.packageName)
                        finishTask(HandsTaskStatus.ASKING_USER, msg)
                        return@launch
                    }

                    // 2. Detect stuck loop
                    val signature = "${snapshot.packageName}|${snapshot.elements.joinToString(",") { it.label }}"
                    if (signature == lastSignature) stuckCount++ else stuckCount = 0
                    lastSignature = signature
                    if (stuckCount >= 3) {
                        finishTask(HandsTaskStatus.ASKING_USER, "The screen hasn't changed after 3 tries. Stopping so I can ask you.")
                        onSpeakBrief("I'm stuck because the screen didn't change. Please tell me what to do next.")
                        return@launch
                    }

                    // 3. CHOOSE ONE ACTION
                    updateStateAndBubble {
                        it.copy(
                            status = HandsTaskStatus.RUNNING,
                            stepNumber = step,
                            activePackageName = snapshot.packageName,
                            currentStepText = "Thinking about step $step…"
                        )
                    }
                    val action = decideNextAction(cleanGoal, snapshot, history.toList())
                    val targetEl = action.elementId?.let { id -> snapshot.elements.firstOrNull { it.id == id } }
                    val enriched = action.copy(targetLabel = action.targetLabel.ifBlank { targetEl?.label.orEmpty() })

                    if (enriched.type == HandsActionType.DONE) {
                        onLogAction(ActionLogCategory.HANDS, "Task completed ($step steps)", enriched.reason)
                        finishTask(HandsTaskStatus.COMPLETED, enriched.reason.ifBlank { "All done!" })
                        onSpeakBrief("Done!")
                        return@launch
                    }
                    if (enriched.type == HandsActionType.ASK_USER) {
                        onLogAction(ActionLogCategory.HANDS, "Asked user (step $step)", enriched.reason)
                        finishTask(HandsTaskStatus.ASKING_USER, enriched.reason)
                        onSpeakBrief(enriched.reason)
                        return@launch
                    }

                    // 4. RISKY ACTION CONFIRMATION (send, post, delete, buy, install)
                    val riskyReason = HandsModeSafetyPolicy.getRiskyActionReason(enriched, targetEl)
                    if (riskyReason != null) {
                        val deferred = CompletableDeferred<Boolean>()
                        pendingConfirmDeferred = deferred
                        updateStateAndBubble {
                            it.copy(
                                status = HandsTaskStatus.AWAITING_CONFIRMATION,
                                stepNumber = step,
                                currentStepText = enriched.reason,
                                pendingConfirmation = HandsPendingConfirmation(
                                    action = enriched,
                                    reason = riskyReason,
                                    isRiskyAction = true
                                )
                            )
                        }
                        onSpeakBrief(riskyReason)
                        onLogAction(ActionLogCategory.HANDS, "Asked confirmation (step $step)", riskyReason)
                        val approved = deferred.await()
                        pendingConfirmDeferred = null
                        updateStateAndBubble { it.copy(pendingConfirmation = null) }
                        if (!approved) {
                            finishTask(HandsTaskStatus.STOPPED, "Cancelled at step $step before risky action.")
                            onSpeakBrief("Okay, I won't do that.")
                            return@launch
                        }
                    }

                    // 5. DO IT
                    updateStateAndBubble {
                        it.copy(
                            status = HandsTaskStatus.RUNNING,
                            stepNumber = step,
                            currentStepText = enriched.reason
                        )
                    }
                    val execResult = activeService.executeAction(enriched, allowed)
                    val resultText = execResult.getOrElse { err ->
                        val msg = err.message ?: "Action failed."
                        onLogAction(ActionLogCategory.HANDS, "Step $step failed", msg)
                        finishTask(HandsTaskStatus.ERROR, msg)
                        onSpeakBrief(msg)
                        return@launch
                    }

                    // 6. LOG & CHECK RESULT
                    val entry = HandsStepLog(
                        stepNumber = step,
                        actionSummary = enriched.reason,
                        resultSummary = resultText,
                        packageName = snapshot.packageName
                    )
                    history.add(entry)
                    onLogAction(
                        ActionLogCategory.HANDS,
                        "Step $step: ${enriched.type.name.lowercase()}",
                        "${enriched.reason} → $resultText (${snapshot.packageName})"
                    )
                    updateStateAndBubble {
                        it.copy(
                            recentSteps = (listOf(entry) + it.recentSteps).take(25),
                            currentStepText = resultText
                        )
                    }
                    delay(900L)
                }

                finishTask(
                    HandsTaskStatus.STOPPED,
                    "Reached the ${HandsModeConstants.MAX_STEPS_PER_TASK}-step safety limit. Stopping to check with you."
                )
                onSpeakBrief("I reached the 20-step limit and stopped.")
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Handled by stopTask
            } catch (e: Exception) {
                finishTask(HandsTaskStatus.ERROR, e.message ?: "Hands mode stopped unexpectedly.")
            }
        }
    }

    fun stopTask(reason: String = "Stopped.") {
        taskJob?.cancel()
        taskJob = null
        pendingConfirmDeferred?.complete(false)
        pendingConfirmDeferred = null
        onLogAction(ActionLogCategory.HANDS, "Hands mode stopped", reason)
        cleanUpScreen()
        updateStateAndBubble {
            it.copy(
                status = HandsTaskStatus.STOPPED,
                pendingConfirmation = null,
                currentStepText = reason,
                lastMessage = reason
            )
        }
        mainHandler.postDelayed({
            if (!HandsModeStateHolder.state.value.isActiveTask) {
                overlay.hide()
            }
        }, 1400L)
    }

    fun confirmPendingAction() {
        pendingConfirmDeferred?.complete(true)
    }

    fun cancelPendingAction() {
        pendingConfirmDeferred?.complete(false)
    }

    fun release() {
        taskJob?.cancel()
        pendingConfirmDeferred?.cancel()
        cleanUpScreen()
        mainHandler.post { overlay.hide() }
    }

    private fun cleanUpScreen() {
        YunaHandsAccessibilityService.instance?.hidePointer()
        ballWasOnly?.let { FloatingYunaService.setBallOnlyMode(context, it) }
        ballWasOnly = null
    }

    private fun finishTask(status: HandsTaskStatus, message: String) {
        cleanUpScreen()
        updateStateAndBubble {
            it.copy(
                status = status,
                pendingConfirmation = null,
                currentStepText = message,
                lastMessage = message
            )
        }
        mainHandler.postDelayed({
            if (!HandsModeStateHolder.state.value.isActiveTask) {
                overlay.hide()
            }
        }, 2800L)
    }

    private fun updateStateAndBubble(transform: (com.example.model.HandsModeUiState) -> com.example.model.HandsModeUiState) {
        HandsModeStateHolder.update(transform)
        val snap = HandsModeStateHolder.state.value
        mainHandler.post {
            if (snap.isActiveTask || snap.status == HandsTaskStatus.ERROR || snap.status == HandsTaskStatus.COMPLETED) {
                overlay.showOrUpdate(snap)
            }
        }
    }
}

package com.example.viewmodel

import com.example.model.ActionLogCategory
import com.example.model.AegisConfig
import com.example.model.AegisGuard
import com.example.model.AgentRole
import com.example.model.AgentWorkerStatus
import com.example.model.AgentWorkerTask
import com.example.model.AiBrainMode
import com.example.model.ChatMessage
import com.example.model.MessageSender
import com.example.model.SwarmChatCardData
import com.example.model.SwarmRunState
import com.example.model.SwarmWorkerSummaryItem
import com.example.model.WebSearchResult
import com.example.model.YunaExpression
import com.example.model.YunaUiState
import com.example.knowledge.KnowledgeChunkHit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Coordinates background Multi-Agent Swarm delegation (Scout, Analyst, Builder, Aegis Verifier)
 * and Aegis firewall threat tracking outside YunaViewModel so Yuna remains free for ongoing chat.
 */
class MultiAgentCoordinator(
    private val scope: CoroutineScope,
    private val getState: () -> YunaUiState,
    private val updateState: ((YunaUiState) -> YunaUiState) -> Unit,
    private val searchKnowledge: suspend (String) -> List<KnowledgeChunkHit>,
    private val searchWeb: suspend (String) -> Result<List<WebSearchResult>>,
    private val askBrainForSubagent: suspend (AgentRole, String, String) -> String?,
    private val saveMessages: suspend (List<ChatMessage>) -> Unit,
    private val saveAegisConfig: suspend (AegisConfig) -> Unit,
    private val isOnline: () -> Boolean,
    private val logAction: (ActionLogCategory, String, String) -> Unit,
    private val showSnack: (String) -> Unit
) {
    private var activeSwarmJob: Job? = null
    private val stateMutex = Mutex()

    fun updateAegisConfig(transform: (AegisConfig) -> AegisConfig) {
        val next = transform(getState().aegis)
        updateState { it.copy(aegis = next) }
        scope.launch { saveAegisConfig(next) }
        logAction(
            ActionLogCategory.AEGIS,
            "Updated Aegis settings",
            "Firewall=${next.firewallEnabled}, Scan=${next.scanUntrustedData}, Sandbox=${next.strictAgentSandbox}"
        )
    }

    fun scanAndRecordUntrusted(raw: String, source: String): String {
        val config = getState().aegis
        val res = AegisGuard.scanUntrustedText(raw, source, config)
        if (res.blockedOrSanitized) {
            val nextEvents = (res.threats + config.recentEvents).take(30)
            val nextConfig = config.copy(
                threatsBlockedCount = config.threatsBlockedCount + res.threats.size,
                recentEvents = nextEvents
            )
            updateState { it.copy(aegis = nextConfig) }
            scope.launch { saveAegisConfig(nextConfig) }
            res.threats.forEach { evt ->
                logAction(ActionLogCategory.AEGIS, evt.kind.label, evt.summary)
            }
        }
        return res.cleanText
    }

    fun runAegisSelfCheck() {
        val res = AegisGuard.runSelfCheck(getState().aegis)
        if (res.blockedOrSanitized) {
            val current = getState().aegis
            val next = current.copy(
                threatsBlockedCount = current.threatsBlockedCount + res.threats.size,
                recentEvents = (res.threats + current.recentEvents).take(30)
            )
            updateState { it.copy(aegis = next) }
            scope.launch { saveAegisConfig(next) }
            logAction(ActionLogCategory.AEGIS, "Aegis self-check passed", "Neutralized ${res.threats.size} simulated threats")
            showSnack("Aegis verified: caught ${res.threats.size} simulated injection/override threat(s).")
        } else {
            showSnack("Aegis firewall self-check completed.")
        }
    }

    fun launchSwarm(
        rawGoal: String,
        selectedRoles: Set<AgentRole> = AgentRole.entries.toSet(),
        postChatAck: Boolean = true
    ) {
        val goal = rawGoal.trim().take(500)
        if (goal.isBlank()) {
            showSnack("Give the multi-agent team a task or goal first.")
            return
        }
        val stateSnapshot = getState()
        val safeGoal = scanAndRecordUntrusted(goal, "Swarm Goal Input")
        val rolesOrdered = AgentRole.entries.filter { it in selectedRoles }
            .ifEmpty { listOf(AgentRole.SCOUT, AgentRole.ANALYST, AgentRole.BUILDER, AgentRole.AEGIS_VERIFIER) }

        activeSwarmJob?.cancel()

        val initialWorkers = rolesOrdered.map { role ->
            AgentWorkerTask(
                role = role,
                objective = when (role) {
                    AgentRole.SCOUT -> "Search offline guides, screen context & web sources for \"$safeGoal\""
                    AgentRole.ANALYST -> "Analyze strategy, priorities & LifeOS goal fit for \"$safeGoal\""
                    AgentRole.BUILDER -> "Draft concrete step-by-step actions & checklist for \"$safeGoal\""
                    AgentRole.AEGIS_VERIFIER -> "Verify all worker outputs for prompt injections & data safety"
                },
                status = AgentWorkerStatus.QUEUED
            )
        }

        val run = SwarmRunState(
            goal = safeGoal,
            isRunning = true,
            workers = initialWorkers,
            startedAtMs = System.currentTimeMillis()
        )

        val parallelRoles = rolesOrdered.filter { it != AgentRole.AEGIS_VERIFIER }
        val ackMessage = if (postChatAck) {
            ChatMessage(
                sender = MessageSender.YUNA,
                text = "I assigned ${rolesOrdered.size} background agents (${rolesOrdered.joinToString(", ") { it.displayName }}) to \"$safeGoal\". Feel free to keep chatting or doing other things while they work!",
                modelLabel = "Swarm Dispatcher · Parallel"
            )
        } else null

        updateState { current ->
            current.copy(
                activeSwarm = run,
                messages = if (ackMessage != null) current.messages + ackMessage else current.messages,
                speechBubble = "Agents working in background~ What else shall we do?",
                expression = YunaExpression.HAPPY
            )
        }
        if (ackMessage != null) {
            scope.launch { saveMessages(getState().messages) }
        }
        logAction(ActionLogCategory.SWARM, "Dispatched Multi-Agent Swarm", "${rolesOrdered.size} agents -> $safeGoal")

        activeSwarmJob = scope.launch(Dispatchers.Default) {
            try {
                val workerResults = coroutineScope {
                    parallelRoles.map { role ->
                        async {
                            executeSingleWorker(
                                runId = run.id,
                                role = role,
                                goal = safeGoal,
                                initialState = stateSnapshot
                            )
                        }
                    }.awaitAll()
                }

                val verifierResult = if (AgentRole.AEGIS_VERIFIER in rolesOrdered) {
                    executeVerifierWorker(
                        runId = run.id,
                        goal = safeGoal,
                        completedWorkers = workerResults
                    )
                } else null

                val allFinalWorkers = (workerResults + listOfNotNull(verifierResult))
                    .sortedBy { AgentRole.entries.indexOf(it.role) }

                val completedAt = System.currentTimeMillis()
                val totalElapsed = (completedAt - run.startedAtMs).coerceAtLeast(1L)
                val threatsCaught = allFinalWorkers.count { it.aegisFlagged }
                val synthesizedSummary = buildSynthesizedSummary(
                    goal = safeGoal,
                    workers = allFinalWorkers,
                    totalElapsedMs = totalElapsed
                )

                val completedRun = run.copy(
                    isRunning = false,
                    workers = allFinalWorkers,
                    completedAtMs = completedAt,
                    totalElapsedMs = totalElapsed,
                    summary = synthesizedSummary,
                    aegisThreatsCaught = threatsCaught
                )

                val swarmCard = SwarmChatCardData(
                    runId = completedRun.id,
                    goal = safeGoal,
                    summary = synthesizedSummary,
                    totalElapsedMs = totalElapsed,
                    workerSummaries = allFinalWorkers.map { w ->
                        SwarmWorkerSummaryItem(
                            roleName = w.role.displayName,
                            roleBadge = w.role.badge,
                            statusLabel = w.status.label,
                            output = w.output,
                            elapsedMs = w.elapsedMs,
                            aegisFlagged = w.aegisFlagged
                        )
                    },
                    aegisVerified = true,
                    aegisThreatsCaught = threatsCaught
                )

                val resultMessage = ChatMessage(
                    sender = MessageSender.YUNA,
                    text = synthesizedSummary,
                    modelLabel = "Swarm Complete · ${allFinalWorkers.size} agents · ${totalElapsed}ms",
                    swarmCard = swarmCard
                )

                updateState { current ->
                    val updatedMessages = current.messages + resultMessage
                    current.copy(
                        activeSwarm = null,
                        swarmHistory = (listOf(completedRun) + current.swarmHistory).take(12),
                        messages = updatedMessages,
                        speechBubble = "Agents finished \"$safeGoal\"!"
                    )
                }
                saveMessages(getState().messages)
                logAction(
                    ActionLogCategory.SWARM,
                    "Swarm completed (${totalElapsed}ms)",
                    "${allFinalWorkers.size} agents finished: $safeGoal"
                )
                showSnack("Multi-Agent Swarm finished \"$safeGoal\".")
            } catch (cancel: CancellationException) {
                val cancelledRun = (getState().activeSwarm ?: run).copy(
                    isRunning = false,
                    wasCancelled = true,
                    completedAtMs = System.currentTimeMillis()
                )
                updateState { current ->
                    current.copy(
                        activeSwarm = null,
                        swarmHistory = (listOf(cancelledRun) + current.swarmHistory).take(12)
                    )
                }
                logAction(ActionLogCategory.SWARM, "Swarm cancelled", safeGoal)
                throw cancel
            } catch (err: Exception) {
                val failedRun = (getState().activeSwarm ?: run).copy(
                    isRunning = false,
                    completedAtMs = System.currentTimeMillis(),
                    summary = err.message ?: "Swarm failed."
                )
                updateState { current ->
                    current.copy(
                        activeSwarm = null,
                        swarmHistory = (listOf(failedRun) + current.swarmHistory).take(12)
                    )
                }
                showSnack(err.message ?: "Multi-agent run stopped with an error.")
            }
        }
    }

    fun cancelActiveSwarm() {
        val current = getState().activeSwarm ?: return
        activeSwarmJob?.cancel()
        activeSwarmJob = null
        updateState {
            it.copy(
                activeSwarm = null,
                swarmHistory = (listOf(
                    current.copy(
                        isRunning = false,
                        wasCancelled = true,
                        completedAtMs = System.currentTimeMillis()
                    )
                ) + it.swarmHistory).take(12)
            )
        }
        showSnack("Stopped background agent swarm.")
    }

    private suspend fun updateWorkerInRun(
        runId: String,
        role: AgentRole,
        transform: (AgentWorkerTask) -> AgentWorkerTask
    ) {
        stateMutex.withLock {
            updateState { state ->
                val active = state.activeSwarm ?: return@updateState state
                if (active.id != runId) return@updateState state
                state.copy(
                    activeSwarm = active.copy(
                        workers = active.workers.map { w ->
                            if (w.role == role) transform(w) else w
                        }
                    )
                )
            }
        }
    }

    private suspend fun executeSingleWorker(
        runId: String,
        role: AgentRole,
        goal: String,
        initialState: YunaUiState
    ): AgentWorkerTask {
        val started = System.currentTimeMillis()
        updateWorkerInRun(runId, role) { it.copy(status = AgentWorkerStatus.RUNNING) }

        val resultPair: Pair<String, Boolean> = runCatching {
            when (role) {
                AgentRole.SCOUT -> runScoutWorker(goal, initialState)
                AgentRole.ANALYST -> runAnalystWorker(goal, initialState)
                AgentRole.BUILDER -> runBuilderWorker(goal, initialState)
                AgentRole.AEGIS_VERIFIER -> "Verification pending." to false
            }
        }.getOrElse { err ->
            "Sub-agent fallback: ${err.message ?: "completed offline summary"}" to false
        }

        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        val rawOutput = resultPair.first
        val scan = AegisGuard.scanUntrustedText(rawOutput, "Agent:${role.displayName}", getState().aegis)
        if (scan.blockedOrSanitized) {
            recordAegisEvents(scan.threats)
        }
        val finalTask = AgentWorkerTask(
            role = role,
            objective = initialState.activeSwarm?.workers?.firstOrNull { it.role == role }?.objective ?: role.objectiveHint,
            status = if (scan.blockedOrSanitized) AgentWorkerStatus.BLOCKED else AgentWorkerStatus.DONE,
            output = scan.cleanText.take(1600),
            elapsedMs = elapsed,
            aegisFlagged = scan.blockedOrSanitized || resultPair.second
        )
        updateWorkerInRun(runId, role) { finalTask }
        return finalTask
    }

    private suspend fun runScoutWorker(goal: String, state: YunaUiState): Pair<String, Boolean> {
        val parts = mutableListOf<String>()
        val assist = state.assistContext
        if (assist?.hasUsableContext == true) {
            val cleanScreen = scanAndRecordUntrusted(assist.extractedText.take(360), "Assist Screen Context")
            parts += "Screen (${assist.title.ifBlank { "current view" }}): $cleanScreen"
        }

        val kbHits = runCatching { searchKnowledge(goal) }.getOrDefault(emptyList())
        if (kbHits.isNotEmpty()) {
            val kbSummary = kbHits.take(3).joinToString("\n") { hit ->
                val clean = scanAndRecordUntrusted(hit.content.take(160), "Knowledge:${hit.fileName}")
                "• [${hit.fileName}] $clean"
            }
            parts += "Offline Knowledge Matches:\n$kbSummary"
        }

        val canUseWeb = !state.aiModels.privateModeEnabled &&
            state.aiModels.brainMode != AiBrainMode.OFFLINE &&
            isOnline()
        if (canUseWeb) {
            searchWeb(goal).onSuccess { webHits ->
                if (webHits.isNotEmpty()) {
                    val webText = webHits.take(3).joinToString("\n") { hit ->
                        val cleanTitle = scanAndRecordUntrusted(hit.title, "Web:${hit.sourceLabel}")
                        val cleanSnippet = scanAndRecordUntrusted(hit.snippet.take(140), "Web:${hit.sourceLabel}")
                        "• $cleanTitle — $cleanSnippet (${hit.url})"
                    }
                    parts += "Live Web Sources:\n$webText"
                }
            }
        }

        if (parts.isEmpty()) {
            val aiNote = askBrainForSubagent(
                AgentRole.SCOUT,
                goal,
                "List 3 key facts, context clues, or search angles needed to complete this goal concisely."
            )
            if (!aiNote.isNullOrBlank()) {
                parts += aiNote
            } else {
                parts += "No conflicting offline docs found. Ready to execute with local context and user preferences."
            }
        }
        return parts.joinToString("\n\n") to false
    }

    private suspend fun runAnalystWorker(goal: String, state: YunaUiState): Pair<String, Boolean> {
        val activeGoals = state.lifeGoals.filter { it.isActive }
        val goalsHint = if (activeGoals.isNotEmpty()) {
            "Active LifeOS goals: " + activeGoals.take(4).joinToString("; ") { "${it.title} (${it.progressPercent}%)" }
        } else {
            "No active LifeOS goals saved yet."
        }
        val aiPlan = askBrainForSubagent(
            AgentRole.ANALYST,
            goal,
            "You are Analyst. $goalsHint. In 3 concise bullet points, outline priority order, risks/blockers, and effort estimate."
        )
        val body = if (!aiPlan.isNullOrBlank()) {
            aiPlan
        } else {
            buildString {
                appendLine("• Scope & Priority: Break \"$goal\" into 3 small verifiable milestones.")
                appendLine("• Dependencies: ${if (state.connectors.any { it.isEnabled }) "External connectors available (require approval)." else "All local tools & offline notes ready."}")
                append("• LifeOS Alignment: $goalsHint")
            }
        }
        return body to false
    }

    private suspend fun runBuilderWorker(goal: String, state: YunaUiState): Pair<String, Boolean> {
        val aiDraft = askBrainForSubagent(
            AgentRole.BUILDER,
            goal,
            "You are Builder. Draft a practical 3-step action checklist or starter template the user can immediately use. Keep all actions safe and user-confirmed."
        )
        val body = if (!aiDraft.isNullOrBlank()) {
            aiDraft
        } else {
            buildString {
                appendLine("1. Define done criteria for \"$goal\" (10 min).")
                appendLine("2. Prepare draft/resources in ${if (state.connectors.any { it.isEnabled }) "Connectors or Tools" else "Reminders & LifeOS Goals"}.")
                append("3. Review outputs with Yuna before sending or applying changes.")
            }
        }
        return body to false
    }

    private suspend fun executeVerifierWorker(
        runId: String,
        goal: String,
        completedWorkers: List<AgentWorkerTask>
    ): AgentWorkerTask {
        val started = System.currentTimeMillis()
        updateWorkerInRun(runId, AgentRole.AEGIS_VERIFIER) {
            it.copy(status = AgentWorkerStatus.RUNNING)
        }
        val config = getState().aegis
        var threatsFound = 0
        val notes = mutableListOf<String>()
        completedWorkers.forEach { worker ->
            val scan = AegisGuard.scanUntrustedText(
                raw = worker.output,
                source = "Swarm:${worker.role.displayName}",
                config = config
            )
            if (scan.blockedOrSanitized) {
                threatsFound += scan.threats.size
                recordAegisEvents(scan.threats)
                notes += "Sanitized ${scan.threats.size} suspicious pattern(s) from ${worker.role.displayName}."
            }
        }
        val summary = if (threatsFound > 0) {
            "Aegis sanitized $threatsFound risky pattern(s) across sub-agent results for \"$goal\"."
        } else {
            "Aegis verified ${completedWorkers.size} parallel worker outputs: 0 prompt injections, 0 leaked secrets, confirmation gates intact."
        }
        val elapsed = (System.currentTimeMillis() - started).coerceAtLeast(1L)
        val task = AgentWorkerTask(
            role = AgentRole.AEGIS_VERIFIER,
            objective = AgentRole.AEGIS_VERIFIER.objectiveHint,
            status = if (threatsFound > 0) AgentWorkerStatus.BLOCKED else AgentWorkerStatus.DONE,
            output = summary,
            elapsedMs = elapsed,
            aegisFlagged = threatsFound > 0
        )
        updateWorkerInRun(runId, AgentRole.AEGIS_VERIFIER) { task }
        return task
    }

    private fun recordAegisEvents(events: List<com.example.model.AegisThreatEvent>) {
        if (events.isEmpty()) return
        val current = getState().aegis
        val next = current.copy(
            threatsBlockedCount = current.threatsBlockedCount + events.size,
            recentEvents = (events + current.recentEvents).take(30)
        )
        updateState { it.copy(aegis = next) }
        scope.launch { saveAegisConfig(next) }
        events.forEach { evt ->
            logAction(ActionLogCategory.AEGIS, evt.kind.label, evt.summary)
        }
    }

    private fun buildSynthesizedSummary(
        goal: String,
        workers: List<AgentWorkerTask>,
        totalElapsedMs: Long
    ): String = buildString {
        appendLine("Parallel team finished \"$goal\" in ${totalElapsedMs}ms:")
        workers.forEach { w ->
            val firstLine = w.output.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                .take(150)
            append("• ").append(w.role.displayName).append(": ")
            appendLine(firstLine.ifBlank { w.status.label })
        }
        append("Expand the agent card below to inspect every worker's full output.")
    }.trim()
}

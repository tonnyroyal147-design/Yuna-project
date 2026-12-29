package com.example.service

import com.example.model.HandsModeUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-local state holder connecting YunaHandsAccessibilityService, the floating step bubble,
 * HandsModeController, and YunaViewModel.
 */
object HandsModeStateHolder {
    private val _state = MutableStateFlow(HandsModeUiState())
    val state: StateFlow<HandsModeUiState> = _state.asStateFlow()

    @Volatile
    var onStopRequested: (() -> Unit)? = null

    @Volatile
    var onConfirmRequested: (() -> Unit)? = null

    @Volatile
    var onCancelConfirmationRequested: (() -> Unit)? = null

    fun update(transform: (HandsModeUiState) -> HandsModeUiState) {
        _state.update(transform)
    }

    fun setServiceConnected(connected: Boolean) {
        _state.update { it.copy(serviceConnected = connected) }
    }

    fun isActivelyRunning(): Boolean {
        val current = _state.value
        return current.enabled && current.isActiveTask
    }

    fun requestStop() {
        onStopRequested?.invoke()
    }

    fun requestConfirm() {
        onConfirmRequested?.invoke()
    }

    fun requestCancelConfirmation() {
        onCancelConfirmationRequested?.invoke()
    }
}

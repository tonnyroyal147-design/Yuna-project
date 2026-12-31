package com.example.streaming

import com.example.model.StreamConnectionPhase
import com.example.model.StreamSocialPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class StreamTelemetrySnapshot(
    val isRunning: Boolean = false,
    val connectionPhase: StreamConnectionPhase = StreamConnectionPhase.IDLE,
    val durationMs: Long = 0L,
    val bytesSent: Long = 0L,
    val actualBitrateKbps: Int = 0,
    val fps: Int = 0,
    val droppedFrames: Int = 0,
    val micMuted: Boolean = false,
    val destinationStatuses: Map<StreamSocialPlatform, SimulcastTargetState> = emptyMap(),
    val errorMessage: String? = null
)

object StreamTelemetryHolder {
    private val _state = MutableStateFlow(StreamTelemetrySnapshot())
    val state: StateFlow<StreamTelemetrySnapshot> = _state.asStateFlow()

    fun update(transform: (StreamTelemetrySnapshot) -> StreamTelemetrySnapshot) {
        _state.update(transform)
    }

    fun reset() {
        _state.value = StreamTelemetrySnapshot()
    }
}

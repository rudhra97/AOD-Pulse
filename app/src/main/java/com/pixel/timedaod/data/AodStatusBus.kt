package com.pixel.timedaod.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Process-local reactive bridge between [com.pixel.timedaod.service.AodTimerService],
 * [com.pixel.timedaod.tile.AodQuickSettingsTileService], and the Compose UI.
 */
object AodStatusBus {
    private const val MAX_LOG_ENTRIES = 10

    private val _runtimeState = MutableStateFlow(AodRuntimeState())
    val runtimeState: StateFlow<AodRuntimeState> = _runtimeState.asStateFlow()

    private val _eventLog = MutableStateFlow<List<AodEventLogEntry>>(emptyList())
    val eventLog: StateFlow<List<AodEventLogEntry>> = _eventLog.asStateFlow()

    fun updateState(transform: (AodRuntimeState) -> AodRuntimeState) {
        _runtimeState.update(transform)
    }

    fun recordEvent(label: String, detail: String = "") {
        val entry = AodEventLogEntry(
            timestampMillis = System.currentTimeMillis(),
            label = label,
            detail = detail
        )
        _eventLog.update { current ->
            (listOf(entry) + current).take(MAX_LOG_ENTRIES)
        }
    }

    fun clearLog() {
        _eventLog.value = emptyList()
    }
}

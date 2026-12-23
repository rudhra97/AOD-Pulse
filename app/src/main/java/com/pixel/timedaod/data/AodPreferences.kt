package com.pixel.timedaod.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AodPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AodConfig> = _config.asStateFlow()

    val current: AodConfig
        get() = _config.value

    private fun loadConfig(): AodConfig {
        val modeName = prefs.getString(KEY_MODE, AodMode.PRE_ARMED.name)
        val mode = AodMode.entries.firstOrNull { it.name == modeName } ?: AodMode.PRE_ARMED

        val restoreName = prefs.getString(KEY_RESTORE_BEHAVIOR, RestoreBehavior.RESTORE_ORIGINAL.name)
        val restore = RestoreBehavior.entries.firstOrNull { it.name == restoreName }
            ?: RestoreBehavior.RESTORE_ORIGINAL

        val hasOriginal = prefs.contains(KEY_ORIGINAL_AOD)
        val original = if (hasOriginal) prefs.getBoolean(KEY_ORIGINAL_AOD, false) else null

        return AodConfig(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            durationSeconds = prefs.getInt(KEY_DURATION_SECONDS, DEFAULT_DURATION_SECONDS)
                .coerceIn(MIN_DURATION_SECONDS, MAX_DURATION_SECONDS),
            mode = mode,
            keepOnWhileCharging = prefs.getBoolean(KEY_KEEP_ON_CHARGING, false),
            pauseInBatterySaver = prefs.getBoolean(KEY_PAUSE_BATTERY_SAVER, true),
            turnOffInPocket = prefs.getBoolean(KEY_TURN_OFF_IN_POCKET, true),
            startOnBoot = prefs.getBoolean(KEY_START_ON_BOOT, true),
            restoreBehavior = restore,
            savedOriginalAodEnabled = original
        )
    }

    fun update(transform: (AodConfig) -> AodConfig): AodConfig {
        val updated = transform(_config.value).let {
            it.copy(durationSeconds = it.durationSeconds.coerceIn(MIN_DURATION_SECONDS, MAX_DURATION_SECONDS))
        }
        prefs.edit().apply {
            putBoolean(KEY_ENABLED, updated.enabled)
            putInt(KEY_DURATION_SECONDS, updated.durationSeconds)
            putString(KEY_MODE, updated.mode.name)
            putBoolean(KEY_KEEP_ON_CHARGING, updated.keepOnWhileCharging)
            putBoolean(KEY_PAUSE_BATTERY_SAVER, updated.pauseInBatterySaver)
            putBoolean(KEY_TURN_OFF_IN_POCKET, updated.turnOffInPocket)
            putBoolean(KEY_START_ON_BOOT, updated.startOnBoot)
            putString(KEY_RESTORE_BEHAVIOR, updated.restoreBehavior.name)
            if (updated.savedOriginalAodEnabled != null) {
                putBoolean(KEY_ORIGINAL_AOD, updated.savedOriginalAodEnabled)
            } else {
                remove(KEY_ORIGINAL_AOD)
            }
        }.apply()
        _config.value = updated
        return updated
    }

    fun saveOriginalAodIfUnset(systemAodEnabled: Boolean?) {
        if (systemAodEnabled == null) return
        if (!prefs.contains(KEY_ORIGINAL_AOD)) {
            update { it.copy(savedOriginalAodEnabled = systemAodEnabled) }
        }
    }

    fun clearSavedOriginalAod() {
        if (prefs.contains(KEY_ORIGINAL_AOD)) {
            update { it.copy(savedOriginalAodEnabled = null) }
        }
    }

    companion object {
        private const val PREFS_NAME = "aod_pulse_prefs"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_DURATION_SECONDS = "duration_seconds"
        private const val KEY_MODE = "aod_mode"
        private const val KEY_KEEP_ON_CHARGING = "keep_on_charging"
        private const val KEY_PAUSE_BATTERY_SAVER = "pause_battery_saver"
        private const val KEY_TURN_OFF_IN_POCKET = "turn_off_in_pocket"
        private const val KEY_START_ON_BOOT = "start_on_boot"
        private const val KEY_RESTORE_BEHAVIOR = "restore_behavior"
        private const val KEY_ORIGINAL_AOD = "saved_original_aod"

        const val DEFAULT_DURATION_SECONDS = 10
        const val MIN_DURATION_SECONDS = 3
        const val MAX_DURATION_SECONDS = 60
    }
}

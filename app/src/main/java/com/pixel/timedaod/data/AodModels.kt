package com.pixel.timedaod.data

/**
 * Strategy for controlling Pixel's `Settings.Secure.doze_always_on`.
 */
enum class AodMode(val title: String, val shortLabel: String) {
    /**
     * Keeps `doze_always_on = 1` while the screen is interactive so locking
     * transitions natively into Pixel AOD with zero delay or flicker, then
     * sets `doze_always_on = 0` once the countdown finishes.
     */
    PRE_ARMED(
        title = "Pre-Armed (Recommended)",
        shortLabel = "Pre-Armed"
    ),

    /**
     * Keeps `doze_always_on = 0` while the screen is interactive, flips it to
     * `1` on screen lock, and back to `0` after the countdown. Useful if you
     * prefer System Settings to show AOD as Off while using your phone, though
     * some Pixel Android builds do not wake AOD after screen-off.
     */
    FORCE_FLIP_ON_LOCK(
        title = "Flip on Lock",
        shortLabel = "Flip on Lock"
    )
}

/**
 * What `doze_always_on` should be set to when AOD Pulse is turned off.
 */
enum class RestoreBehavior(val title: String) {
    RESTORE_ORIGINAL("Restore previous setting"),
    ALWAYS_OFF("Keep AOD Off"),
    ALWAYS_ON("Keep AOD On")
}

data class AodConfig(
    val enabled: Boolean = false,
    val durationSeconds: Int = 10,
    val mode: AodMode = AodMode.PRE_ARMED,
    val keepOnWhileCharging: Boolean = false,
    val pauseInBatterySaver: Boolean = true,
    val turnOffInPocket: Boolean = true,
    val startOnBoot: Boolean = true,
    val restoreBehavior: RestoreBehavior = RestoreBehavior.RESTORE_ORIGINAL,
    val savedOriginalAodEnabled: Boolean? = null
)

enum class ServicePhase {
    STOPPED,
    PERMISSION_MISSING,
    ARMED,
    COUNTDOWN_ACTIVE,
    KEPT_ON_CHARGING,
    PAUSED_BATTERY_SAVER,
    AOD_TURNED_OFF_WAITING_UNLOCK
}

data class AodRuntimeState(
    val phase: ServicePhase = ServicePhase.STOPPED,
    val countdownRemainingSeconds: Int? = null,
    val systemAodEnabled: Boolean? = null,
    val systemDozeEnabled: Boolean? = null,
    val isCharging: Boolean = false,
    val isBatterySaver: Boolean = false,
    val isProximityNear: Boolean = false,
    val lastWriteSuccess: Boolean? = null,
    val lastError: String? = null
)

data class AodEventLogEntry(
    val timestampMillis: Long,
    val label: String,
    val detail: String
)

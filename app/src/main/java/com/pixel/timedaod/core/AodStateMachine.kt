package com.pixel.timedaod.core

import com.pixel.timedaod.data.AodConfig
import com.pixel.timedaod.data.AodMode
import com.pixel.timedaod.data.RestoreBehavior
import com.pixel.timedaod.data.ServicePhase

/**
 * Pure, framework-free state machine that determines the desired value of
 * `Settings.Secure.doze_always_on` and timer lifecycle for every device event.
 */
class AodStateMachine {

    data class Snapshot(
        val sessionId: Long = 0L,
        val phase: ServicePhase = ServicePhase.STOPPED,
        val isInteractive: Boolean = true,
        val isCharging: Boolean = false,
        val isBatterySaver: Boolean = false,
        val isProximityNear: Boolean = false,
        val activeTimerSessionId: Long? = null
    )

    data class Decision(
        val snapshot: Snapshot,
        /** Non-null when `Settings.Secure.doze_always_on` should be written. */
        val setSystemAodEnabled: Boolean? = null,
        /** Non-null when a countdown timer should be scheduled for this session ID. */
        val startTimerSessionId: Long? = null,
        val startTimerDurationSeconds: Int? = null,
        /** True when any running countdown timer and wake lock must be cancelled. */
        val cancelTimer: Boolean = false,
        /** Human-readable description for diagnostics / event log. */
        val logReason: String
    )

    sealed class Event {
        data class ServiceStarted(
            val isInteractive: Boolean,
            val isCharging: Boolean,
            val isBatterySaver: Boolean
        ) : Event()

        object ScreenOn : Event()
        object ScreenOff : Event()
        data class TimerExpired(val sessionId: Long) : Event()
        data class ChargingChanged(val isCharging: Boolean) : Event()
        data class BatterySaverChanged(val isBatterySaver: Boolean) : Event()
        data class ProximityChanged(val isNear: Boolean) : Event()
        data class ConfigUpdated(val isInteractive: Boolean) : Event()
        object ServiceStopped : Event()
    }

    var state: Snapshot = Snapshot()
        private set

    fun reduce(event: Event, config: AodConfig): Decision {
        return when (event) {
            is Event.ServiceStarted -> handleInteractiveOrEnvironment(
                base = state.copy(
                    isInteractive = event.isInteractive,
                    isCharging = event.isCharging,
                    isBatterySaver = event.isBatterySaver,
                    isProximityNear = false
                ),
                config = config,
                reason = if (event.isInteractive) "Service started (screen on)" else "Service started (screen off)",
                allowStartTimerOnOff = false
            )

            Event.ScreenOn -> handleInteractiveOrEnvironment(
                base = state.copy(
                    isInteractive = true,
                    isProximityNear = false
                ),
                config = config,
                reason = "Screen turned on",
                allowStartTimerOnOff = false
            )

            Event.ScreenOff -> {
                val nextSession = state.sessionId + 1L
                val updated = state.copy(
                    sessionId = nextSession,
                    isInteractive = false,
                    activeTimerSessionId = null
                )

                when {
                    config.pauseInBatterySaver && updated.isBatterySaver -> {
                        commit(
                            Decision(
                                snapshot = updated.copy(phase = ServicePhase.PAUSED_BATTERY_SAVER),
                                setSystemAodEnabled = false,
                                cancelTimer = true,
                                logReason = "Locked during Battery Saver (AOD off)"
                            )
                        )
                    }

                    config.keepOnWhileCharging && updated.isCharging -> {
                        commit(
                            Decision(
                                snapshot = updated.copy(phase = ServicePhase.KEPT_ON_CHARGING),
                                setSystemAodEnabled = true,
                                cancelTimer = true,
                                logReason = "Locked while charging (AOD stays on)"
                            )
                        )
                    }

                    config.turnOffInPocket && updated.isProximityNear -> {
                        commit(
                            Decision(
                                snapshot = updated.copy(phase = ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK),
                                setSystemAodEnabled = false,
                                cancelTimer = true,
                                logReason = "Locked in pocket (AOD off immediately)"
                            )
                        )
                    }

                    else -> {
                        val safeDuration = config.durationSeconds.coerceIn(1, 300)
                        commit(
                            Decision(
                                snapshot = updated.copy(
                                    phase = ServicePhase.COUNTDOWN_ACTIVE,
                                    activeTimerSessionId = nextSession
                                ),
                                setSystemAodEnabled = true,
                                startTimerSessionId = nextSession,
                                startTimerDurationSeconds = safeDuration,
                                cancelTimer = true,
                                logReason = "Screen locked · AOD on for ${safeDuration}s"
                            )
                        )
                    }
                }
            }

            is Event.TimerExpired -> {
                if (event.sessionId != state.activeTimerSessionId || state.isInteractive) {
                    return Decision(
                        snapshot = state,
                        logReason = "Ignored stale timer callback"
                    )
                }
                if (config.keepOnWhileCharging && state.isCharging) {
                    return commit(
                        Decision(
                            snapshot = state.copy(
                                phase = ServicePhase.KEPT_ON_CHARGING,
                                activeTimerSessionId = null
                            ),
                            setSystemAodEnabled = true,
                            cancelTimer = true,
                            logReason = "Timer skipped (device charging)"
                        )
                    )
                }
                val nextSession = state.sessionId + 1L
                commit(
                    Decision(
                        snapshot = state.copy(
                            sessionId = nextSession,
                            phase = ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK,
                            activeTimerSessionId = null
                        ),
                        setSystemAodEnabled = false,
                        cancelTimer = true,
                        logReason = "Timer finished · AOD turned off"
                    )
                )
            }

            is Event.ChargingChanged -> {
                val base = state.copy(isCharging = event.isCharging)
                if (config.keepOnWhileCharging && !base.isInteractive) {
                    if (event.isCharging) {
                        val nextSession = base.sessionId + 1L
                        return commit(
                            Decision(
                                snapshot = base.copy(
                                    sessionId = nextSession,
                                    phase = ServicePhase.KEPT_ON_CHARGING,
                                    activeTimerSessionId = null
                                ),
                                setSystemAodEnabled = true,
                                cancelTimer = true,
                                logReason = "Charger connected · AOD kept on"
                            )
                        )
                    } else if (base.phase == ServicePhase.KEPT_ON_CHARGING) {
                        val nextSession = base.sessionId + 1L
                        val safeDuration = config.durationSeconds.coerceIn(1, 300)
                        return commit(
                            Decision(
                                snapshot = base.copy(
                                    sessionId = nextSession,
                                    phase = ServicePhase.COUNTDOWN_ACTIVE,
                                    activeTimerSessionId = nextSession
                                ),
                                setSystemAodEnabled = true,
                                startTimerSessionId = nextSession,
                                startTimerDurationSeconds = safeDuration,
                                cancelTimer = true,
                                logReason = "Charger unplugged · AOD on for ${safeDuration}s"
                            )
                        )
                    }
                }
                commit(
                    Decision(
                        snapshot = base,
                        logReason = if (event.isCharging) "Charger connected" else "Charger unplugged"
                    )
                )
            }

            is Event.BatterySaverChanged -> handleInteractiveOrEnvironment(
                base = state.copy(isBatterySaver = event.isBatterySaver),
                config = config,
                reason = if (event.isBatterySaver) "Battery Saver enabled" else "Battery Saver disabled",
                allowStartTimerOnOff = false
            )

            is Event.ProximityChanged -> {
                val base = state.copy(isProximityNear = event.isNear)
                if (event.isNear &&
                    config.turnOffInPocket &&
                    !base.isInteractive &&
                    base.phase == ServicePhase.COUNTDOWN_ACTIVE
                ) {
                    val nextSession = base.sessionId + 1L
                    return commit(
                        Decision(
                            snapshot = base.copy(
                                sessionId = nextSession,
                                phase = ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK,
                                activeTimerSessionId = null
                            ),
                            setSystemAodEnabled = false,
                            cancelTimer = true,
                            logReason = "Pocket detected · AOD turned off early"
                        )
                    )
                }
                commit(
                    Decision(
                        snapshot = base,
                        logReason = if (event.isNear) "Proximity near" else "Proximity far"
                    )
                )
            }

            is Event.ConfigUpdated -> handleInteractiveOrEnvironment(
                base = state.copy(isInteractive = event.isInteractive),
                config = config,
                reason = "Settings updated",
                allowStartTimerOnOff = false
            )

            Event.ServiceStopped -> {
                val restoreValue = when (config.restoreBehavior) {
                    RestoreBehavior.RESTORE_ORIGINAL -> config.savedOriginalAodEnabled
                    RestoreBehavior.ALWAYS_OFF -> false
                    RestoreBehavior.ALWAYS_ON -> true
                }
                val nextSession = state.sessionId + 1L
                commit(
                    Decision(
                        snapshot = state.copy(
                            sessionId = nextSession,
                            phase = ServicePhase.STOPPED,
                            activeTimerSessionId = null,
                            isProximityNear = false
                        ),
                        setSystemAodEnabled = restoreValue,
                        cancelTimer = true,
                        logReason = when (restoreValue) {
                            true -> "Stopped · restored AOD to On"
                            false -> "Stopped · restored AOD to Off"
                            null -> "Stopped"
                        }
                    )
                )
            }
        }
    }

    private fun handleInteractiveOrEnvironment(
        base: Snapshot,
        config: AodConfig,
        reason: String,
        allowStartTimerOnOff: Boolean
    ): Decision {
        val nextSession = base.sessionId + 1L
        val updated = base.copy(
            sessionId = nextSession,
            activeTimerSessionId = null
        )

        if (config.pauseInBatterySaver && updated.isBatterySaver) {
            return commit(
                Decision(
                    snapshot = updated.copy(phase = ServicePhase.PAUSED_BATTERY_SAVER),
                    setSystemAodEnabled = false,
                    cancelTimer = true,
                    logReason = "$reason · paused for Battery Saver"
                )
            )
        }

        if (config.keepOnWhileCharging && updated.isCharging) {
            return commit(
                Decision(
                    snapshot = updated.copy(phase = ServicePhase.KEPT_ON_CHARGING),
                    setSystemAodEnabled = true,
                    cancelTimer = true,
                    logReason = "$reason · kept on while charging"
                )
            )
        }

        if (updated.isInteractive) {
            val desiredArmedAod = when (config.mode) {
                AodMode.PRE_ARMED -> true
                AodMode.FORCE_FLIP_ON_LOCK -> false
            }
            return commit(
                Decision(
                    snapshot = updated.copy(phase = ServicePhase.ARMED),
                    setSystemAodEnabled = desiredArmedAod,
                    cancelTimer = true,
                    logReason = if (desiredArmedAod) {
                        "$reason · pre-armed AOD (${config.durationSeconds}s timer)"
                    } else {
                        "$reason · armed in flip-on-lock mode"
                    }
                )
            )
        }

        // Screen is off during a non-lock event (e.g., settings change or battery saver turned off).
        if (!allowStartTimerOnOff) {
            // Preserve active countdown if one is still running and we weren't paused.
            if (state.phase == ServicePhase.COUNTDOWN_ACTIVE && state.activeTimerSessionId != null) {
                return commit(
                    Decision(
                        snapshot = state.copy(
                            isCharging = base.isCharging,
                            isBatterySaver = base.isBatterySaver,
                            isProximityNear = base.isProximityNear
                        ),
                        logReason = "$reason · countdown continues"
                    )
                )
            }
            return commit(
                Decision(
                    snapshot = updated.copy(phase = ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK),
                    setSystemAodEnabled = false,
                    cancelTimer = true,
                    logReason = "$reason · waiting for next unlock"
                )
            )
        }

        return Decision(snapshot = updated, logReason = reason)
    }

    private fun commit(decision: Decision): Decision {
        state = decision.snapshot
        return decision
    }
}

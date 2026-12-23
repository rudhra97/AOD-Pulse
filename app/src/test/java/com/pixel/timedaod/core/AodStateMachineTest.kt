package com.pixel.timedaod.core

import com.pixel.timedaod.data.AodConfig
import com.pixel.timedaod.data.AodMode
import com.pixel.timedaod.data.RestoreBehavior
import com.pixel.timedaod.data.ServicePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AodStateMachineTest {

    @Test
    fun preArmedFlow_showsAodForTenSecondsThenTurnsOffAndRearms() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 10, mode = AodMode.PRE_ARMED)

        val start = sm.reduce(
            AodStateMachine.Event.ServiceStarted(
                isInteractive = true,
                isCharging = false,
                isBatterySaver = false
            ),
            config
        )
        assertEquals(ServicePhase.ARMED, start.snapshot.phase)
        assertEquals(true, start.setSystemAodEnabled)
        assertNull(start.startTimerSessionId)

        val lock = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        assertEquals(ServicePhase.COUNTDOWN_ACTIVE, lock.snapshot.phase)
        assertEquals(true, lock.setSystemAodEnabled)
        assertEquals(10, lock.startTimerDurationSeconds)
        val timerSession = lock.startTimerSessionId
        assertNotNull(timerSession)

        val expire = sm.reduce(AodStateMachine.Event.TimerExpired(timerSession!!), config)
        assertEquals(ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK, expire.snapshot.phase)
        assertEquals(false, expire.setSystemAodEnabled)
        assertTrue(expire.cancelTimer)

        val unlock = sm.reduce(AodStateMachine.Event.ScreenOn, config)
        assertEquals(ServicePhase.ARMED, unlock.snapshot.phase)
        assertEquals(true, unlock.setSystemAodEnabled)
        assertTrue(unlock.cancelTimer)
    }

    @Test
    fun flipOnLockMode_keepsAodOffWhileUnlocked() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 10, mode = AodMode.FORCE_FLIP_ON_LOCK)

        val start = sm.reduce(
            AodStateMachine.Event.ServiceStarted(true, isCharging = false, isBatterySaver = false),
            config
        )
        assertEquals(false, start.setSystemAodEnabled)

        val lock = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        assertEquals(true, lock.setSystemAodEnabled)
        assertEquals(10, lock.startTimerDurationSeconds)

        val expire = sm.reduce(AodStateMachine.Event.TimerExpired(lock.startTimerSessionId!!), config)
        assertEquals(false, expire.setSystemAodEnabled)

        val unlock = sm.reduce(AodStateMachine.Event.ScreenOn, config)
        assertEquals(false, unlock.setSystemAodEnabled)
    }

    @Test
    fun staleTimerFromPreviousLock_isIgnored() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 10)

        sm.reduce(AodStateMachine.Event.ServiceStarted(true, false, false), config)
        val firstLock = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        sm.reduce(AodStateMachine.Event.ScreenOn, config)
        val secondLock = sm.reduce(AodStateMachine.Event.ScreenOff, config)

        val staleExpire = sm.reduce(AodStateMachine.Event.TimerExpired(firstLock.startTimerSessionId!!), config)
        assertNull(staleExpire.setSystemAodEnabled)
        assertEquals(ServicePhase.COUNTDOWN_ACTIVE, staleExpire.snapshot.phase)

        val validExpire = sm.reduce(AodStateMachine.Event.TimerExpired(secondLock.startTimerSessionId!!), config)
        assertEquals(false, validExpire.setSystemAodEnabled)
        assertEquals(ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK, validExpire.snapshot.phase)
    }

    @Test
    fun keepOnWhileCharging_skipsTimerAndStartsCountdownOnUnplug() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 10, keepOnWhileCharging = true)

        sm.reduce(AodStateMachine.Event.ServiceStarted(true, isCharging = true, isBatterySaver = false), config)
        val lockCharging = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        assertEquals(ServicePhase.KEPT_ON_CHARGING, lockCharging.snapshot.phase)
        assertEquals(true, lockCharging.setSystemAodEnabled)
        assertNull(lockCharging.startTimerSessionId)

        val unplug = sm.reduce(AodStateMachine.Event.ChargingChanged(false), config)
        assertEquals(ServicePhase.COUNTDOWN_ACTIVE, unplug.snapshot.phase)
        assertEquals(10, unplug.startTimerDurationSeconds)
        assertNotNull(unplug.startTimerSessionId)
    }

    @Test
    fun batterySaver_turnsAodOffAndSuppressesTimer() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 10, pauseInBatterySaver = true)

        sm.reduce(AodStateMachine.Event.ServiceStarted(true, isCharging = false, isBatterySaver = true), config)
        val lock = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        assertEquals(ServicePhase.PAUSED_BATTERY_SAVER, lock.snapshot.phase)
        assertEquals(false, lock.setSystemAodEnabled)
        assertNull(lock.startTimerSessionId)
    }

    @Test
    fun pocketProximity_turnsAodOffEarlyDuringCountdown() {
        val sm = AodStateMachine()
        val config = AodConfig(enabled = true, durationSeconds = 15, turnOffInPocket = true)

        sm.reduce(AodStateMachine.Event.ServiceStarted(true, false, false), config)
        val lock = sm.reduce(AodStateMachine.Event.ScreenOff, config)
        assertEquals(ServicePhase.COUNTDOWN_ACTIVE, lock.snapshot.phase)

        val pocket = sm.reduce(AodStateMachine.Event.ProximityChanged(true), config)
        assertEquals(ServicePhase.AOD_TURNED_OFF_WAITING_UNLOCK, pocket.snapshot.phase)
        assertEquals(false, pocket.setSystemAodEnabled)
        assertTrue(pocket.cancelTimer)
    }

    @Test
    fun serviceStopped_respectsRestoreBehavior() {
        val sm = AodStateMachine()
        val restoreOriginal = AodConfig(
            enabled = false,
            restoreBehavior = RestoreBehavior.RESTORE_ORIGINAL,
            savedOriginalAodEnabled = false
        )
        sm.reduce(AodStateMachine.Event.ServiceStarted(true, false, false), restoreOriginal)
        val stopOriginal = sm.reduce(AodStateMachine.Event.ServiceStopped, restoreOriginal)
        assertEquals(false, stopOriginal.setSystemAodEnabled)
        assertEquals(ServicePhase.STOPPED, stopOriginal.snapshot.phase)

        val forceOn = restoreOriginal.copy(restoreBehavior = RestoreBehavior.ALWAYS_ON)
        val stopOn = sm.reduce(AodStateMachine.Event.ServiceStopped, forceOn)
        assertEquals(true, stopOn.setSystemAodEnabled)

        val forceOff = restoreOriginal.copy(restoreBehavior = RestoreBehavior.ALWAYS_OFF)
        val stopOff = sm.reduce(AodStateMachine.Event.ServiceStopped, forceOff)
        assertEquals(false, stopOff.setSystemAodEnabled)
    }
}

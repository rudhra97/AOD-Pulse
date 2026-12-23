package com.pixel.timedaod.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.pixel.timedaod.AodPulseApplication
import com.pixel.timedaod.MainActivity
import com.pixel.timedaod.R
import com.pixel.timedaod.core.AodStateMachine
import com.pixel.timedaod.data.AodMode
import com.pixel.timedaod.data.AodPreferences
import com.pixel.timedaod.data.AodStatusBus
import com.pixel.timedaod.data.ServicePhase
import com.pixel.timedaod.data.SystemAodController
import com.pixel.timedaod.receiver.AodAlarmReceiver
import com.pixel.timedaod.tile.AodQuickSettingsTileService
import kotlin.math.ceil

class AodTimerService : Service(), SensorEventListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val stateMachine = AodStateMachine()

    private lateinit var preferences: AodPreferences
    private lateinit var aodController: SystemAodController
    private lateinit var notificationManager: NotificationManager
    private lateinit var alarmManager: AlarmManager
    private lateinit var powerManager: PowerManager
    private lateinit var sensorManager: SensorManager

    private var proximitySensor: Sensor? = null
    private var isProximityRegistered = false
    private var receiverRegistered = false
    private var wakeLock: PowerManager.WakeLock? = null

    private var activeDeadlineElapsedMs: Long? = null
    private var activeTimerSessionId: Long? = null
    private var countdownRunnable: Runnable? = null

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> dispatch(AodStateMachine.Event.ScreenOff)
                Intent.ACTION_SCREEN_ON -> dispatch(AodStateMachine.Event.ScreenOn)
                Intent.ACTION_POWER_CONNECTED -> dispatch(AodStateMachine.Event.ChargingChanged(true))
                Intent.ACTION_POWER_DISCONNECTED -> dispatch(AodStateMachine.Event.ChargingChanged(false))
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED ->
                    dispatch(AodStateMachine.Event.BatterySaverChanged(aodController.isPowerSaveMode()))
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val app = application as AodPulseApplication
        preferences = app.preferences
        aodController = app.aodController
        notificationManager = getSystemService(NotificationManager::class.java)
        alarmManager = getSystemService(AlarmManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        sensorManager = getSystemService(SensorManager::class.java)
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)

        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AodPulse::CountdownLock"
        ).apply {
            setReferenceCounted(false)
        }

        registerSystemReceivers()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Must enter foreground immediately when started with startForegroundService.
        startForegroundSafely(buildNotification())

        when (intent?.action) {
            ACTION_DISABLE -> {
                preferences.update { it.copy(enabled = false) }
                stopAndRestore()
                return START_NOT_STICKY
            }

            ACTION_TIMER_ALARM -> {
                val sessionId = intent.getLongExtra(EXTRA_SESSION_ID, -1L)
                if (sessionId >= 0L) {
                    dispatch(AodStateMachine.Event.TimerExpired(sessionId))
                }
                return START_STICKY
            }

            ACTION_REFRESH_CONFIG -> {
                if (!preferences.current.enabled) {
                    stopAndRestore()
                    return START_NOT_STICKY
                }
                if (!aodController.hasWriteSecureSettingsPermission()) {
                    reportPermissionMissing()
                    stopSelf()
                    return START_NOT_STICKY
                }
                dispatch(AodStateMachine.Event.ConfigUpdated(aodController.isInteractive()))
                return START_STICKY
            }

            ACTION_SIMULATE_LOCK_TEST -> {
                if (!aodController.hasWriteSecureSettingsPermission()) {
                    reportPermissionMissing()
                    return START_STICKY
                }
                // Allows verifying from the UI that WRITE_SECURE_SETTINGS flips doze_always_on.
                AodStatusBus.recordEvent(
                    label = "Test lock",
                    detail = "Running ${preferences.current.durationSeconds}s timer"
                )
                dispatch(AodStateMachine.Event.ScreenOff)
                return START_STICKY
            }

            else -> {
                if (!preferences.current.enabled) {
                    stopAndRestore()
                    return START_NOT_STICKY
                }
                if (!aodController.hasWriteSecureSettingsPermission()) {
                    reportPermissionMissing()
                    stopSelf()
                    return START_NOT_STICKY
                }
                // Save the user's pre-existing Pixel AOD setting before we start overriding it.
                preferences.saveOriginalAodIfUnset(aodController.readDozeAlwaysOn())
                dispatch(
                    AodStateMachine.Event.ServiceStarted(
                        isInteractive = aodController.isInteractive(),
                        isCharging = aodController.isCharging(),
                        isBatterySaver = aodController.isPowerSaveMode()
                    )
                )
                return START_STICKY
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        cancelTimerAndWakeLock()
        unregisterProximity()
        unregisterSystemReceivers()
        if (stateMachine.state.phase != ServicePhase.STOPPED && !preferences.current.enabled) {
            val stopDecision = stateMachine.reduce(AodStateMachine.Event.ServiceStopped, preferences.current)
            stopDecision.setSystemAodEnabled?.let { aodController.writeDozeAlwaysOn(it) }
            publishState(null, stopDecision.setSystemAodEnabled)
        }
        requestTileRefresh(this)
        super.onDestroy()
    }

    private fun stopAndRestore() {
        cancelTimerAndWakeLock()
        unregisterProximity()
        val decision = stateMachine.reduce(AodStateMachine.Event.ServiceStopped, preferences.current)
        var writeResult: Result<Unit>? = null
        decision.setSystemAodEnabled?.let { desired ->
            if (aodController.hasWriteSecureSettingsPermission()) {
                writeResult = aodController.writeDozeAlwaysOn(desired)
            }
        }
        if (writeResult?.isSuccess != false) {
            preferences.clearSavedOriginalAod()
        }
        AodStatusBus.recordEvent(label = decision.logReason)
        publishState(null, decision.setSystemAodEnabled, writeResult)
        requestTileRefresh(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun reportPermissionMissing() {
        preferences.update { it.copy(enabled = false) }
        AodStatusBus.updateState {
            it.copy(
                phase = ServicePhase.PERMISSION_MISSING,
                countdownRemainingSeconds = null,
                lastError = "Missing WRITE_SECURE_SETTINGS permission"
            )
        }
        AodStatusBus.recordEvent(
            label = "Permission required",
            detail = "Grant WRITE_SECURE_SETTINGS via ADB"
        )
        requestTileRefresh(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun dispatch(event: AodStateMachine.Event) {
        val config = preferences.current
        val decision = stateMachine.reduce(event, config)

        if (decision.cancelTimer) {
            cancelTimerAndWakeLock()
        }

        var writeResult: Result<Unit>? = null
        decision.setSystemAodEnabled?.let { enabled ->
            writeResult = aodController.writeDozeAlwaysOn(enabled)
        }

        if (decision.startTimerSessionId != null && decision.startTimerDurationSeconds != null) {
            startCountdown(
                sessionId = decision.startTimerSessionId,
                durationSeconds = decision.startTimerDurationSeconds
            )
            if (config.turnOffInPocket) {
                registerProximity()
            }
        } else {
            unregisterProximity()
        }

        val remaining = activeDeadlineElapsedMs?.let { deadline ->
            val leftMs = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            ceil(leftMs / 1000.0).toInt()
        }

        val detail = when (val result = writeResult) {
            null -> ""
            else -> if (result.isSuccess) {
                "AOD → ${if (decision.setSystemAodEnabled == true) "ON" else "OFF"}"
            } else {
                "Write failed: ${result.exceptionOrNull()?.message ?: "error"}"
            }
        }
        AodStatusBus.recordEvent(label = decision.logReason, detail = detail)
        publishState(remaining, decision.setSystemAodEnabled, writeResult)
        updateNotification()
        requestTileRefresh(this)
    }

    private fun publishState(
        remainingSeconds: Int?,
        lastAttemptedAod: Boolean? = null,
        writeResult: Result<Unit>? = null
    ) {
        val snapshot = stateMachine.state
        AodStatusBus.updateState { previous ->
            previous.copy(
                phase = snapshot.phase,
                countdownRemainingSeconds = remainingSeconds,
                systemAodEnabled = aodController.readDozeAlwaysOn() ?: lastAttemptedAod ?: previous.systemAodEnabled,
                systemDozeEnabled = aodController.readDozeEnabled(),
                isCharging = snapshot.isCharging,
                isBatterySaver = snapshot.isBatterySaver,
                isProximityNear = snapshot.isProximityNear,
                lastWriteSuccess = writeResult?.isSuccess ?: previous.lastWriteSuccess,
                lastError = writeResult?.exceptionOrNull()?.message
            )
        }
    }

    private fun startCountdown(sessionId: Long, durationSeconds: Int) {
        val durationMs = durationSeconds * 1000L
        val deadline = SystemClock.elapsedRealtime() + durationMs
        activeTimerSessionId = sessionId
        activeDeadlineElapsedMs = deadline

        // Keep CPU awake only for the short AOD countdown window (bounded with safety buffer).
        runCatching {
            wakeLock?.acquire(durationMs + WAKE_LOCK_BUFFER_MS)
        }

        // Schedule AlarmManager backup in case of deep doze during longer durations.
        scheduleAlarmBackup(sessionId, deadline)

        val ticker = object : Runnable {
            override fun run() {
                if (activeTimerSessionId != sessionId) return
                val remainingMs = deadline - SystemClock.elapsedRealtime()
                if (remainingMs <= 0L) {
                    dispatch(AodStateMachine.Event.TimerExpired(sessionId))
                    return
                }
                val remainingSec = ceil(remainingMs / 1000.0).toInt()
                AodStatusBus.updateState { it.copy(countdownRemainingSeconds = remainingSec) }
                updateNotification(remainingSec)

                val nextDelay = if (remainingMs > 1000L) 1000L else remainingMs.coerceAtLeast(16L)
                mainHandler.postDelayed(this, nextDelay)
            }
        }
        countdownRunnable = ticker
        mainHandler.postDelayed(ticker, if (durationMs > 1000L) 1000L else durationMs)
    }

    private fun cancelTimerAndWakeLock() {
        countdownRunnable?.let { mainHandler.removeCallbacks(it) }
        countdownRunnable = null
        activeTimerSessionId = null
        activeDeadlineElapsedMs = null
        cancelAlarmBackup()
        releaseWakeLock()
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
    }

    private fun scheduleAlarmBackup(sessionId: Long, triggerAtElapsedMs: Long) {
        val pendingIntent = buildAlarmPendingIntent(sessionId)
        runCatching {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedMs,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAtElapsedMs,
                    pendingIntent
                )
            }
        }
    }

    private fun cancelAlarmBackup() {
        runCatching {
            alarmManager.cancel(buildAlarmPendingIntent(0L))
        }
    }

    private fun buildAlarmPendingIntent(sessionId: Long): PendingIntent {
        val intent = Intent(this, AodAlarmReceiver::class.java).apply {
            action = AodAlarmReceiver.ACTION_TIMER_EXPIRED
            putExtra(EXTRA_SESSION_ID, sessionId)
        }
        return PendingIntent.getBroadcast(
            this,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun registerSystemReceivers() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            systemReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterSystemReceivers() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(systemReceiver) }
        receiverRegistered = false
    }

    private fun registerProximity() {
        val sensor = proximitySensor ?: return
        if (isProximityRegistered) return
        isProximityRegistered = sensorManager.registerListener(
            this,
            sensor,
            SensorManager.SENSOR_DELAY_NORMAL
        )
    }

    private fun unregisterProximity() {
        if (!isProximityRegistered) return
        runCatching { sensorManager.unregisterListener(this) }
        isProximityRegistered = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_PROXIMITY) return
        val sensor = proximitySensor ?: return
        val distance = event.values.firstOrNull() ?: return
        val isNear = distance < sensor.maximumRange && distance < 5f
        dispatch(AodStateMachine.Event.ProximityChanged(isNear))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startForegroundSafely(notification: Notification) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateNotification(remainingOverride: Int? = null) {
        notificationManager.notify(NOTIFICATION_ID, buildNotification(remainingOverride))
    }

    private fun buildNotification(remainingOverride: Int? = null): Notification {
        val config = preferences.current
        val phase = stateMachine.state.phase
        val remaining = remainingOverride ?: AodStatusBus.runtimeState.value.countdownRemainingSeconds

        val title = when (phase) {
            ServicePhase.COUNTDOWN_ACTIVE ->
                getString(R.string.notification_title_countdown, remaining ?: config.durationSeconds)
            ServicePhase.KEPT_ON_CHARGING -> getString(R.string.notification_title_charging)
            ServicePhase.PAUSED_BATTERY_SAVER -> getString(R.string.notification_title_battery_saver)
            else -> getString(R.string.notification_title_armed)
        }

        val text = when (config.mode) {
            AodMode.PRE_ARMED -> getString(R.string.notification_text_armed, config.durationSeconds)
            AodMode.FORCE_FLIP_ON_LOCK -> getString(R.string.notification_text_force_flip, config.durationSeconds)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disableIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, AodTimerService::class.java).apply { action = ACTION_DISABLE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AodPulseApplication.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_aod)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                0,
                getString(R.string.notification_action_disable),
                disableIntent
            )
            .build()
    }

    companion object {
        const val ACTION_START = "com.pixel.timedaod.action.START"
        const val ACTION_DISABLE = "com.pixel.timedaod.action.DISABLE"
        const val ACTION_REFRESH_CONFIG = "com.pixel.timedaod.action.REFRESH_CONFIG"
        const val ACTION_TIMER_ALARM = "com.pixel.timedaod.action.TIMER_ALARM"
        const val ACTION_SIMULATE_LOCK_TEST = "com.pixel.timedaod.action.SIMULATE_LOCK_TEST"
        const val EXTRA_SESSION_ID = "extra_session_id"

        private const val NOTIFICATION_ID = 1001
        private const val ALARM_REQUEST_CODE = 2001
        private const val WAKE_LOCK_BUFFER_MS = 3_000L

        fun start(context: Context): Result<Unit> = runCatching {
            val intent = Intent(context, AodTimerService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AodTimerService::class.java).apply { action = ACTION_DISABLE }
            runCatching { context.startService(intent) }
                .onFailure { context.stopService(Intent(context, AodTimerService::class.java)) }
        }

        fun refreshConfig(context: Context) {
            val intent = Intent(context, AodTimerService::class.java).apply { action = ACTION_REFRESH_CONFIG }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun triggerTestLock(context: Context) {
            val intent = Intent(context, AodTimerService::class.java).apply { action = ACTION_SIMULATE_LOCK_TEST }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun requestTileRefresh(context: Context) {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, AodQuickSettingsTileService::class.java)
                )
            }
        }
    }
}

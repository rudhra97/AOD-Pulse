package com.pixel.timedaod.data

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Direct interface to Android's Secure Settings for Always-On Display (AOD)
 * and device state queries tailored for Google Pixel devices.
 */
class SystemAodController(private val context: Context) {

    private val resolver = context.applicationContext.contentResolver
    private val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun hasWriteSecureSettingsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        return powerManager.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun hasPostNotificationsPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun isInteractive(): Boolean = powerManager.isInteractive

    fun isPowerSaveMode(): Boolean = powerManager.isPowerSaveMode

    fun isCharging(): Boolean {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val status = statusIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = statusIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
    }

    fun readDozeAlwaysOn(): Boolean? = readSecureBoolean(KEY_DOZE_ALWAYS_ON)

    fun readDozeEnabled(): Boolean? = readSecureBoolean(KEY_DOZE_ENABLED)

    fun readTapToCheckEnabled(): Boolean? = readSecureBoolean(KEY_DOZE_TAP_GESTURE)

    fun readLiftToCheckEnabled(): Boolean? = readSecureBoolean(KEY_DOZE_PICK_UP_GESTURE)

    fun writeDozeAlwaysOn(enabled: Boolean): Result<Unit> {
        if (!hasWriteSecureSettingsPermission()) {
            return Result.failure(
                SecurityException("WRITE_SECURE_SETTINGS permission has not been granted.")
            )
        }
        return runCatching {
            val wrote = Settings.Secure.putInt(
                resolver,
                KEY_DOZE_ALWAYS_ON,
                if (enabled) 1 else 0
            )
            if (!wrote) {
                error("Settings.Secure.putInt returned false for $KEY_DOZE_ALWAYS_ON")
            }
            // Ensure master ambient display flag stays enabled when turning AOD on,
            // otherwise Pixel will not display AOD at all.
            if (enabled && readDozeEnabled() == false) {
                Settings.Secure.putInt(resolver, KEY_DOZE_ENABLED, 1)
            }
        }
    }

    /**
     * Emits the current value of `doze_always_on` immediately and whenever Pixel
     * SystemUI, Settings, or AOD Pulse updates it.
     */
    fun observeDozeAlwaysOn(): Flow<Boolean?> = callbackFlow {
        val uri: Uri = Settings.Secure.getUriFor(KEY_DOZE_ALWAYS_ON)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(readDozeAlwaysOn())
            }
        }
        trySend(readDozeAlwaysOn())
        resolver.registerContentObserver(uri, false, observer)
        awaitClose {
            resolver.unregisterContentObserver(observer)
        }
    }

    fun isPixelDevice(): Boolean {
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val model = Build.MODEL.orEmpty()
        return manufacturer.equals("Google", ignoreCase = true) ||
            brand.equals("google", ignoreCase = true) ||
            model.contains("Pixel", ignoreCase = true)
    }

    fun deviceSummary(): String = "${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    fun adbGrantCommand(): String =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun adbRevokeCommand(): String =
        "adb shell pm revoke ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun wirelessShellGrantCommand(): String =
        "pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    private fun readSecureBoolean(key: String): Boolean? {
        return runCatching {
            val value = Settings.Secure.getInt(resolver, key, -1)
            when (value) {
                1 -> true
                0 -> false
                else -> null
            }
        }.getOrNull()
    }

    companion object {
        const val KEY_DOZE_ALWAYS_ON = "doze_always_on"
        const val KEY_DOZE_ENABLED = "doze_enabled"
        const val KEY_DOZE_TAP_GESTURE = "doze_tap_gesture"
        const val KEY_DOZE_PICK_UP_GESTURE = "doze_pick_up_gesture"
    }
}

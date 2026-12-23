package com.pixel.timedaod

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.pixel.timedaod.data.AodPreferences
import com.pixel.timedaod.data.SystemAodController

class AodPulseApplication : Application() {

    lateinit var preferences: AodPreferences
        private set

    lateinit var aodController: SystemAodController
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AodPreferences(this)
        aodController = SystemAodController(this)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                setSound(null, null)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "aod_pulse_service_channel"
    }
}

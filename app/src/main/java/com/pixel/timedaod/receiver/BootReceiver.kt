package com.pixel.timedaod.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pixel.timedaod.AodPulseApplication
import com.pixel.timedaod.service.AodTimerService

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val app = context.applicationContext as AodPulseApplication
        val config = app.preferences.current
        if (config.enabled && config.startOnBoot && app.aodController.hasWriteSecureSettingsPermission()) {
            AodTimerService.start(context)
        }
    }
}

package com.pixel.timedaod.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.pixel.timedaod.service.AodTimerService

class AodAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_TIMER_EXPIRED) return
        val sessionId = intent.getLongExtra(AodTimerService.EXTRA_SESSION_ID, -1L)
        if (sessionId < 0L) return

        val serviceIntent = Intent(context, AodTimerService::class.java).apply {
            action = AodTimerService.ACTION_TIMER_ALARM
            putExtra(AodTimerService.EXTRA_SESSION_ID, sessionId)
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }
    }

    companion object {
        const val ACTION_TIMER_EXPIRED = "com.pixel.timedaod.action.ALARM_TIMER_EXPIRED"
    }
}

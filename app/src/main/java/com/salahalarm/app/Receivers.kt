package com.salahalarm.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at the alarm time: starts the sound, then sets the next alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = intent.getIntExtra(Scheduler.EXTRA_PRAYER, -1)
        val prayerTime = intent.getLongExtra(Scheduler.EXTRA_PRAYER_TIME, 0L)
        if (prayer in 0..4) {
            val svc = Intent(context, PlayerService::class.java)
                .putExtra(Scheduler.EXTRA_PRAYER, prayer)
                .putExtra(Scheduler.EXTRA_PRAYER_TIME, prayerTime)
            try {
                context.startForegroundService(svc)
            } catch (e: Exception) {
                PlayerService.notifyOnly(context, prayer, prayerTime)
            }
        }
        Scheduler.scheduleNext(context)
    }
}

/** Re-sets alarms after restart, time change or app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Scheduler.scheduleNext(context)
    }
}

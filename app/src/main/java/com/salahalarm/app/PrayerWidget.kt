package com.salahalarm.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Home screen widget: next prayer, live countdown and a short Quran verse. */
class PrayerWidget : AppWidgetProvider() {

    override fun onUpdate(c: Context, mgr: AppWidgetManager, ids: IntArray) = updateAll(c)

    companion object {
        fun updateAll(base: Context) {
            val mgr = AppWidgetManager.getInstance(base)
            val ids = runCatching { mgr.getAppWidgetIds(ComponentName(base, PrayerWidget::class.java)) }.getOrNull()
            if (ids == null || ids.isEmpty()) return
            val c = Lang.wrap(base)
            val v = RemoteViews(base.packageName, R.layout.widget_prayer)
            val open = PendingIntent.getActivity(base, 20, Intent(base, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            v.setOnClickPendingIntent(R.id.w_root, open)
            v.setTextViewText(R.id.w_label, c.getString(R.string.next_prayer))

            val p = Prefs(c)
            if (p.hasLocation) {
                val now = System.currentTimeMillis()
                val today = PrayerCalc.times(c, Date(now))
                var idx = today.indexOfFirst { it.time > now }
                val at: Long
                if (idx == -1) {
                    idx = 0
                    at = PrayerCalc.times(c, Date(now + 24 * 3600_000L))[0].time
                } else at = today[idx].time
                v.setTextViewText(R.id.w_name, Prayers.name(c, idx))
                v.setTextViewText(R.id.w_time, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at)))
                v.setChronometer(R.id.w_count, SystemClock.elapsedRealtime() + (at - now), null, true)
                v.setChronometerCountDown(R.id.w_count, true)
                v.setViewVisibility(R.id.w_count, View.VISIBLE)
            } else {
                v.setTextViewText(R.id.w_name, c.getString(R.string.set_location_title))
                v.setTextViewText(R.id.w_time, "")
                v.setViewVisibility(R.id.w_count, View.GONE)
            }

            val friday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
            val verse = Verses.pick(friday, Hijri.isRamadan(c))
            v.setTextViewText(R.id.w_verse_ar, verse.ar)
            v.setTextViewText(R.id.w_verse_en, "${verse.en} (${verse.ref})")
            runCatching { mgr.updateAppWidget(ids, v) }
        }
    }
}

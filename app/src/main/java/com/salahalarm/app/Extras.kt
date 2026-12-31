package com.salahalarm.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.Calendar
import java.util.Date

/** Settings for the extra features, kept in the same store as the rest of the app. */
class ExtraPrefs(c: Context) {
    private val sp = c.getSharedPreferences("salah", Context.MODE_PRIVATE)
    var ramadanMode: Boolean
        get() = sp.getBoolean("ramadanMode", true); set(v) = sp.edit().putBoolean("ramadanMode", v).apply()
    /** Minutes before Fajr for the Suhoor alarm; 0 = off. */
    var suhoorBefore: Int
        get() = sp.getInt("suhoorBefore", 30); set(v) = sp.edit().putInt("suhoorBefore", v).apply()
    /** Minutes before Dhuhr on Friday; 0 = off. */
    var jumuahBefore: Int
        get() = sp.getInt("jumuahBefore", 60); set(v) = sp.edit().putInt("jumuahBefore", v).apply()
    var adhkar: Boolean
        get() = sp.getBoolean("adhkar", false); set(v) = sp.edit().putBoolean("adhkar", v).apply()
    var hijriEvents: Boolean
        get() = sp.getBoolean("hijriEvents", true); set(v) = sp.edit().putBoolean("hijriEvents", v).apply()
    /** -1, 0 or +1 day, to match the local moon sighting. */
    var hijriAdjust: Int
        get() = sp.getInt("hijriAdjust", 0); set(v) = sp.edit().putInt("hijriAdjust", v).apply()
    /** "OFF", "VIBRATE" or "DND". */
    var phoneMode: String
        get() = sp.getString("phoneMode", "OFF")!!; set(v) = sp.edit().putString("phoneMode", v).apply()
    var phoneMinutes: Int
        get() = sp.getInt("phoneMinutes", 20); set(v) = sp.edit().putInt("phoneMinutes", v).apply()

    // saved phone state while phone mode is on
    var phoneActive: Boolean
        get() = sp.getBoolean("phoneActive", false); set(v) = sp.edit().putBoolean("phoneActive", v).apply()
    var savedRinger: Int
        get() = sp.getInt("savedRinger", -1); set(v) = sp.edit().putInt("savedRinger", v).apply()
    var savedFilter: Int
        get() = sp.getInt("savedFilter", -1); set(v) = sp.edit().putInt("savedFilter", v).apply()
    var savedPolicy: String
        get() = sp.getString("savedPolicy", "")!!; set(v) = sp.edit().putString("savedPolicy", v).apply()
    var appliedMode: String
        get() = sp.getString("appliedMode", "")!!; set(v) = sp.edit().putString("appliedMode", v).apply()
}

object Hijri {
    fun date(c: Context, day: LocalDate): HijrahDate =
        HijrahDate.from(day.plusDays(ExtraPrefs(c).hijriAdjust.toLong()))

    fun ofMillis(c: Context, t: Long): HijrahDate =
        date(c, Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).toLocalDate())

    fun adjust(c: Context) = ExtraPrefs(c).hijriAdjust
    fun month(h: HijrahDate) = h.get(ChronoField.MONTH_OF_YEAR)
    fun day(h: HijrahDate) = h.get(ChronoField.DAY_OF_MONTH)

    fun isRamadan(c: Context, t: Long = System.currentTimeMillis()) =
        ExtraPrefs(c).ramadanMode && runCatching { month(ofMillis(c, t)) == 9 }.getOrDefault(false)
}

/** Schedules the extra reminders: Suhoor, Jumu'ah, adhkar, Hijri events, phone mode, widget refresh. */
object Extras {
    const val A_SUHOOR = "suhoor"; const val A_JUMUAH = "jumuah"; const val A_ADHKAR_M = "adhkar_m"
    const val A_ADHKAR_E = "adhkar_e"; const val A_HIJRI = "hijri"; const val A_PHONE_ON = "phone_on"
    const val A_PHONE_OFF = "phone_off"; const val A_WIDGET = "widget"
    private val CODES = mapOf(A_SUHOOR to 200, A_JUMUAH to 201, A_ADHKAR_M to 202, A_ADHKAR_E to 203,
        A_HIJRI to 204, A_PHONE_ON to 205, A_PHONE_OFF to 206, A_WIDGET to 207)
    const val EXTRA_TIME = "time"
    private const val CHANNEL = "salah_extras"

    fun pending(c: Context, action: String, time: Long = 0L): PendingIntent =
        PendingIntent.getBroadcast(c, CODES.getValue(action),
            Intent(c, ExtraReceiver::class.java).setAction(action).putExtra(EXTRA_TIME, time),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun set(c: Context, action: String, at: Long?, extraTime: Long = 0L) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(c, action, extraTime)
        if (at == null) { am.cancel(pi); return }
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun dayMillis(offset: Int): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }.time

    /** Set every extra alarm to its next time. Safe to call often. */
    fun scheduleAll(c: Context) {
        val p = Prefs(c)
        val x = ExtraPrefs(c)
        val now = System.currentTimeMillis()
        if (!p.hasLocation) {
            CODES.keys.filter { it != A_PHONE_OFF }.forEach { set(c, it, null) }
            return
        }
        val days = (0..7).map { PrayerCalc.times(c, dayMillis(it)) }

        // Phone mode starts at the next prayer time
        if (x.phoneMode != "OFF") {
            val next = days.take(2).flatten().map { it.time }.filter { it > now + 5000 }.minOrNull()
            set(c, A_PHONE_ON, next)
        } else set(c, A_PHONE_ON, null)

        // Suhoor: before Fajr on Ramadan days
        val suhoor = if (x.suhoorBefore > 0) days.take(3).map { it[0].time - x.suhoorBefore * 60_000L }
            .firstOrNull { it > now && Hijri.isRamadan(c, it + x.suhoorBefore * 60_000L) } else null
        set(c, A_SUHOOR, suhoor, suhoor?.plus(x.suhoorBefore * 60_000L) ?: 0L)

        // Jumu'ah: before Dhuhr on Friday
        var jum: Long? = null; var jumPrayer = 0L
        if (x.jumuahBefore > 0) for (i in 0..7) {
            val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, i) }
            if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY) {
                val t = days[i][1].time - x.jumuahBefore * 60_000L
                if (t > now) { jum = t; jumPrayer = days[i][1].time; break }
            }
        }
        set(c, A_JUMUAH, jum, jumPrayer)

        // Adhkar: 20 min after Fajr and after Asr
        if (x.adhkar) {
            set(c, A_ADHKAR_M, days.take(2).map { it[0].time + 20 * 60_000L }.firstOrNull { it > now })
            set(c, A_ADHKAR_E, days.take(2).map { it[2].time + 20 * 60_000L }.firstOrNull { it > now })
        } else { set(c, A_ADHKAR_M, null); set(c, A_ADHKAR_E, null) }

        // Hijri events: check every evening at 20:30 for tomorrow
        if (x.hijriEvents) {
            val cal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 20); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0) }
            if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
            set(c, A_HIJRI, cal.timeInMillis)
        } else set(c, A_HIJRI, null)

        // Widget: refresh just after the next prayer time
        val nextPrayer = days.take(2).flatten().map { it.time }.filter { it > now }.minOrNull()
        // Widget: after the next prayer, and at least every hour so the verse changes.
        val nextHour = (System.currentTimeMillis() / 3_600_000L + 1) * 3_600_000L + 1000
        set(c, A_WIDGET, listOfNotNull(nextPrayer?.plus(2000), nextHour).min())
        PrayerWidget.updateAll(c)
    }

    // ---------- Notifications ----------

    fun notify(base: Context, id: Int, title: String, body: String, actions: List<Notification.Action> = emptyList()) {
        val c = Lang.wrap(base)
        val nm = c.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, c.getString(R.string.channel_extras),
                NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(c, 10, Intent(c, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
        actions.forEach { b.addAction(it) }
        runCatching { nm.notify(id, b.build()) }
    }

    // ---------- Phone mode (Vibrate / Do Not Disturb) ----------

    fun hasDndAccess(c: Context) = c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted

    fun phoneOn(base: Context) {
        val c = Lang.wrap(base)
        val x = ExtraPrefs(c)
        if (x.phoneMode == "OFF" || x.phoneActive) return
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = c.getSystemService(NotificationManager::class.java)
        var applied = ""
        if (x.phoneMode == "DND" && nm.isNotificationPolicyAccessGranted) {
            runCatching {
                val old = nm.notificationPolicy
                x.savedPolicy = "${old.priorityCategories},${old.priorityCallSenders},${old.priorityMessageSenders}"
                x.savedFilter = nm.currentInterruptionFilter
                var cats = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                    NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
                if (Build.VERSION.SDK_INT >= 28) cats = cats or NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS
                nm.notificationPolicy = NotificationManager.Policy(cats,
                    NotificationManager.Policy.PRIORITY_SENDERS_STARRED, NotificationManager.Policy.PRIORITY_SENDERS_STARRED)
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                applied = "DND"
            }
        }
        if (applied.isEmpty() && am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            runCatching {
                x.savedRinger = am.ringerMode
                am.ringerMode = AudioManager.RINGER_MODE_VIBRATE
                applied = "VIBRATE"
            }
        }
        if (applied.isEmpty()) return  // phone already quiet: leave it alone
        x.phoneActive = true
        x.appliedMode = applied
        val until = System.currentTimeMillis() + x.phoneMinutes * 60_000L
        set(c, A_PHONE_OFF, until)
        val untilText = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(until))
        val restore = Notification.Action.Builder(null as android.graphics.drawable.Icon?, c.getString(R.string.phone_restore_now),
            pending(c, A_PHONE_OFF)).build()
        notify(c, 31, c.getString(if (applied == "DND") R.string.phone_dnd_on else R.string.phone_vibrate_on),
            c.getString(if (applied == "DND") R.string.phone_dnd_body else R.string.phone_vibrate_body, untilText), listOf(restore))
    }

    fun phoneOff(c: Context) {
        val x = ExtraPrefs(c)
        if (!x.phoneActive) return
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = c.getSystemService(NotificationManager::class.java)
        if (x.appliedMode == "DND") runCatching {
            val parts = x.savedPolicy.split(",").mapNotNull { it.toIntOrNull() }
            if (parts.size == 3) nm.notificationPolicy = NotificationManager.Policy(parts[0], parts[1], parts[2])
            // only switch DND off if it is still the one we set
            if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_PRIORITY && x.savedFilter > 0)
                nm.setInterruptionFilter(x.savedFilter)
        }
        if (x.appliedMode == "VIBRATE") runCatching {
            if (am.ringerMode == AudioManager.RINGER_MODE_VIBRATE && x.savedRinger >= 0) am.ringerMode = x.savedRinger
        }
        x.phoneActive = false
        x.appliedMode = ""
        set(c, A_PHONE_OFF, null)
        nm.cancel(31)
    }
}

/** Handles all extra alarms. */
class ExtraReceiver : BroadcastReceiver() {
    override fun onReceive(base: Context, intent: Intent) {
        val c = Lang.wrap(base)
        val x = ExtraPrefs(c)
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        when (intent.action) {
            Extras.A_SUHOOR -> {
                val fajr = intent.getLongExtra(Extras.EXTRA_TIME, 0L)
                val svc = Intent(base, PlayerService::class.java)
                    .putExtra(Scheduler.EXTRA_PRAYER, -2)
                    .putExtra(PlayerService.EXTRA_TITLE, c.getString(R.string.suhoor_title))
                    .putExtra(PlayerService.EXTRA_BODY, c.getString(R.string.suhoor_body, fmt.format(Date(fajr))))
                runCatching { base.startForegroundService(svc) }.onFailure {
                    Extras.notify(c, 32, c.getString(R.string.suhoor_title), c.getString(R.string.suhoor_body, fmt.format(Date(fajr))))
                }
            }
            Extras.A_JUMUAH -> {
                val t = intent.getLongExtra(Extras.EXTRA_TIME, 0L)
                Extras.notify(c, 33, c.getString(R.string.jumuah_title), c.getString(R.string.jumuah_body, fmt.format(Date(t))))
            }
            Extras.A_ADHKAR_M -> Extras.notify(c, 34, c.getString(R.string.adhkar_morning), c.getString(R.string.adhkar_body))
            Extras.A_ADHKAR_E -> Extras.notify(c, 35, c.getString(R.string.adhkar_evening), c.getString(R.string.adhkar_body))
            Extras.A_HIJRI -> {
                val tomorrow = LocalDate.now().plusDays(1)
                val h = runCatching { Hijri.date(c, tomorrow) }.getOrNull()
                if (h != null) {
                    val m = Hijri.month(h); val d = Hijri.day(h)
                    val msg = when {
                        m == 9 && d == 1 -> R.string.ev_ramadan
                        m == 12 && d == 9 -> R.string.ev_arafah
                        m == 1 && d == 9 -> R.string.ev_tasua
                        m == 1 && d == 10 -> R.string.ev_ashura
                        d in 13..15 && m != 9 && !(m == 12 && d == 13) -> R.string.ev_white_days
                        else -> 0
                    }
                    if (msg != 0) Extras.notify(c, 36, c.getString(R.string.ev_title), c.getString(msg))
                }
            }
            Extras.A_PHONE_ON -> Extras.phoneOn(c)
            Extras.A_PHONE_OFF -> Extras.phoneOff(c)
            Extras.A_WIDGET -> PrayerWidget.updateAll(c)
        }
        if (intent.action != Extras.A_PHONE_OFF) Extras.scheduleAll(base)
    }
}

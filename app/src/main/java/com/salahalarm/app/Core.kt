package com.salahalarm.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.util.Calendar
import java.util.Date

/** Sound choice for each prayer. */
enum class SoundMode(val labelRes: Int, val shortRes: Int) {
    TAKBIR(R.string.sound_takbir, R.string.sound_takbir),
    ADHAN(R.string.sound_adhan, R.string.sound_adhan),
    SOFT(R.string.sound_soft, R.string.sound_soft_short),
    SON(R.string.sound_son, R.string.sound_son),
    CUSTOM(R.string.sound_custom, R.string.sound_custom_short),
    SILENT(R.string.sound_silent, R.string.sound_silent),
    OFF(R.string.sound_off, R.string.sound_off)
}

object Prayers {
    private val NAME_RES = listOf(R.string.fajr, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha)
    fun name(c: Context, i: Int): String = c.getString(NAME_RES[i])
    const val MAX_BEFORE = 20

    /** Methods offered. Check against the local masjid. */
    val METHODS = listOf(
        CalculationMethod.MUSLIM_WORLD_LEAGUE,
        CalculationMethod.UMM_AL_QURA,
        CalculationMethod.DUBAI,
        CalculationMethod.QATAR,
        CalculationMethod.KUWAIT,
        CalculationMethod.EGYPTIAN,
        CalculationMethod.KARACHI,
        CalculationMethod.NORTH_AMERICA,
        CalculationMethod.MOON_SIGHTING_COMMITTEE,
        CalculationMethod.SINGAPORE
    )
}

/** Settings store. */
class Prefs(private val context: Context) {
    private val sp = context.getSharedPreferences("salah", Context.MODE_PRIVATE)

    // ---- Location (no default: the person sets it) ----
    val hasLocation: Boolean get() = sp.contains("lat") && sp.contains("lon")
    var lat: Double
        get() = sp.getString("lat", "0")!!.toDouble()
        set(v) = sp.edit().putString("lat", v.toString()).apply()
    var lon: Double
        get() = sp.getString("lon", "0")!!.toDouble()
        set(v) = sp.edit().putString("lon", v.toString()).apply()
    var place: String
        get() = sp.getString("place", "")!!
        set(v) = sp.edit().putString("place", v).apply()

    fun setLocation(lat: Double, lon: Double, name: String) {
        sp.edit().putString("lat", lat.toString()).putString("lon", lon.toString())
            .putString("place", name).apply()
    }

    // ---- Calculation ----
    var method: String
        get() = sp.getString("method", CalculationMethod.MUSLIM_WORLD_LEAGUE.name)!!
        set(v) = sp.edit().putString("method", v).apply()
    var hanafi: Boolean
        get() = sp.getBoolean("hanafi", false)
        set(v) = sp.edit().putBoolean("hanafi", v).apply()

    // ---- Sounds ----
    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()
    var vibrate: Boolean
        get() = sp.getBoolean("vibrate", true)
        set(v) = sp.edit().putBoolean("vibrate", v).apply()
    var voice: String
        get() = sp.getString("voice", "MISHARY")!!
        set(v) = sp.edit().putString("voice", v).apply()

    /** Sheikh Hussain Manbai reminder: on = in the sound list with its credit; off = hidden everywhere. */
    var showSheikh: Boolean
        get() = sp.getBoolean("showSheikh", true)
        set(v) = sp.edit().putBoolean("showSheikh", v).apply()

    fun availableModes(): List<SoundMode> =
        SoundMode.values().filter { (it != SoundMode.SOFT || (showSheikh && Sounds.hasSheikh(context))) && (it != SoundMode.SON || Sounds.hasSon(context)) }

    private fun fix(m: SoundMode) = if (m == SoundMode.SOFT && (!showSheikh || !Sounds.hasSheikh(context))) SoundMode.TAKBIR else m

    fun sound(i: Int): SoundMode = fix(
        runCatching { SoundMode.valueOf(sp.getString("sound_$i", SoundMode.TAKBIR.name)!!) }
            .getOrDefault(SoundMode.TAKBIR))
    fun setSound(i: Int, m: SoundMode) = sp.edit().putString("sound_$i", m.name).apply()

    fun lastSound(i: Int): SoundMode = fix(
        runCatching { SoundMode.valueOf(sp.getString("last_$i", SoundMode.TAKBIR.name)!!) }
            .getOrDefault(SoundMode.TAKBIR))
    fun setLastSound(i: Int, m: SoundMode) = sp.edit().putString("last_$i", m.name).apply()

    /** One setting for all prayers: 0 = at prayer time (default), or 1..20 minutes before. */
    fun before(@Suppress("UNUSED_PARAMETER") i: Int = 0): Int = sp.getInt("remindBefore", 0).coerceIn(0, Prayers.MAX_BEFORE)
    fun setBefore(min: Int) = sp.edit().putInt("remindBefore", min.coerceIn(0, Prayers.MAX_BEFORE)).apply()

    /** Name of the person's own sound file for a prayer (file itself is in app storage). */
    fun customName(i: Int): String? = sp.getString("customName_$i", null)
    fun setCustomName(i: Int, name: String?) = sp.edit().putString("customName_$i", name).apply()

    // ---- First run ----
    var languageChosen: Boolean
        get() = sp.getBoolean("languageChosen", false)
        set(v) = sp.edit().putBoolean("languageChosen", v).apply()
}

object PrayerCalc {
    private fun params(p: Prefs) = runCatching { CalculationMethod.valueOf(p.method) }
        .getOrDefault(CalculationMethod.MUSLIM_WORLD_LEAGUE).parameters
        .also { it.madhab = if (p.hanafi) Madhab.HANAFI else Madhab.SHAFI }

    private fun pt(context: Context, day: Date, adjust: Boolean = true): PrayerTimes {
        val p = Prefs(context)
        val params = params(p)
        if (!adjust) params.methodAdjustments = com.batoulapps.adhan.PrayerAdjustments()
        return PrayerTimes(Coordinates(p.lat, p.lon), DateComponents.from(day), params)
    }

    /** Fajr, Dhuhr, Asr, Maghrib, Isha. Only call when a location is set. */
    fun times(context: Context, day: Date): List<Date> =
        pt(context, day).let { listOf(it.fajr, it.dhuhr, it.asr, it.maghrib, it.isha) }

    fun sunrise(context: Context, day: Date): Date = pt(context, day).sunrise

    /** Sunset = Maghrib without any method adjustment. */
    fun sunset(context: Context, day: Date): Date = pt(context, day, adjust = false).maghrib
}

data class NextAlarm(val prayer: Int, val prayerTime: Long, val ringAt: Long)

object Scheduler {
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_PRAYER_TIME = "prayerTime"

    /** Finds the next alarm across today and the next two days. */
    fun findNext(context: Context, now: Long = System.currentTimeMillis()): NextAlarm? {
        val p = Prefs(context)
        if (!p.enabled || !p.hasLocation) return null
        var best: NextAlarm? = null
        for (offset in 0..2) {
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, offset)
            val times = PrayerCalc.times(context, cal.time)
            for (i in 0..4) {
                if (p.sound(i) == SoundMode.OFF) continue
                val prayerTime = times[i].time
                val ringAt = prayerTime - p.before(i) * 60_000L
                if (ringAt > now + 1000 && (best == null || ringAt < best.ringAt)) {
                    best = NextAlarm(i, prayerTime, ringAt)
                }
            }
            if (best != null) return best
        }
        return best
    }

    private fun pending(context: Context, next: NextAlarm?): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
        if (next != null) {
            i.putExtra(EXTRA_PRAYER, next.prayer)
            i.putExtra(EXTRA_PRAYER_TIME, next.prayerTime)
        }
        return PendingIntent.getBroadcast(
            context, 100, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Cancels any old alarm and sets the next one. Call after any settings change. */
    fun scheduleNext(context: Context): NextAlarm? {
        runCatching { Extras.scheduleAll(context) }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(context, null))
        val next = findNext(context) ?: return null
        val pi = pending(context, next)
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (canExact) {
            val show = PendingIntent.getActivity(
                context, 101, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.setAlarmClock(AlarmManager.AlarmClockInfo(next.ringAt, show), pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.ringAt, pi)
        }
        return next
    }
}

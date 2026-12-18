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
    CUSTOM(R.string.sound_custom, R.string.sound_custom_short),
    SILENT(R.string.sound_silent, R.string.sound_silent),
    OFF(R.string.sound_off, R.string.sound_off)
}

object Prayers {
    private val NAME_RES = listOf(R.string.fajr, R.string.dhuhr, R.string.asr, R.string.maghrib, R.string.isha)
    fun name(c: Context, i: Int): String = c.getString(NAME_RES[i])
    val BEFORE_OPTIONS = listOf(0, 5, 10, 15, 20, 30)

    /** Methods offered. Default chosen to be checked against local masjid times. */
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

/** Simple settings store. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("salah", Context.MODE_PRIVATE)

    var lat: Double
        get() = sp.getString("lat", "17.0151")!!.toDouble()   // Salalah default
        set(v) = sp.edit().putString("lat", v.toString()).apply()
    var lon: Double
        get() = sp.getString("lon", "54.0924")!!.toDouble()
        set(v) = sp.edit().putString("lon", v.toString()).apply()
    var place: String
        get() = sp.getString("place", "Salalah (default)")!!
        set(v) = sp.edit().putString("place", v).apply()
    var method: String
        get() = sp.getString("method", CalculationMethod.MUSLIM_WORLD_LEAGUE.name)!!
        set(v) = sp.edit().putString("method", v).apply()
    var hanafi: Boolean
        get() = sp.getBoolean("hanafi", false)
        set(v) = sp.edit().putBoolean("hanafi", v).apply()
    var customUri: String?
        get() = sp.getString("customUri", null)
        set(v) = sp.edit().putString("customUri", v).apply()
    var customName: String?
        get() = sp.getString("customName", null)
        set(v) = sp.edit().putString("customName", v).apply()

    fun sound(i: Int): SoundMode {
        val m = runCatching { SoundMode.valueOf(sp.getString("sound_$i", SoundMode.TAKBIR.name)!!) }
            .getOrDefault(SoundMode.TAKBIR)
        return if (m == SoundMode.SOFT && !showSheikh) SoundMode.TAKBIR else m
    }

    /** Adhan voice: "MISHARY" or "NASSER". */
    var voice: String
        get() = sp.getString("voice", "MISHARY")!!
        set(v) = sp.edit().putString("voice", v).apply()

    /** Sheikh Hussain Manbai reminder can be removed from the list. */
    var showSheikh: Boolean
        get() = sp.getBoolean("showSheikh", true)
        set(v) = sp.edit().putBoolean("showSheikh", v).apply()

    fun availableModes(): List<SoundMode> =
        SoundMode.values().filter { it != SoundMode.SOFT || showSheikh }
    fun setSound(i: Int, m: SoundMode) = sp.edit().putString("sound_$i", m.name).apply()

    fun before(i: Int): Int = sp.getInt("before_$i", 10)

    /** Master switch for all reminders. */
    var enabled: Boolean
        get() = sp.getBoolean("enabled", true)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** Last sound used before a prayer was switched off with the bell. */
    fun lastSound(i: Int): SoundMode =
        runCatching { SoundMode.valueOf(sp.getString("last_$i", SoundMode.TAKBIR.name)!!) }.getOrDefault(SoundMode.TAKBIR)
            .let { if (it == SoundMode.SOFT && !showSheikh) SoundMode.TAKBIR else it }
    fun setLastSound(i: Int, m: SoundMode) = sp.edit().putString("last_$i", m.name).apply()
    fun setBefore(i: Int, min: Int) = sp.edit().putInt("before_$i", min).apply()
}

object PrayerCalc {
    /** Returns Fajr, Dhuhr, Asr, Maghrib, Isha for the given day. */
    fun times(context: Context, day: Date): List<Date> {
        val p = Prefs(context)
        val method = runCatching { CalculationMethod.valueOf(p.method) }
            .getOrDefault(CalculationMethod.MUSLIM_WORLD_LEAGUE)
        val params = method.parameters
        params.madhab = if (p.hanafi) Madhab.HANAFI else Madhab.SHAFI
        val pt = PrayerTimes(Coordinates(p.lat, p.lon), DateComponents.from(day), params)
        return listOf(pt.fajr, pt.dhuhr, pt.asr, pt.maghrib, pt.isha)
    }

    fun sunrise(context: Context, day: Date): Date {
        val p = Prefs(context)
        val method = runCatching { CalculationMethod.valueOf(p.method) }
            .getOrDefault(CalculationMethod.MUSLIM_WORLD_LEAGUE)
        return PrayerTimes(Coordinates(p.lat, p.lon), DateComponents.from(day), method.parameters).sunrise
    }

    /** Sunset = Maghrib without any method adjustment. */
    fun sunset(context: Context, day: Date): Date {
        val p = Prefs(context)
        val params = runCatching { CalculationMethod.valueOf(p.method) }
            .getOrDefault(CalculationMethod.MUSLIM_WORLD_LEAGUE).parameters
        params.methodAdjustments = com.batoulapps.adhan.PrayerAdjustments()
        return PrayerTimes(Coordinates(p.lat, p.lon), DateComponents.from(day), params).maghrib
    }
}

data class NextAlarm(val prayer: Int, val prayerTime: Long, val ringAt: Long)

object Scheduler {
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_PRAYER_TIME = "prayerTime"

    /** Finds the next alarm across today and the next two days. */
    fun findNext(context: Context, now: Long = System.currentTimeMillis()): NextAlarm? {
        val p = Prefs(context)
        if (!p.enabled) return null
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
            context, 100, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    /** Cancels any old alarm and sets the next one. Call after any settings change. */
    fun scheduleNext(context: Context): NextAlarm? {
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

package com.salahalarm.app

import android.content.Context
import java.util.Calendar

/** Prayer record: which of the five prayers were ticked as prayed, for each day. */
object Tracker {
    private fun sp(c: Context) = c.getSharedPreferences("record", Context.MODE_PRIVATE)

    fun key(cal: Calendar) = String.format(
        java.util.Locale.US, "%04d%02d%02d",
        cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)
    )

    fun keyOf(timeMillis: Long): String = key(Calendar.getInstance().apply { timeInMillis = timeMillis })
    fun todayKey(): String = keyOf(System.currentTimeMillis())

    /** Bit i set = prayer i (0 Fajr … 4 Isha) prayed. */
    fun mask(c: Context, day: String): Int = sp(c).getInt(day, 0)
    fun isDone(c: Context, day: String, prayer: Int) = mask(c, day) and (1 shl prayer) != 0
    fun count(c: Context, day: String) = Integer.bitCount(mask(c, day) and 0b11111)

    fun set(c: Context, day: String, prayer: Int, done: Boolean) {
        val m = mask(c, day)
        val n = if (done) m or (1 shl prayer) else m and (1 shl prayer).inv()
        sp(c).edit().putInt(day, n).apply()
    }

    fun toggle(c: Context, day: String, prayer: Int) = set(c, day, prayer, !isDone(c, day, prayer))

    /** Full days (all 5) in a row, ending today (or yesterday if today isn't complete yet). */
    fun streak(c: Context): Int {
        val cal = Calendar.getInstance()
        if (count(c, key(cal)) < 5) cal.add(Calendar.DAY_OF_YEAR, -1)
        var n = 0
        while (count(c, key(cal)) == 5 && n < 3650) { n++; cal.add(Calendar.DAY_OF_YEAR, -1) }
        return n
    }

    /** Prayers ticked in a month, and the most possible up to today. */
    fun monthTotals(c: Context, year: Int, month: Int): Pair<Int, Int> {
        val cal = Calendar.getInstance().apply { clear(); set(year, month, 1) }
        val today = Calendar.getInstance()
        var done = 0; var possible = 0
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (d in 1..days) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            if (cal.after(today)) break
            done += count(c, key(cal)); possible += 5
        }
        return done to possible
    }
}

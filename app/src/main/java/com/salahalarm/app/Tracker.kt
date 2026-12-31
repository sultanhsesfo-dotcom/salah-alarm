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

    // ---- Late (qada) marks: a ticked prayer can be marked as prayed late ----
    fun isLate(c: Context, day: String, prayer: Int) = sp(c).getInt("L$day", 0) and (1 shl prayer) != 0
    fun setLate(c: Context, day: String, prayer: Int, late: Boolean) {
        val m = sp(c).getInt("L$day", 0)
        sp(c).edit().putInt("L$day", if (late) m or (1 shl prayer) else m and (1 shl prayer).inv()).apply()
    }

    /** Tap cycle on the home screen: not prayed -> on time -> late -> not prayed. */
    fun cycle(c: Context, day: String, prayer: Int) {
        when {
            !isDone(c, day, prayer) -> { set(c, day, prayer, true); setLate(c, day, prayer, false) }
            !isLate(c, day, prayer) -> setLate(c, day, prayer, true)
            else -> { set(c, day, prayer, false); setLate(c, day, prayer, false) }
        }
    }

    /** Tarawih is kept as bit 5 (Ramadan only), outside the five-prayer count. */
    const val TARAWIH = 5

    /** The prayer missed most often this month (days before today). Null if none missed. */
    fun mostMissed(c: Context, year: Int, month: Int): Pair<Int, Int>? {
        val cal = Calendar.getInstance().apply { clear(); set(year, month, 1) }
        val today = Calendar.getInstance()
        val missed = IntArray(5)
        for (d in 1..cal.getActualMaximum(Calendar.DAY_OF_MONTH)) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            if (!cal.before(today) || key(cal) == todayKey()) break
            val k = key(cal)
            for (i in 0..4) if (!isDone(c, k, i)) missed[i]++
        }
        val i = missed.indices.maxByOrNull { missed[it] } ?: return null
        return if (missed[i] == 0) null else i to missed[i]
    }

    /** Text summary of the last 7 days, for sharing. */
    fun weekText(c: Context): String {
        val cal = Calendar.getInstance()
        var done = 0
        val lines = StringBuilder()
        val days = java.text.SimpleDateFormat("EEE d MMM", c.resources.configuration.locales[0])
        val rows = mutableListOf<String>()
        repeat(7) {
            val k = key(cal)
            val n = count(c, k)
            done += n
            rows.add("${days.format(cal.time)}: ${"✅".repeat(n)}${"▫️".repeat(5 - n)} $n/5")
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        rows.reversed().forEach { lines.append(it).append('\n') }
        return c.getString(R.string.share_text, done, lines.toString())
    }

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

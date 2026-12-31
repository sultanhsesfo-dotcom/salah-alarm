package com.salahalarm.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.text.DateFormatSymbols
import java.util.Calendar

/** Prayer record calendar: each day coloured by how many of the five prayers were ticked. */
class RecordActivity : Activity() {

    private lateinit var col: LinearLayout
    private val shown = Calendar.getInstance()   // month on screen

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        setContentView(Ui.screen(this, ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col, MATCH_PARENT, WRAP_CONTENT) }, Ui.Tab.RECORD))
        render()
    }

    override fun onResume() { super.onResume(); render() }

    private fun dp(v: Int) = Ui.dp(this, v)

    private val FULL = Color.parseColor("#2E7D4F")
    private val SOME = Color.parseColor("#F2B233")
    private val NONE get() = if (Ui.dark) Color.parseColor("#2A3530") else Color.parseColor("#E4E8E5")

    private fun render() {
        col.removeAllViews()
        col.addView(Ui.titleBar(this, getString(R.string.record_title), back = false))

        // Summary card
        val (done, possible) = Tracker.monthTotals(this, shown.get(Calendar.YEAR), shown.get(Calendar.MONTH))
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(this@RecordActivity)
            setPadding(dp(20), dp(16), dp(20), dp(16))
        }
        summary.addView(Ui.text(this, getString(R.string.record_month_total, done, possible), 18f, Color.WHITE, true))
        summary.addView(Ui.text(this, getString(R.string.record_streak, Tracker.streak(this)), 15f, Ui.GOLD, true).apply {
            setPadding(0, dp(4), 0, 0)
        })
        Tracker.mostMissed(this, shown.get(Calendar.YEAR), shown.get(Calendar.MONTH))?.let { (p, n) ->
            summary.addView(Ui.text(this, getString(R.string.record_most_missed, Prayers.name(this, p), n), 13f,
                Color.parseColor("#CFE3DA")).apply { setPadding(0, dp(4), 0, 0) })
        }
        col.addView(summary, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })

        // Month switcher
        val months = DateFormatSymbols.getInstance(resources.configuration.locales[0]).months
        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(16), 0, dp(8)) }
        nav.addView(Ui.text(this, "◀", 20f, Ui.GREEN, true).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4)); setOnClickListener { shown.add(Calendar.MONTH, -1); render() }
        })
        nav.addView(Ui.text(this, "${months[shown.get(Calendar.MONTH)]} ${shown.get(Calendar.YEAR)}", 18f, Ui.TEXT, true).apply {
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val now = Calendar.getInstance()
        val isCurrent = shown.get(Calendar.YEAR) == now.get(Calendar.YEAR) && shown.get(Calendar.MONTH) == now.get(Calendar.MONTH)
        nav.addView(Ui.text(this, "▶", 20f, if (isCurrent) NONE else Ui.GREEN, true).apply {
            setPadding(dp(12), dp(4), dp(12), dp(4))
            setOnClickListener { if (!isCurrent) { shown.add(Calendar.MONTH, 1); render() } }
        })
        col.addView(nav)

        // Weekday header
        val first = Calendar.getInstance().firstDayOfWeek
        val shortDays = DateFormatSymbols.getInstance(resources.configuration.locales[0]).shortWeekdays
        val head = LinearLayout(this)
        for (k in 0..6) {
            val wd = (first - 1 + k) % 7 + 1
            head.addView(Ui.text(this, shortDays[wd], 12f, Ui.MUTED, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        col.addView(head)

        // Calendar grid
        val cal = (shown.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
        val lead = (cal.get(Calendar.DAY_OF_WEEK) - first + 7) % 7
        val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        var cell = 0
        var row = LinearLayout(this)
        fun addRow() { col.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, dp(52))); row = LinearLayout(this) }
        repeat(lead) { row.addView(View(this), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)); cell++ }
        for (d in 1..days) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            val future = cal.after(now)
            val key = Tracker.key(cal)
            val n = Tracker.count(this, key)
            val isToday = key == Tracker.todayKey()
            val bg = when { future -> Color.TRANSPARENT; n == 5 -> FULL; n > 0 -> SOME; else -> NONE }
            val day = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = Ui.rounded(this@RecordActivity, bg, 12, if (isToday) Ui.TITLE else null)
                if (!future) {
                    val dayCal = cal.clone() as Calendar
                    setOnClickListener { editDay(dayCal) }
                }
            }
            day.addView(Ui.text(this, "$d", 15f, if (n == 5) Color.WHITE else if (future) Ui.MUTED else Ui.TEXT, true).apply {
                gravity = Gravity.CENTER
            })
            if (!future && n in 1..4) day.addView(Ui.text(this, "$n/5", 10f, Ui.TEXT).apply { gravity = Gravity.CENTER })
            row.addView(day, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) })
            cell++
            if (cell % 7 == 0) addRow()
        }
        if (cell % 7 != 0) {
            repeat(7 - cell % 7) { row.addView(View(this), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f)) }
            addRow()
        }

        // Legend
        val legend = LinearLayout(this).apply { gravity = Gravity.CENTER; setPadding(0, dp(14), 0, 0) }
        for ((color, label) in listOf(FULL to getString(R.string.record_all5), SOME to getString(R.string.record_some),
            NONE to getString(R.string.record_none))) {
            legend.addView(View(this).apply { background = Ui.rounded(this@RecordActivity, color, 4) },
                LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginStart = dp(10); marginEnd = dp(6) })
            legend.addView(Ui.text(this, label, 12f, Ui.MUTED))
        }
        col.addView(legend)
        col.addView(Ui.text(this, getString(R.string.record_hint), 12f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(10), 0, 0)
        })

        dashboard()
    }

    /** My dashboard: last 7 days, each prayer this month, on time vs late. Stays on the phone. */
    private fun dashboard() {
        col.addView(Ui.text(this, getString(R.string.dashboard).uppercase(), 12f, Ui.GREEN, true).apply { setPadding(dp(4), dp(22), 0, dp(6)) })

        // Last 7 days
        val week = Ui.card(this)
        week.addView(Ui.text(this, getString(R.string.last_7_days), 15f, Ui.TITLE, true))
        val bars = LinearLayout(this).apply { gravity = Gravity.BOTTOM; setPadding(0, dp(10), 0, 0) }
        val shortDays = DateFormatSymbols.getInstance(resources.configuration.locales[0]).shortWeekdays
        for (k in 6 downTo 0) {
            val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -k) }
            val n = Tracker.count(this, Tracker.key(day))
            val colm = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM }
            colm.addView(Ui.text(this, "$n", 11f, Ui.MUTED, true).apply { gravity = Gravity.CENTER })
            colm.addView(View(this).apply { background = Ui.rounded(this@RecordActivity, if (n == 5) FULL else if (n > 0) SOME else NONE, 6) },
                LinearLayout.LayoutParams(dp(22), dp(8 + n * 16)))
            colm.addView(Ui.text(this, shortDays[day.get(Calendar.DAY_OF_WEEK)], 11f, Ui.MUTED).apply { gravity = Gravity.CENTER })
            bars.addView(colm, LinearLayout.LayoutParams(0, dp(130), 1f))
        }
        week.addView(bars)
        col.addView(Ui.spaced(this, week, 5))

        // Each prayer this month
        val y = shown.get(Calendar.YEAR); val m = shown.get(Calendar.MONTH)
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { set(y, m, 1) }
        val last = if (y == now.get(Calendar.YEAR) && m == now.get(Calendar.MONTH)) now.get(Calendar.DAY_OF_MONTH) else cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val done = IntArray(5); val late = IntArray(5)
        for (d in 1..last) {
            cal.set(Calendar.DAY_OF_MONTH, d)
            val key = Tracker.key(cal)
            for (p in 0..4) if (Tracker.isDone(this, key, p)) { done[p]++; if (Tracker.isLate(this, key, p)) late[p]++ }
        }
        val per = Ui.card(this)
        per.addView(Ui.text(this, getString(R.string.each_prayer_month), 15f, Ui.TITLE, true))
        for (p in 0..4) {
            val pct = if (last > 0) done[p] * 100 / last else 0
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, 0) }
            r.addView(Ui.text(this, Prayers.name(this, p), 14f, Ui.TEXT, true), LinearLayout.LayoutParams(dp(80), WRAP_CONTENT))
            val track = LinearLayout(this).apply { background = Ui.rounded(this@RecordActivity, NONE, 6) }
            track.addView(View(this).apply { background = Ui.rounded(this@RecordActivity, Ui.GREEN, 6) },
                LinearLayout.LayoutParams(0, dp(12), pct.coerceAtLeast(0).toFloat()))
            track.addView(View(this), LinearLayout.LayoutParams(0, dp(12), (100 - pct).toFloat()))
            r.addView(track, LinearLayout.LayoutParams(0, dp(12), 1f))
            r.addView(Ui.text(this, "$pct%", 13f, Ui.MUTED, true).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(dp(48), WRAP_CONTENT))
            per.addView(r)
        }
        col.addView(Ui.spaced(this, per, 5))

        // On time vs late
        val tot = done.sum(); val lt = late.sum()
        val ot = Ui.card(this)
        ot.addView(Ui.text(this, getString(R.string.on_time_vs_late), 15f, Ui.TITLE, true))
        val r = LinearLayout(this).apply { setPadding(0, dp(8), 0, 0) }
        fun stat(v: Int, label: String, color: Int) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@RecordActivity, "$v", 26f, color, true))
            addView(Ui.text(this@RecordActivity, label, 12f, Ui.MUTED))
        }
        r.addView(stat(tot - lt, getString(R.string.tick_on_time), Ui.GREEN), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        r.addView(stat(lt, getString(R.string.tick_late), Ui.LATE), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        r.addView(stat(last * 5 - tot, getString(R.string.not_marked), Ui.MUTED), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        ot.addView(r)
        col.addView(Ui.spaced(this, ot, 5))
        col.addView(Ui.text(this, getString(R.string.dashboard_private), 12f, Ui.MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
    }

    /** Tick or untick the five prayers of one day. */
    private fun editDay(day: Calendar) {
        val key = Tracker.key(day)
        val ramadanDay = Hijri.isRamadan(this, day.timeInMillis)
        val slots = if (ramadanDay) (0..4).toList() + Tracker.TARAWIH else (0..4).toList()
        val names = slots.map { if (it == Tracker.TARAWIH) getString(R.string.tarawih) else Prayers.name(this, it) }.toTypedArray()
        val checked = BooleanArray(slots.size) { Tracker.isDone(this, key, slots[it]) }
        AlertDialog.Builder(this)
            .setTitle(DateFormat.getDateInstance(DateFormat.FULL).format(day.time))
            .setMultiChoiceItems(names, checked) { _, which, isChecked -> checked[which] = isChecked }
            .setPositiveButton(android.R.string.ok) { _, _ ->
                for (k in slots.indices) Tracker.set(this, key, slots[k], checked[k])
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}

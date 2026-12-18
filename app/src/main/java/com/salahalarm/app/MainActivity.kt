package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.DateFormat
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Home screen: next prayer with countdown, and the five prayers as cards. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var nextName: TextView
    private lateinit var nextTime: TextView
    private lateinit var countdown: TextView
    private lateinit var alarmLine: TextView
    private lateinit var dateLine: TextView
    private lateinit var placeLine: TextView
    private lateinit var list: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() { refresh(); handler.postDelayed(this, 30_000L) }
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.statusBarColor = Ui.GREEN_DARK
        setContentView(buildUi())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() { super.onResume(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        // Top bar: app name + settings button
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, "Salah Alarm", 22f, Ui.GREEN_DARK, true),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_preferences)
            background = Ui.rounded(this@MainActivity, Ui.CARD, 24)
            contentDescription = getString(R.string.settings)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(bar)

        dateLine = Ui.text(this, "", 14f, Ui.MUTED)
        root.addView(dateLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(2) })

        // Hero card: next prayer
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(this@MainActivity)
            setPadding(dp(22), dp(20), dp(22), dp(20))
        }
        hero.addView(Ui.text(this, getString(R.string.next_prayer), 12f, Ui.GOLD, true))
        nextName = Ui.text(this, "", 34f, android.graphics.Color.WHITE, true)
        hero.addView(nextName)
        nextTime = Ui.text(this, "", 20f, android.graphics.Color.WHITE)
        hero.addView(nextTime)
        countdown = Ui.text(this, "", 16f, Ui.GOLD, true)
        hero.addView(countdown, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        alarmLine = Ui.text(this, "", 13f, android.graphics.Color.parseColor("#CFE3DA"))
        hero.addView(alarmLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) })
        root.addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })

        root.addView(Ui.text(this, getString(R.string.today), 16f, Ui.TEXT, true),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(18); bottomMargin = dp(6) })

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)

        placeLine = Ui.text(this, "", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(placeLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        root.addView(Ui.text(this, getString(R.string.tap_prayer_hint), 12f, Ui.MUTED).apply { gravity = Gravity.CENTER })

        return ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            addView(root, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun refresh() {
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        val now = System.currentTimeMillis()
        val times = PrayerCalc.times(this, Date(now))

        val greg = DateFormat.getDateInstance(DateFormat.FULL).format(Date(now))
        val hijri = runCatching {
            HijrahDate.now().format(DateTimeFormatter.ofPattern("d MMMM y G", resources.configuration.locales[0]))
        }.getOrDefault("")
        dateLine.text = if (hijri.isEmpty()) greg else "$greg  ·  $hijri"

        // Next prayer (regardless of alarm settings)
        var nextIdx = times.indexOfFirst { it.time > now }
        val nextAt: Long
        if (nextIdx == -1) {
            nextIdx = 0
            val tomorrow = Date(now + 24 * 3600_000L)
            nextAt = PrayerCalc.times(this, tomorrow)[0].time
        } else nextAt = times[nextIdx].time
        nextName.text = Prayers.name(this, nextIdx)
        nextTime.text = fmt.format(Date(nextAt))
        val mins = ((nextAt - now) / 60_000L).toInt()
        countdown.text = if (mins >= 60) getString(R.string.in_h_min, mins / 60, mins % 60)
            else getString(R.string.in_min, mins)

        val alarm = Scheduler.scheduleNext(this)
        alarmLine.text = if (alarm == null) getString(R.string.no_reminders) else
            getString(R.string.reminder_at, Prayers.name(this, alarm.prayer), fmt.format(Date(alarm.ringAt)))

        // Prayer cards
        list.removeAllViews()
        for (i in 0..4) list.addView(prayerCard(i, fmt.format(times[i]), i == nextIdx && nextAt == times[i].time))

        placeLine.text = "${placeLabel(this, prefs.place)}  ·  ${methodLabel(prefs.method)}"
    }

    private fun prayerCard(i: Int, time: String, isNext: Boolean): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = if (isNext) Ui.rounded(this@MainActivity, Ui.NEXT_BG, 16, Ui.GREEN)
            else Ui.rounded(this@MainActivity, Ui.CARD, 16)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            elevation = dp(1).toFloat()
            setOnClickListener { editPrayer(i) }
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(Ui.text(this, Prayers.name(this, i), 18f, Ui.TEXT, true))
        val mode = prefs.sound(i)
        val sub = if (mode == SoundMode.OFF) getString(R.string.reminder_off) else
            "${getString(mode.shortRes)}  ·  ${beforeLabel(this, prefs.before(i))}"
        left.addView(Ui.text(this, sub, 13f, if (mode == SoundMode.OFF) Ui.MUTED else Ui.GREEN))
        card.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        card.addView(Ui.text(this, time, 20f, if (isNext) Ui.GREEN_DARK else Ui.TEXT, true))

        return LinearLayout(this).apply {
            setPadding(0, dp(4), 0, dp(4))
            addView(card, MATCH_PARENT, WRAP_CONTENT)
        }
    }

    private fun editPrayer(i: Int) {
        val modes = SoundMode.values()
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_sound_title, Prayers.name(this, i)))
            .setSingleChoiceItems(modes.map { getString(it.labelRes) }.toTypedArray(), modes.indexOf(prefs.sound(i))) { d, which ->
                prefs.setSound(i, modes[which])
                d.dismiss()
                if (modes[which] == SoundMode.CUSTOM && prefs.customUri == null) {
                    AlertDialog.Builder(this)
                        .setMessage(R.string.choose_file_first_msg)
                        .setPositiveButton(R.string.open_settings) { _, _ ->
                            startActivity(Intent(this, SettingsActivity::class.java))
                        }
                        .setNegativeButton(R.string.later, null).show()
                } else if (modes[which] != SoundMode.OFF) editBefore(i)
                refresh()
            }
            .show()
    }

    private fun editBefore(i: Int) {
        val opts = Prayers.BEFORE_OPTIONS
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.dlg_before_title, Prayers.name(this, i)))
            .setSingleChoiceItems(opts.map { beforeLabel(this, it) }.toTypedArray(),
                opts.indexOf(prefs.before(i)).coerceAtLeast(0)) { d, which ->
                prefs.setBefore(i, opts[which]); d.dismiss(); refresh()
            }
            .show()
    }

    companion object {
        fun beforeLabel(c: Context, m: Int): String =
            if (m == 0) c.getString(R.string.at_prayer_time) else c.getString(R.string.min_before, m)
        fun placeLabel(c: Context, p: String): String =
            if (p == "My location") c.getString(R.string.my_location) else c.getString(R.string.salalah_default)
        fun methodLabel(name: String) = name.replace('_', ' ').lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase() }
    }
}

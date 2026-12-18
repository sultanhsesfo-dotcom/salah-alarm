package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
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
            contentDescription = "Settings"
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
        hero.addView(Ui.text(this, "NEXT PRAYER", 12f, Ui.GOLD, true))
        nextName = Ui.text(this, "", 34f, android.graphics.Color.WHITE, true)
        hero.addView(nextName)
        nextTime = Ui.text(this, "", 20f, android.graphics.Color.WHITE)
        hero.addView(nextTime)
        countdown = Ui.text(this, "", 16f, Ui.GOLD, true)
        hero.addView(countdown, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        alarmLine = Ui.text(this, "", 13f, android.graphics.Color.parseColor("#CFE3DA"))
        hero.addView(alarmLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) })
        root.addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(14) })

        root.addView(Ui.text(this, "Today", 16f, Ui.TEXT, true),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(18); bottomMargin = dp(6) })

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list)

        placeLine = Ui.text(this, "", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(placeLine, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) })
        root.addView(Ui.text(this, "Tap a prayer to change its sound", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER })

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
            HijrahDate.now().format(DateTimeFormatter.ofPattern("d MMMM y", Locale.ENGLISH)) + " AH"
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
        nextName.text = Prayers.NAMES[nextIdx]
        nextTime.text = fmt.format(Date(nextAt))
        val mins = ((nextAt - now) / 60_000L).toInt()
        countdown.text = if (mins >= 60) "in ${mins / 60} h ${mins % 60} min" else "in $mins min"

        val alarm = Scheduler.scheduleNext(this)
        alarmLine.text = if (alarm == null) "No reminders on" else
            "Reminder: ${Prayers.NAMES[alarm.prayer]} at ${fmt.format(Date(alarm.ringAt))}"

        // Prayer cards
        list.removeAllViews()
        for (i in 0..4) list.addView(prayerCard(i, fmt.format(times[i]), i == nextIdx && nextAt == times[i].time))

        placeLine.text = "${prefs.place}  ·  ${methodLabel(prefs.method)}"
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
        left.addView(Ui.text(this, Prayers.NAMES[i], 18f, Ui.TEXT, true))
        val mode = prefs.sound(i)
        val sub = if (mode == SoundMode.OFF) "Reminder off" else
            "${shortLabel(mode)}  ·  ${beforeLabel(prefs.before(i))}"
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
            .setTitle("${Prayers.NAMES[i]} reminder sound")
            .setSingleChoiceItems(modes.map { it.label }.toTypedArray(), modes.indexOf(prefs.sound(i))) { d, which ->
                prefs.setSound(i, modes[which])
                d.dismiss()
                if (modes[which] == SoundMode.CUSTOM && prefs.customUri == null) {
                    AlertDialog.Builder(this)
                        .setMessage("Choose your sound file in Settings first. Until then the soft tone plays.")
                        .setPositiveButton("Open Settings") { _, _ ->
                            startActivity(Intent(this, SettingsActivity::class.java))
                        }
                        .setNegativeButton("Later", null).show()
                } else if (modes[which] != SoundMode.OFF) editBefore(i)
                refresh()
            }
            .show()
    }

    private fun editBefore(i: Int) {
        val opts = Prayers.BEFORE_OPTIONS
        AlertDialog.Builder(this)
            .setTitle("When should ${Prayers.NAMES[i]} remind you?")
            .setSingleChoiceItems(opts.map { beforeLabel(it) }.toTypedArray(),
                opts.indexOf(prefs.before(i)).coerceAtLeast(0)) { d, which ->
                prefs.setBefore(i, opts[which]); d.dismiss(); refresh()
            }
            .show()
    }

    companion object {
        fun beforeLabel(m: Int) = if (m == 0) "At prayer time" else "$m min before"
        fun shortLabel(m: SoundMode) = when (m) {
            SoundMode.SOFT -> "Soft tone"
            SoundMode.CUSTOM -> "My sound"
            SoundMode.SILENT -> "Notification only"
            SoundMode.OFF -> "Off"
        }
        fun methodLabel(name: String) = name.replace('_', ' ').lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase() }
    }
}

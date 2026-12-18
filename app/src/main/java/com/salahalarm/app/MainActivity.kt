package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.text.DateFormat
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

/** Home: next prayer with live countdown, reminder switch, permissions, Today/Tomorrow list. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var nextName: TextView
    private lateinit var nextTime: TextView
    private lateinit var countdown: TextView
    private lateinit var alarmLine: TextView
    private lateinit var dateLine: TextView
    private lateinit var placeLine: TextView
    private lateinit var masterSwitch: Switch
    private lateinit var masterSub: TextView
    private lateinit var chips: LinearLayout
    private lateinit var allSoundValue: TextView
    private lateinit var tabToday: TextView
    private lateinit var tabTomorrow: TextView
    private lateinit var list: LinearLayout
    private var dayOffset = 0
    private var nextAt = 0L
    private var lastFullRefresh = 0L

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (now >= nextAt || now - lastFullRefresh > 60_000L) refresh() else updateCountdown(now)
            handler.postDelayed(this, 1000L)
        }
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

    override fun onResume() { super.onResume(); refresh(); handler.post(tick) }
    override fun onPause() { super.onPause(); handler.removeCallbacks(tick) }

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }

    // ---------------- Layout ----------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, getString(R.string.app_name), 22f, Ui.GREEN_DARK, true),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_preferences)
            background = Ui.rounded(this@MainActivity, Ui.CARD, 24)
            contentDescription = getString(R.string.settings)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(bar)

        dateLine = Ui.text(this, "", 14f, Ui.MUTED)
        root.addView(dateLine, lp(2))

        // Hero: next prayer + live countdown
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.gradient(this@MainActivity)
            setPadding(dp(22), dp(20), dp(22), dp(20))
        }
        hero.addView(Ui.text(this, getString(R.string.next_prayer), 12f, Ui.GOLD, true))
        nextName = Ui.text(this, "", 34f, Color.WHITE, true); hero.addView(nextName)
        nextTime = Ui.text(this, "", 20f, Color.WHITE); hero.addView(nextTime)
        countdown = Ui.text(this, "", 22f, Ui.GOLD, true); hero.addView(countdown, lp(8))
        alarmLine = Ui.text(this, "", 13f, Color.parseColor("#CFE3DA")); hero.addView(alarmLine, lp(4))
        root.addView(hero, lp(14))

        // Status card: master switch + permissions
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@MainActivity, Ui.CARD, 16)
            setPadding(dp(18), dp(12), dp(14), dp(14))
        }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(Ui.text(this, getString(R.string.channel_name), 16f, Ui.TEXT, true))
        masterSub = Ui.text(this, "", 13f, Ui.MUTED); texts.addView(masterSub)
        row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        masterSwitch = Switch(this).apply {
            isChecked = prefs.enabled
            setOnCheckedChangeListener { _, on -> prefs.enabled = on; refresh() }
        }
        row.addView(masterSwitch)
        status.addView(row)

        // One sound for all prayers (like the reference app)
        val allRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            setOnClickListener { chooseSoundForAll() }
        }
        allRow.addView(Ui.text(this, "🔊 " + getString(R.string.sound_for_all), 14f, Ui.TEXT),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        allSoundValue = Ui.text(this, "", 14f, Ui.GREEN, true)
        allRow.addView(allSoundValue)
        allRow.addView(Ui.text(this, "  ▾", 14f, Ui.GREEN))
        status.addView(allRow)

        chips = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        status.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chips)
        }, lp(10))
        root.addView(status, lp(12))

        // Today / Tomorrow tabs
        val tabs = LinearLayout(this).apply {
            background = Ui.rounded(this@MainActivity, Ui.CARD, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        tabToday = tab(getString(R.string.today)) { dayOffset = 0; refresh() }
        tabTomorrow = tab(getString(R.string.tomorrow)) { dayOffset = 1; refresh() }
        tabs.addView(tabToday, LinearLayout.LayoutParams(0, dp(42), 1f))
        tabs.addView(tabTomorrow, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(tabs, lp(14))

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(list, lp(6))

        placeLine = Ui.text(this, "", 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }
        root.addView(placeLine, lp(12))
        root.addView(Ui.text(this, getString(R.string.tap_prayer_hint), 12f, Ui.MUTED).apply { gravity = Gravity.CENTER })

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun tab(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 15f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun chip(label: String, ok: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = (if (ok) "✓ " else "! ") + label
        textSize = 13f
        setTextColor(if (ok) Ui.GREEN else Color.parseColor("#9A6200"))
        background = Ui.rounded(this@MainActivity, if (ok) Ui.NEXT_BG else Color.parseColor("#FFF1D6"), 20)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { onClick() }
    }

    // ---------------- Data ----------------

    private fun refresh() {
        lastFullRefresh = System.currentTimeMillis()
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        val now = System.currentTimeMillis()
        val today = PrayerCalc.times(this, Date(now))

        val greg = DateFormat.getDateInstance(DateFormat.FULL).format(Date(now))
        val hijri = runCatching {
            HijrahDate.now().format(DateTimeFormatter.ofPattern("d MMMM y G", resources.configuration.locales[0]))
        }.getOrDefault("")
        dateLine.text = if (hijri.isEmpty()) greg else "$greg  ·  $hijri"

        // Next prayer (always shown, even if its reminder is off)
        var nextIdx = today.indexOfFirst { it.time > now }
        if (nextIdx == -1) {
            nextIdx = 0
            nextAt = PrayerCalc.times(this, Date(now + 24 * 3600_000L))[0].time
        } else nextAt = today[nextIdx].time
        nextName.text = Prayers.name(this, nextIdx)
        nextTime.text = fmt.format(Date(nextAt))
        updateCountdown(now)

        val alarm = Scheduler.scheduleNext(this)
        alarmLine.text = if (alarm == null) getString(R.string.no_reminders) else
            getString(R.string.reminder_at, Prayers.name(this, alarm.prayer), fmt.format(Date(alarm.ringAt)))

        // Status card
        masterSub.text = getString(if (prefs.enabled) R.string.reminders_on else R.string.reminders_all_off)
        if (masterSwitch.isChecked != prefs.enabled) masterSwitch.isChecked = prefs.enabled
        val modesNow = (0..4).map { prefs.sound(it) }.distinct()
        allSoundValue.text = if (modesNow.size == 1) getString(modesNow[0].shortRes) else "—"
        chips.removeAllViews()
        chips.addView(Ui.text(this, getString(R.string.permissions), 13f, Ui.MUTED))
        val gap = { LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(8) } }
        chips.addView(chip(getString(R.string.perm_battery), batteryOk()) { openBattery() }, gap())
        chips.addView(chip(getString(R.string.perm_alarm), alarmOk()) { openAlarm() }, gap())
        chips.addView(chip(getString(R.string.perm_notif), notifOk()) { openNotif() }, gap())

        // Tabs
        styleTab(tabToday, dayOffset == 0)
        styleTab(tabTomorrow, dayOffset == 1)

        // Prayer list for the chosen day
        val day = Date(now + dayOffset * 24 * 3600_000L)
        val times = if (dayOffset == 0) today else PrayerCalc.times(this, day)
        val sunrise = PrayerCalc.sunrise(this, day)
        list.removeAllViews()
        for (i in 0..4) {
            list.addView(prayerCard(i, fmt.format(times[i]), dayOffset == 0 && times[i].time == nextAt))
            if (i == 0) list.addView(sunCard("☀ " + getString(R.string.sunrise), fmt.format(sunrise)))
            if (i == 2) list.addView(sunCard("🌇 " + getString(R.string.sunset),
                fmt.format(PrayerCalc.sunset(this, day))))
        }

        placeLine.text = "${placeLabel(this, prefs.place)}  ·  ${methodLabel(prefs.method)}"
    }

    private fun updateCountdown(now: Long) {
        val s = ((nextAt - now) / 1000L).coerceAtLeast(0)
        countdown.text = getString(R.string.in_hms,
            String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60))
    }

    private fun styleTab(t: TextView, active: Boolean) {
        t.setTextColor(if (active) Color.WHITE else Ui.TEXT)
        t.background = if (active) Ui.rounded(this, Ui.GREEN, 12) else null
        t.setTypeface(null, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
    }

    private fun prayerCard(i: Int, time: String, isNext: Boolean): View {
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = if (isNext) Ui.rounded(this@MainActivity, Ui.NEXT_BG, 16, Ui.GREEN)
            else Ui.rounded(this@MainActivity, Ui.CARD, 16)
            setPadding(dp(18), dp(12), dp(8), dp(12))
            setOnClickListener { editPrayer(i) }
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(Ui.text(this, Prayers.name(this, i), 18f, Ui.TEXT, true))
        val mode = prefs.sound(i)
        val sub = if (mode == SoundMode.OFF) getString(R.string.reminder_off) else
            "${getString(mode.shortRes)}  ·  ${beforeLabel(this, prefs.before(i))}"
        left.addView(Ui.text(this, sub, 13f, if (mode == SoundMode.OFF || !prefs.enabled) Ui.MUTED else Ui.GREEN))
        card.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        card.addView(Ui.text(this, time, 20f, if (isNext) Ui.GREEN_DARK else Ui.TEXT, true))

        // Bell: quick on/off for this prayer
        val on = mode != SoundMode.OFF
        card.addView(TextView(this).apply {
            text = if (on) "🔔" else "🔕"
            textSize = 22f
            alpha = if (on && prefs.enabled) 1f else 0.45f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(4), dp(10), dp(4))
            setOnClickListener {
                if (on) { prefs.setLastSound(i, mode); prefs.setSound(i, SoundMode.OFF) }
                else prefs.setSound(i, prefs.lastSound(i))
                refresh()
            }
        })
        return LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)); addView(card, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun sunCard(title: String, time: String): View {
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@MainActivity, Color.parseColor("#FBF3E4"), 16)
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        left.addView(Ui.text(this, title, 15f, Color.parseColor("#8A5A00"), true))
        if (title.contains(getString(R.string.sunrise)))
            left.addView(Ui.text(this, getString(R.string.sunrise_note), 12f, Ui.MUTED))
        card.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        card.addView(Ui.text(this, time, 16f, Color.parseColor("#8A5A00"), true))
        return LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)); addView(card, MATCH_PARENT, WRAP_CONTENT) }
    }

    // ---------------- Permissions ----------------

    private fun batteryOk() = (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
    private fun alarmOk() = Build.VERSION.SDK_INT < 31 ||
        (getSystemService(ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
    private fun notifOk() = Build.VERSION.SDK_INT < 33 ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openBattery() {
        AlertDialog.Builder(this)
            .setTitle(R.string.perm_battery)
            .setMessage(R.string.battery_hint)
            .setPositiveButton(R.string.open_settings) { _, _ ->
                runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                    .onFailure { openAppSettings() }
            }
            .setNegativeButton(R.string.later, null).show()
    }

    private fun openAlarm() {
        if (Build.VERSION.SDK_INT >= 31) runCatching {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }.onFailure { openAppSettings() }
    }

    private fun openNotif() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        }.onFailure { openAppSettings() }
    }

    private fun openAppSettings() {
        runCatching {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    // ---------------- Editing ----------------

    private fun editPrayer(i: Int) {
        val modes = prefs.availableModes()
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

    private fun chooseSoundForAll() {
        val modes = prefs.availableModes().filter { it != SoundMode.OFF }
        val now = (0..4).map { prefs.sound(it) }.distinct().singleOrNull()
        AlertDialog.Builder(this)
            .setTitle(R.string.sound_for_all)
            .setSingleChoiceItems(modes.map { getString(it.labelRes) }.toTypedArray(), modes.indexOf(now)) { d, which ->
                for (p in 0..4) prefs.setSound(p, modes[which])
                d.dismiss()
                if (modes[which] == SoundMode.CUSTOM && prefs.customUri == null)
                    startActivity(Intent(this, SettingsActivity::class.java))
                refresh()
            }.show()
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

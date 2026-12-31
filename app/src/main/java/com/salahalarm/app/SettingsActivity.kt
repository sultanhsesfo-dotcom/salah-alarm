package com.salahalarm.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Settings: language, location, calculation, sounds, Sheikh reminder, vibration, reliability, credits. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var col: LinearLayout

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        setContentView(ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col, MATCH_PARENT, WRAP_CONTENT) })
        render()
    }

    override fun onResume() { super.onResume(); render() }
    override fun onPause() { super.onPause(); Preview.stop() }

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun section(title: String) = Ui.text(this, title.uppercase(Locale.getDefault()), 12f, Ui.GREEN, true).apply {
        setPadding(dp(4), dp(18), 0, dp(6))
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = Ui.rounded(this@SettingsActivity, Ui.CARD, 14)
        setPadding(dp(18), dp(14), dp(18), dp(14))
    }

    private fun wrap(v: View) = LinearLayout(this).apply { setPadding(0, dp(3), 0, dp(3)); addView(v, MATCH_PARENT, WRAP_CONTENT) }

    /** A tappable row with a title and a value. */
    private fun row(title: String, value: String, onClick: () -> Unit): View = wrap(card().apply {
        setOnClickListener { onClick() }
        addView(Ui.text(this@SettingsActivity, title, 16f, Ui.TEXT, true))
        addView(Ui.text(this@SettingsActivity, value, 14f, Ui.MUTED))
    })

    private fun switchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit): View {
        val box = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@SettingsActivity, Ui.CARD, 14)
            setPadding(dp(18), dp(12), dp(12), dp(12))
        }
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(Ui.text(this, title, 16f, Ui.TEXT, true))
        t.addView(Ui.text(this, sub, 13f, Ui.MUTED))
        box.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        box.addView(Switch(this).apply { isChecked = on; setOnCheckedChangeListener { _, v -> onChange(v) } })
        return wrap(box)
    }

    private fun smallButton(text: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(if (primary) android.graphics.Color.WHITE else Ui.TITLE)
        background = Ui.rounded(this@SettingsActivity, if (primary) Ui.GREEN else Ui.NEXT_BG, 20)
        setOnClickListener { onClick() }
    }

    private fun hint(s: String) = Ui.text(this, s, 12f, Ui.MUTED).apply { setPadding(dp(4), dp(2), dp(4), dp(6)) }

    // ---------------- Screen ----------------

    private fun render() {
        col.removeAllViews()
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, "‹", 30f, Ui.TITLE, true).apply {
            setPadding(dp(4), 0, dp(16), dp(4)); setOnClickListener { finish() }
        })
        bar.addView(Ui.text(this, getString(R.string.settings), 22f, Ui.TITLE, true))
        col.addView(bar)

        // General
        col.addView(section(getString(R.string.sec_general)))
        col.addView(row(getString(R.string.language), Lang.NATIVE[Lang.TAGS.indexOf(Lang.current(this)).coerceAtLeast(0)]) { chooseLanguage() })
        col.addView(row(getString(R.string.theme), getString(themeLabel(Ui.themeMode(this)))) { chooseTheme() })

        // Prayer times
        col.addView(section(getString(R.string.sec_prayer_times)))
        col.addView(row(getString(R.string.calc_method), MainActivity.methodLabel(prefs.method)) { chooseMethod() })
        col.addView(row(getString(R.string.asr_time),
            getString(if (prefs.hanafi) R.string.asr_hanafi else R.string.asr_standard)) { chooseAsr() })
        col.addView(hint(getString(R.string.method_hint)))

        // Sounds
        col.addView(section(getString(R.string.sec_sounds)))
        col.addView(row(getString(R.string.remind_me), MainActivity.beforeLabel(this, prefs.before())) { chooseRemindMe() })
        col.addView(row(getString(R.string.adhan_voice),
            getString(if (prefs.voice == "NASSER") R.string.voice_nasser else R.string.voice_mishary)) { chooseVoice() })
        if (prefs.voice == "NASSER") col.addView(hint(getString(R.string.nasser_fajr_note)))
        if (Sounds.hasSheikh(this)) col.addView(switchRow(getString(R.string.show_sheikh), getString(R.string.show_sheikh_sub), prefs.showSheikh) {
            prefs.showSheikh = it
            Scheduler.scheduleNext(this)
            render()
        })
        col.addView(switchRow(getString(R.string.vibrate), getString(R.string.vibrate_sub), prefs.vibrate) { prefs.vibrate = it })
        col.addView(hint(getString(R.string.own_sound_hint)))

        // Reliability (optional, asked only here)
        // Phone at prayer time (device control)
        val x = ExtraPrefs(this)
        col.addView(section(getString(R.string.sec_phone)))
        col.addView(row(getString(R.string.phone_mode), getString(when (x.phoneMode) {
            "VIBRATE" -> R.string.phone_mode_vibrate; "DND" -> R.string.phone_mode_dnd; else -> R.string.phone_mode_off
        })) { choosePhoneMode() })
        if (x.phoneMode != "OFF") {
            col.addView(row(getString(R.string.phone_duration), getString(R.string.minutes_n, x.phoneMinutes)) { choosePhoneMinutes() })
            if (x.phoneMode == "DND" && !Extras.hasDndAccess(this)) col.addView(hint(getString(R.string.dnd_access_needed)))
        }
        col.addView(hint(getString(R.string.phone_hint)))

        // Ramadan, Friday and reminders
        col.addView(section(getString(R.string.sec_ramadan)))
        col.addView(switchRow(getString(R.string.ramadan_mode), getString(R.string.ramadan_mode_sub), x.ramadanMode) {
            x.ramadanMode = it; Scheduler.scheduleNext(this) })
        col.addView(row(getString(R.string.suhoor_alarm),
            if (x.suhoorBefore > 0) getString(R.string.min_before_fajr, x.suhoorBefore) else getString(R.string.sound_off)) {
            chooseMinutes(getString(R.string.suhoor_alarm), listOf(0, 15, 30, 45, 60, 90), x.suhoorBefore) { x.suhoorBefore = it } })
        col.addView(row(getString(R.string.jumuah_reminder),
            if (x.jumuahBefore > 0) getString(R.string.min_before_jumuah, x.jumuahBefore) else getString(R.string.sound_off)) {
            chooseMinutes(getString(R.string.jumuah_reminder), listOf(0, 30, 60, 90, 120), x.jumuahBefore) { x.jumuahBefore = it } })
        col.addView(switchRow(getString(R.string.adhkar_reminder), getString(R.string.adhkar_reminder_sub), x.adhkar) {
            x.adhkar = it; Scheduler.scheduleNext(this) })
        col.addView(switchRow(getString(R.string.hijri_events), getString(R.string.hijri_events_sub), x.hijriEvents) {
            x.hijriEvents = it; Scheduler.scheduleNext(this) })
        val hijriToday = runCatching {
            Hijri.date(this, java.time.LocalDate.now()).format(java.time.format.DateTimeFormatter.ofPattern("d MMMM y G",
                resources.configuration.locales[0]))
        }.getOrDefault("")
        col.addView(row(getString(R.string.hijri_adjust), "$hijriToday  (${if (x.hijriAdjust > 0) "+" else ""}${x.hijriAdjust})") {
            chooseHijriAdjust() })
        col.addView(hint(getString(R.string.hijri_adjust_hint)))

        col.addView(section(getString(R.string.sec_reliability)))
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val batteryOk = pm.isIgnoringBatteryOptimizations(packageName)
        col.addView(row(getString(R.string.perm_battery),
            getString(if (batteryOk) R.string.battery_ok else R.string.battery_hint)) { openBattery() })

        // Credits
        col.addView(section(getString(R.string.sec_credits)))
        val credits = card()
        credits.addView(Ui.text(this, getString(R.string.credit_adhan), 14f, Ui.TEXT).apply { setPadding(0, 0, 0, dp(10)) })
        if (prefs.showSheikh && Sounds.hasSheikh(this)) {
            credits.addView(Ui.text(this, getString(R.string.credit_reminder), 14f, Ui.TEXT, true))
            credits.addView(Ui.text(this, "instagram.com/asaam.pro", 14f, Ui.GREEN).apply {
                setPadding(0, dp(2), 0, dp(10))
                setOnClickListener { openUrl("https://www.instagram.com/asaam.pro") }
            })
        }
        credits.addView(Ui.text(this, getString(R.string.created_by), 12f, Ui.MUTED))
        credits.addView(Ui.text(this, "sultan.elg@gmail.com", 14f, Ui.GREEN).apply {
            setOnClickListener { openUrl("mailto:sultan.elg@gmail.com") }
        })
        col.addView(wrap(credits))
    }

    // ---------------- Pickers ----------------

    private fun chooseLanguage() {
        AlertDialog.Builder(this)
            .setTitle(R.string.language)
            .setSingleChoiceItems(Lang.NATIVE.toTypedArray(), Lang.TAGS.indexOf(Lang.current(this)).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                Lang.set(this, Lang.TAGS[which])
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
                startActivity(Intent(this, SettingsActivity::class.java))
                finish()
            }.show()
    }

    private fun themeLabel(m: String) = when (m) { "LIGHT" -> R.string.theme_light; "DARK" -> R.string.theme_dark; else -> R.string.theme_system }

    private fun chooseTheme() {
        val ids = listOf("SYSTEM", "LIGHT", "DARK")
        AlertDialog.Builder(this)
            .setTitle(R.string.theme)
            .setSingleChoiceItems(ids.map { getString(themeLabel(it)) }.toTypedArray(), ids.indexOf(Ui.themeMode(this)).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                getSharedPreferences("salah", Context.MODE_PRIVATE).edit().putString("theme", ids[which]).commit()
                PrayerWidget.updateAll(this)
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
                startActivity(Intent(this, SettingsActivity::class.java))
                finish()
            }.show()
    }

    /** "At prayer time" (default) or "Before prayer time" with a typed number of minutes, up to 20. */
    private fun chooseRemindMe() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(8), dp(22), 0) }
        val group = android.widget.RadioGroup(this)
        val atTime = android.widget.RadioButton(this).apply { id = View.generateViewId(); text = getString(R.string.at_prayer_time) }
        val before = android.widget.RadioButton(this).apply { id = View.generateViewId(); text = getString(R.string.before_prayer_time) }
        group.addView(atTime); group.addView(before)
        box.addView(group)
        val num = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = getString(R.string.minutes_hint, Prayers.MAX_BEFORE)
            filters = arrayOf<android.text.InputFilter>(android.text.InputFilter.LengthFilter(2))
            if (prefs.before() > 0) setText(prefs.before().toString())
        }
        box.addView(num, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        box.addView(hint(getString(R.string.remind_me_hint, Prayers.MAX_BEFORE)))
        group.check(if (prefs.before() > 0) before.id else atTime.id)
        num.isEnabled = prefs.before() > 0
        group.setOnCheckedChangeListener { _, id -> num.isEnabled = id == before.id; if (num.isEnabled) num.requestFocus() }
        val dlg = AlertDialog.Builder(this)
            .setTitle(R.string.remind_me)
            .setView(box)
            .setPositiveButton(android.R.string.ok, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (group.checkedRadioButtonId == atTime.id) prefs.setBefore(0)
                else {
                    val n = num.text.toString().toIntOrNull()
                    if (n == null || n < 1 || n > Prayers.MAX_BEFORE) {
                        num.error = getString(R.string.minutes_hint, Prayers.MAX_BEFORE); return@setOnClickListener
                    }
                    prefs.setBefore(n)
                }
                Scheduler.scheduleNext(this); dlg.dismiss(); render()
            }
        }
        dlg.show()
    }

    private fun chooseMethod() {
        val methods = Prayers.METHODS
        AlertDialog.Builder(this)
            .setTitle(R.string.calc_method)
            .setSingleChoiceItems(methods.map { MainActivity.methodLabel(it.name) }.toTypedArray(),
                methods.indexOfFirst { it.name == prefs.method }.coerceAtLeast(0)) { d, which ->
                prefs.method = methods[which].name; d.dismiss(); Scheduler.scheduleNext(this); render()
            }.show()
    }

    private fun chooseAsr() {
        AlertDialog.Builder(this)
            .setTitle(R.string.asr_time)
            .setSingleChoiceItems(arrayOf(getString(R.string.asr_standard), getString(R.string.asr_hanafi)),
                if (prefs.hanafi) 1 else 0) { d, which ->
                prefs.hanafi = which == 1; d.dismiss(); Scheduler.scheduleNext(this); render()
            }.show()
    }

    private fun choosePhoneMode() {
        val x = ExtraPrefs(this)
        val ids = listOf("OFF", "VIBRATE", "DND")
        val labels = listOf(getString(R.string.phone_mode_off), getString(R.string.phone_mode_vibrate), getString(R.string.phone_mode_dnd))
        AlertDialog.Builder(this)
            .setTitle(R.string.phone_mode)
            .setSingleChoiceItems(labels.toTypedArray(), ids.indexOf(x.phoneMode).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                x.phoneMode = ids[which]
                if (ids[which] == "OFF") Extras.phoneOff(this)
                if (ids[which] == "DND" && !Extras.hasDndAccess(this)) {
                    // Device control: Android needs the person to allow Do Not Disturb access once
                    AlertDialog.Builder(this)
                        .setMessage(R.string.dnd_access_explain)
                        .setPositiveButton(R.string.open_settings) { _, _ ->
                            runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                        }
                        .setNegativeButton(android.R.string.cancel, null).show()
                }
                Scheduler.scheduleNext(this); render()
            }.show()
    }

    private fun choosePhoneMinutes() {
        val x = ExtraPrefs(this)
        chooseMinutes(getString(R.string.phone_duration), listOf(10, 15, 20, 30, 45, 60), x.phoneMinutes) { x.phoneMinutes = it }
    }

    private fun chooseMinutes(title: String, opts: List<Int>, current: Int, save: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(opts.map { if (it == 0) getString(R.string.sound_off) else getString(R.string.minutes_n, it) }
                .toTypedArray(), opts.indexOf(current).coerceAtLeast(0)) { d, which ->
                save(opts[which]); d.dismiss(); Scheduler.scheduleNext(this); render()
            }.show()
    }

    private fun chooseHijriAdjust() {
        val x = ExtraPrefs(this)
        val opts = listOf(-1, 0, 1)
        AlertDialog.Builder(this)
            .setTitle(R.string.hijri_adjust)
            .setSingleChoiceItems(arrayOf("-1", "0", "+1"), opts.indexOf(x.hijriAdjust).coerceAtLeast(0)) { d, which ->
                x.hijriAdjust = opts[which]; d.dismiss(); Scheduler.scheduleNext(this); render()
            }.show()
    }

    private fun chooseVoice() {
        val ids = listOf("MISHARY", "NASSER")
        Preview.choose(this, getString(R.string.adhan_voice),
            listOf(getString(R.string.voice_mishary), getString(R.string.voice_nasser)),
            ids.indexOf(prefs.voice).coerceAtLeast(0),
            preview = { Sounds.uri(this, SoundMode.TAKBIR, 1, ids[it]) }
        ) { which -> prefs.voice = ids[which]; render() }
    }

    private fun openBattery() {
        runCatching { startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            .onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }
            }
    }

    private fun openUrl(u: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
    }
}

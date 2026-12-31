package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Home: location, next prayer with live countdown, reminder switch, Today/Tomorrow list. */
class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var places: Places
    private lateinit var dateLine: TextView
    private lateinit var locCard: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var nextName: TextView
    private lateinit var nextTime: TextView
    private lateinit var countdown: TextView
    private lateinit var alarmLine: TextView
    private lateinit var masterSwitch: Switch
    private lateinit var masterSub: TextView
    private lateinit var allSoundValue: TextView
    private lateinit var tabToday: TextView
    private lateinit var tabTomorrow: TextView
    private lateinit var list: LinearLayout
    private lateinit var ramadanCard: LinearLayout
    private var dayOffset = 0
    private var nextAt = 0L
    private var lastFullRefresh = 0L
    private var pendingCustom: List<Int> = emptyList()

    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            if (prefs.hasLocation) {
                if (now >= nextAt || now - lastFullRefresh > 60_000L) refresh() else updateCountdown(now)
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        places = Places(this) { onLocationSaved() }
        window.statusBarColor = Ui.GREEN_DARK
        Lang.ensureSet(this)
        setContentView(buildUi())
        if (!prefs.languageChosen) askLanguage()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        handler.post(tick)
        places.refreshSilently()   // follow the phone's location (e.g. when travelling)
    }

    override fun onPause() { super.onPause(); handler.removeCallbacks(tick); Preview.stop() }

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun lp(top: Int = 0) = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(top) }

    // ---------------- First run ----------------

    private fun askLanguage() {
        AlertDialog.Builder(this)
            .setTitle("Choose language / மொழியைத் தேர்வு செய்யவும்")
            .setItems(Lang.NATIVE.toTypedArray()) { _, which ->
                Lang.set(this, Lang.TAGS[which])
                recreate()
            }
            .setCancelable(false)
            .show()
    }

    // ---------------- Layout ----------------

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }

        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, getString(R.string.app_name), 20f, Ui.GREEN_DARK, true).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(TextView(this).apply {
            text = "📿"
            textSize = 18f
            gravity = Gravity.CENTER
            background = Ui.rounded(this@MainActivity, Ui.CARD, 22)
            contentDescription = getString(R.string.tasbih)
            setOnClickListener { startActivity(Intent(this@MainActivity, TasbihActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(6) })
        bar.addView(TextView(this).apply {
            text = "📅"
            textSize = 20f
            gravity = Gravity.CENTER
            background = Ui.rounded(this@MainActivity, Ui.CARD, 24)
            contentDescription = getString(R.string.record_title)
            setOnClickListener { startActivity(Intent(this@MainActivity, RecordActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(6) })
        bar.addView(TextView(this).apply {
            text = "🧭"
            textSize = 20f
            gravity = Gravity.CENTER
            background = Ui.rounded(this@MainActivity, Ui.CARD, 24)
            contentDescription = getString(R.string.qibla)
            setOnClickListener {
                if (prefs.hasLocation) startActivity(Intent(this@MainActivity, QiblaActivity::class.java))
                else places.useCurrent()
            }
        }, LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(6) })
        bar.addView(ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_preferences)
            background = Ui.rounded(this@MainActivity, Ui.CARD, 24)
            contentDescription = getString(R.string.settings)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
        root.addView(bar)

        dateLine = Ui.text(this, "", 14f, Ui.MUTED)
        root.addView(dateLine, lp(2))

        locCard = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(locCard, lp(12))

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(content)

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
        content.addView(hero, lp(12))

        // Ramadan card (shown only in Ramadan)
        ramadanCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@MainActivity, Color.parseColor("#FBF3E4"), 16)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        content.addView(ramadanCard, lp(12))

        // Reminders card: master switch + one sound for all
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
            setOnCheckedChangeListener { _, on ->
                prefs.enabled = on
                if (on) askNotifications()
                refresh()
            }
        }
        row.addView(masterSwitch)
        status.addView(row)
        val allRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
            setOnClickListener { chooseSoundForAll() }
        }
        allRow.addView(Ui.text(this, getString(R.string.sound_for_all), 14f, Ui.TEXT),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        allSoundValue = Ui.text(this, "", 14f, Ui.GREEN, true)
        allRow.addView(allSoundValue)
        allRow.addView(Ui.text(this, "  ▾", 14f, Ui.GREEN))
        status.addView(allRow)
        content.addView(status, lp(12))

        // Today / Tomorrow
        val tabs = LinearLayout(this).apply {
            background = Ui.rounded(this@MainActivity, Ui.CARD, 14)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        tabToday = tab(getString(R.string.today)) { dayOffset = 0; refresh() }
        tabTomorrow = tab(getString(R.string.tomorrow)) { dayOffset = 1; refresh() }
        tabs.addView(tabToday, LinearLayout.LayoutParams(0, dp(42), 1f))
        tabs.addView(tabTomorrow, LinearLayout.LayoutParams(0, dp(42), 1f))
        content.addView(tabs, lp(14))

        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(list, lp(6))
        content.addView(Ui.text(this, getString(R.string.tap_prayer_hint), 12f, Ui.MUTED).apply {
            gravity = Gravity.CENTER
        }, lp(10))

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(root, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun tab(label: String, onClick: () -> Unit) = TextView(this).apply {
        text = label
        textSize = 15f
        gravity = Gravity.CENTER
        setOnClickListener { onClick() }
    }

    private fun bigButton(label: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(if (primary) Color.WHITE else Ui.GREEN_DARK)
        background = Ui.rounded(this@MainActivity, if (primary) Ui.GREEN else Ui.NEXT_BG, 24)
        setOnClickListener { onClick() }
    }

    // ---------------- Data ----------------

    private fun refresh() {
        lastFullRefresh = System.currentTimeMillis()
        val now = System.currentTimeMillis()
        val greg = DateFormat.getDateInstance(DateFormat.FULL).format(Date(now))
        val hijri = runCatching {
            Hijri.date(this, java.time.LocalDate.now()).format(DateTimeFormatter.ofPattern("d MMMM y G", resources.configuration.locales[0]))
        }.getOrDefault("")
        dateLine.text = if (hijri.isEmpty()) greg else "$greg  ·  $hijri"

        buildLocationCard()
        if (!prefs.hasLocation) { content.visibility = View.GONE; return }
        content.visibility = View.VISIBLE

        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        val today = PrayerCalc.times(this, Date(now))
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

        masterSub.text = getString(if (prefs.enabled) R.string.reminders_on else R.string.reminders_all_off)
        if (masterSwitch.isChecked != prefs.enabled) masterSwitch.isChecked = prefs.enabled
        val modesNow = (0..4).map { prefs.sound(it) }.distinct()
        allSoundValue.text = if (modesNow.size == 1) getString(modesNow[0].shortRes) else getString(R.string.mixed)

        styleTab(tabToday, dayOffset == 0)
        styleTab(tabTomorrow, dayOffset == 1)

        val day = Date(now + dayOffset * 24 * 3600_000L)
        val times = if (dayOffset == 0) today else PrayerCalc.times(this, day)
        list.removeAllViews()
        for (i in 0..4) {
            list.addView(prayerCard(i, fmt.format(times[i]), dayOffset == 0 && times[i].time == nextAt))
            if (i == 0) list.addView(sunCard(R.drawable.ic_sunrise, getString(R.string.sunrise), fmt.format(PrayerCalc.sunrise(this, day))))
            if (i == 2) list.addView(sunCard(R.drawable.ic_sunset, getString(R.string.sunset), fmt.format(PrayerCalc.sunset(this, day))))
        }
        if (dayOffset == 0 && Hijri.isRamadan(this)) list.addView(tarawihCard())
        buildRamadanCard(now, today, fmt)
    }

    private fun buildLocationCard() {
        locCard.removeAllViews()
        if (prefs.hasLocation) {
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = Ui.rounded(this@MainActivity, Ui.CARD, 14)
                setPadding(dp(16), dp(10), dp(16), dp(10))
            }
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            t.addView(Ui.text(this, "📍 " + prefs.place.ifEmpty { getString(R.string.my_location) }, 15f, Ui.TEXT, true))
            t.addView(Ui.text(this, methodLabel(prefs.method), 12f, Ui.MUTED))
            row.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            locCard.addView(row)
        } else {
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.rounded(this@MainActivity, Ui.CARD, 16)
                setPadding(dp(20), dp(20), dp(20), dp(20))
            }
            card.addView(Ui.text(this, "📍 " + getString(R.string.set_location_title), 18f, Ui.TEXT, true))
            card.addView(Ui.text(this, getString(R.string.set_location_body), 14f, Ui.MUTED).apply { setPadding(0, dp(6), 0, dp(14)) })
            card.addView(bigButton(getString(R.string.use_my_location), true) { places.useCurrent() },
                LinearLayout.LayoutParams(MATCH_PARENT, dp(48)))
            locCard.addView(card)
        }
    }

    private fun onLocationSaved() {
        refresh()
        if (prefs.enabled) askNotifications()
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

    private fun soundLine(i: Int): String {
        val mode = prefs.sound(i)
        if (mode == SoundMode.OFF) return getString(R.string.reminder_off)
        val name = if (mode == SoundMode.CUSTOM) prefs.customName(i) ?: getString(mode.shortRes) else getString(mode.shortRes)
        return "$name  ·  ${beforeLabel(this, prefs.before(i))}"
    }

    private fun prayerCard(i: Int, time: String, isNext: Boolean): View {
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = if (isNext) Ui.rounded(this@MainActivity, Ui.NEXT_BG, 16, Ui.GREEN)
            else Ui.rounded(this@MainActivity, Ui.CARD, 16)
            setPadding(if (dayOffset == 0) dp(8) else dp(18), dp(12), dp(8), dp(12))
            setOnClickListener { editPrayer(i) }
        }
        // Tick: "I have prayed this" (today only)
        if (dayOffset == 0) {
            val done = Tracker.isDone(this, Tracker.todayKey(), i)
            val late = done && Tracker.isLate(this, Tracker.todayKey(), i)
            card.addView(TextView(this).apply {
                text = if (done) "✓" else ""
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                background = if (done) android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(if (late) LATE else Ui.GREEN)
                } else android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setStroke(dp(2), Ui.MUTED)
                }
                contentDescription = getString(R.string.mark_prayed)
                setOnClickListener { Tracker.cycle(this@MainActivity, Tracker.todayKey(), i); refresh() }
            }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(12) })
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val friday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dayOffset) }
            .get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        left.addView(Ui.text(this, if (i == 1 && friday) getString(R.string.jumuah) else Prayers.name(this, i), 18f, Ui.TEXT, true))
        val mode = prefs.sound(i)
        left.addView(Ui.text(this, soundLine(i), 13f, if (mode == SoundMode.OFF || !prefs.enabled) Ui.MUTED else Ui.GREEN).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        card.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        card.addView(Ui.text(this, time, 20f, if (isNext) Ui.GREEN_DARK else Ui.TEXT, true))

        val on = mode != SoundMode.OFF
        card.addView(TextView(this).apply {
            text = if (on) "🔔" else "🔕"
            textSize = 14f
            alpha = if (on && prefs.enabled) 1f else 0.45f
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(8), dp(6), dp(8))
            setOnClickListener {
                if (on) { prefs.setLastSound(i, mode); prefs.setSound(i, SoundMode.OFF) }
                else { prefs.setSound(i, prefs.lastSound(i)); askNotifications() }
                refresh()
            }
        })
        return LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)); addView(card, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun buildRamadanCard(now: Long, today: List<Date>, fmt: DateFormat) {
        ramadanCard.removeAllViews()
        if (!Hijri.isRamadan(this)) { ramadanCard.visibility = View.GONE; return }
        ramadanCard.visibility = View.VISIBLE
        val brown = Color.parseColor("#8A5A00")
        // Next Suhoor end (Fajr) and next Iftar (Maghrib)
        val fajr = if (today[0].time > now) today[0].time else PrayerCalc.times(this, Date(now + 86_400_000L))[0].time
        val iftar = if (today[3].time > now) today[3].time else PrayerCalc.times(this, Date(now + 86_400_000L))[3].time
        ramadanCard.addView(Ui.text(this, "🌙 " + getString(R.string.ramadan_kareem), 16f, brown, true))
        val row = LinearLayout(this).apply { setPadding(0, dp(6), 0, 0) }
        fun cell(title: String, t: Long) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(Ui.text(this@MainActivity, title, 12f, Ui.MUTED))
            addView(Ui.text(this@MainActivity, fmt.format(Date(t)), 20f, brown, true))
            val m = ((t - now) / 60_000L).toInt()
            addView(Ui.text(this@MainActivity, if (m >= 60) getString(R.string.in_h_m, m / 60, m % 60)
                else getString(R.string.in_m, m), 12f, Ui.TEXT))
        }
        row.addView(cell(getString(R.string.suhoor_ends), fajr), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(cell(getString(R.string.iftar), iftar), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        ramadanCard.addView(row)
    }

    private fun tarawihCard(): View {
        val key = Tracker.todayKey()
        val done = Tracker.isDone(this, key, Tracker.TARAWIH)
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@MainActivity, Color.parseColor("#FBF3E4"), 16)
            setPadding(dp(8), dp(12), dp(18), dp(12))
            setOnClickListener { Tracker.toggle(this@MainActivity, key, Tracker.TARAWIH); refresh() }
        }
        card.addView(TextView(this).apply {
            text = if (done) "✓" else ""
            textSize = 16f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                if (done) setColor(Ui.GREEN) else setStroke(dp(2), Ui.MUTED)
            }
        }, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(12) })
        card.addView(Ui.text(this, "🌙 " + getString(R.string.tarawih), 17f, Color.parseColor("#8A5A00"), true),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)); addView(card, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun sunCard(icon: Int, title: String, time: String): View {
        val card = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@MainActivity, Color.parseColor("#FBF3E4"), 16)
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        card.addView(Ui.text(this, title, 15f, Color.parseColor("#8A5A00"), true).apply {
            setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
            compoundDrawablePadding = dp(10)
            gravity = Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        card.addView(Ui.text(this, time, 16f, Color.parseColor("#8A5A00"), true))
        return LinearLayout(this).apply { setPadding(0, dp(4), 0, dp(4)); addView(card, MATCH_PARENT, WRAP_CONTENT) }
    }

    // ---------------- Permissions (only when needed) ----------------

    /** Notifications are needed only for reminders, so ask when the person turns one on. */
    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        places.onPermission(requestCode, grantResults)
    }

    // ---------------- Sounds ----------------

    private fun editPrayer(i: Int) {
        val modes = prefs.availableModes()
        val labels = modes.map {
            if (it == SoundMode.CUSTOM && prefs.customName(i) != null) "${getString(it.labelRes)} (${prefs.customName(i)})"
            else getString(it.labelRes)
        }
        Preview.choose(this, getString(R.string.dlg_sound_title, Prayers.name(this, i)),
            labels, modes.indexOf(prefs.sound(i)),
            preview = { Sounds.uri(this, modes[it], i) }
        ) { which ->
            val m = modes[which]
            if (m == SoundMode.CUSTOM) { chooseOwnSound(i); return@choose }
            prefs.setSound(i, m)
            if (m != SoundMode.OFF) { askNotifications(); editBefore(i) }
            refresh()
        }
    }

    /** Own sound: keep the current file or pick a new one, for this prayer or all prayers. */
    private fun chooseOwnSound(i: Int) {
        val current = prefs.customName(i)
        val options = mutableListOf<String>()
        if (current != null) options.add(getString(R.string.keep_file, current))
        options.add(getString(R.string.new_file_this, Prayers.name(this, i)))
        options.add(getString(R.string.new_file_all))
        AlertDialog.Builder(this)
            .setTitle(R.string.sound_custom)
            .setItems(options.toTypedArray()) { _, which ->
                val idx = if (current == null) which + 1 else which
                when (idx) {
                    0 -> { prefs.setSound(i, SoundMode.CUSTOM); askNotifications(); refresh() }
                    1 -> pickFile(listOf(i))
                    else -> pickFile((0..4).toList())
                }
            }.show()
    }

    private fun pickFile(prayers: List<Int>) {
        pendingCustom = prayers
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        runCatching { startActivityForResult(intent, REQ_FILE) }
            .onFailure { Toast.makeText(this, R.string.no_file_app, Toast.LENGTH_LONG).show() }
    }

    @Deprecated("Simple API is fine here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_FILE || resultCode != RESULT_OK || pendingCustom.isEmpty()) return
        val uri = data?.data ?: return
        val targets = pendingCustom
        Thread {
            val name = Sounds.saveCustom(this, uri, targets)
            runOnUiThread {
                if (name == null) {
                    Toast.makeText(this, R.string.file_failed, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, getString(R.string.file_saved, name), Toast.LENGTH_SHORT).show()
                    Preview.play(this, Sounds.uri(this, SoundMode.CUSTOM, targets.first()))
                    askNotifications()
                }
                refresh()
            }
        }.start()
    }

    private fun chooseSoundForAll() {
        val modes = prefs.availableModes().filter { it != SoundMode.OFF }
        val now = (0..4).map { prefs.sound(it) }.distinct().singleOrNull()
        Preview.choose(this, getString(R.string.sound_for_all),
            modes.map { getString(it.labelRes) }, modes.indexOf(now),
            preview = { Sounds.uri(this, modes[it], 1) }
        ) { which ->
            val m = modes[which]
            if (m == SoundMode.CUSTOM) { pickFile((0..4).toList()); return@choose }
            for (p in 0..4) prefs.setSound(p, m)
            askNotifications()
            refresh()
        }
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
        private val LATE = Color.parseColor("#E08A1E")
        private const val REQ_NOTIF = 1
        private const val REQ_FILE = 5
        fun beforeLabel(c: Context, m: Int): String =
            if (m == 0) c.getString(R.string.at_prayer_time) else c.getString(R.string.min_before, m)
        fun methodLabel(name: String) = name.replace('_', ' ').lowercase(Locale.ROOT)
            .replaceFirstChar { it.uppercase() }
    }
}

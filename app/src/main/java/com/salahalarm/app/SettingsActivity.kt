package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.Switch
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Settings: location, calculation method, Asr, own sound, tests. */
class SettingsActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var locValue: TextView
    private lateinit var methodValue: TextView
    private lateinit var asrValue: TextView
    private lateinit var soundValue: TextView
    private lateinit var voiceValue: TextView
    private lateinit var voiceNote: TextView
    private lateinit var sheikhSwitch: Switch

    private lateinit var langValue: TextView

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        window.statusBarColor = Ui.GREEN_DARK
        setContentView(buildUi())
        refresh()
    }

    private fun dp(v: Int) = Ui.dp(this, v)

    private fun section(title: String) = Ui.text(this, title.uppercase(Locale.ROOT), 12f, Ui.GREEN, true).apply {
        setPadding(dp(4), dp(18), 0, dp(6))
    }

    /** A tappable white row with a title and a value line. */
    private fun row(title: String, onClick: () -> Unit): Pair<View, TextView> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@SettingsActivity, Ui.CARD, 14)
            setPadding(dp(18), dp(14), dp(18), dp(14))
            setOnClickListener { onClick() }
        }
        box.addView(Ui.text(this, title, 16f, Ui.TEXT, true))
        val value = Ui.text(this, "", 14f, Ui.MUTED)
        box.addView(value)
        val wrap = LinearLayout(this).apply { setPadding(0, dp(3), 0, dp(3)); addView(box, MATCH_PARENT, WRAP_CONTENT) }
        return wrap to value
    }

    private fun button(text: String, primary: Boolean, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setTextColor(if (primary) android.graphics.Color.WHITE else Ui.GREEN_DARK)
        background = Ui.rounded(this@SettingsActivity, if (primary) Ui.GREEN else Ui.NEXT_BG, 24)
        setOnClickListener { onClick() }
    }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, if (resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) "›" else "‹", 30f, Ui.GREEN_DARK, true).apply {
            setPadding(dp(4), 0, dp(16), dp(4)); setOnClickListener { finish() }
        })
        bar.addView(Ui.text(this, getString(R.string.settings), 22f, Ui.GREEN_DARK, true))
        col.addView(bar)

        col.addView(section(getString(R.string.sec_general)))
        row(getString(R.string.language)) { chooseLanguage() }.let { col.addView(it.first); langValue = it.second }

        col.addView(section(getString(R.string.sec_prayer_times)))
        row(getString(R.string.location)) { chooseLocation() }.let { col.addView(it.first); locValue = it.second }
        row(getString(R.string.calc_method)) { chooseMethod() }.let { col.addView(it.first); methodValue = it.second }
        row(getString(R.string.asr_time)) { chooseAsr() }.let { col.addView(it.first); asrValue = it.second }
        col.addView(Ui.text(this, getString(R.string.method_hint),
            12f, Ui.MUTED).apply { setPadding(dp(4), dp(4), 0, 0) })

        col.addView(section(getString(R.string.sec_sounds)))
        row(getString(R.string.adhan_voice)) { chooseVoice() }.let { col.addView(it.first); voiceValue = it.second }
        voiceNote = Ui.text(this, getString(R.string.nasser_fajr_note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(2), 0, dp(6)) }
        col.addView(voiceNote)

        val sheikhBox = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@SettingsActivity, Ui.CARD, 14)
            setPadding(dp(18), dp(12), dp(12), dp(12))
        }
        val sheikhTexts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sheikhTexts.addView(Ui.text(this, getString(R.string.show_sheikh), 15f, Ui.TEXT, true))
        sheikhTexts.addView(Ui.text(this, getString(R.string.show_sheikh_sub), 13f, Ui.MUTED))
        sheikhBox.addView(sheikhTexts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        sheikhSwitch = Switch(this).apply {
            isChecked = prefs.showSheikh
            setOnCheckedChangeListener { _, on -> prefs.showSheikh = on; refresh() }
        }
        sheikhBox.addView(sheikhSwitch)
        col.addView(LinearLayout(this).apply { setPadding(0, dp(3), 0, dp(3)); addView(sheikhBox, MATCH_PARENT, WRAP_CONTENT) })
        row(getString(R.string.my_sound_file)) { pickSound() }.let { col.addView(it.first); soundValue = it.second }
        col.addView(Ui.text(this, getString(R.string.my_sound_hint),
            12f, Ui.MUTED).apply { setPadding(dp(4), dp(4), 0, dp(8)) })

        fun pair(a: Pair<Int, SoundMode>, b: Pair<Int, SoundMode>) = LinearLayout(this).apply {
            addView(button(getString(a.first), true) { test(a.second) },
                LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            addView(button(getString(b.first), true) { test(b.second) },
                LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        }
        col.addView(pair(R.string.test_adhan to SoundMode.ADHAN, R.string.test_takbir to SoundMode.TAKBIR))
        col.addView(pair(R.string.test_reminder to SoundMode.SOFT, R.string.test_mine to SoundMode.CUSTOM),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        col.addView(Ui.text(this, getString(R.string.fajr_note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(6), 0, 0) })
        col.addView(button(getString(R.string.stop_sound), false) {
            startService(Intent(this, PlayerService::class.java).setAction(PlayerService.ACTION_STOP))
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        col.addView(section(getString(R.string.sec_good_to_know)))
        col.addView(Ui.text(this, getString(R.string.tips), 13f, Ui.TEXT).apply { setPadding(dp(4), 0, dp(4), 0); setLineSpacing(dp(3).toFloat(), 1f) })

        col.addView(section(getString(R.string.sec_credits)))
        val credits = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(this@SettingsActivity, Ui.CARD, 14)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        credits.addView(Ui.text(this, getString(R.string.credit_reminder), 14f, Ui.TEXT, true))
        credits.addView(Ui.text(this, "instagram.com/asaam.pro", 14f, Ui.GREEN).apply {
            setPadding(0, dp(2), 0, dp(10))
            setOnClickListener { openUrl("https://www.instagram.com/asaam.pro") }
        })
        credits.addView(Ui.text(this, getString(R.string.credit_adhan), 14f, Ui.TEXT).apply { setPadding(0, 0, 0, dp(10)) })
        credits.addView(Ui.text(this, getString(R.string.created_by), 12f, Ui.MUTED))
        credits.addView(Ui.text(this, "sultan.elg@gmail.com", 14f, Ui.GREEN).apply {
            setOnClickListener { openUrl("mailto:sultan.elg@gmail.com") }
        })
        val ver = runCatching { packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull() ?: ""
        credits.addView(Ui.text(this, "Salah Alarm v$ver", 12f, Ui.MUTED).apply { setPadding(0, dp(10), 0, 0) })
        col.addView(credits)

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun refresh() {
        val lang = Lang.current(this)
        langValue.text = Lang.TAGS.indexOf(lang).let { if (it <= 0) getString(R.string.system_default) else Lang.NATIVE[it] }
        locValue.text = "${MainActivity.placeLabel(this, prefs.place)}  (%.3f, %.3f)".format(Locale.US, prefs.lat, prefs.lon)
        methodValue.text = MainActivity.methodLabel(prefs.method)
        asrValue.text = getString(if (prefs.hanafi) R.string.asr_hanafi else R.string.asr_standard)
        soundValue.text = prefs.customName ?: getString(R.string.no_file)
        voiceValue.text = getString(if (prefs.voice == "NASSER") R.string.voice_nasser else R.string.voice_mishary)
        voiceNote.visibility = if (prefs.voice == "NASSER") View.VISIBLE else View.GONE
        Scheduler.scheduleNext(this)
    }

    private fun chooseVoice() {
        val ids = listOf("MISHARY", "NASSER")
        AlertDialog.Builder(this)
            .setTitle(R.string.adhan_voice)
            .setSingleChoiceItems(arrayOf(getString(R.string.voice_mishary), getString(R.string.voice_nasser)),
                ids.indexOf(prefs.voice).coerceAtLeast(0)) { d, which ->
                prefs.voice = ids[which]; d.dismiss(); refresh()
            }.show()
    }

    private fun chooseLanguage() {
        val names = Lang.NATIVE.toMutableList().also { it[0] = getString(R.string.system_default) }
        AlertDialog.Builder(this)
            .setTitle(R.string.language)
            .setSingleChoiceItems(names.toTypedArray(), Lang.TAGS.indexOf(Lang.current(this)).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                Lang.set(this, Lang.TAGS[which])
                // Restart screens so the new language shows everywhere
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
                startActivity(Intent(this, SettingsActivity::class.java))
                finish()
            }.show()
    }

    private fun chooseLocation() {
        AlertDialog.Builder(this)
            .setTitle(R.string.location)
            .setItems(arrayOf(getString(R.string.use_my_location), getString(R.string.salalah_default))) { _, which ->
                if (which == 0) askLocation() else {
                    prefs.lat = 17.0151; prefs.lon = 54.0924; prefs.place = "Salalah (default)"; refresh()
                }
            }.show()
    }

    private fun chooseMethod() {
        val methods = Prayers.METHODS
        AlertDialog.Builder(this)
            .setTitle(R.string.calc_method)
            .setSingleChoiceItems(methods.map { MainActivity.methodLabel(it.name) }.toTypedArray(),
                methods.indexOfFirst { it.name == prefs.method }.coerceAtLeast(0)) { d, which ->
                prefs.method = methods[which].name; d.dismiss(); refresh()
            }.show()
    }

    private fun chooseAsr() {
        AlertDialog.Builder(this)
            .setTitle(R.string.asr_time)
            .setSingleChoiceItems(arrayOf(getString(R.string.asr_standard), getString(R.string.asr_hanafi)),
                if (prefs.hanafi) 1 else 0) { d, which ->
                prefs.hanafi = which == 1; d.dismiss(); refresh()
            }.show()
    }

    private fun openUrl(u: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
    }

    private fun test(mode: SoundMode) {
        if (mode == SoundMode.CUSTOM && prefs.customUri == null) {
            Toast.makeText(this, R.string.choose_file_first, Toast.LENGTH_SHORT).show(); return
        }
        startForegroundService(Intent(this, PlayerService::class.java)
            .putExtra(Scheduler.EXTRA_PRAYER, -1)
            .putExtra(PlayerService.EXTRA_TEST_MODE, mode.name))
    }

    private fun pickSound() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(i, REQ_SOUND)
    }

    @Deprecated("Simple API is fine here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_SOUND || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) { }
        var name = getString(R.string.chosen_file)
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        prefs.customUri = uri.toString()
        prefs.customName = name
        refresh()
    }

    private fun askLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
            return
        }
        val lm = getSystemService(LOCATION_SERVICE) as LocationManager
        val last = try {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
        } catch (_: SecurityException) { null }
        if (last != null) { saveLocation(last); return }

        Toast.makeText(this, R.string.finding_location, Toast.LENGTH_SHORT).show()
        val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
            LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
        try {
            lm.requestLocationUpdates(provider, 0L, 0f, object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    lm.removeUpdates(this); saveLocation(loc)
                }
                @Deprecated("Needed on older Android")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }, Looper.getMainLooper())
        } catch (_: Exception) {
            Toast.makeText(this, R.string.turn_on_location, Toast.LENGTH_LONG).show()
        }
    }

    private fun saveLocation(loc: Location) {
        prefs.lat = loc.latitude
        prefs.lon = loc.longitude
        prefs.place = "My location"
        Toast.makeText(this, R.string.location_saved, Toast.LENGTH_SHORT).show()
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_LOC && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) askLocation()
    }

    companion object {
        private const val REQ_LOC = 2
        private const val REQ_SOUND = 3
    }
}

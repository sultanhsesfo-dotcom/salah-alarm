package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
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
        bar.addView(Ui.text(this, "‹", 30f, Ui.GREEN_DARK, true).apply {
            setPadding(dp(4), 0, dp(16), dp(4)); setOnClickListener { finish() }
        })
        bar.addView(Ui.text(this, "Settings", 22f, Ui.GREEN_DARK, true))
        col.addView(bar)

        col.addView(section("Prayer times"))
        row("Location") { chooseLocation() }.let { col.addView(it.first); locValue = it.second }
        row("Calculation method") { chooseMethod() }.let { col.addView(it.first); methodValue = it.second }
        row("Asr time") { chooseAsr() }.let { col.addView(it.first); asrValue = it.second }
        col.addView(Ui.text(this, "Compare with your local masjid for a few days and pick the method that matches.",
            12f, Ui.MUTED).apply { setPadding(dp(4), dp(4), 0, 0) })

        col.addView(section("Sounds"))
        row("My sound file") { pickSound() }.let { col.addView(it.first); soundValue = it.second }
        col.addView(Ui.text(this, "Any Adhan or Allahu Akbar recording saved on your phone.",
            12f, Ui.MUTED).apply { setPadding(dp(4), dp(4), 0, dp(8)) })

        val tests = LinearLayout(this)
        tests.addView(button("Test soft tone", true) { test(false) },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
        tests.addView(button("Test my sound", true) { test(true) },
            LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        col.addView(tests)
        col.addView(button("Stop sound", false) {
            startService(Intent(this, PlayerService::class.java).setAction(PlayerService.ACTION_STOP))
        }, LinearLayout.LayoutParams(MATCH_PARENT, dp(48)).apply { topMargin = dp(10) })

        col.addView(section("Good to know"))
        col.addView(Ui.text(this,
            "• Reminders use the alarm volume, so they ring even in silent mode.\n" +
            "• Tap a prayer on the home screen to change its sound or timing.\n" +
            "• If reminders don't ring, turn off battery saver for Salah Alarm in your phone settings.",
            13f, Ui.TEXT).apply { setPadding(dp(4), 0, dp(4), 0); setLineSpacing(dp(3).toFloat(), 1f) })

        return ScrollView(this).apply { setBackgroundColor(Ui.BG); addView(col, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun refresh() {
        locValue.text = "${prefs.place}  (%.3f, %.3f)".format(Locale.US, prefs.lat, prefs.lon)
        methodValue.text = MainActivity.methodLabel(prefs.method)
        asrValue.text = if (prefs.hanafi) "Hanafi" else "Standard (Shafi, Maliki, Hanbali)"
        soundValue.text = prefs.customName ?: "No file chosen"
        Scheduler.scheduleNext(this)
    }

    private fun chooseLocation() {
        AlertDialog.Builder(this)
            .setTitle("Location")
            .setItems(arrayOf("Use my current location", "Salalah (default)")) { _, which ->
                if (which == 0) askLocation() else {
                    prefs.lat = 17.0151; prefs.lon = 54.0924; prefs.place = "Salalah (default)"; refresh()
                }
            }.show()
    }

    private fun chooseMethod() {
        val methods = Prayers.METHODS
        AlertDialog.Builder(this)
            .setTitle("Calculation method")
            .setSingleChoiceItems(methods.map { MainActivity.methodLabel(it.name) }.toTypedArray(),
                methods.indexOfFirst { it.name == prefs.method }.coerceAtLeast(0)) { d, which ->
                prefs.method = methods[which].name; d.dismiss(); refresh()
            }.show()
    }

    private fun chooseAsr() {
        AlertDialog.Builder(this)
            .setTitle("Asr time")
            .setSingleChoiceItems(arrayOf("Standard (Shafi, Maliki, Hanbali)", "Hanafi"),
                if (prefs.hanafi) 1 else 0) { d, which ->
                prefs.hanafi = which == 1; d.dismiss(); refresh()
            }.show()
    }

    private fun test(custom: Boolean) {
        if (custom && prefs.customUri == null) {
            Toast.makeText(this, "Choose a sound file first", Toast.LENGTH_SHORT).show(); return
        }
        startForegroundService(Intent(this, PlayerService::class.java)
            .putExtra(Scheduler.EXTRA_PRAYER, -1)
            .putExtra(PlayerService.EXTRA_TEST_CUSTOM, custom))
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
        var name = "Chosen file"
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

        Toast.makeText(this, "Finding location...", Toast.LENGTH_SHORT).show()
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
            Toast.makeText(this, "Turn on location and try again", Toast.LENGTH_LONG).show()
        }
    }

    private fun saveLocation(loc: Location) {
        prefs.lat = loc.latitude
        prefs.lon = loc.longitude
        prefs.place = "My location"
        Toast.makeText(this, "Location saved", Toast.LENGTH_SHORT).show()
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

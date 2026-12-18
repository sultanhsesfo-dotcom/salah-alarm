package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Typeface
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.provider.OpenableColumns
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var placeText: TextView
    private lateinit var nextText: TextView
    private lateinit var customText: TextView
    private val timeTexts = mutableListOf<TextView>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        setContentView(buildUi())
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    // ---------- UI ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun label(text: String, size: Float = 15f, bold: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(6), 0, dp(2))
    }

    private fun <T> spinner(items: List<T>, names: (T) -> String, selected: Int, onPick: (Int) -> Unit) =
        Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, items.map(names))
            setSelection(selected.coerceIn(0, items.size - 1), false)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    onPick(pos); refresh()
                }
                override fun onNothingSelected(p: AdapterView<*>?) {}
            }
        }

    private fun button(text: String, onClick: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { onClick() }
    }

    private fun buildUi(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(24))
        }

        nextText = label("", 17f, true)
        col.addView(nextText)

        placeText = label("")
        col.addView(placeText)
        col.addView(button("Use my current location") { askLocation() })

        col.addView(label("Calculation method (check against your masjid)", 14f, true))
        val methods = Prayers.METHODS
        col.addView(spinner(methods, { it.name.replace('_', ' ').lowercase(Locale.ROOT)
            .replaceFirstChar { c -> c.uppercase() } },
            methods.indexOfFirst { it.name == prefs.method }.coerceAtLeast(0)) { prefs.method = methods[it].name })

        col.addView(label("Asr time", 14f, true))
        col.addView(spinner(listOf("Standard (Shafi, Maliki, Hanbali)", "Hanafi"), { it },
            if (prefs.hanafi) 1 else 0) { prefs.hanafi = it == 1 })

        for (i in 0..4) {
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(10), 0, dp(4))
            }
            val t = label(Prayers.NAMES[i], 18f, true)
            timeTexts.add(t)
            box.addView(t)
            val modes = SoundMode.values().toList()
            box.addView(spinner(modes, { it.label }, modes.indexOf(prefs.sound(i))) { prefs.setSound(i, modes[it]) })
            val opts = Prayers.BEFORE_OPTIONS
            box.addView(spinner(opts, { if (it == 0) "At prayer time" else "$it min before" },
                opts.indexOf(prefs.before(i)).coerceAtLeast(0)) { prefs.setBefore(i, opts[it]) })
            col.addView(box)
        }

        col.addView(label("My sound", 14f, true))
        customText = label("")
        col.addView(customText)
        col.addView(button("Choose my sound file (Adhan, Allahu Akbar...)") { pickSound() })

        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("Test soft tone") { test(false) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(button("Test my sound") { test(true) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        col.addView(row)
        col.addView(button("Stop sound") {
            startService(Intent(this, PlayerService::class.java).setAction(PlayerService.ACTION_STOP))
        })

        col.addView(label("Tip: alarms use the alarm volume, so they ring even in silent mode. " +
                "Keep the phone's battery saver from closing this app.", 13f))

        return ScrollView(this).apply { addView(col, MATCH_PARENT, WRAP_CONTENT) }
    }

    private fun refresh() {
        if (!::placeText.isInitialized) return
        val fmt = DateFormat.getTimeInstance(DateFormat.SHORT)
        placeText.text = "Location: ${prefs.place}  (%.3f, %.3f)".format(Locale.US, prefs.lat, prefs.lon)
        val times = PrayerCalc.times(this, Date())
        for (i in 0..4) timeTexts[i].text = "${Prayers.NAMES[i]}   ${fmt.format(times[i])}"
        customText.text = prefs.customName ?: "No file chosen yet"
        val next = Scheduler.scheduleNext(this)
        nextText.text = if (next == null) "No alarm set" else
            "Next alarm: ${Prayers.NAMES[next.prayer]} at ${fmt.format(Date(next.ringAt))}"
    }

    private fun test(custom: Boolean) {
        if (custom && prefs.customUri == null) {
            Toast.makeText(this, "Choose a sound file first", Toast.LENGTH_SHORT).show(); return
        }
        startForegroundService(Intent(this, PlayerService::class.java)
            .putExtra(Scheduler.EXTRA_PRAYER, -1)
            .putExtra(PlayerService.EXTRA_TEST_CUSTOM, custom))
    }

    // ---------- Sound file ----------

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

    // ---------- Location ----------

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
        private const val REQ_NOTIF = 1
        private const val REQ_LOC = 2
        private const val REQ_SOUND = 3
    }
}

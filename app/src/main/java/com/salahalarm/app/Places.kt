package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import java.util.Locale

/** Choosing a location: current location (asks permission only now) or search by city name. */
class Places(private val a: Activity, private val onSaved: () -> Unit) {

    companion object { const val REQ_LOC = 42 }

    fun show() {
        AlertDialog.Builder(a)
            .setTitle(R.string.location)
            .setItems(arrayOf(a.getString(R.string.use_my_location), a.getString(R.string.search_city))) { _, which ->
                if (which == 0) useCurrent() else search()
            }.show()
    }

    // ---------- Search by city ----------

    fun search() {
        val input = EditText(a).apply {
            hint = a.getString(R.string.city_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
            setSingleLine()
        }
        val pad = Ui.dp(a, 20)
        val box = android.widget.FrameLayout(a).apply { setPadding(pad, Ui.dp(a, 8), pad, 0); addView(input) }
        AlertDialog.Builder(a)
            .setTitle(R.string.search_city)
            .setView(box)
            .setPositiveButton(R.string.search) { _, _ -> find(input.text.toString().trim()) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun find(q: String) {
        if (q.isEmpty()) return
        if (!Geocoder.isPresent()) { toast(R.string.search_unavailable); return }
        toast(R.string.searching)
        Thread {
            val list = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(a, Locale.ENGLISH).getFromLocationName(q, 6)
            }.getOrNull().orEmpty()
            a.runOnUiThread {
                if (list.isEmpty()) { toast(R.string.city_not_found); return@runOnUiThread }
                val names = list.map { label(it) }
                AlertDialog.Builder(a)
                    .setTitle(R.string.choose_place)
                    .setItems(names.toTypedArray()) { _, i ->
                        save(list[i].latitude, list[i].longitude, names[i])
                    }.show()
            }
        }.start()
    }

    private fun label(ad: Address): String = listOfNotNull(
        ad.locality ?: ad.subAdminArea ?: ad.featureName, ad.adminArea, ad.countryName
    ).distinct().joinToString(", ")

    // ---------- Current location ----------

    fun useCurrent() {
        if (a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
            return
        }
        val lm = a.getSystemService(Activity.LOCATION_SERVICE) as LocationManager
        val last = runCatching {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
        }.getOrNull()
        if (last != null && System.currentTimeMillis() - last.time < 6 * 3600_000L) { saveFix(last); return }

        toast(R.string.finding_location)
        val provider = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
            LocationManager.NETWORK_PROVIDER else LocationManager.GPS_PROVIDER
        try {
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) { lm.removeUpdates(this); saveFix(loc) }
                @Deprecated("Needed on older Android")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            // Give up after 30 s and fall back to the last known fix, if any
            Handler(Looper.getMainLooper()).postDelayed({
                lm.removeUpdates(listener)
                if (last != null && !Prefs(a).hasLocation) saveFix(last)
            }, 30_000L)
        } catch (e: Exception) {
            if (last != null) saveFix(last) else toast(R.string.turn_on_location)
        }
    }

    /** Call from the activity's onRequestPermissionsResult. */
    fun onPermission(requestCode: Int, grants: IntArray) {
        if (requestCode != REQ_LOC) return
        if (grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) useCurrent()
        else AlertDialog.Builder(a)
            .setMessage(R.string.location_denied)
            .setPositiveButton(R.string.search_city) { _, _ -> search() }
            .setNegativeButton(android.R.string.cancel, null).show()
    }

    private fun saveFix(loc: Location) {
        Thread {
            val name = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(a, Locale.ENGLISH).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.let { label(it) }
            }.getOrNull() ?: a.getString(R.string.my_location)
            a.runOnUiThread { save(loc.latitude, loc.longitude, name) }
        }.start()
    }

    private fun save(lat: Double, lon: Double, name: String) {
        Prefs(a).setLocation(lat, lon, name)
        toast(R.string.location_saved)
        onSaved()
    }

    private fun toast(res: Int) = Toast.makeText(a, res, Toast.LENGTH_SHORT).show()
}

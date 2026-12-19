package com.salahalarm.app

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.util.Locale

/** Location = the phone's current location only. Updated by itself each time the app opens. */
class Places(private val a: Activity, private val onSaved: () -> Unit) {

    companion object { const val REQ_LOC = 42 }

    private fun granted() =
        a.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Button "Use my current location": asks permission if needed, then saves the location. */
    fun useCurrent() {
        if (!granted()) {
            a.requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQ_LOC)
            return
        }
        locate(showMessages = true)
    }

    /** Silent update when the app opens (only if permission was already given), so travel is followed. */
    fun refreshSilently() {
        if (granted()) locate(showMessages = false)
    }

    fun onPermission(requestCode: Int, grants: IntArray) {
        if (requestCode != REQ_LOC) return
        if (grants.firstOrNull() == PackageManager.PERMISSION_GRANTED) locate(showMessages = true)
        else toast(R.string.location_denied)
    }

    private fun locate(showMessages: Boolean) {
        val lm = a.getSystemService(Activity.LOCATION_SERVICE) as LocationManager
        val last = runCatching {
            listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
        }.getOrNull()
        if (last != null && System.currentTimeMillis() - last.time < 30 * 60_000L) { save(last, showMessages); return }

        if (showMessages) toast(R.string.finding_location)
        val provider = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        if (provider == null) {
            if (last != null) save(last, showMessages) else if (showMessages) toast(R.string.turn_on_location)
            return
        }
        try {
            var done = false
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    lm.removeUpdates(this); if (!done) { done = true; save(loc, showMessages) }
                }
                @Deprecated("Needed on older Android")
                override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
                override fun onProviderEnabled(p: String) {}
                override fun onProviderDisabled(p: String) {}
            }
            lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
            Handler(Looper.getMainLooper()).postDelayed({
                lm.removeUpdates(listener)
                if (!done && last != null) { done = true; save(last, showMessages) }
            }, 30_000L)
        } catch (e: Exception) {
            if (last != null) save(last, showMessages)
        }
    }

    private fun save(loc: Location, showMessages: Boolean) {
        val p = Prefs(a)
        // Ignore tiny moves (under ~2 km) so times don't jump around
        if (p.hasLocation) {
            val d = FloatArray(1)
            Location.distanceBetween(p.lat, p.lon, loc.latitude, loc.longitude, d)
            if (d[0] < 2000f && p.place.isNotEmpty()) { if (showMessages) toast(R.string.location_saved); return }
        }
        Thread {
            val name = runCatching {
                @Suppress("DEPRECATION")
                Geocoder(a, Locale.ENGLISH).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()?.let { ad ->
                    listOfNotNull(ad.locality ?: ad.subAdminArea, ad.countryName).distinct().joinToString(", ")
                }
            }.getOrNull()?.ifEmpty { null } ?: a.getString(R.string.my_location)
            a.runOnUiThread {
                p.setLocation(loc.latitude, loc.longitude, name)
                if (showMessages) toast(R.string.location_saved)
                onSaved()
            }
        }.start()
    }

    private fun toast(res: Int) = Toast.makeText(a, res, Toast.LENGTH_SHORT).show()
}

package com.salahalarm.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Where each sound comes from, the downloadable Sheikh reminder, and the person's own files. */
object Sounds {
    /** The Sheikh Hussain Manbai reminder is not inside the app; it is downloaded and can be deleted. */
    const val SHEIKH_URL =
        "https://raw.githubusercontent.com/sultanhsesfo-dotcom/salah-alarm/main/sounds/sheikh_reminder.mp3"

    private fun dir(c: Context) = File(c.filesDir, "sounds").apply { mkdirs() }
    fun sheikhFile(c: Context) = File(dir(c), "sheikh_reminder.mp3")
    fun customFile(c: Context, prayer: Int) = File(dir(c), "custom_$prayer")

    fun rawUri(c: Context, res: Int): Uri = Uri.parse("android.resource://${c.packageName}/$res")

    /** The file a sound choice plays for a prayer (0 = Fajr; -1 = preview with no prayer). */
    fun uri(c: Context, mode: SoundMode, prayer: Int, voice: String = Prefs(c).voice): Uri? = when (mode) {
        SoundMode.CUSTOM -> customFile(c, prayer.coerceAtLeast(0)).takeIf { it.exists() }?.let { Uri.fromFile(it) }
        SoundMode.ADHAN -> rawUri(c, when {
            prayer == 0 -> R.raw.mishary_fajr   // the only Fajr Adhan we have (Mishary)
            voice == "NASSER" -> R.raw.nasser_adhan
            else -> R.raw.mishary_adhan
        })
        SoundMode.TAKBIR -> rawUri(c, if (voice == "NASSER") R.raw.takbir_nasser else R.raw.takbir_mishary)
        SoundMode.SOFT -> sheikhFile(c).takeIf { it.exists() }?.let { Uri.fromFile(it) }
        SoundMode.SILENT, SoundMode.OFF -> null
    }

    /** Always-available fallback if a file is missing. */
    fun fallback(c: Context): Uri = uri(c, SoundMode.TAKBIR, 1)!!

    /** Downloads the Sheikh reminder. Run off the main thread. */
    fun downloadSheikh(c: Context): Boolean = try {
        val tmp = File(dir(c), "sheikh.tmp")
        val con = URL(SHEIKH_URL).openConnection() as HttpURLConnection
        con.connectTimeout = 15000; con.readTimeout = 30000
        con.inputStream.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
        val ok = con.responseCode == 200 && tmp.length() > 10_000
        if (ok) tmp.renameTo(sheikhFile(c)) else tmp.delete()
        ok
    } catch (e: Exception) { false }

    /** Deletes the Sheikh reminder file and moves any prayer using it to Allahu Akbar. */
    fun deleteSheikh(c: Context) {
        val p = Prefs(c)
        for (i in 0..4) {
            if (p.lastSound(i) == SoundMode.SOFT) p.setLastSound(i, SoundMode.TAKBIR)
        }
        // read raw stored values before the file goes, then move them
        val sp = c.getSharedPreferences("salah", Context.MODE_PRIVATE)
        for (i in 0..4) if (sp.getString("sound_$i", null) == SoundMode.SOFT.name) p.setSound(i, SoundMode.TAKBIR)
        sheikhFile(c).delete()
        p.sheikhWanted = false
    }

    /** Copies a picked audio file into the app so it keeps working even if the original moves. */
    fun saveCustom(c: Context, src: Uri, prayers: List<Int>): String? {
        var name = "audio"
        runCatching {
            c.contentResolver.query(src, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) name = it.getString(0) ?: name
            }
        }
        return try {
            val first = customFile(c, prayers.first())
            c.contentResolver.openInputStream(src)!!.use { inp -> first.outputStream().use { inp.copyTo(it) } }
            for (p in prayers.drop(1)) first.copyTo(customFile(c, p), overwrite = true)
            val prefs = Prefs(c)
            for (p in prayers) { prefs.setCustomName(p, name); prefs.setSound(p, SoundMode.CUSTOM) }
            name
        } catch (e: Exception) { null }
    }
}

package com.salahalarm.app

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File

/** Where each sound comes from, and the person's own sound files. */
object Sounds {
    private fun dir(c: Context) = File(c.filesDir, "sounds").apply { mkdirs() }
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
        SoundMode.SOFT -> sheikhRes(c).takeIf { it != 0 }?.let { rawUri(c, it) }
        SoundMode.SON -> sonRes(c).takeIf { it != 0 }?.let { rawUri(c, it) }
        SoundMode.SILENT, SoundMode.OFF -> null
    }

    /** The son's reminder exists only in the family version. */
    fun sonRes(c: Context): Int = c.resources.getIdentifier("son_reminder", "raw", c.packageName)
    fun hasSon(c: Context) = sonRes(c) != 0

    /** The Sheikh's reminder is also only in the family version (no public permission yet). */
    fun sheikhRes(c: Context): Int = c.resources.getIdentifier("sheikh_reminder", "raw", c.packageName)
    fun hasSheikh(c: Context) = sheikhRes(c) != 0

    /** Always-available fallback if a file is missing. */
    fun fallback(c: Context): Uri = uri(c, SoundMode.TAKBIR, 1)!!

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

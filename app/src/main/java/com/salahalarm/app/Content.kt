package com.salahalarm.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

/** Loads the built-in content files (the JSON files in assets/content) once and keeps them in memory. */
object Content {
    private val cache = HashMap<String, JSONObject>()

    @Synchronized
    fun load(c: Context, name: String): JSONObject = cache.getOrPut(name) {
        JSONObject(c.assets.open("content/$name").bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    fun isTamil(c: Context) = Lang.current(c) == "ta"

    /** Picks the Tamil or English field of an object, e.g. tr(o, "ta", "en"). */
    fun tr(c: Context, o: JSONObject, ta: String = "ta", en: String = "en"): String =
        if (isTamil(c) && o.optString(ta).isNotEmpty()) o.optString(ta) else o.optString(en)

    fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

    // ---------- favourites / bookmarks (stored as string sets) ----------
    private fun sp(c: Context) = c.getSharedPreferences("salah", Context.MODE_PRIVATE)
    fun has(c: Context, set: String, key: String) = sp(c).getStringSet(set, emptySet())!!.contains(key)
    fun toggle(c: Context, set: String, key: String): Boolean {
        val s = sp(c).getStringSet(set, emptySet())!!.toMutableSet()
        val now = if (s.contains(key)) { s.remove(key); false } else { s.add(key); true }
        sp(c).edit().putStringSet(set, s).apply()
        return now
    }
    fun all(c: Context, set: String): Set<String> = sp(c).getStringSet(set, emptySet())!!

    /** Arabic text size chosen by the person (sp). */
    fun arabicSize(c: Context) = sp(c).getFloat("arSize", 24f)
    fun setArabicSize(c: Context, v: Float) = sp(c).edit().putFloat("arSize", v.coerceIn(16f, 40f)).apply()

    fun share(a: Activity, text: String) {
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
        a.startActivity(Intent.createChooser(send, a.getString(R.string.share)))
    }

    fun copy(a: Activity, text: String) {
        a.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("text", text))
        Toast.makeText(a, R.string.copied, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Plays a built-in recording again and again, a chosen number of times (0 = no limit),
 * so people can listen and learn by heart. Files live in assets/<path>.
 */
object RepeatPlayer {
    private var mp: MediaPlayer? = null
    private var left = 0
    var playing: String? = null; private set
    private var onChange: (() -> Unit)? = null

    val COUNTS = listOf(1, 3, 5, 7, 10, 33, 0)

    fun exists(c: Context, path: String) = runCatching { c.assets.openFd(path).close(); true }.getOrDefault(false)

    fun repeatCount(c: Context) = c.getSharedPreferences("salah", Context.MODE_PRIVATE).getInt("repeatCount", 3)
    fun setRepeatCount(c: Context, n: Int) = c.getSharedPreferences("salah", Context.MODE_PRIVATE).edit().putInt("repeatCount", n).apply()

    fun play(c: Context, path: String, changed: () -> Unit) {
        stop()
        onChange = changed
        left = repeatCount(c)
        playing = path
        startOnce(c, path)
        changed()
    }

    private fun startOnce(c: Context, path: String) {
        mp = runCatching {
            val fd = c.assets.openFd(path)
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                fd.close()
                setOnCompletionListener {
                    if (left == 0 || --left > 0) { seekTo(0); start() } else RepeatPlayer.stop()
                }
                prepare(); start()
            }
        }.getOrNull()
        if (mp == null) stop()
    }

    fun stop() {
        runCatching { mp?.stop() }
        mp?.release(); mp = null
        playing = null
        onChange?.invoke(); onChange = null
    }
}

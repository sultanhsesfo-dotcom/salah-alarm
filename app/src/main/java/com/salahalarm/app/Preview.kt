package com.salahalarm.app

import android.app.AlertDialog
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri

/** Plays a short preview while the person is choosing a sound, like Android's ringtone picker. */
object Preview {
    private var mp: MediaPlayer? = null

    fun play(c: Context, uri: Uri?) {
        stop()
        if (uri == null) return
        mp = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(c, uri)
                setOnCompletionListener { stop() }
                prepare()
                start()
            }
        }.getOrNull()
    }

    fun stop() {
        runCatching { mp?.stop() }
        mp?.release()
        mp = null
    }

    /**
     * A list dialog: tapping an item plays it, OK saves, Cancel keeps the old choice.
     * [preview] returns what to play for an item (null = nothing).
     */
    fun choose(
        c: Context, title: String, labels: List<String>, selected: Int,
        preview: (Int) -> Uri?, onOk: (Int) -> Unit
    ) {
        var pick = selected
        AlertDialog.Builder(c)
            .setTitle(title)
            .setSingleChoiceItems(labels.toTypedArray(), selected) { _, which ->
                pick = which
                play(c, preview(which))
            }
            .setPositiveButton(android.R.string.ok) { _, _ -> if (pick >= 0) onOk(pick) }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { stop() }
            .show()
    }
}

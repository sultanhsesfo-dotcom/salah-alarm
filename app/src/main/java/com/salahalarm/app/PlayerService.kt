package com.salahalarm.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import java.text.DateFormat
import java.util.Date

/** Plays the chosen sound on the alarm stream, with a Stop button. */
class PlayerService : Service() {

    private var player: MediaPlayer? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything(remove = true)
            return START_NOT_STICKY
        }
        val prayer = intent?.getIntExtra(Scheduler.EXTRA_PRAYER, -1) ?: -1
        val prayerTime = intent?.getLongExtra(Scheduler.EXTRA_PRAYER_TIME, 0L) ?: 0L
        val test = prayer !in 0..4

        val n = buildNotification(this, prayer, prayerTime, withStop = true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }

        val prefs = Prefs(this)
        val testMode = intent?.getStringExtra(EXTRA_TEST_MODE)
            ?.let { runCatching { SoundMode.valueOf(it) }.getOrNull() } ?: SoundMode.SOFT
        val mode = if (test) testMode else prefs.sound(prayer)
        if (mode == SoundMode.SILENT || mode == SoundMode.OFF) {
            // Leave a normal notification and stop the service.
            stopEverything(remove = true)
            notifyOnly(this, prayer, prayerTime)
            return START_NOT_STICKY
        }
        val uri = soundUri(this, mode, prayer) ?: softUri(this)

        if (!play(uri) && uri != softUri(this)) {
            play(softUri(this)) // fall back to built-in tone if the file is missing
        }
        return START_NOT_STICKY
    }

    private fun play(uri: Uri): Boolean = try {
        player?.release()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            setDataSource(this@PlayerService, uri)
            setOnCompletionListener { stopEverything(remove = false) }
            prepare()
            start()
        }
        true
    } catch (e: Exception) {
        false
    }

    private fun stopEverything(remove: Boolean) {
        player?.release()
        player = null
        stopForeground(if (remove) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH)
        stopSelf()
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.salahalarm.app.STOP"
        const val EXTRA_TEST_MODE = "testMode"

        /** The file a sound choice plays for a prayer (0 = Fajr). Null for no sound. */
        fun soundUri(c: Context, mode: SoundMode, prayer: Int, voice: String = Prefs(c).voice): Uri? {
            val prefs = Prefs(c)
            return when (mode) {
                SoundMode.CUSTOM -> prefs.customUri?.let { Uri.parse(it) }
                SoundMode.ADHAN -> rawUri(c, when {
                    prayer == 0 -> R.raw.mishary_fajr  // only Fajr Adhan we have (Mishary)
                    voice == "NASSER" -> R.raw.nasser_adhan
                    else -> R.raw.mishary_adhan
                })
                SoundMode.TAKBIR -> rawUri(c, if (voice == "NASSER") R.raw.takbir_nasser else R.raw.takbir_mishary)
                SoundMode.SOFT -> softUri(c)
                SoundMode.SILENT, SoundMode.OFF -> null
            }
        }

        fun rawUri(c: Context, res: Int): Uri = Uri.parse("android.resource://${c.packageName}/$res")
        private const val CHANNEL = "salah_alarm"
        private const val NOTIF_ID = 7

        fun softUri(c: Context): Uri =
            Uri.parse("android.resource://${c.packageName}/${R.raw.soft_tone}")

        private fun channel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
                ch.setSound(null, null) // the service plays the sound itself
                nm.createNotificationChannel(ch)
            }
        }

        fun text(c: Context, prayer: Int, prayerTime: Long): Pair<String, String> {
            if (prayer !in 0..4) return c.getString(R.string.app_name) to c.getString(R.string.test_sound)
            val name = Prayers.name(c, prayer)
            val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prayerTime))
            val mins = ((prayerTime - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0)
            val body = if (mins <= 0) c.getString(R.string.notif_now, name, time)
                else c.getString(R.string.notif_soon, name, time, mins.toInt())
            return c.getString(R.string.notif_title) to body
        }

        fun buildNotification(base: Context, prayer: Int, prayerTime: Long, withStop: Boolean): Notification {
            val c = Lang.wrap(base)
            channel(c)
            val (title, body) = text(c, prayer, prayerTime)
            val open = PendingIntent.getActivity(
                c, 1, Intent(c, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val b = Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(body)
                .setContentIntent(open)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
            if (withStop) {
                val stop = PendingIntent.getService(
                    c, 2, Intent(c, PlayerService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, c.getString(R.string.stop), stop).build())
                b.setDeleteIntent(stop)
            }
            return b.build()
        }

        fun notifyOnly(c: Context, prayer: Int, prayerTime: Long) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID + 1, buildNotification(c, prayer, prayerTime, withStop = false))
        }
    }
}

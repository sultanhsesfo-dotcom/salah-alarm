package com.salahalarm.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.text.DateFormat
import java.util.Date

/** Plays the chosen sound on the alarm stream, shows the full-screen Adhan screen, vibrates if wanted. */
class PlayerService : Service() {

    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private val handler = Handler(Looper.getMainLooper())
    private var screenReceiverOn = false

    /** Power button (screen turns off) = stop completely. */
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { stopEverything(remove = true) }
    }
    private val safetyStop = Runnable { stopEverything(remove = true) }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything(remove = true)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_DONE) {
            // "Prayed" from the notification: tick it in the prayer record and stop the sound
            val p = intent.getIntExtra(Scheduler.EXTRA_PRAYER, -1)
            val t = intent.getLongExtra(Scheduler.EXTRA_PRAYER_TIME, System.currentTimeMillis())
            if (p in 0..4) Tracker.set(this, Tracker.keyOf(t), p, true)
            getSystemService(NotificationManager::class.java).cancel(NOTIF_ID + 1)
            stopEverything(remove = true)
            return START_NOT_STICKY
        }
        val prayer = intent?.getIntExtra(Scheduler.EXTRA_PRAYER, -1) ?: -1
        val prayerTime = intent?.getLongExtra(Scheduler.EXTRA_PRAYER_TIME, 0L) ?: 0L

        val n = buildNotification(this, prayer, prayerTime, playing = true,
            title = intent?.getStringExtra(EXTRA_TITLE), body = intent?.getStringExtra(EXTRA_BODY))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(NOTIF_ID, n)
        }

        val prefs = Prefs(this)
        val mode = if (prayer in 0..4) prefs.sound(prayer) else SoundMode.TAKBIR
        if (mode == SoundMode.SILENT || mode == SoundMode.OFF) {
            stopEverything(remove = true)
            notifyOnly(this, prayer, prayerTime)
            return START_NOT_STICKY
        }
        val uri = Sounds.uri(this, mode, prayer) ?: Sounds.fallback(this)
        if (!play(uri)) play(Sounds.fallback(this))
        if (prefs.vibrate) startVibration()

        // Listen for the power button a moment later (the screen may be turning on for the alarm first)
        handler.postDelayed({
            if (player != null && !screenReceiverOn) {
                val f = IntentFilter(Intent.ACTION_SCREEN_OFF)
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenOff, f, RECEIVER_NOT_EXPORTED)
                else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(screenOff, f)
                screenReceiverOn = true
            }
        }, 2000L)
        // Never play longer than the sound itself (+30 s), and never more than 6 minutes
        val len = runCatching { player?.duration ?: 0 }.getOrDefault(0).toLong()
        handler.removeCallbacks(safetyStop)
        handler.postDelayed(safetyStop, if (len in 1..330_000) len + 30_000L else 360_000L)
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

    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31)
            getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        runCatching {
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 900), 1),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }
    }

    private fun stopEverything(remove: Boolean) {
        handler.removeCallbacksAndMessages(null)
        if (screenReceiverOn) { runCatching { unregisterReceiver(screenOff) }; screenReceiverOn = false }
        runCatching { player?.stop() }
        player?.release()
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
        sendBroadcast(Intent(ACTION_FINISHED).setPackage(packageName))
        if (remove) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (screenReceiverOn) { runCatching { unregisterReceiver(screenOff) }; screenReceiverOn = false }
        player?.release()
        player = null
        runCatching { vibrator?.cancel() }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.salahalarm.app.STOP"
        const val ACTION_DONE = "com.salahalarm.app.DONE"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val ACTION_FINISHED = "com.salahalarm.app.FINISHED"
        private const val CHANNEL = "salah_alarm_v2"
        private const val NOTIF_ID = 7

        private fun channel(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, c.getString(R.string.channel_name), NotificationManager.IMPORTANCE_HIGH)
                ch.setSound(null, null) // the service plays the sound itself
                ch.enableVibration(false) // and vibrates itself if wanted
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

        fun buildNotification(base: Context, prayer: Int, prayerTime: Long, playing: Boolean,
                              title: String? = null, body: String? = null): Notification {
            val c = Lang.wrap(base)
            channel(c)
            val (t0, b0) = text(c, prayer, prayerTime)
            val title = title ?: t0
            val body = body ?: b0
            val screen = Intent(c, AlarmActivity::class.java)
                .putExtra(Scheduler.EXTRA_PRAYER, prayer)
                .putExtra(Scheduler.EXTRA_PRAYER_TIME, prayerTime)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            val screenPi = PendingIntent.getActivity(c, 3, screen,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val b = Notification.Builder(c, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(body)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
            if (prayer in 0..4) {
                val done = PendingIntent.getService(
                    c, 4, Intent(c, PlayerService::class.java).setAction(ACTION_DONE)
                        .putExtra(Scheduler.EXTRA_PRAYER, prayer).putExtra(Scheduler.EXTRA_PRAYER_TIME, prayerTime),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, c.getString(R.string.prayed_action), done).build())
            }
            if (playing) {
                val stop = PendingIntent.getService(
                    c, 2, Intent(c, PlayerService::class.java).setAction(ACTION_STOP),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?, c.getString(R.string.stop), stop).build())
                b.setDeleteIntent(stop)
                b.setContentIntent(screenPi)
                if (prayer in 0..4) b.setFullScreenIntent(screenPi, true)
            } else {
                b.setContentIntent(PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            }
            return b.build()
        }

        fun notifyOnly(c: Context, prayer: Int, prayerTime: Long) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.notify(NOTIF_ID + 1, buildNotification(c, prayer, prayerTime, playing = false))
        }
    }
}

package com.salahalarm.app

import android.app.Activity
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import java.text.DateFormat
import java.util.Date

/** Full-screen Adhan screen: shows over the lock screen with a big Stop button. */
class AlarmActivity : Activity() {

    private val finished = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = finish()
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Ui.GREEN_DARK

        val prayer = intent.getIntExtra(Scheduler.EXTRA_PRAYER, -1)
        val prayerTime = intent.getLongExtra(Scheduler.EXTRA_PRAYER_TIME, 0L)
        val dp = { v: Int -> Ui.dp(this, v) }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Ui.GREEN_DARK, Ui.GREEN))
            setPadding(dp(32), dp(48), dp(32), dp(48))
        }
        root.addView(Ui.text(this, "🕌", 64f, Color.WHITE).apply { gravity = Gravity.CENTER })
        root.addView(Ui.text(this, getString(R.string.notif_title), 18f, Ui.GOLD, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(8))
        })
        if (prayer in 0..4) {
            root.addView(Ui.text(this, Prayers.name(this, prayer), 44f, Color.WHITE, true).apply { gravity = Gravity.CENTER })
            root.addView(Ui.text(this, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prayerTime)),
                26f, Color.WHITE).apply { gravity = Gravity.CENTER })
        }
        root.addView(Button(this).apply {
            text = getString(R.string.stop)
            textSize = 22f
            isAllCaps = false
            setTextColor(Ui.GREEN_DARK)
            background = Ui.rounded(this@AlarmActivity, Color.WHITE, 40)
            setOnClickListener {
                startService(Intent(this@AlarmActivity, PlayerService::class.java).setAction(PlayerService.ACTION_STOP))
                finish()
            }
        }, LinearLayout.LayoutParams(dp(220), dp(80)).apply { topMargin = dp(56) })
        setContentView(root)

        val f = IntentFilter(PlayerService.ACTION_FINISHED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(finished, f, RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(finished, f)
    }

    /** Volume buttons also stop the alarm. */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            startService(Intent(this, PlayerService::class.java).setAction(PlayerService.ACTION_STOP))
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(finished) }
        super.onDestroy()
    }
}

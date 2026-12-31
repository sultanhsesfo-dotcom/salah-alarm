package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView

/** Simple tasbih counter: tap the big circle; vibrates at 33 and at the target. */
class TasbihActivity : Activity() {

    private val phrases = listOf("سُبْحَانَ اللّٰه\nSubhanAllah", "الْحَمْدُ لِلّٰه\nAlhamdulillah", "اللّٰهُ أَكْبَر\nAllahu Akbar",
        "لَا إِلٰهَ إِلَّا اللّٰه\nLa ilaha illallah", "أَسْتَغْفِرُ اللّٰه\nAstaghfirullah")
    private val targets = listOf(33, 100, 0)
    private var phrase = 0
    private var target = 0
    private var count = 0
    private lateinit var countText: TextView
    private lateinit var phraseText: TextView
    private lateinit var targetText: TextView

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.GREEN_DARK
        val dp = { v: Int -> Ui.dp(this, v) }
        val sp = getSharedPreferences("salah", MODE_PRIVATE)
        phrase = sp.getInt("tasbihPhrase", 0); target = sp.getInt("tasbihTarget", 0); count = sp.getInt("tasbihCount", 0)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.text(this, "‹", 30f, Ui.GREEN_DARK, true).apply {
            setPadding(dp(4), 0, dp(16), dp(4)); setOnClickListener { finish() }
        })
        bar.addView(Ui.text(this, getString(R.string.tasbih), 22f, Ui.GREEN_DARK, true))
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        phraseText = Ui.text(this, "", 22f, Ui.GREEN_DARK, true).apply {
            gravity = Gravity.CENTER; setPadding(0, dp(24), 0, dp(4))
            setOnClickListener { phrase = (phrase + 1) % phrases.size; count = 0; show() }
        }
        root.addView(phraseText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(Ui.text(this, getString(R.string.tasbih_change_hint), 12f, Ui.MUTED).apply { gravity = Gravity.CENTER })

        countText = TextView(this).apply {
            textSize = 64f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Ui.GREEN) }
            setOnClickListener { tap() }
        }
        root.addView(countText, LinearLayout.LayoutParams(dp(240), dp(240)).apply { topMargin = dp(28) })

        targetText = Ui.text(this, "", 16f, Ui.GREEN, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(16), dp(20), dp(16), dp(8))
            setOnClickListener { target = (target + 1) % targets.size; show() }
        }
        root.addView(targetText, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(Ui.text(this, getString(R.string.tasbih_reset), 16f, Ui.MUTED, true).apply {
            gravity = Gravity.CENTER; setPadding(dp(16), dp(8), dp(16), dp(8))
            setOnClickListener { count = 0; show() }
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(root)
        show()
    }

    private fun tap() {
        count++
        val t = targets[target]
        when {
            t > 0 && count == t -> buzz(400)
            count % 33 == 0 -> buzz(120)
            else -> buzz(15)
        }
        if (t > 0 && count > t) count = 1
        show()
    }

    private fun buzz(ms: Long) {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        runCatching { v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    private fun show() {
        phraseText.text = phrases[phrase]
        countText.text = "$count"
        val t = targets[target]
        targetText.text = if (t > 0) getString(R.string.tasbih_target, t) else getString(R.string.tasbih_free)
        getSharedPreferences("salah", MODE_PRIVATE).edit()
            .putInt("tasbihPhrase", phrase).putInt("tasbihTarget", target).putInt("tasbihCount", count).apply()
    }
}

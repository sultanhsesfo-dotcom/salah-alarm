package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Qibla direction: a compass that points to the Kaaba from the saved location. */
class QiblaActivity : Activity(), SensorEventListener {

    private lateinit var compass: CompassView
    private lateinit var info: TextView
    private var sm: SensorManager? = null
    private var qibla = 0f

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Ui.GREEN_DARK
        val p = Prefs(this)
        qibla = bearing(p.lat, p.lon, 21.4225, 39.8262).toFloat()
        val dp = { v: Int -> Ui.dp(this, v) }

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
        bar.addView(Ui.text(this, getString(R.string.qibla), 22f, Ui.GREEN_DARK, true))
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        root.addView(Ui.text(this, p.place, 14f, Ui.MUTED).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, 0) })
        compass = CompassView(this)
        root.addView(compass, LinearLayout.LayoutParams(dp(300), dp(300)).apply { topMargin = dp(24) })
        info = Ui.text(this, "", 18f, Ui.GREEN_DARK, true).apply { gravity = Gravity.CENTER }
        root.addView(info, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(20) })
        root.addView(Ui.text(this, getString(R.string.qibla_hint), 13f, Ui.MUTED).apply {
            gravity = Gravity.CENTER; setPadding(dp(8), dp(16), dp(8), 0)
        })
        setContentView(root)

        sm = getSystemService(SENSOR_SERVICE) as SensorManager
        if (sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) == null) {
            info.text = getString(R.string.qibla_no_sensor, String.format(Locale.US, "%.0f", qibla))
        }
        compass.update(0f, qibla)
    }

    override fun onResume() {
        super.onResume()
        sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
            sm?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onPause() { super.onPause(); sm?.unregisterListener(this) }

    private val rot = FloatArray(9)
    private val ori = FloatArray(3)
    private var smooth = 0f

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, e.values)
        SensorManager.getOrientation(rot, ori)
        val az = ((Math.toDegrees(ori[0].toDouble()) + 360) % 360).toFloat()
        // smooth the jitter, taking the 359 -> 0 wrap into account
        var d = az - smooth
        if (d > 180) d -= 360
        if (d < -180) d += 360
        smooth = (smooth + d * 0.15f + 360) % 360
        compass.update(smooth, qibla)
        var diff = qibla - smooth
        if (diff > 180) diff -= 360
        if (diff < -180) diff += 360
        info.text = if (kotlin.math.abs(diff) < 5) getString(R.string.qibla_facing)
            else getString(R.string.qibla_turn, String.format(Locale.US, "%.0f", qibla))
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    companion object {
        /** Initial great-circle bearing from point 1 to point 2, degrees from true north. */
        fun bearing(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
            val dl = Math.toRadians(lon2 - lon1)
            val y = sin(dl) * cos(p2)
            val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
            return (Math.toDegrees(atan2(y, x)) + 360) % 360
        }
    }
}

/** Simple compass dial with N mark and a gold arrow to the Qibla. */
class CompassView(c: Context) : View(c) {
    private var heading = 0f
    private var qibla = 0f
    private val dial = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GREEN; style = Paint.Style.STROKE; strokeWidth = 10f }
    private val north = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#C0392B"); textSize = 48f; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Ui.GOLD }
    private val kaaba = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D2B24") }

    fun update(heading: Float, qibla: Float) { this.heading = heading; this.qibla = qibla; invalidate() }

    override fun onDraw(cv: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = minOf(cx, cy) - 12f
        cv.drawCircle(cx, cy, r, dial)
        cv.drawCircle(cx, cy, r, ring)
        cv.save()
        cv.rotate(-heading, cx, cy)       // dial turns so N points to real north
        cv.drawText("N", cx, cy - r + 60f, north)
        cv.rotate(qibla, cx, cy)          // arrow to the Qibla
        val path = Path().apply {
            moveTo(cx, cy - r + 70f); lineTo(cx - 30f, cy); lineTo(cx + 30f, cy); close()
        }
        cv.drawPath(path, arrow)
        cv.drawRect(cx - 22f, cy - r + 22f, cx + 22f, cy - r + 66f, kaaba)
        cv.restore()
        cv.drawCircle(cx, cy, 14f, kaaba)
    }
}

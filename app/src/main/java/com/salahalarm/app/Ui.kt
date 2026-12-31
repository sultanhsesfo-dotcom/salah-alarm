package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Shared colours (light and dark), theme, bottom menu bar and small view helpers. */
object Ui {
    /** True while the dark theme is in use. Set by [applyTheme]. */
    var dark = false

    val GREEN_DARK = Color.parseColor("#0B3D2E")          // backgrounds (header, status bar)
    val GREEN: Int get() = if (dark) Color.parseColor("#2E9E72") else Color.parseColor("#14614A")
    val GOLD = Color.parseColor("#D4AF37")
    val BG: Int get() = if (dark) Color.parseColor("#0F1613") else Color.parseColor("#F3F5F2")
    val CARD: Int get() = if (dark) Color.parseColor("#1A2420") else Color.WHITE
    val TEXT: Int get() = if (dark) Color.parseColor("#E6EEE9") else Color.parseColor("#1D2B24")
    val MUTED: Int get() = if (dark) Color.parseColor("#94A39B") else Color.parseColor("#6B7A72")
    val NEXT_BG: Int get() = if (dark) Color.parseColor("#1E3A2E") else Color.parseColor("#E6F2EC")
    /** Titles and headings. */
    val TITLE: Int get() = if (dark) Color.parseColor("#A8E0C5") else Color.parseColor("#0B3D2E")
    val SUN_BG: Int get() = if (dark) Color.parseColor("#2A2418") else Color.parseColor("#FBF3E4")
    val SUN_TEXT: Int get() = if (dark) Color.parseColor("#F2C46B") else Color.parseColor("#8A5A00")
    val LATE = Color.parseColor("#E08A1E")

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    /** "LIGHT", "DARK" or "SYSTEM". */
    fun themeMode(c: Context) = c.getSharedPreferences("salah", Context.MODE_PRIVATE).getString("theme", "SYSTEM")!!

    /** Call at the start of every screen's onCreate, before super.onCreate. */
    fun applyTheme(a: Activity) {
        dark = when (themeMode(a)) {
            "DARK" -> true
            "LIGHT" -> false
            else -> (a.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }
        a.setTheme(if (dark) R.style.AppTheme_Dark else R.style.AppTheme)
        a.window.statusBarColor = GREEN_DARK
        a.window.navigationBarColor = CARD
    }

    fun rounded(c: Context, color: Int, radiusDp: Int = 16, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (strokeColor != null) setStroke(dp(c, 2), strokeColor)
        }

    fun gradient(c: Context): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(GREEN_DARK, Color.parseColor("#14614A"))).apply {
            cornerRadius = dp(c, 24).toFloat()
        }

    fun text(c: Context, s: String, sizeSp: Float, color: Int = TEXT, bold: Boolean = false) =
        TextView(c).apply {
            text = s
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }

    /** A white rounded card. */
    fun card(c: Context, padH: Int = 18, padV: Int = 14) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(c, CARD, 16)
        setPadding(dp(c, padH), dp(c, padV), dp(c, padH), dp(c, padV))
    }

    /** Wraps a view with small top/bottom spacing, for lists of cards. */
    fun spaced(c: Context, v: View, vertical: Int = 4) = LinearLayout(c).apply {
        setPadding(0, dp(c, vertical), 0, dp(c, vertical))
        addView(v, MATCH_PARENT, WRAP_CONTENT)
    }

    /** Screen title bar with an optional back arrow. */
    fun titleBar(a: Activity, title: String, back: Boolean): View {
        val bar = LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL }
        if (back) bar.addView(text(a, if (a.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL) "›" else "‹",
            30f, TITLE, true).apply { setPadding(dp(a, 4), 0, dp(a, 16), dp(a, 4)); setOnClickListener { a.finish() } })
        bar.addView(text(a, title, 22f, TITLE, true).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return bar
    }

    /** Standard scrolling column used by most screens. */
    fun column(c: Context) = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(BG)
        setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 24))
    }

    fun scroll(c: Context, content: View) = ScrollView(c).apply {
        setBackgroundColor(BG)
        isFillViewport = true
        addView(content, MATCH_PARENT, WRAP_CONTENT)
    }

    // ---------------- Bottom menu bar ----------------

    enum class Tab(val icon: String, val label: Int, val cls: Class<out Activity>) {
        HOME("🏠", R.string.tab_home, MainActivity::class.java),
        DUAS("🤲", R.string.tab_duas, DuaActivity::class.java),
        QURAN("📖", R.string.tab_quran, QuranActivity::class.java),
        RECORD("📅", R.string.tab_record, RecordActivity::class.java),
        MORE("☰", R.string.tab_more, MoreActivity::class.java)
    }

    /** The main screens: content above, menu bar fixed at the bottom. */
    fun screen(a: Activity, content: View, selected: Tab): View {
        val root = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(BG) }
        root.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(View(a).apply { setBackgroundColor(if (dark) Color.parseColor("#26332D") else Color.parseColor("#E1E6E3")) },
            LinearLayout.LayoutParams(MATCH_PARENT, 1))
        val bar = LinearLayout(a).apply { setBackgroundColor(CARD); setPadding(0, dp(a, 6), 0, dp(a, 6)) }
        for (t in Tab.values()) {
            val on = t == selected
            val item = LinearLayout(a).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setOnClickListener {
                    if (!on) {
                        a.startActivity(Intent(a, t.cls).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                        @Suppress("DEPRECATION") a.overridePendingTransition(0, 0)
                    }
                }
            }
            item.addView(text(a, t.icon, 20f, TEXT).apply {
                gravity = Gravity.CENTER
                alpha = if (on) 1f else 0.55f
                background = if (on) rounded(a, NEXT_BG, 14) else null
                setPadding(dp(a, 14), dp(a, 2), dp(a, 14), dp(a, 2))
            })
            item.addView(text(a, a.getString(t.label), 11f, if (on) GREEN else MUTED, on).apply { gravity = Gravity.CENTER })
            bar.addView(item, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return root
    }
}

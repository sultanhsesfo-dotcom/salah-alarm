package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.salahalarm.app.Content.objects
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.format.TextStyle
import java.time.temporal.ChronoField
import java.util.Locale

/** "More" tab: a grid of tools and learning sections. */
class MoreActivity : Activity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        val col = Ui.column(this)
        col.addView(Ui.titleBar(this, getString(R.string.tab_more), back = false))
        val items = listOf(
            Triple("⚙", R.string.settings, Intent(this, SettingsActivity::class.java)),
            Triple("📿", R.string.tasbih, Intent(this, TasbihActivity::class.java)),
            Triple("🧭", R.string.qibla, Intent(this, QiblaActivity::class.java)),
            Triple("🗓", R.string.islamic_calendar, Intent(this, CalendarActivity::class.java)),
            Triple("✨", R.string.names99, ContentActivity.intent(this, "names")),
            Triple("🕌", R.string.salah_guide, ContentActivity.intent(this, "salah")),
            Triple("🕋", R.string.umrah_guide, ContentActivity.intent(this, "umrah")),
            Triple("🐪", R.string.hajj_guide, ContentActivity.intent(this, "hajj")),
            Triple("💰", R.string.zakat, Intent(this, ZakatActivity::class.java)),
            Triple("🤝", R.string.greetings, ContentActivity.intent(this, "greetings")),
            Triple("📜", R.string.hadith, ContentActivity.intent(this, "hadith")),
        )
        var row: LinearLayout? = null
        items.forEachIndexed { i, (icon, label, intent) ->
            if (i % 2 == 0) {
                row = LinearLayout(this)
                col.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Ui.dp(this@MoreActivity, 10) })
            }
            val tile = Ui.card(this, 14, 18).apply {
                gravity = Gravity.CENTER
                setOnClickListener {
                    if (label == R.string.qibla && !Prefs(this@MoreActivity).hasLocation)
                        android.widget.Toast.makeText(this@MoreActivity, R.string.set_location_title, android.widget.Toast.LENGTH_LONG).show()
                    else startActivity(intent)
                }
                addView(Ui.text(this@MoreActivity, icon, 28f).apply { gravity = Gravity.CENTER })
                addView(Ui.text(this@MoreActivity, getString(label), 14f, Ui.TEXT, true).apply {
                    gravity = Gravity.CENTER; setPadding(0, Ui.dp(this@MoreActivity, 6), 0, 0)
                })
            }
            row!!.addView(tile, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                if (i % 2 == 0) marginEnd = Ui.dp(this@MoreActivity, 5) else marginStart = Ui.dp(this@MoreActivity, 5)
            })
            if (i % 2 == 0 && i == items.size - 1) row!!.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = Ui.dp(this@MoreActivity, 5) })
        }
        setContentView(Ui.screen(this, Ui.scroll(this, col), Ui.Tab.MORE))
    }
}

/** Shows one built-in list: 99 Names, greetings, hadith, or a step-by-step guide. */
class ContentActivity : Activity() {
    companion object {
        fun intent(c: Context, kind: String) = Intent(c, ContentActivity::class.java).putExtra("kind", kind)
    }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))
    private fun dp(v: Int) = Ui.dp(this, v)

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra("kind") ?: "names"
        val col = Ui.column(this)
        val title = when (kind) {
            "names" -> R.string.names99; "greetings" -> R.string.greetings; "hadith" -> R.string.hadith
            "salah" -> R.string.salah_guide; "umrah" -> R.string.umrah_guide; else -> R.string.hajj_guide
        }
        col.addView(Ui.titleBar(this, getString(title), back = true))
        val ta = Content.isTamil(this)
        when (kind) {
            "names" -> for (o in Content.load(this, "names.json").getJSONArray("names").objects()) {
                val card = Ui.card(this)
                val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                top.addView(badge("${o.getInt("n")}"))
                top.addView(Ui.text(this, o.getString("tl"), 15f, Ui.TEXT, true).apply { setPadding(dp(10), 0, 0, 0) },
                    LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                top.addView(Ui.text(this, o.getString("ar"), 24f, Ui.TITLE))
                card.addView(top)
                card.addView(Ui.text(this, if (ta) o.getString("ta") else o.getString("en"), 14f, Ui.MUTED).apply { setPadding(0, dp(6), 0, 0) })
                col.addView(Ui.spaced(this, card))
            }
            "greetings" -> for (o in Content.load(this, "greetings.json").getJSONArray("items").objects()) {
                val card = Ui.card(this)
                card.addView(arabic(o.getString("ar")))
                if (ta) card.addView(Ui.text(this, o.getString("tl_ta"), 15f, Ui.TITLE, true))
                card.addView(Ui.text(this, if (ta) o.getString("ta") else o.getString("en"), 14f, Ui.TEXT).apply { setPadding(0, dp(4), 0, 0) })
                card.addView(Ui.text(this, "🕒 " + (if (ta) o.getString("when_ta") else o.getString("when_en")), 12f, Ui.MUTED).apply { setPadding(0, dp(6), 0, 0) })
                val share = "${o.getString("ar")}\n${if (ta) o.getString("tl_ta") + "\n" else ""}${if (ta) o.getString("ta") else o.getString("en")}"
                card.setOnLongClickListener { Content.share(this, share); true }
                col.addView(Ui.spaced(this, card))
            }
            "hadith" -> Content.load(this, "hadith.json").getJSONArray("items").objects().forEachIndexed { i, o ->
                val card = Ui.card(this)
                val body = if (ta) o.getString("ta") else o.getString("en")
                card.addView(badge("${i + 1}"))
                card.addView(Ui.text(this, body, 15f, Ui.TEXT).apply { setPadding(0, dp(8), 0, 0); setLineSpacing(dp(3).toFloat(), 1f) })
                card.addView(Ui.text(this, getString(R.string.source_is, o.getString("ref")), 12f, Ui.GREEN).apply { setPadding(0, dp(6), 0, 0) })
                card.setOnLongClickListener { Content.share(this, "$body\n(${o.getString("ref")})\n— ${getString(R.string.app_name)}"); true }
                col.addView(Ui.spaced(this, card))
            }
            else -> Content.load(this, "guides.json").getJSONArray(kind).objects().forEachIndexed { i, o ->
                val card = Ui.card(this)
                val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                top.addView(badge("${i + 1}"))
                top.addView(Ui.text(this, if (ta) o.getString("ta") else o.getString("en"), 16f, Ui.TITLE, true).apply { setPadding(dp(10), 0, 0, 0) })
                card.addView(top)
                card.addView(Ui.text(this, if (ta) o.getString("body_ta") else o.getString("body_en"), 14f, Ui.TEXT).apply {
                    setPadding(0, dp(8), 0, 0); setLineSpacing(dp(3).toFloat(), 1f)
                })
                col.addView(Ui.spaced(this, card))
            }
        }
        val note = if (kind == "greetings" || kind == "hadith") R.string.long_press_share else R.string.content_note
        col.addView(Ui.text(this, getString(note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(12), dp(4), 0) })
        setContentView(Ui.scroll(this, col))
    }

    private fun badge(t: String) = Ui.text(this, t, 12f, Ui.GREEN, true).apply {
        gravity = Gravity.CENTER; minWidth = dp(30)
        background = Ui.rounded(this@ContentActivity, Ui.NEXT_BG, 14); setPadding(dp(8), dp(3), dp(8), dp(3))
    }

    private fun arabic(t: String) = Ui.text(this, t, Content.arabicSize(this), Ui.TEXT).apply {
        gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL; setPadding(0, 0, 0, dp(6))
    }
}

/** Zakat calculator: the person enters today's gold or silver price; nisab 85 g gold or 595 g silver; zakat 2.5%. */
class ZakatActivity : Activity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))
    private fun dp(v: Int) = Ui.dp(this, v)
    private val fields = LinkedHashMap<Int, EditText>()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        val col = Ui.column(this)
        col.addView(Ui.titleBar(this, getString(R.string.zakat), back = true))
        col.addView(Ui.text(this, getString(R.string.zakat_intro), 13f, Ui.MUTED).apply { setPadding(0, dp(4), 0, dp(10)) })

        val price = Ui.card(this)
        price.addView(Ui.text(this, getString(R.string.zakat_prices), 15f, Ui.TITLE, true))
        for (r in listOf(R.string.gold_price, R.string.silver_price)) price.addView(field(r))
        col.addView(Ui.spaced(this, price))

        val assets = Ui.card(this)
        assets.addView(Ui.text(this, getString(R.string.zakat_assets), 15f, Ui.TITLE, true))
        for (r in listOf(R.string.z_cash, R.string.z_gold_g, R.string.z_silver_g, R.string.z_business, R.string.z_owed)) assets.addView(field(r))
        assets.addView(Ui.text(this, getString(R.string.zakat_debts), 15f, Ui.TITLE, true).apply { setPadding(0, dp(12), 0, 0) })
        assets.addView(field(R.string.z_debts))
        col.addView(Ui.spaced(this, assets))

        val result = Ui.card(this).apply { background = Ui.rounded(this@ZakatActivity, Ui.NEXT_BG, 16) }
        val out = Ui.text(this, getString(R.string.zakat_enter), 15f, Ui.TEXT).apply { setLineSpacing(dp(4).toFloat(), 1f) }
        result.addView(out)
        col.addView(Ui.spaced(this, result, 8))
        col.addView(Ui.text(this, getString(R.string.zakat_note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(8), dp(4), 0) })

        val watcher = object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable?) { out.text = calc() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        }
        fields.values.forEach { it.addTextChangedListener(watcher) }
        setContentView(Ui.scroll(this, col))
    }

    private fun field(label: Int): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(8), 0, 0) }
        box.addView(Ui.text(this, getString(label), 13f, Ui.MUTED))
        val e = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Ui.TEXT); setHintTextColor(Ui.MUTED); hint = "0"
            setSingleLine()
        }
        fields[label] = e
        box.addView(e, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        return box
    }

    private fun v(id: Int) = fields[id]?.text?.toString()?.toDoubleOrNull() ?: 0.0
    private fun money(d: Double) = String.format(Locale.US, "%,.3f", d)

    private fun calc(): String {
        val gold = v(R.string.gold_price); val silver = v(R.string.silver_price)
        if (gold <= 0 && silver <= 0) return getString(R.string.zakat_enter)
        val wealth = v(R.string.z_cash) + v(R.string.z_gold_g) * gold + v(R.string.z_silver_g) * silver +
            v(R.string.z_business) + v(R.string.z_owed) - v(R.string.z_debts)
        // Nisab: the lower of the two thresholds that has a price entered (silver is lower and safer for the poor).
        val nisabs = listOfNotNull(if (gold > 0) 85 * gold else null, if (silver > 0) 595 * silver else null)
        val nisab = nisabs.min()
        val lines = StringBuilder()
        lines.append(getString(R.string.z_total, money(wealth))).append('\n')
        lines.append(getString(R.string.z_nisab, money(nisab))).append('\n')
        if (wealth >= nisab && wealth > 0) lines.append(getString(R.string.z_due, money(wealth * 0.025)))
        else lines.append(getString(R.string.z_not_due))
        return lines.toString()
    }
}

/** Islamic calendar: Hijri month grid, special days with their history and the Sunnah acts, with sources. */
class CalendarActivity : Activity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))
    private fun dp(v: Int) = Ui.dp(this, v)
    private lateinit var col: LinearLayout
    private var shown: HijrahDate = HijrahDate.now()

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        shown = Hijri.date(this, LocalDate.now()).with(ChronoField.DAY_OF_MONTH, 1)
        col = Ui.column(this)
        setContentView(Ui.scroll(this, col))
        render()
    }

    private val events get() = Content.load(this, "events.json").getJSONArray("events").objects()
    private val ta get() = Content.isTamil(this)

    private fun monthName(m: Int) = resources.getStringArray(R.array.hijri_months)[m - 1]

    private fun render() {
        col.removeAllViews()
        col.addView(Ui.titleBar(this, getString(R.string.islamic_calendar), back = true))
        val m = Hijri.month(shown); val y = shown.get(ChronoField.YEAR)

        val nav = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(8)) }
        nav.addView(arrow("‹") { shown = shown.minus(1, java.time.temporal.ChronoUnit.MONTHS); render() })
        nav.addView(Ui.text(this, "${monthName(m)} $y", 18f, Ui.TITLE, true).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        nav.addView(arrow("›") { shown = shown.plus(1, java.time.temporal.ChronoUnit.MONTHS); render() })
        col.addView(nav)

        // Month grid (Hijri day big, Gregorian day small).
        val grid = Ui.card(this, 8, 10)
        val names = LinearLayout(this)
        val first = LocalDate.from(shown).minusDays(Hijri.adjust(this).toLong())
        val days = shown.lengthOfMonth()
        for (d in listOf(java.time.DayOfWeek.SUNDAY) + java.time.DayOfWeek.values().filter { it != java.time.DayOfWeek.SUNDAY }.toList())
            names.addView(Ui.text(this, d.getDisplayName(TextStyle.NARROW, resources.configuration.locales[0]), 11f, Ui.MUTED, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        grid.addView(names)
        val today = LocalDate.now()
        val special = events.filter { it.getInt("m") == m && it.getInt("d") > 0 }.map { it.getInt("d") }.toSet()
        val lead = first.dayOfWeek.value % 7
        var row = LinearLayout(this)
        for (cell in 0 until lead + days) {
            if (cell % 7 == 0) { row = LinearLayout(this); grid.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, dp(46))) }
            val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
            if (cell >= lead) {
                val hd = cell - lead + 1
                val g = first.plusDays((hd - 1).toLong())
                val white = hd in 13..15
                box.background = when {
                    g == today -> Ui.rounded(this, Ui.GREEN, 12)
                    hd in special || (m == 9) -> Ui.rounded(this, Ui.NEXT_BG, 12)
                    else -> null
                }
                val fg = if (g == today) android.graphics.Color.WHITE else Ui.TEXT
                box.addView(Ui.text(this, "$hd", 15f, fg, hd in special || g == today).apply { gravity = Gravity.CENTER })
                box.addView(Ui.text(this, "${g.dayOfMonth}" + if (white) " ○" else "", 9f, if (g == today) android.graphics.Color.WHITE else Ui.MUTED).apply { gravity = Gravity.CENTER })
            }
            row.addView(box, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { setMargins(dp(2), dp(2), dp(2), dp(2)) })
        }
        col.addView(grid)
        col.addView(Ui.text(this, getString(R.string.cal_legend), 11f, Ui.MUTED).apply { setPadding(dp(4), dp(6), 0, dp(8)) })

        // This month's special days.
        val mine = events.filter { it.getInt("m") == m }
        if (mine.isEmpty()) col.addView(Ui.text(this, getString(R.string.no_special_days), 14f, Ui.MUTED).apply { setPadding(dp(4), dp(6), 0, dp(6)) })
        for (e in mine) col.addView(Ui.spaced(this, eventCard(e, first), 5))

        val w = Content.load(this, "events.json").getJSONObject("weekly")
        col.addView(Ui.spaced(this, Ui.card(this).apply {
            addView(Ui.text(this@CalendarActivity, getString(R.string.every_week), 15f, Ui.TITLE, true))
            addView(Ui.text(this@CalendarActivity, if (ta) w.getString("ta") else w.getString("en"), 14f, Ui.TEXT).apply { setPadding(0, dp(6), 0, 0) })
        }, 5))

        // All special days of the year.
        col.addView(Ui.text(this, getString(R.string.whole_year).uppercase(), 12f, Ui.GREEN, true).apply { setPadding(dp(4), dp(16), 0, dp(4)) })
        for (e in events.filter { it.getInt("m") != m }) {
            val label = (if (e.getInt("d") > 0) "${e.getInt("d")} " else "") + monthName(e.getInt("m"))
            val r = Ui.card(this, 16, 12).apply {
                addView(Ui.text(this@CalendarActivity, if (ta) e.getString("ta") else e.getString("en"), 14f, Ui.TEXT, true))
                addView(Ui.text(this@CalendarActivity, label, 12f, Ui.MUTED))
                setOnClickListener {
                    shown = shown.with(ChronoField.MONTH_OF_YEAR, e.getInt("m").toLong()); render()
                }
            }
            col.addView(Ui.spaced(this, r, 3))
        }
        col.addView(Ui.text(this, getString(R.string.cal_note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(12), dp(4), 0) })
    }

    private fun eventCard(e: org.json.JSONObject, first: LocalDate): View {
        val card = Ui.card(this)
        val d = e.getInt("d")
        val dateLine = if (d > 0) "$d ${monthName(e.getInt("m"))} · " +
            first.plusDays((d - 1).toLong()).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", resources.configuration.locales[0]))
        else getString(R.string.whole_month)
        card.addView(Ui.text(this, dateLine, 12f, Ui.GREEN, true))
        card.addView(Ui.text(this, if (ta) e.getString("ta") else e.getString("en"), 17f, Ui.TITLE, true).apply { setPadding(0, dp(2), 0, dp(4)) })
        card.addView(label(getString(R.string.history)))
        card.addView(body(if (ta) e.getString("hist_ta") else e.getString("hist_en")))
        card.addView(label(getString(R.string.sunnah_acts)))
        card.addView(body(if (ta) e.getString("do_ta") else e.getString("do_en")))
        card.addView(Ui.text(this, getString(R.string.source_is, e.getString("ref")), 12f, Ui.GREEN).apply { setPadding(0, dp(8), 0, 0) })
        return card
    }

    private fun label(t: String) = Ui.text(this, t.uppercase(), 11f, Ui.MUTED, true).apply { setPadding(0, dp(8), 0, dp(2)) }
    private fun body(t: String) = Ui.text(this, t, 14f, Ui.TEXT).apply { setLineSpacing(dp(3).toFloat(), 1f) }
    private fun arrow(t: String, onClick: () -> Unit): TextView = Ui.text(this, t, 26f, Ui.GREEN, true).apply {
        setPadding(dp(16), 0, dp(16), dp(4)); setOnClickListener { onClick() }
    }
}

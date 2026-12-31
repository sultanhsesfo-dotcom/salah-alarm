package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import com.salahalarm.app.Content.objects
import org.json.JSONArray
import org.json.JSONObject

/**
 * Quran: list of 114 surahs (with last read, bookmarks and search), and a reader
 * with Arabic (Tanzil simple text) and English meaning (Pickthall, public domain).
 */
class QuranActivity : Activity() {

    private var surah = 0          // 0 = list screen
    private var startAyah = 1

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun sp() = getSharedPreferences("salah", Context.MODE_PRIVATE)
    private fun surahs() = Content.load(this, "quran.json").getJSONArray("surahs")

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        surah = intent.getIntExtra("surah", 0)
        startAyah = intent.getIntExtra("ayah", 1)
        if (surah == 0) showList() else showReader()
    }

    override fun onResume() {
        super.onResume()
        if (surah == 0) showList()
    }

    private fun open(s: Int, a: Int) =
        startActivity(Intent(this, QuranActivity::class.java).putExtra("surah", s).putExtra("ayah", a))

    // ---------------- Surah list ----------------

    private var query = ""

    private fun showList() {
        val col = Ui.column(this)
        col.addView(Ui.titleBar(this, getString(R.string.tab_quran), back = false))
        col.addView(Ui.text(this, getString(R.string.quran_sub), 12f, Ui.MUTED).apply { setPadding(0, dp(2), 0, dp(10)) })

        val last = sp().getString("lastRead", null)
        if (last != null) {
            val (s, a) = last.split(":").map { it.toInt() }
            val o = surahs().getJSONObject(s - 1)
            col.addView(Ui.card(this).apply {
                background = Ui.gradient(this@QuranActivity)
                addView(Ui.text(this@QuranActivity, getString(R.string.continue_reading), 12f, android.graphics.Color.WHITE).apply { alpha = 0.8f })
                addView(Ui.text(this@QuranActivity, "${o.getString("tl")} · ${getString(R.string.ayah_n, a)}", 18f, android.graphics.Color.WHITE, true))
                setOnClickListener { open(s, a) }
            })
        }

        val search = EditText(this).apply {
            hint = getString(R.string.search_quran)
            setText(query); setSingleLine()
            setTextColor(Ui.TEXT); setHintTextColor(Ui.MUTED)
            background = Ui.rounded(this@QuranActivity, Ui.CARD, 24)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        col.addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { query = s.toString(); fill(list) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        fill(list)
        setContentView(Ui.screen(this, Ui.scroll(this, col), Ui.Tab.QURAN))
    }

    private fun fill(list: LinearLayout) {
        list.removeAllViews()
        val q = query.trim().lowercase()
        val all = surahs()

        if (q.isEmpty()) {
            val marks = Content.all(this, "bookmarks").map { it.split(":").map(String::toInt) }.sortedWith(compareBy({ it[0] }, { it[1] }))
            if (marks.isNotEmpty()) {
                list.addView(section(getString(R.string.bookmarks)))
                for ((s, a) in marks) list.addView(Ui.spaced(this, row("🔖", "${all.getJSONObject(s - 1).getString("tl")} $s:$a", null) { open(s, a) }, 3))
            }
            list.addView(section(getString(R.string.surahs)))
            for (i in 0 until all.length()) {
                val o = all.getJSONObject(i)
                list.addView(Ui.spaced(this, surahRow(o), 3))
            }
            return
        }

        // Search by surah name or number first, then inside the English meaning.
        val names = (0 until all.length()).map { all.getJSONObject(it) }.filter {
            it.getString("tl").lowercase().contains(q) || it.getString("en").lowercase().contains(q) ||
                it.getString("ar").contains(q) || it.getInt("n").toString() == q
        }
        for (o in names) list.addView(Ui.spaced(this, surahRow(o), 3))
        if (q.length < 3) return
        list.addView(section(getString(R.string.in_meaning)))
        var hits = 0
        loop@ for (i in 0 until all.length()) {
            val o = all.getJSONObject(i); val v = o.getJSONArray("v")
            for (j in 0 until v.length()) {
                val ar = v.getJSONArray(j)
                if (ar.getString(1).lowercase().contains(q) || ar.getString(0).contains(q)) {
                    val s = o.getInt("n")
                    list.addView(Ui.spaced(this, row("", "${o.getString("tl")} $s:${j + 1}", ar.getString(1)) { open(s, j + 1) }, 3))
                    if (++hits >= 60) break@loop
                }
            }
        }
        if (hits == 0 && names.isEmpty()) list.addView(Ui.text(this, getString(R.string.nothing_found), 14f, Ui.MUTED).apply { setPadding(dp(4), dp(10), 0, 0) })
    }

    private fun section(t: String) = Ui.text(this, t.uppercase(), 12f, Ui.GREEN, true).apply { setPadding(dp(4), dp(16), 0, dp(4)) }

    private fun surahRow(o: JSONObject): View {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@QuranActivity, Ui.CARD, 14)
            setPadding(dp(14), dp(12), dp(16), dp(12))
            setOnClickListener { open(o.getInt("n"), 1) }
        }
        row.addView(Ui.text(this, "${o.getInt("n")}", 13f, Ui.GREEN, true).apply {
            gravity = Gravity.CENTER; background = Ui.rounded(this@QuranActivity, Ui.NEXT_BG, 18)
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        val mid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0) }
        mid.addView(Ui.text(this, o.getString("tl"), 15f, Ui.TEXT, true))
        val place = if (o.getString("place").startsWith("Madin")) getString(R.string.madani) else getString(R.string.makki)
        mid.addView(Ui.text(this, "${o.getString("en")} · $place · ${getString(R.string.ayahs_n, o.getJSONArray("v").length())}", 12f, Ui.MUTED))
        row.addView(mid, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(Ui.text(this, o.getString("ar"), 20f, Ui.TITLE))
        return row
    }

    private fun row(icon: String, title: String, sub: String?, onClick: () -> Unit): View {
        val box = Ui.card(this, 16, 12).apply { setOnClickListener { onClick() } }
        box.addView(Ui.text(this, if (icon.isEmpty()) title else "$icon  $title", 14f, Ui.TEXT, true))
        if (sub != null) box.addView(Ui.text(this, sub, 13f, Ui.MUTED).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
        return box
    }

    // ---------------- Reader ----------------

    private lateinit var verses: JSONArray
    private lateinit var info: JSONObject

    private fun showReader() {
        info = surahs().getJSONObject(surah - 1)
        verses = info.getJSONArray("v")
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BG) }
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(8)) }
        top.addView(Ui.titleBar(this, "$surah. ${info.getString("tl")}", back = true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        top.addView(pill("A−") { Content.setArabicSize(this, Content.arabicSize(this) - 2); adapter.notifyDataSetChanged() })
        top.addView(pill("A+") { Content.setArabicSize(this, Content.arabicSize(this) + 2); adapter.notifyDataSetChanged() },
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6) })
        root.addView(top)

        val list = ListView(this).apply {
            divider = null; dividerHeight = 0
            setPadding(dp(12), 0, dp(12), dp(16)); clipToPadding = false
            selector = android.graphics.drawable.ColorDrawable(0)
            adapter = this@QuranActivity.adapter
            setOnScrollListener(object : AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: AbsListView?, s: Int) {}
                override fun onScroll(v: AbsListView?, first: Int, count: Int, total: Int) {
                    val ayah = (first - header).coerceAtLeast(0) + 1
                    sp().edit().putString("lastRead", "$surah:${ayah.coerceAtMost(verses.length())}").apply()
                }
            })
        }
        root.addView(list, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        setContentView(root)
        if (startAyah > 1) list.setSelection(startAyah - 1 + header)
    }

    /** Surahs except At-Tawbah (9) begin with Bismillah, shown as a header (Al-Fatiha has it as ayah 1). */
    private val header get() = if (surah != 1 && surah != 9) 1 else 0

    private fun pill(t: String, onClick: () -> Unit) = Ui.text(this, t, 14f, Ui.GREEN, true).apply {
        background = Ui.rounded(this@QuranActivity, Ui.NEXT_BG, 16)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { onClick() }
    }

    private val adapter = object : BaseAdapter() {
        override fun getCount() = verses.length() + header
        override fun getItem(p: Int) = p
        override fun getItemId(p: Int) = p.toLong()
        override fun getView(p: Int, convert: View?, parent: ViewGroup?): View {
            if (p < header) return Ui.spaced(this@QuranActivity, Ui.text(this@QuranActivity, Content.load(this@QuranActivity, "quran.json").getString("bismillah"), Content.arabicSize(this@QuranActivity), Ui.TITLE).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(8))
            }, 6)
            val a = p - header + 1
            return Ui.spaced(this@QuranActivity, ayahCard(a), 5)
        }
    }

    private fun ayahCard(a: Int): View {
        val v = verses.getJSONArray(a - 1)
        val card = Ui.card(this)
        val key = "$surah:$a"
        val head = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        head.addView(Ui.text(this, key, 12f, Ui.GREEN, true).apply {
            background = Ui.rounded(this@QuranActivity, Ui.NEXT_BG, 12); setPadding(dp(10), dp(3), dp(10), dp(3))
        })
        head.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        val marked = Content.has(this, "bookmarks", key)
        head.addView(icon(if (marked) "🔖" else "🏷") {
            Content.toggle(this, "bookmarks", key); adapter.notifyDataSetChanged()
        })
        val text = "${v.getString(0)}\n\n${v.getString(1)}\n\n(${getString(R.string.quran_ref, info.getString("tl"), surah, a)})"
        head.addView(icon("⧉") { Content.copy(this, text) })
        head.addView(icon("↗") { Content.share(this, text + "\n— " + getString(R.string.app_name)) })
        card.addView(head)
        card.addView(Ui.text(this, v.getString(0), Content.arabicSize(this) + 2, Ui.TEXT).apply {
            gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(8).toFloat(), 1f); setPadding(0, dp(10), 0, dp(10))
        })
        card.addView(Ui.text(this, v.getString(1), 15f, Ui.MUTED).apply { setLineSpacing(dp(3).toFloat(), 1f) })
        return card
    }

    private fun icon(t: String, onClick: () -> Unit) = Ui.text(this, t, 17f, Ui.GREEN).apply {
        setPadding(dp(10), dp(4), dp(10), dp(4))
        setOnClickListener { onClick() }
    }
}

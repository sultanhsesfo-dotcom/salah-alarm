package com.salahalarm.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.salahalarm.app.Content.objects
import org.json.JSONObject

/**
 * Duas (Hisn al-Muslim): groups → chapters → duas.
 * Each dua: Arabic, Tamil transliteration, meaning (Tamil or English), source; favourite, copy, share, audio with repeat.
 */
class DuaActivity : Activity() {

    private lateinit var col: LinearLayout
    private var chapterId = -1
    private var favourites = false
    private var query = ""

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Lang.wrap(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        Ui.applyTheme(this)
        super.onCreate(savedInstanceState)
        chapterId = intent.getIntExtra("chapter", -1)
        favourites = intent.getBooleanExtra("favourites", false)
        col = Ui.column(this)
        val scroll = Ui.scroll(this, col)
        setContentView(if (chapterId < 0 && !favourites) Ui.screen(this, scroll, Ui.Tab.DUAS) else scroll)
        render()
    }

    override fun onPause() { super.onPause(); RepeatPlayer.stop() }

    private fun dp(v: Int) = Ui.dp(this, v)
    private fun groups() = Content.load(this, "duas.json").getJSONArray("groups").objects()

    private fun render() {
        col.removeAllViews()
        when {
            favourites -> renderDuas(getString(R.string.favourites), favouriteItems(), back = true)
            chapterId >= 0 -> {
                val ch = groups().flatMap { it.getJSONArray("cats").objects() }.first { it.getInt("id") == chapterId }
                renderDuas(Content.tr(this, ch), ch.getJSONArray("items").objects().mapIndexed { j, o -> Triple(chapterId, j, o) }, back = true)
            }
            else -> renderHome()
        }
    }

    // ---------------- Home: search, favourites, groups and chapters ----------------

    private fun renderHome() {
        col.addView(Ui.titleBar(this, getString(R.string.tab_duas), back = false))
        col.addView(Ui.text(this, getString(R.string.duas_sub), 13f, Ui.MUTED).apply { setPadding(0, dp(2), 0, dp(10)) })

        val search = EditText(this).apply {
            hint = getString(R.string.search_duas)
            setText(query)
            setSingleLine()
            setTextColor(Ui.TEXT); setHintTextColor(Ui.MUTED)
            background = Ui.rounded(this@DuaActivity, Ui.CARD, 24)
            setPadding(dp(18), dp(12), dp(18), dp(12))
        }
        col.addView(search, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(list)
        search.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { query = s.toString(); fillHome(list) }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        fillHome(list)
    }

    private fun fillHome(list: LinearLayout) {
        list.removeAllViews()
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            val n = Content.all(this, "favDuas").size
            list.addView(Ui.spaced(this, chapterRow("★ " + getString(R.string.favourites), n) {
                startActivity(Intent(this, DuaActivity::class.java).putExtra("favourites", true))
            }), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(10) })
        }
        for (g in groups()) {
            val cats = g.getJSONArray("cats").objects().filter { c ->
                q.isEmpty() || c.getString("en").lowercase().contains(q) || c.getString("ta").contains(q) ||
                    c.getJSONArray("items").objects().any { it.optString("en").lowercase().contains(q) || it.optString("ta").contains(q) }
            }
            if (cats.isEmpty()) continue
            list.addView(Ui.text(this, Content.tr(this, g).uppercase(), 12f, Ui.GREEN, true).apply { setPadding(dp(4), dp(16), 0, dp(4)) })
            for (c in cats) list.addView(Ui.spaced(this, chapterRow(Content.tr(this, c), c.getJSONArray("items").length()) {
                startActivity(Intent(this, DuaActivity::class.java).putExtra("chapter", c.getInt("id")))
            }, 3))
        }
    }

    private fun chapterRow(title: String, count: Int, onClick: () -> Unit): View {
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.rounded(this@DuaActivity, Ui.CARD, 14)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            setOnClickListener { onClick() }
        }
        row.addView(Ui.text(this, title, 15f, Ui.TEXT, true), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(Ui.text(this, "$count", 13f, Ui.MUTED).apply {
            background = Ui.rounded(this@DuaActivity, Ui.NEXT_BG, 12); setPadding(dp(10), dp(2), dp(10), dp(2))
        })
        return row
    }

    // ---------------- A chapter (or favourites): the dua cards ----------------

    private fun favouriteItems(): List<Triple<Int, Int, JSONObject>> {
        val fav = Content.all(this, "favDuas")
        return groups().flatMap { it.getJSONArray("cats").objects() }.flatMap { c ->
            val id = c.getInt("id")
            c.getJSONArray("items").objects().mapIndexedNotNull { j, o -> if ("${id}_$j" in fav) Triple(id, j, o) else null }
        }
    }

    private fun renderDuas(title: String, items: List<Triple<Int, Int, JSONObject>>, back: Boolean) {
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        bar.addView(Ui.titleBar(this, title, back), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(pill("A−") { Content.setArabicSize(this, Content.arabicSize(this) - 2); render() })
        bar.addView(pill("A+") { Content.setArabicSize(this, Content.arabicSize(this) + 2); render() },
            LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(6) })
        col.addView(bar)
        if (items.isEmpty()) col.addView(Ui.text(this, getString(R.string.no_favourites), 14f, Ui.MUTED).apply {
            setPadding(0, dp(24), 0, 0); gravity = Gravity.CENTER })
        items.forEachIndexed { k, (cid, j, o) -> col.addView(Ui.spaced(this, duaCard(cid, j, o, k + 1), 6)) }
        col.addView(Ui.text(this, getString(R.string.dua_note), 12f, Ui.MUTED).apply { setPadding(dp(4), dp(12), dp(4), 0) })
    }

    private fun pill(t: String, onClick: () -> Unit) = Ui.text(this, t, 14f, Ui.GREEN, true).apply {
        background = Ui.rounded(this@DuaActivity, Ui.NEXT_BG, 16)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { onClick() }
    }

    private fun duaCard(cid: Int, j: Int, o: JSONObject, n: Int): View {
        val card = Ui.card(this)
        val key = "${cid}_$j"
        val tamil = Content.isTamil(this)

        card.addView(Ui.text(this, "$n", 12f, Ui.MUTED, true))
        card.addView(Ui.text(this, o.getString("ar"), Content.arabicSize(this), Ui.TEXT).apply {
            gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL
            setLineSpacing(dp(6).toFloat(), 1f); setPadding(0, dp(4), 0, dp(8))
        })
        val count = o.optInt("count", 1)
        if (count > 1) card.addView(Ui.text(this, getString(R.string.repeat_times, count), 12f, Ui.LATE, true))

        if (tamil && o.has("tl_ta")) {
            card.addView(label(getString(R.string.transliteration)))
            card.addView(Ui.text(this, o.getString("tl_ta"), 15f, Ui.TITLE, true).apply { setLineSpacing(dp(3).toFloat(), 1f) })
        }
        val meaning = if (tamil) o.optString("ta") else o.optString("en")
        if (meaning.isNotEmpty()) {
            card.addView(label(getString(R.string.meaning)))
            card.addView(Ui.text(this, meaning, 15f, Ui.TEXT).apply { setLineSpacing(dp(3).toFloat(), 1f) })
        }
        if (o.has("ref")) card.addView(Ui.text(this, getString(R.string.source_is, o.getString("ref")), 12f, Ui.GREEN).apply { setPadding(0, dp(8), 0, 0) })
        else if (o.has("src_ar")) {
            card.addView(label(getString(R.string.source_arabic)))
            card.addView(Ui.text(this, o.getString("src_ar"), 13f, Ui.MUTED).apply { gravity = Gravity.END; textDirection = View.TEXT_DIRECTION_RTL })
        }

        // Actions
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0) }
        val fav = Content.has(this, "favDuas", key)
        actions.addView(action(if (fav) "★" else "☆") { Content.toggle(this, "favDuas", key); render() })
        val shareText = buildString {
            append(o.getString("ar").trim())
            if (tamil && o.has("tl_ta")) append("\n\n").append(o.getString("tl_ta"))
            if (meaning.isNotEmpty()) append("\n\n").append(meaning)
            if (o.has("ref")) append("\n(").append(o.getString("ref")).append(")")
            append("\n— ").append(getString(R.string.app_name))
        }
        actions.addView(action(getString(R.string.copy)) { Content.copy(this, shareText) })
        actions.addView(action(getString(R.string.share)) { Content.share(this, shareText) })

        // Audio with repeat (only when a recording is included for this dua)
        val audio = "dua_audio/$key.mp3"
        if (RepeatPlayer.exists(this, audio)) {
            val on = RepeatPlayer.playing == audio
            actions.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
            val n = RepeatPlayer.repeatCount(this)
            actions.addView(action("🔁 " + (if (n == 0) "∞" else "×$n")) {
                val i = RepeatPlayer.COUNTS.indexOf(RepeatPlayer.repeatCount(this))
                RepeatPlayer.setRepeatCount(this, RepeatPlayer.COUNTS[(i + 1) % RepeatPlayer.COUNTS.size]); render()
            })
            actions.addView(action(if (on) "■" else "▶") {
                if (on) RepeatPlayer.stop() else RepeatPlayer.play(this, audio) { runOnUiThread { render() } }
            })
        }
        card.addView(actions)
        return card
    }

    private fun label(t: String) = Ui.text(this, t.uppercase(), 11f, Ui.MUTED, true).apply { setPadding(0, dp(10), 0, dp(2)) }

    private fun action(t: String, onClick: () -> Unit): TextView = Ui.text(this, t, 14f, Ui.GREEN, true).apply {
        background = Ui.rounded(this@DuaActivity, Ui.NEXT_BG, 16)
        setPadding(dp(14), dp(7), dp(14), dp(7))
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }
}

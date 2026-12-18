package com.salahalarm.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** App language: follows the phone, or a language picked in Settings. */
object Lang {
    /** Language tags offered, with their names written in their own script. "" = phone language. */
    val TAGS = listOf("", "en", "ar", "ta", "ur", "hi", "ml", "bn", "id", "ms", "tr", "fr")
    val NATIVE = listOf("", "English", "العربية", "தமிழ்", "اردو", "हिन्दी", "മലയാളം", "বাংলা",
        "Bahasa Indonesia", "Bahasa Melayu", "Türkçe", "Français")

    private fun prefs(c: Context) = c.getSharedPreferences("salah", Context.MODE_PRIVATE)

    fun current(c: Context): String =
        if (Build.VERSION.SDK_INT >= 33) {
            val l = c.getSystemService(LocaleManager::class.java).applicationLocales
            if (l.isEmpty) "" else l[0].language.let { if (it == "in") "id" else it }
        } else prefs(c).getString("lang", "") ?: ""

    fun set(c: Context, tag: String) {
        if (Build.VERSION.SDK_INT >= 33) {
            // Android 13+: the system keeps it, and it shows in Settings > Apps > App languages
            c.getSystemService(LocaleManager::class.java).applicationLocales =
                if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag)
        } else prefs(c).edit().putString("lang", tag).apply()
    }

    /** Wraps a context in the chosen language (Android 12 and older; 13+ is handled by the system). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = prefs(base).getString("lang", "") ?: ""
        if (tag.isEmpty()) return base
        val loc = Locale.forLanguageTag(tag)
        Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return base.createConfigurationContext(cfg)
    }
}

package com.salahalarm.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** App language: English or Tamil, chosen by the person (never taken from the phone automatically). */
object Lang {
    val TAGS = listOf("en", "ta")
    val NATIVE = listOf("English", "தமிழ்")

    private fun prefs(c: Context) = c.getSharedPreferences("salah", Context.MODE_PRIVATE)

    fun current(c: Context): String {
        val tag = if (Build.VERSION.SDK_INT >= 33) {
            val l = c.getSystemService(LocaleManager::class.java).applicationLocales
            if (l.isEmpty) "en" else l[0].language
        } else prefs(c).getString("lang", "en") ?: "en"
        return if (tag in TAGS) tag else "en"
    }

    fun set(c: Context, tag: String) {
        prefs(c).edit().putString("lang", tag).putBoolean("languageChosen", true).apply()
        if (Build.VERSION.SDK_INT >= 33) {
            c.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        }
    }

    /** Android 13+: make sure the app is never left on the phone language. */
    fun ensureSet(c: Context) {
        if (Build.VERSION.SDK_INT >= 33) {
            val lm = c.getSystemService(LocaleManager::class.java)
            val l = lm.applicationLocales
            if (l.isEmpty || l[0].language !in TAGS) {
                lm.applicationLocales = LocaleList.forLanguageTags(prefs(c).getString("lang", "en") ?: "en")
            }
        }
    }

    /** Wraps a context in the chosen language (Android 12 and older; 13+ is handled by the system). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= 33) return base
        val tag = prefs(base).getString("lang", "en") ?: "en"
        val loc = Locale.forLanguageTag(tag)
        Locale.setDefault(loc)
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        cfg.setLayoutDirection(loc)
        return base.createConfigurationContext(cfg)
    }
}

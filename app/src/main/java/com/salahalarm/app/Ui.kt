package com.salahalarm.app

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.TextView

/** Shared colours and small view helpers. */
object Ui {
    val GREEN_DARK = Color.parseColor("#0B3D2E")
    val GREEN = Color.parseColor("#14614A")
    val GOLD = Color.parseColor("#D4AF37")
    val BG = Color.parseColor("#F3F5F2")
    val CARD = Color.WHITE
    val TEXT = Color.parseColor("#1D2B24")
    val MUTED = Color.parseColor("#6B7A72")
    val NEXT_BG = Color.parseColor("#E6F2EC")

    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun rounded(c: Context, color: Int, radiusDp: Int = 16, strokeColor: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(c, radiusDp).toFloat()
            if (strokeColor != null) setStroke(dp(c, 2), strokeColor)
        }

    fun gradient(c: Context): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(GREEN_DARK, GREEN)).apply {
            cornerRadius = dp(c, 24).toFloat()
        }

    fun text(c: Context, s: String, sizeSp: Float, color: Int = TEXT, bold: Boolean = false) =
        TextView(c).apply {
            text = s
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(Typeface.DEFAULT, Typeface.BOLD)
        }
}

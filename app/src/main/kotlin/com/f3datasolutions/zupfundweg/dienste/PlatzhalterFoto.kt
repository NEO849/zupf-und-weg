package com.f3datasolutions.zupfundweg.dienste

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import kotlin.math.sin

/**
 * Erzeugt ruhige, weiche Platzhalter-"Fotos" (Himmel-Verlauf, weicher Sonnen-Schein,
 * mehrere Huegel-Schichten fuer Tiefe, Vignette). Dient als Test-Motiv, bis echte
 * Fotos angebunden werden. Deterministisch pro Nummer -> Rueckgaengig zeigt dasselbe Bild.
 */
object PlatzhalterFoto {

    private data class Szene(val himmelOben: Int, val himmelUnten: Int, val boden: Int, val sonne: Int)

    private val szenen = arrayOf(
        Szene(Color.parseColor("#2a4a63"), Color.parseColor("#e6b98a"), Color.parseColor("#20323a"), Color.parseColor("#ffe3b0")),
        Szene(Color.parseColor("#3a3350"), Color.parseColor("#c98a5b"), Color.parseColor("#141f24"), Color.parseColor("#ffd9a0")),
        Szene(Color.parseColor("#1f3b44"), Color.parseColor("#6fc3a1"), Color.parseColor("#15242a"), Color.parseColor("#eaf7ef")),
        Szene(Color.parseColor("#402a2f"), Color.parseColor("#d79a6a"), Color.parseColor("#1a1416"), Color.parseColor("#ffd0a0"))
    )

    fun erzeuge(nr: Int): Bitmap {
        val w = 1024; val h = 1365
        val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val s = szenen[((nr % szenen.size) + szenen.size) % szenen.size]
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // Himmel
        p.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(s.himmelOben, s.himmelUnten, s.boden),
            floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Weicher Sonnen-Schein
        val sx = w * 0.72f; val sy = h * 0.28f; val sr = w * 0.55f
        p.shader = RadialGradient(
            sx, sy, sr,
            intArrayOf(s.sonne, s.sonne, Color.TRANSPARENT),
            floatArrayOf(0f, 0.16f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Weiche Huegel-Schichten (hinten heller, vorne dunkler) -> Tiefe
        for (layer in 0 until 3) {
            val yb = h * (0.55f + layer * 0.13f)
            val amp = 90f - layer * 16f
            val phase = nr + layer * 1.7f
            val t = layer / 2f
            p.shader = LinearGradient(
                0f, yb - 160f, 0f, h.toFloat(),
                ColorUtils.blendARGB(s.himmelUnten, s.boden, 0.35f + 0.3f * t),
                s.boden, Shader.TileMode.CLAMP
            )
            val path = Path(); path.moveTo(0f, h.toFloat())
            var x = 0f
            while (x <= w) {
                val y = yb + sin(x * 0.004f + phase) * amp + sin(x * 0.013f + phase * 2f) * amp * 0.4f
                path.lineTo(x, y); x += 6f
            }
            path.lineTo(w.toFloat(), h.toFloat()); path.close()
            c.drawPath(path, p)
        }

        // Sanfte Vignette
        p.shader = RadialGradient(
            w / 2f, h * 0.5f, h * 0.85f,
            intArrayOf(Color.TRANSPARENT, Color.argb(115, 0, 0, 0)),
            floatArrayOf(0.45f, 1f), Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)

        // Dezentes Label
        p.shader = null
        p.color = Color.argb(210, 233, 227, 216)
        p.textSize = 52f
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        c.drawText("Erinnerung ${nr + 1}", 64f, h - 80f, p)

        return bm
    }
}

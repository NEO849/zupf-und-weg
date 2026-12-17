package com.f3datasolutions.zupfundweg.grafik

import kotlin.math.sqrt

/**
 * Baut das Ruhe-Gitter der Foto-Membran: Ruhelage-Positionen, Textur-Koordinaten,
 * die Abstands-Constraints (Struktur / Scher / Biege) und die Dreiecks-Indizes.
 * Reine Geometrie, keine Physik, keine GL-Aufrufe.
 */
class GitterGeometrie(
    val breite: Int,
    val hoehe: Int,
    val halbBreite: Float,
    val halbHoehe: Float
) {
    val anzahl = breite * hoehe
    val ruheX = FloatArray(anzahl)
    val ruheY = FloatArray(anzahl)
    val uv = FloatArray(anzahl * 2)

    // Constraints als parallele Arrays (Index a, Index b, Ruhelaenge)
    val paarA: IntArray
    val paarB: IntArray
    val paarRuhe: FloatArray

    val indizes: ShortArray

    fun index(i: Int, j: Int) = j * breite + i

    init {
        for (j in 0 until hoehe) for (i in 0 until breite) {
            val u = i.toFloat() / (breite - 1)
            val v = j.toFloat() / (hoehe - 1)
            val k = index(i, j)
            ruheX[k] = (u * 2f - 1f) * halbBreite
            ruheY[k] = (1f - v * 2f) * halbHoehe   // oben = +y
            uv[k * 2] = u
            uv[k * 2 + 1] = v
        }

        val a = ArrayList<Int>(); val b = ArrayList<Int>(); val rest = ArrayList<Float>()
        fun paar(k1: Int, k2: Int) {
            a.add(k1); b.add(k2)
            val dx = ruheX[k1] - ruheX[k2]; val dy = ruheY[k1] - ruheY[k2]
            rest.add(sqrt(dx * dx + dy * dy))
        }
        for (j in 0 until hoehe) for (i in 0 until breite) {
            val k = index(i, j)
            if (i + 1 < breite) paar(k, index(i + 1, j))                 // horizontal
            if (j + 1 < hoehe) paar(k, index(i, j + 1))                  // vertikal
            if (i + 1 < breite && j + 1 < hoehe) paar(k, index(i + 1, j + 1)) // scher
            if (i + 1 < breite && j - 1 >= 0) paar(k, index(i + 1, j - 1))    // scher
            if (i + 2 < breite) paar(k, index(i + 2, j))                 // biege
            if (j + 2 < hoehe) paar(k, index(i, j + 2))                  // biege
        }
        paarA = a.toIntArray(); paarB = b.toIntArray(); paarRuhe = rest.toFloatArray()

        val idx = ArrayList<Short>()
        for (j in 0 until hoehe - 1) for (i in 0 until breite - 1) {
            val p = index(i, j); val q = index(i + 1, j); val r = index(i, j + 1); val s = index(i + 1, j + 1)
            idx.add(p.toShort()); idx.add(q.toShort()); idx.add(r.toShort())
            idx.add(q.toShort()); idx.add(s.toShort()); idx.add(r.toShort())
        }
        indizes = idx.toShortArray()
    }
}

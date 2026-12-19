package com.f3datasolutions.zupfundweg.grafik

import com.f3datasolutions.zupfundweg.dienste.EffektEinstellungen
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Weichkoerper-Simulation: positionsbasiert (Verlet-Integration + Constraint-Projektion).
 * Fester Zeitschritt ueber Substufen -> bleibt stabil, auch bei sehr schnellem Wischen.
 * Bei ungueltigen Werten (NaN/Unendlich) setzt sie sauber in die Ruhelage zurueck.
 */
class WeichkoerperSim(val geo: GitterGeometrie) {
    val n = geo.anzahl
    val px = FloatArray(n); val py = FloatArray(n); val pz = FloatArray(n) // aktuelle Position
    val qx = FloatArray(n); val qy = FloatArray(n); val qz = FloatArray(n) // vorherige Position

    var griffK = -1
    var griffZielX = 0f
    var griffZielY = 0f
    var greift = false

    init { setzeRuhe() }

    fun setzeRuhe() {
        for (k in 0 until n) {
            px[k] = geo.ruheX[k]; py[k] = geo.ruheY[k]; pz[k] = 0f
            qx[k] = geo.ruheX[k]; qy[k] = geo.ruheY[k]; qz[k] = 0f
        }
    }

    /** Laesst das Foto aus der Tiefe nach vorn einruecken. */
    fun ausDerTiefe() { for (k in 0 until n) { pz[k] = -0.6f; qz[k] = -0.6f } }

    fun naechsterPartikel(mx: Float, my: Float): Int {
        var best = -1; var bd = Float.MAX_VALUE
        for (k in 0 until n) {
            val dx = geo.ruheX[k] - mx; val dy = geo.ruheY[k] - my
            val d = dx * dx + dy * dy
            if (d < bd) { bd = d; best = k }
        }
        return best
    }

    /** Ein Substep der Simulation. */
    fun schritt() {
        val d = 1f - EffektEinstellungen.daempfung
        for (k in 0 until n) {
            val nx = px[k] + (px[k] - qx[k]) * d
            val ny = py[k] + (py[k] - qy[k]) * d
            val nz = pz[k] + (pz[k] - qz[k]) * d
            qx[k] = px[k]; qy[k] = py[k]; qz[k] = pz[k]
            px[k] = nx; py[k] = ny; pz[k] = nz
        }

        val steif = EffektEinstellungen.steifigkeit
        val na = geo.paarA; val nb = geo.paarB; val nr = geo.paarRuhe
        for (it in 0 until GefuehlsWerte.CONSTRAINT_ITER) {
            var p = 0
            while (p < na.size) {
                val a = na[p]; val b = nb[p]; val rest = nr[p]; p++
                var dx = px[b] - px[a]; var dy = py[b] - py[a]; var dz = pz[b] - pz[a]
                val len = sqrt(dx * dx + dy * dy + dz * dz)
                if (len < 1e-6f) continue
                val diff = (len - rest) / len * 0.5f * steif
                dx *= diff; dy *= diff; dz *= diff
                px[a] += dx; py[a] += dy; pz[a] += dz
                px[b] -= dx; py[b] -= dy; pz[b] -= dz
            }
        }

        val rk = GefuehlsWerte.RUECKSTELLKRAFT
        for (k in 0 until n) {
            val ex = geo.ruheX[k] - px[k]; val ey = geo.ruheY[k] - py[k]
            val dist = sqrt(ex * ex + ey * ey)
            val kraft = rk * (1f + dist.pow(GefuehlsWerte.RUECKSTELL_STEIGEND))
            px[k] += ex * kraft; py[k] += ey * kraft
            pz[k] += (0f - pz[k]) * (rk * 2.2f)
        }

        if (greift && griffK >= 0) {
            px[griffK] = griffZielX; py[griffK] = griffZielY
            val wr = GefuehlsWerte.WOELB_RADIUS; val w = EffektEinstellungen.woelbung
            for (k in 0 until n) {
                val dx = geo.ruheX[k] - geo.ruheX[griffK]; val dy = geo.ruheY[k] - geo.ruheY[griffK]
                val fall = exp(-(dx * dx + dy * dy) / (wr * wr))
                pz[k] += (w * fall - pz[k]) * 0.35f
            }
        }

        // NaN/Inf-Schutz: mehrere Knoten stichproben (nicht nur Ecke 0), damit eine
        // lokal entstehende Explosion nicht erst ueber Umwege den Reset ausloest.
        val pm = n / 2
        if (!px[0].isFinite() || !py[0].isFinite() || !pz[0].isFinite() ||
            !px[pm].isFinite() || !py[pm].isFinite() ||
            !px[n - 1].isFinite() || !py[n - 1].isFinite()
        ) {
            setzeRuhe(); greift = false; griffK = -1
        }
    }

    /** Fuellt Positions- und Normalen-Puffer (inkl. leises Ruhe-Atmen auf z). */
    fun baueMesh(pos: FloatArray, nrm: FloatArray, atmenZ: Float) {
        val gw = geo.breite; val gh = geo.hoehe
        for (j in 0 until gh) for (i in 0 until gw) {
            val k = geo.index(i, j)
            pos[k * 3] = px[k]
            pos[k * 3 + 1] = py[k]
            pos[k * 3 + 2] = pz[k] + atmenZ * sin((i + j) * 0.3f)
        }
        for (j in 0 until gh) for (i in 0 until gw) {
            val k = geo.index(i, j)
            val il = geo.index(maxOf(0, i - 1), j); val ir = geo.index(minOf(gw - 1, i + 1), j)
            val jd = geo.index(i, maxOf(0, j - 1)); val ju = geo.index(i, minOf(gh - 1, j + 1))
            val tx = pos[ir * 3] - pos[il * 3]; val ty = pos[ir * 3 + 1] - pos[il * 3 + 1]; val tz = pos[ir * 3 + 2] - pos[il * 3 + 2]
            val bx = pos[ju * 3] - pos[jd * 3]; val by = pos[ju * 3 + 1] - pos[jd * 3 + 1]; val bz = pos[ju * 3 + 2] - pos[jd * 3 + 2]
            val nx = ty * bz - tz * by; val ny = tz * bx - tx * bz; val nz = tx * by - ty * bx
            val l = sqrt(nx * nx + ny * ny + nz * nz)
            if (l < 1e-6f) {
                // Entartetes Dreieck (kollabiert): gueltigen Ersatz-Normal setzen,
                // sonst erzeugt normalize((0,0,0)) im Shader NaN -> schwarze Flecken.
                nrm[k * 3] = 0f; nrm[k * 3 + 1] = 0f; nrm[k * 3 + 2] = 1f
            } else {
                nrm[k * 3] = nx / l; nrm[k * 3 + 1] = ny / l; nrm[k * 3 + 2] = nz / l
            }
        }
    }
}

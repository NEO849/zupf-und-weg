package com.f3datasolutions.zupfundweg.dienste

import android.content.Context

/**
 * Die vom Benutzer einstellbaren Effekt-Werte - der user-facing Teil des frueheren
 * Werte-Panels. Drei verstaendliche Regler (Weichheit, Tempo, Woelbung) statt Dutzend
 * Physik-Zahlen. Die Simulation liest diese Werte LIVE in jedem Frame, darum veraendert
 * ein Reglerzug die Gummihaut sofort sichtbar. Persistiert in SharedPreferences.
 *
 * Standardwerte sind so gewaehlt, dass sie das in der Vorschau abgestimmte Gefuehl
 * exakt reproduzieren (Steifigkeit 0.90, Daempfung 0.10, Woelbung 0.42, Dauer 360/440 ms).
 */
object EffektEinstellungen {

    @Volatile var weichheit = 0.385f     // 0 = straff, 1 = sehr weich
    @Volatile var tempo = 0.5f           // 0 = gemaechlich, 1 = flink
    @Volatile var woelbungRoh = 0.49f    // 0 = flach, 1 = stark gewoelbt

    // Abgeleitete Physik-Werte (die die Simulation tatsaechlich nutzt)
    val steifigkeit: Float get() = lerp(0.95f, 0.82f, weichheit)
    val daempfung: Float get() = lerp(0.07f, 0.14f, weichheit)
    val woelbung: Float get() = lerp(0.25f, 0.60f, woelbungRoh)
    private val zeitFaktor: Float get() = lerp(1.3f, 0.7f, tempo)
    val loeschDauerMs: Long get() = (360f * zeitFaktor).toLong()
    val behaltDauerMs: Long get() = (440f * zeitFaktor).toLong()

    fun lade(ctx: Context) {
        val p = ctx.getSharedPreferences(DATEI, Context.MODE_PRIVATE)
        weichheit = p.getFloat("weichheit", weichheit)
        tempo = p.getFloat("tempo", tempo)
        woelbungRoh = p.getFloat("woelbung", woelbungRoh)
    }

    fun speichere(ctx: Context) {
        ctx.getSharedPreferences(DATEI, Context.MODE_PRIVATE).edit()
            .putFloat("weichheit", weichheit)
            .putFloat("tempo", tempo)
            .putFloat("woelbung", woelbungRoh)
            .apply()
    }

    fun zuruecksetzen() { weichheit = 0.385f; tempo = 0.5f; woelbungRoh = 0.49f }

    private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t.coerceIn(0f, 1f)
    private const val DATEI = "zupf_effekte"
}

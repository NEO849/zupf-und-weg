package com.f3datasolutions.zupfundweg.dienste

/**
 * Die waehlbaren Zeitraeume fuer das Aufraeumen. Die Zeitraeume ueberlappen bewusst
 * (eine Woche liegt auch im Monat) - sie sind Blickwinkel, keine disjunkten Toepfe.
 */
enum class Zeitraum(val anzeige: String, val tageZurueck: Long) {
    LETZTE_WOCHE("Letzte Woche", 7),
    DIESER_MONAT("Dieser Monat", 30),
    DIESES_JAHR("Dieses Jahr", 365),
    AELTER("Ältere Schätze", -365),   // alles, was AElter als ein Jahr ist
    ALLE("Alle Fotos", 0);            // ohne Grenze

    /** Inklusive Millisekunden-Grenzen relativ zu jetzt. */
    fun grenzen(jetzt: Long): LongRange {
        val tag = 86_400_000L
        return when (this) {
            ALLE -> Long.MIN_VALUE..Long.MAX_VALUE   // wirklich ALLES (auch zukunfts-datierte/fehlerhafte EXIF)
            AELTER -> Long.MIN_VALUE..(jetzt - 365 * tag)
            else -> (jetzt - tageZurueck * tag)..jetzt
        }
    }

    fun passt(zeitMillis: Long, jetzt: Long): Boolean = zeitMillis in grenzen(jetzt)
}

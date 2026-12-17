package com.f3datasolutions.zupfundweg.grafik

/**
 * ALLE Werte fuer Gefuehl und Timing an EINER Stelle (wie gefordert).
 * Diese Zahlen wurden in der Browser-Vorschau abgestimmt und hierher uebernommen.
 * Wer das Gefuehl aendern will, aendert nur diese Datei.
 */
object GefuehlsWerte {
    // --- Gitter / Foto-Karte ---
    const val GITTER_BREITE = 32      // Gitterpunkte quer (A51-sparsam gewaehlt)
    const val GITTER_HOEHE = 48       // Gitterpunkte hoch
    const val HALB_BREITE = 0.72f     // halbe Fotobreite im Modellraum
    const val HALB_HOEHE = 0.96f      // halbe Fotohoehe (Hochformat 3:4)

    // --- Physik (Weichkoerper) ---
    const val STEIFIGKEIT = 0.90f           // haelt die Form (hoeher = schnappiger)
    const val DAEMPFUNG = 0.10f             // daempft Schwingungen
    const val RUECKSTELLKRAFT = 0.055f      // zieht zur Mitte zurueck
    const val RUECKSTELL_STEIGEND = 1.8f    // Widerstand steigt mit Dehnung
    const val WOELBUNG = 0.42f              // Woelbung unter dem Finger
    const val WOELB_RADIUS = 0.38f          // Reichweite der Woelbung
    const val SUBSTUFEN = 4                 // Physik-Substeps pro Frame
    const val CONSTRAINT_ITER = 3           // Iterationen pro Substep (mehr = schnappiger)

    // --- Entscheidung ---
    const val SCHWELLE = 0.30f              // Anteil der Breite bis zum Einrasten
    const val FLINK_SCHWELLE = 1.9f         // Wisch-Tempo fuer Sofort-Entscheidung

    // --- Ruhe / Kamera ---
    const val ATMEN = 0.012f
    const val NEIGUNG_GRAD = 4.0f
    const val SICHTFELD_GRAD = 42.0f

    // --- Animationsdauern (ms) ---
    const val LOESCH_DAUER_MS = 360L
    const val BEHALT_DAUER_MS = 440L
    const val RUECK_DAUER_MS = 350L
    const val RUECK_SICHTBAR_MS = 1500L     // Rueckgaengig-Knopf sichtbar nach Loeschen
}

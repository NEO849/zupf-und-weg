package com.f3datasolutions.zupfundweg.dienste

import android.content.Context
import java.util.concurrent.Executors

/**
 * Merkt sich dauerhaft (ueber SharedPreferences), welche Fotos die Nutzerin bereits
 * entschieden hat - getrennt nach "behalten" und "zum Papierkorb vorgemerkt". Dadurch
 * kommen beim erneuten Oeffnen nicht dieselben Bilder von vorne, und der Loesch-Vorrat
 * uebersteht das Verlassen des Bildschirms. Schluessel sind MediaStore-_IDs (stabil).
 *
 * Thread-sicher (synchronized): geschrieben wird vom UI-Thread nach jeder Entscheidung,
 * gelesen auch beim Zusammenstellen der Bild-Liste.
 */
class FortschrittSpeicher(context: Context) {
    private val prefs = context.getSharedPreferences("zupf_fortschritt", Context.MODE_PRIVATE)
    private val schreiber = Executors.newSingleThreadExecutor()   // serielles Schreiben, nie auf dem UI-Thread
    private val behalten = ladeSet(KEY_BEHALTEN)
    private val papierkorb = ladeSet(KEY_PAPIERKORB)

    private fun ladeSet(key: String): MutableSet<Long> =
        (prefs.getStringSet(key, emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }.toMutableSet()

    // Aufrufer haelt den @Synchronized-Monitor: hier nur eine SCHNELLE Long-Kopie ziehen,
    // die teure String-Serialisierung + der Disk-Write laufen im Hintergrund. So bleibt
    // jeder Wisch ruckelfrei, auch wenn die "behalten"-Menge auf Tausende waechst.
    private fun speichere() {
        val b = HashSet(behalten)
        val p = HashSet(papierkorb)
        schreiber.execute {
            prefs.edit()
                .putStringSet(KEY_BEHALTEN, b.mapTo(HashSet(b.size)) { it.toString() })
                .putStringSet(KEY_PAPIERKORB, p.mapTo(HashSet(p.size)) { it.toString() })
                .apply()
        }
    }

    @Synchronized fun istErledigt(id: Long): Boolean = id in behalten || id in papierkorb

    @Synchronized fun merkeBehalten(id: Long) {
        papierkorb.remove(id); behalten.add(id); speichere()
    }

    @Synchronized fun merkePapierkorb(id: Long) {
        behalten.remove(id); papierkorb.add(id); speichere()
    }

    /** Macht die letzte Entscheidung zu einem Foto rueckgaengig. */
    @Synchronized fun widerrufe(id: Long) {
        behalten.remove(id); papierkorb.remove(id); speichere()
    }

    @Synchronized fun papierkorbIds(): Set<Long> = papierkorb.toSet()

    /** Nach erfolgreichem Verschieben in den System-Papierkorb: aus der Buchfuehrung nehmen. */
    @Synchronized fun entferne(ids: Collection<Long>) {
        val menge = ids.toSet()
        papierkorb.removeAll(menge); behalten.removeAll(menge); speichere()
    }

    private companion object {
        const val KEY_BEHALTEN = "behalten"
        const val KEY_PAPIERKORB = "papierkorb"
    }
}

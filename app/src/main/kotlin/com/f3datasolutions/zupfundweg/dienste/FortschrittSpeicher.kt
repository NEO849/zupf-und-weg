package com.f3datasolutions.zupfundweg.dienste

import android.content.Context
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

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
    private val geplant = AtomicBoolean(false)                    // haelt max. EINEN Schreibvorgang in der Queue
    private val behalten = ladeSet(KEY_BEHALTEN)
    private val papierkorb = ladeSet(KEY_PAPIERKORB)

    private fun ladeSet(key: String): MutableSet<Long> =
        (prefs.getStringSet(key, emptySet()) ?: emptySet())
            .mapNotNull { it.toLongOrNull() }.toMutableSet()

    // Coalescing statt Schreiben-pro-Wisch: bei schnellem Durchwischen (tausende Fotos) wuerde
    // ein voller Set-Rewrite je Entscheidung quadratisch wachsen und die Queue stauen. Stattdessen
    // genau EINEN Flush einplanen; weitere Entscheidungen reihen keinen zweiten ein, sondern werden
    // vom laufenden Flush beim Ausfuehren mitgenommen. Aufrufer haelt @Synchronized(this).
    private fun speichere() {
        if (geplant.compareAndSet(false, true)) schreiber.execute { flush() }
    }

    private fun flush() {
        geplant.set(false)   // ZUERST freigeben: jede danach eintreffende Entscheidung plant einen frischen Flush
        val b: HashSet<String>; val p: HashSet<String>
        synchronized(this) {  // konsistenter Snapshot des NEUESTEN Stands
            b = behalten.mapTo(HashSet(behalten.size)) { it.toString() }
            p = papierkorb.mapTo(HashSet(papierkorb.size)) { it.toString() }
        }
        prefs.edit().putStringSet(KEY_BEHALTEN, b).putStringSet(KEY_PAPIERKORB, p).apply()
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

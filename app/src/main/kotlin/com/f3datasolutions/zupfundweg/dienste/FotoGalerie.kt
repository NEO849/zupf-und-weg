package com.f3datasolutions.zupfundweg.dienste

import android.content.ContentUris
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore
import android.util.Size

/**
 * Liest die Foto-Galerie ueber MediaStore (nur Lesen) und dekodiert einzelne Bilder
 * sparsam herunter (wichtig fuer das A51 mit Mali-G72: nie ein 12-MP-Bild voll in die
 * GPU laden). Orientierung aus EXIF wird von ImageDecoder automatisch korrigiert.
 */
object FotoGalerie {

    data class Eintrag(val id: Long, val uri: Uri, val zeitMillis: Long)

    /** Alle Bilder, neueste AUFNAHME zuerst. */
    fun ladeAlle(resolver: ContentResolver): List<Eintrag> {
        val liste = ArrayList<Eintrag>()
        // DATE_TAKEN = wann das Foto AUFGENOMMEN wurde (Millisekunden, kann 0/null sein),
        // DATE_ADDED = wann die Datei aufs GERAET kam (Sekunden). Fuer "Dieses Jahr" zaehlt
        // die Aufnahmezeit - sonst gelten nach einem Handy-Wechsel/Umzug ALLE Fotos als neu.
        val spalten = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATE_TAKEN,
            MediaStore.Images.Media.DATE_ADDED
        )
        val basis = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        resolver.query(basis, spalten, null, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iTaken = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_TAKEN)
            val iAdded = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val taken = c.getLong(iTaken)                       // 0 wenn kein EXIF-Datum
                val zeit = if (taken > 0L) taken else c.getLong(iAdded) * 1000L
                liste.add(Eintrag(id, ContentUris.withAppendedId(basis, id), zeit))
            }
        }
        // Neueste Aufnahme zuerst; bei gleichem Zeitstempel nach ID -> stabile, deterministische Reihenfolge.
        liste.sortWith(compareByDescending<Eintrag> { it.zeitMillis }.thenByDescending { it.id })
        return liste
    }

    /** Anzahl Bilder je Zeitraum (fuer die Menue-Karten). */
    fun zaehle(alle: List<Eintrag>, jetzt: Long): Map<Zeitraum, Int> =
        Zeitraum.entries.associateWith { z -> alle.count { z.passt(it.zeitMillis, jetzt) } }

    fun filter(alle: List<Eintrag>, zeitraum: Zeitraum, jetzt: Long): List<Eintrag> =
        alle.filter { zeitraum.passt(it.zeitMillis, jetzt) }

    /** Dekodiert ein Bild heruntergerechnet auf ~zielBreite px. Null bei Fehler. */
    fun dekodiere(resolver: ContentResolver, uri: Uri, zielBreite: Int): Bitmap? {
        val roh = try {
            val quelle = ImageDecoder.createSource(resolver, uri)
            ImageDecoder.decodeBitmap(quelle) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE   // GLUtils braucht lesbare Pixel
                decoder.isMutableRequired = false
                // sRGB erzwingen -> 8-Bit ARGB statt RGBA_F16 bei HDR/P3-Fotos (Samsung).
                // GLUtils.texImage2D kennt F16 NICHT und laedt es als SCHWARZ hoch (Mali-G72).
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
                // Direkt auf Anzeigegroesse herunterskalieren (laengste Seite = zielBreite).
                // Spart ~4x Speicher gegenueber Vollaufloesung -> kein OOM nach wenigen Bildern.
                val w = info.size.width; val h = info.size.height
                val groesste = maxOf(w, h)
                if (groesste > zielBreite) {
                    val f = zielBreite.toFloat() / groesste
                    decoder.setTargetSize(maxOf(1, (w * f).toInt()), maxOf(1, (h * f).toInt()))
                }
            }
        } catch (_: Throwable) {
            // Fallback: System-Thumbnail - sehr robust fuer Galerie-Bilder, liefert ARGB_8888.
            try { resolver.loadThumbnail(uri, Size(zielBreite, zielBreite * 4 / 3), null) }
            catch (_: Throwable) { null }
        } ?: return null
        // Fuer GL garantiert ein uploadbares 8-Bit-ARGB-Bitmap (nie F16/HARDWARE).
        return if (!roh.isRecycled && roh.config == Bitmap.Config.ARGB_8888) roh
               else try { roh.copy(Bitmap.Config.ARGB_8888, false) ?: roh } catch (_: Throwable) { roh }
    }
}

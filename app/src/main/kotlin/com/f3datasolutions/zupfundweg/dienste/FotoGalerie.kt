package com.f3datasolutions.zupfundweg.dienste

import android.content.ContentUris
import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.MediaStore

/**
 * Liest die Foto-Galerie ueber MediaStore (nur Lesen) und dekodiert einzelne Bilder
 * sparsam herunter (wichtig fuer das A51 mit Mali-G72: nie ein 12-MP-Bild voll in die
 * GPU laden). Orientierung aus EXIF wird von ImageDecoder automatisch korrigiert.
 */
object FotoGalerie {

    data class Eintrag(val id: Long, val uri: Uri, val zeitMillis: Long)

    /** Alle Bilder, neueste zuerst. */
    fun ladeAlle(resolver: ContentResolver): List<Eintrag> {
        val liste = ArrayList<Eintrag>()
        val spalten = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED)
        val basis = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        resolver.query(basis, spalten, null, null, "${MediaStore.Images.Media.DATE_ADDED} DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iZeit = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val zeitSek = c.getLong(iZeit)             // DATE_ADDED ist in Sekunden
                liste.add(Eintrag(id, ContentUris.withAppendedId(basis, id), zeitSek * 1000L))
            }
        }
        return liste
    }

    /** Anzahl Bilder je Zeitraum (fuer die Menue-Karten). */
    fun zaehle(alle: List<Eintrag>, jetzt: Long): Map<Zeitraum, Int> =
        Zeitraum.entries.associateWith { z -> alle.count { z.passt(it.zeitMillis, jetzt) } }

    fun filter(alle: List<Eintrag>, zeitraum: Zeitraum, jetzt: Long): List<Eintrag> =
        alle.filter { zeitraum.passt(it.zeitMillis, jetzt) }

    /** Dekodiert ein Bild heruntergerechnet auf ~zielBreite px. Null bei Fehler. */
    fun dekodiere(resolver: ContentResolver, uri: Uri, zielBreite: Int): Bitmap? = try {
        val quelle = ImageDecoder.createSource(resolver, uri)
        ImageDecoder.decodeBitmap(quelle) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE  // GLUtils braucht lesbare Pixel
            decoder.isMutableRequired = false
            val breite = info.size.width
            decoder.setTargetSampleSize(probe(breite, zielBreite))
        }
    } catch (_: Exception) { null }

    private fun probe(breite: Int, ziel: Int): Int {
        var s = 1
        while (breite / (s * 2) >= ziel) s *= 2
        return s
    }
}

package com.f3datasolutions.zupfundweg.grafik

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import com.f3datasolutions.zupfundweg.dienste.VibrationsDienst
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * Die OpenGL-Flaeche: verbindet Finger + Neigungssensor mit dem Renderer UND versorgt ihn
 * mit Foto-Texturen. Bilder werden auf einem Hintergrund-Thread VORGELADEN und zwischen-
 * gespeichert, damit das Wischen nie auf einen Dekodier-Vorgang warten muss. Fuehrt
 * ausserdem die Buchfuehrung: Behalten-Zaehler und die Liste der zum Loeschen vorgemerkten
 * Fotos (nur Indizes - geloescht wird nie hier, sondern spaeter ueber den System-Papierkorb).
 *
 * @param anzahlFotos  Anzahl echter Fotos, oder -1 fuer eine endlose Platzhalter-Vorschau.
 * @param uris         URIs der Fotos (null in der Vorschau) - fuer die Loesch-Liste.
 * @param dekodiere    Liefert das Bitmap zu einem Index (evtl. langsam, laeuft im Hintergrund).
 */
class FotoGlFlaeche(
    context: Context,
    private val anzahlFotos: Int,
    private val uris: List<Uri>?,
    private val dekodiere: (Int) -> Bitmap?
) : GLSurfaceView(context), SensorEventListener {

    private val geo = GitterGeometrie(
        GefuehlsWerte.GITTER_BREITE, GefuehlsWerte.GITTER_HOEHE,
        GefuehlsWerte.HALB_BREITE, GefuehlsWerte.HALB_HOEHE
    )
    private val vibration = VibrationsDienst(context)
    private val sensorMgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val beschleunigung = sensorMgr?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val haupt = Handler(Looper.getMainLooper())
    private val neigungRad = GefuehlsWerte.NEIGUNG_GRAD * Math.PI.toFloat() / 180f

    // Rueckmeldungen an die Compose-Oberflaeche.
    var beiStatus: ((behalten: Int, vorgemerkt: Int, index: Int) -> Unit)? = null
    var beiEntscheidung: ((loeschen: Boolean) -> Unit)? = null
    var beiFertig: (() -> Unit)? = null

    private val renderer: FotoRenderer

    // --- Vorlade-Cache ---
    private val cache = object : LinkedHashMap<Int, Bitmap>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Bitmap>) = size > 6
    }
    private val imGange = ConcurrentHashMap.newKeySet<Int>()
    private val dekoder = Executors.newSingleThreadExecutor()
    private val platzhalter = weichesBild(0xFF11303A.toInt(), 0xFF0B2127.toInt())
    private val fertigBild = weichesBild(0xFF143b33.toInt(), 0xFF0B2127.toInt())
    @Volatile private var aktuellerIndex = 0

    // --- Buchfuehrung ---
    // WICHTIG: Der GL-Thread SCHREIBT (WischHoerer-Callbacks), der UI-Thread LIEST/LEERT
    // (vorgemerkteUris/leereVormerkung). Alle Zugriffe laufen deshalb ueber buchSperre -
    // sonst droht beim gleichzeitigen Wischen + "loeschen"-Tippen eine
    // ConcurrentModificationException (Absturz genau im Loeschen-Moment).
    private val buchSperre = Any()
    private val verlauf = ArrayDeque<Pair<Int, Boolean>>()   // (index, loeschen)
    private val vorgemerkt = LinkedHashSet<Int>()
    private var behalten = 0

    init {
        setEGLContextClientVersion(3)
        val hoerer = object : WischHoerer {
            override fun aufEntscheidung(loeschen: Boolean, behaltenGesamt: Int) {
                synchronized(buchSperre) {
                    verlauf.addLast(aktuellerIndex to loeschen)
                    if (loeschen) vorgemerkt.add(aktuellerIndex) else behalten++
                }
                haupt.post { beiEntscheidung?.invoke(loeschen) }
                meldeStatus()
            }
            override fun aufVibration(ms: Long) { vibration.tick(ms) }
            override fun aufRueckgaengig() {
                synchronized(buchSperre) {
                    val letzte = verlauf.removeLastOrNull() ?: return
                    if (letzte.second) vorgemerkt.remove(letzte.first) else behalten--
                }
                meldeStatus()
            }
            override fun aufFotoWechsel(fotoNr: Int) {
                aktuellerIndex = fotoNr
                if (anzahlFotos in 0..fotoNr) haupt.post { beiFertig?.invoke() }
                prefetch(fotoNr); prefetch(fotoNr + 1)
                meldeStatus()
            }
        }
        renderer = FotoRenderer(geo, platzhalter, { idx -> holeFuerRenderer(idx) }, hoerer)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
        prefetch(0); prefetch(1)
    }

    private fun meldeStatus() {
        val b: Int; val v: Int
        synchronized(buchSperre) { b = behalten; v = vorgemerkt.size }
        val i = aktuellerIndex
        haupt.post { beiStatus?.invoke(b, v, i) }
    }

    /** Vom GL-Thread aufgerufen: schnell, nie null. */
    private fun holeFuerRenderer(index: Int): Bitmap {
        if (anzahlFotos in 0..index) return fertigBild
        synchronized(cache) { cache[index] }?.let { return it }
        prefetch(index)
        return platzhalter
    }

    private fun prefetch(index: Int) {
        if (index < 0 || anzahlFotos in 0..index) return
        synchronized(cache) { if (cache.containsKey(index)) return }
        if (!imGange.add(index)) return
        dekoder.execute {
            val bm = try { dekodiere(index) } catch (_: Exception) { null }
            imGange.remove(index)
            if (bm != null) {
                synchronized(cache) { cache[index] = bm }
                if (index == aktuellerIndex) queueEvent { renderer.setzeNeuesBitmap(bm) }
            }
        }
    }

    /** URIs der zum Loeschen vorgemerkten Fotos (fuer den System-Papierkorb). */
    fun vorgemerkteUris(): List<Uri> {
        val u = uris ?: return emptyList()
        val kopie = synchronized(buchSperre) { vorgemerkt.toList() }  // Snapshot unter Lock
        return kopie.mapNotNull { u.getOrNull(it) }
    }

    fun leereVormerkung() {
        synchronized(buchSperre) { vorgemerkt.clear() }
        meldeStatus()
    }

    fun freigeben() { dekoder.shutdownNow() }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (width == 0 || height == 0) return true
        val nx = e.x / width * 2f - 1f
        val ny = 1f - e.y / height * 2f
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> queueEvent { renderer.beruehreStart(nx, ny) }
            MotionEvent.ACTION_MOVE -> queueEvent { renderer.beruehreBewegt(nx, ny) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> queueEvent { renderer.beruehreEnde() }
        }
        return true
    }

    fun tasteLoeschen() = queueEvent { renderer.knopfEntscheidung(true) }
    fun tasteBehalten() = queueEvent { renderer.knopfEntscheidung(false) }
    fun macheRueckgaengig() = queueEvent { renderer.rueckgaengig() }

    override fun onResume() {
        super.onResume()
        beschleunigung?.let { sensorMgr?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    override fun onPause() {
        sensorMgr?.unregisterListener(this)
        super.onPause()
    }

    override fun onSensorChanged(ev: SensorEvent) {
        if (ev.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val roll = (-ev.values[0] / 9.81f).coerceIn(-1f, 1f)
        renderer.zielTiltY = roll * neigungRad
        renderer.zielTiltX = 0f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun <T> List<T>.getOrNull(i: Int): T? = if (i in indices) this[i] else null

    private fun weichesBild(oben: Int, unten: Int): Bitmap {
        val bm = Bitmap.createBitmap(64, 85, Bitmap.Config.ARGB_8888)
        val c = Canvas(bm)
        val p = Paint()
        p.shader = LinearGradient(0f, 0f, 0f, 85f, oben, unten, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, 64f, 85f, p)
        return bm
    }
}

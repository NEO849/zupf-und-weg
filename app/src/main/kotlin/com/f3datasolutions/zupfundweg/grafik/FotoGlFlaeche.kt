package com.f3datasolutions.zupfundweg.grafik

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import com.f3datasolutions.zupfundweg.dienste.PlatzhalterFoto
import com.f3datasolutions.zupfundweg.dienste.VibrationsDienst

/**
 * Die OpenGL-Flaeche: verbindet Finger-Eingaben und den Neigungs-Sensor mit dem Renderer.
 * Eingaben werden ueber queueEvent an den GL-Thread uebergeben (dort laeuft die Physik),
 * Rueckmeldungen an die Oberflaeche ueber einen Handler auf den Haupt-Thread gebracht.
 */
class FotoGlFlaeche(context: Context) : GLSurfaceView(context), SensorEventListener {

    private val geo = GitterGeometrie(
        GefuehlsWerte.GITTER_BREITE, GefuehlsWerte.GITTER_HOEHE,
        GefuehlsWerte.HALB_BREITE, GefuehlsWerte.HALB_HOEHE
    )
    private val vibration = VibrationsDienst(context)
    private val sensorMgr = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val beschleunigung = sensorMgr?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val haupt = Handler(Looper.getMainLooper())
    private val neigungRad = GefuehlsWerte.NEIGUNG_GRAD * Math.PI.toFloat() / 180f

    // Rueckmeldungen an die Compose-Oberflaeche (von dort gesetzt).
    var beiEntscheidung: ((Boolean, Int) -> Unit)? = null
    var beiFotoWechsel: ((Int) -> Unit)? = null

    private val renderer: FotoRenderer

    init {
        setEGLContextClientVersion(3)
        val hoerer = object : WischHoerer {
            override fun aufEntscheidung(loeschen: Boolean, behaltenGesamt: Int) {
                haupt.post { beiEntscheidung?.invoke(loeschen, behaltenGesamt) }
            }
            override fun aufVibration(ms: Long) { vibration.tick(ms) }
            override fun aufFotoWechsel(fotoNr: Int) {
                haupt.post { beiFotoWechsel?.invoke(fotoNr) }
            }
        }
        renderer = FotoRenderer(
            geo = geo,
            pendingBitmap = PlatzhalterFoto.erzeuge(0),
            bitmapFuer = { nr -> PlatzhalterFoto.erzeuge(nr) },
            hoerer = hoerer
        )
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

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
}

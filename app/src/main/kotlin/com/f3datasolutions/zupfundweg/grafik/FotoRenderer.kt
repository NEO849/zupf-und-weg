package com.f3datasolutions.zupfundweg.grafik

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.SystemClock
import com.f3datasolutions.zupfundweg.dienste.EffektEinstellungen
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan

/** Meldet Membran-Ereignisse an die Oberflaeche (dort auf den UI-Thread gebracht). */
interface WischHoerer {
    fun aufEntscheidung(loeschen: Boolean, behaltenGesamt: Int)
    fun aufVibration(ms: Long)
    fun aufFotoWechsel(fotoNr: Int)
    fun aufRueckgaengig()
}

/**
 * Rendert die Gummi-Membran mit OpenGL ES 3.0 und fuehrt Physik + Entscheidungs-
 * Animationen auf dem GL-Thread aus. Alle Eingaben kommen ueber queueEvent herein,
 * laufen also ebenfalls auf dem GL-Thread -> keine Nebenlaeufigkeits-Konflikte.
 */
class FotoRenderer(
    private val geo: GitterGeometrie,
    @Volatile private var pendingBitmap: Bitmap?,
    private val bitmapFuer: (Int) -> Bitmap,
    private val hoerer: WischHoerer
) : GLSurfaceView.Renderer {

    private val sim = WeichkoerperSim(geo)

    private val posArr = FloatArray(geo.anzahl * 3)
    private val nrmArr = FloatArray(geo.anzahl * 3)
    private lateinit var posBuf: FloatBuffer
    private lateinit var nrmBuf: FloatBuffer
    private lateinit var uvBuf: FloatBuffer
    private lateinit var idxBuf: ShortBuffer

    private var prog = 0
    private var aPos = 0; private var aNrm = 0; private var aUV = 0
    private var uMVP = 0; private var uTex = 0
    private var uGlass = 0; private var uDelete = 0; private var uSweep = 0; private var uAlpha = 0
    private val vbo = IntArray(3)
    private val ebo = IntArray(1)
    private val texId = IntArray(1)

    private val projM = FloatArray(16); private val viewM = FloatArray(16)
    private val modelM = FloatArray(16); private val tmpM = FloatArray(16); private val mvpM = FloatArray(16)
    private var camDist = 3f; private var fitX = 1f; private var fitY = 1f

    private enum class Z { RUHE, GRIFF, ENTSCHEIDET }
    private var zustand = Z.RUHE
    private var fotoNr = 0
    private var stapel = 0
    private data class Eintrag(val loeschen: Boolean, val fotoNr: Int)
    private val verlauf = ArrayList<Eintrag>()

    private var glass = 0f; private var del = 0f; private var sweep = 0f; private var alpha = 1f

    private var animLoeschen = false; private var animBehalten = false; private var animRueck = false
    private var animStart = 0L; private var animDauer = 0L

    private var letzteFingerX = 0f; private var letzteZeit = 0L; private var fingerVX = 0f

    @Volatile var zielTiltX = 0f
    @Volatile var zielTiltY = 0f
    private var tiltX = 0f; private var tiltY = 0f

    private val hw = GefuehlsWerte.HALB_BREITE
    private val hh = GefuehlsWerte.HALB_HOEHE

    // pendingIndex schliesst das Enqueue-vs-Advance-Rennen (G1): ein nachziehender Push fuer
    // Foto N, der erst ankommt, nachdem schon auf N+1 gewischt wurde, wird verworfen statt die
    // veraltete (falsche) Textur hochzuladen. -1 = bedingungslos laden (Init/Platzhalter).
    // Nur GL-Thread (setze via queueEvent, Pruefung in onDrawFrame) -> kein volatile noetig.
    private var pendingIndex = -1
    fun setzeNeuesBitmap(bm: Bitmap, index: Int) { pendingBitmap = bm; pendingIndex = index }

    // ---------------- GL-Lebenszyklus ----------------
    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        prog = baueProgramm(VS, FS)
        aPos = GLES30.glGetAttribLocation(prog, "aPos")
        aNrm = GLES30.glGetAttribLocation(prog, "aNormal")
        aUV = GLES30.glGetAttribLocation(prog, "aUV")
        uMVP = GLES30.glGetUniformLocation(prog, "uMVP")
        uTex = GLES30.glGetUniformLocation(prog, "uTex")
        uGlass = GLES30.glGetUniformLocation(prog, "uGlass")
        uDelete = GLES30.glGetUniformLocation(prog, "uDelete")
        uSweep = GLES30.glGetUniformLocation(prog, "uSweep")
        uAlpha = GLES30.glGetUniformLocation(prog, "uAlpha")

        posBuf = fb(posArr.size); nrmBuf = fb(nrmArr.size)
        uvBuf = fb(geo.uv.size).apply { put(geo.uv); position(0) }
        idxBuf = sb(geo.indizes.size).apply { put(geo.indizes); position(0) }

        GLES30.glGenBuffers(3, vbo, 0)
        GLES30.glGenBuffers(1, ebo, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[2])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, geo.uv.size * 4, uvBuf, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, geo.indizes.size * 2, idxBuf, GLES30.GL_STATIC_DRAW)

        GLES30.glGenTextures(1, texId, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId[0])
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        // Nach (Neu-)Erzeugung des GL-Kontexts IMMER die aktuelle Textur laden -
        // sonst zeigt die Membran nach App-Wechsel/Kontextverlust Schwarz.
        ladeTextur(pendingBitmap ?: bitmapFuer(fotoNr))
        pendingBitmap = null

        GLES30.glClearColor(0.043f, 0.129f, 0.153f, 1f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        sim.ausDerTiefe()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES30.glViewport(0, 0, w, h)
        val aspect = w.toFloat() / h
        Matrix.perspectiveM(projM, 0, GefuehlsWerte.SICHTFELD_GRAD, aspect, 0.1f, 50f)
        val t = tan(Math.toRadians((GefuehlsWerte.SICHTFELD_GRAD / 2.0))).toFloat()
        camDist = max((hh * 1.18f) / t, (hw * 1.12f) / (t * aspect))
        Matrix.setIdentityM(viewM, 0); Matrix.translateM(viewM, 0, 0f, 0f, -camDist)
        Matrix.multiplyMM(tmpM, 0, projM, 0, viewM, 0)
        val o = FloatArray(4)
        Matrix.multiplyMV(o, 0, tmpM, 0, floatArrayOf(hw, 0f, 0f, 1f), 0); fitX = o[0] / o[3]
        Matrix.multiplyMV(o, 0, tmpM, 0, floatArrayOf(0f, hh, 0f, 1f), 0); fitY = o[1] / o[3]
    }

    override fun onDrawFrame(gl: GL10?) {
        // Nur hochladen, wenn der Push noch zum aktuell angezeigten Foto gehoert (G1):
        // ein veralteter Push wird verworfen, die korrekte Textur haelt der Pull-Pfad/naechstesFoto.
        pendingBitmap?.let { if (pendingIndex < 0 || pendingIndex == fotoNr) ladeTextur(it); pendingBitmap = null }
        val t = SystemClock.uptimeMillis()
        val atmenZ = GefuehlsWerte.ATMEN * sin(t * 0.0016f)

        if (animLoeschen || animBehalten || animRueck) {
            val p = ((t - animStart).toFloat() / animDauer).coerceIn(0f, 1f)
            val e = p * p * (3f - 2f * p)
            when {
                animLoeschen -> {
                    del = e; alpha = 1f - e * 0.9f
                    for (k in 0 until sim.n) {
                        val zx = -hw - 0.2f; val zy = geo.ruheY[k] * (1f - e * 0.7f)
                        sim.px[k] += (zx - sim.px[k]) * 0.18f * e
                        sim.py[k] += (zy - sim.py[k]) * 0.12f * e
                        sim.pz[k] += sin(geo.ruheY[k] * 6f + e * 6f) * 0.02f * e
                    }
                    if (p >= 1f) naechstesFoto()
                }
                animBehalten -> {
                    glass = e; sweep = e; alpha = 1f
                    for (k in 0 until sim.n) {
                        sim.px[k] += (geo.ruheX[k] - sim.px[k]) * 0.4f
                        sim.py[k] += (geo.ruheY[k] - sim.py[k]) * 0.4f
                        sim.pz[k] *= 0.7f
                    }
                    if (p > 0.6f) { val q = (p - 0.6f) / 0.4f; for (k in 0 until sim.n) sim.px[k] += hw * 2.5f * 0.06f * q }
                    if (p >= 1f) naechstesFoto()
                }
                else -> { del = 0f; glass = 0f; alpha = 1f; if (p >= 1f) animRueck = false }
            }
        } else {
            glass += (0f - glass) * 0.2f; del += (0f - del) * 0.2f
        }

        repeat(GefuehlsWerte.SUBSTUFEN) { sim.schritt() }
        sim.baueMesh(posArr, nrmArr, atmenZ)
        posBuf.clear(); posBuf.put(posArr); posBuf.position(0)
        nrmBuf.clear(); nrmBuf.put(nrmArr); nrmBuf.position(0)

        tiltX += (zielTiltX - tiltX) * 0.08f; tiltY += (zielTiltY - tiltY) * 0.08f
        Matrix.setIdentityM(modelM, 0)
        Matrix.rotateM(modelM, 0, Math.toDegrees(tiltY.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelM, 0, Math.toDegrees(tiltX.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.multiplyMM(tmpM, 0, projM, 0, viewM, 0)
        Matrix.multiplyMM(mvpM, 0, tmpM, 0, modelM, 0)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glUseProgram(prog)
        GLES30.glUniformMatrix4fv(uMVP, 1, false, mvpM, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId[0])
        GLES30.glUniform1i(uTex, 0)
        GLES30.glUniform1f(uGlass, glass); GLES30.glUniform1f(uDelete, del)
        GLES30.glUniform1f(uSweep, sweep); GLES30.glUniform1f(uAlpha, alpha)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, posArr.size * 4, posBuf, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(aPos); GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[1])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, nrmArr.size * 4, nrmBuf, GLES30.GL_DYNAMIC_DRAW)
        GLES30.glEnableVertexAttribArray(aNrm); GLES30.glVertexAttribPointer(aNrm, 3, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo[2])
        GLES30.glEnableVertexAttribArray(aUV); GLES30.glVertexAttribPointer(aUV, 2, GLES30.GL_FLOAT, false, 0, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo[0])
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, geo.indizes.size, GLES30.GL_UNSIGNED_SHORT, 0)
    }

    // ---------------- Eingaben (laufen via queueEvent auf dem GL-Thread) ----------------
    fun beruehreStart(nx: Float, ny: Float) {
        if (zustand == Z.ENTSCHEIDET) return
        val mx = nx / fitX * hw; val my = ny / fitY * hh
        sim.griffK = sim.naechsterPartikel(mx, my)
        sim.griffZielX = mx; sim.griffZielY = my; sim.greift = true
        zustand = Z.GRIFF
        letzteFingerX = mx; letzteZeit = SystemClock.uptimeMillis(); fingerVX = 0f
        hoerer.aufVibration(8)
    }

    fun beruehreBewegt(nx: Float, ny: Float) {
        if (zustand != Z.GRIFF) return
        val mx = nx / fitX * hw; val my = ny / fitY * hh
        sim.griffZielX = mx; sim.griffZielY = my
        val jetzt = SystemClock.uptimeMillis(); val dt = max(1L, jetzt - letzteZeit)
        fingerVX = (mx - letzteFingerX) / (dt / 1000f)
        letzteFingerX = mx; letzteZeit = jetzt
    }

    fun beruehreEnde() {
        if (zustand != Z.GRIFF) return
        val auslenkung = sim.griffZielX
        val schnell = abs(fingerVX) > GefuehlsWerte.FLINK_SCHWELLE
        val ueber = abs(auslenkung) > GefuehlsWerte.SCHWELLE * hw * 2f
        if (ueber || schnell) {
            val links = (auslenkung < 0f) || (schnell && fingerVX < 0f)
            starteEntscheidung(links)
        } else {
            zustand = Z.RUHE; sim.greift = false; sim.griffK = -1
        }
    }

    fun knopfEntscheidung(loeschen: Boolean) { if (zustand != Z.ENTSCHEIDET) starteEntscheidung(loeschen) }

    fun rueckgaengig() {
        if (verlauf.isEmpty() || zustand == Z.ENTSCHEIDET) return
        val letzte = verlauf.removeAt(verlauf.size - 1)
        if (!letzte.loeschen) stapel = max(0, stapel - 1)
        fotoNr = letzte.fotoNr
        sim.setzeRuhe()
        ladeTextur(bitmapFuer(fotoNr))
        glass = 0f; del = 0f; alpha = 1f; zustand = Z.RUHE
        animRueck = true; animLoeschen = false; animBehalten = false
        animStart = SystemClock.uptimeMillis(); animDauer = GefuehlsWerte.RUECK_DAUER_MS
        val versatz = if (letzte.loeschen) -0.9f else 0.9f
        for (k in 0 until sim.n) { sim.px[k] += versatz; sim.qx[k] = sim.px[k] }
        hoerer.aufVibration(10)
        hoerer.aufRueckgaengig()
        hoerer.aufFotoWechsel(fotoNr)
    }

    // ---------------- intern ----------------
    private fun starteEntscheidung(loeschen: Boolean) {
        zustand = Z.ENTSCHEIDET; sim.greift = false; sim.griffK = -1
        verlauf.add(Eintrag(loeschen, fotoNr))
        animStart = SystemClock.uptimeMillis(); animRueck = false
        if (loeschen) {
            animLoeschen = true; animBehalten = false; animDauer = EffektEinstellungen.loeschDauerMs
            hoerer.aufVibration(24)
        } else {
            animBehalten = true; animLoeschen = false; animDauer = EffektEinstellungen.behaltDauerMs
            stapel++; hoerer.aufVibration(18)
        }
        hoerer.aufEntscheidung(loeschen, stapel)
    }

    private fun naechstesFoto() {
        fotoNr++
        sim.setzeRuhe(); sim.ausDerTiefe()
        glass = 0f; del = 0f; alpha = 1f; zustand = Z.RUHE
        animLoeschen = false; animBehalten = false
        ladeTextur(bitmapFuer(fotoNr))
        hoerer.aufFotoWechsel(fotoNr)
    }

    private fun ladeTextur(bm: Bitmap) {
        // Nur 8-Bit-ARGB ist sicher uploadbar; alles andere zuerst konvertieren.
        val sicher = if (!bm.isRecycled && bm.config == Bitmap.Config.ARGB_8888) bm
            else try { bm.copy(Bitmap.Config.ARGB_8888, false) } catch (_: Throwable) { null } ?: return
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId[0])
        try {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, sicher, 0)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        } catch (_: Throwable) {
            // Lieber die vorherige Textur behalten als schwarz werden oder abstuerzen.
        }
    }

    private fun fb(size: Int): FloatBuffer =
        ByteBuffer.allocateDirect(size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

    private fun sb(size: Int): ShortBuffer =
        ByteBuffer.allocateDirect(size * 2).order(ByteOrder.nativeOrder()).asShortBuffer()

    private fun baueProgramm(vs: String, fs: String): Int {
        val v = teilshader(GLES30.GL_VERTEX_SHADER, vs)
        val f = teilshader(GLES30.GL_FRAGMENT_SHADER, fs)
        val p = GLES30.glCreateProgram()
        GLES30.glAttachShader(p, v); GLES30.glAttachShader(p, f); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "Link: " + GLES30.glGetProgramInfoLog(p) }
        // Nach dem Linken haelt das Programm seine Kopie - die Teilshader freigeben.
        GLES30.glDetachShader(p, v); GLES30.glDetachShader(p, f)
        GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
        return p
    }

    private fun teilshader(typ: Int, quelle: String): Int {
        val s = GLES30.glCreateShader(typ)
        GLES30.glShaderSource(s, quelle); GLES30.glCompileShader(s)
        val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        check(ok[0] != 0) { "Shader: " + GLES30.glGetShaderInfoLog(s) }
        return s
    }

    companion object {
        private const val VS = """#version 300 es
in vec3 aPos; in vec3 aNormal; in vec2 aUV;
uniform mat4 uMVP;
out vec3 vN; out vec2 vUV;
void main(){ vN=aNormal; vUV=aUV; gl_Position = uMVP*vec4(aPos,1.0); }"""

        private const val FS = """#version 300 es
precision highp float;
in vec3 vN; in vec2 vUV;
uniform sampler2D uTex;
uniform float uGlass; uniform float uDelete; uniform float uSweep; uniform float uAlpha;
out vec4 frag;
void main(){
  vec3 N = normalize(vN);
  vec3 L = normalize(vec3(0.35,0.55,0.85));
  vec3 V = vec3(0.0,0.0,1.0);
  vec3 base = texture(uTex, vUV).rgb;
  float diff = clamp(dot(N,L),0.0,1.0);
  vec3 H = normalize(L+V);
  float spec = pow(clamp(dot(N,H),0.0,1.0), mix(22.0,130.0,uGlass));
  float fres = pow(1.0 - clamp(dot(N,V),0.0,1.0), 3.0);
  vec3 col = base*(0.74 + 0.34*diff);
  col += vec3(0.92,0.96,1.0)*spec*mix(0.45,1.3,uGlass);
  col += vec3(0.70,0.85,0.80)*fres*(0.14 + 0.5*uGlass);
  if(uGlass>0.001){
    float band = smoothstep(0.10,0.0, abs((vUV.x*0.6+vUV.y*0.4) - uSweep));
    col += vec3(0.44,0.76,0.63)*band*uGlass;
    col = mix(col, col*vec3(0.92,1.06,1.0), uGlass*0.25);
  }
  if(uDelete>0.001){
    col = mix(col, col*vec3(1.15,0.68,0.42), uDelete*0.65);
    col *= (1.0 - 0.33*uDelete);
  }
  frag = vec4(col, uAlpha);
}"""
    }
}

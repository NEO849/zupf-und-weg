package com.f3datasolutions.zupfundweg.ansichten

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.f3datasolutions.zupfundweg.dienste.Zeitraum

private val Tintenpetrol = Color(0xFF0B2127)
private val Nebelweiss = Color(0xFFE9E3D8)
private val Jade = Color(0xFF6FC3A1)
private val Kupfer = Color(0xFFC98A5B)

/**
 * Start-Menue: lebendiger Hintergrund (zwei langsam driftende Lichtschleier), der Titel
 * mit Spiegel-Reflex, und die Zeitraeume als kaskadierende Glaskarten mit echter Fotozahl.
 * Alles neigt sich leicht mit dem Handy (Parallaxe ueber den Beschleunigungssensor).
 */
@Composable
fun MenueBildschirm(
    zaehlung: Map<Zeitraum, Int>,
    onWaehle: (Zeitraum) -> Unit,
    onEffekte: () -> Unit
) {
    val ctx = LocalContext.current
    var neige by remember { mutableFloatStateOf(0f) }

    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (e.sensor.type != Sensor.TYPE_ACCELEROMETER) return
                val z = (-e.values[0] / 9.81f).coerceIn(-1f, 1f)
                neige = neige * 0.85f + z * 0.15f
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sensor?.let { sm.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        onDispose { sm?.unregisterListener(listener) }
    }

    val takt = rememberInfiniteTransition(label = "aurora")
    val a1 by takt.animateFloat(0f, 1f, infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Reverse), label = "a1")
    val a2 by takt.animateFloat(0f, 1f, infiniteRepeatable(tween(18000, easing = LinearEasing), RepeatMode.Reverse), label = "a2")

    Box(
        Modifier
            .fillMaxSize()
            .background(Tintenpetrol)
            .drawBehind {
                val w = size.width; val h = size.height
                drawRect(
                    Brush.radialGradient(
                        listOf(Jade.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(w * (0.25f + 0.20f * a1) + neige * 40f, h * (0.20f + 0.10f * a1)),
                        radius = w * 0.9f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(Kupfer.copy(alpha = 0.13f), Color.Transparent),
                        center = Offset(w * (0.80f - 0.25f * a2) + neige * 40f, h * (0.44f + 0.14f * a2)),
                        radius = w * 0.95f
                    )
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(66.dp))
            TitelReflex()
            Spacer(Modifier.height(10.dp))
            Text("Wähle, wo du aufräumen möchtest", color = Nebelweiss.copy(alpha = 0.7f), fontSize = 14.sp)
            Spacer(Modifier.height(34.dp))

            val eintraege = Zeitraum.entries.filter { (zaehlung[it] ?: 0) > 0 || it == Zeitraum.ALLE }
            eintraege.forEachIndexed { i, z ->
                val n = zaehlung[z] ?: 0
                val akzent = if (i % 2 == 0) Jade else Kupfer
                GlasKarte(z.anzeige, "$n Fotos", akzent, i, { neige }) { onWaehle(z) }
                Spacer(Modifier.height(14.dp))
            }

            Spacer(Modifier.height(12.dp))
            EffekteKnopf({ neige }, onEffekte)
            Spacer(Modifier.height(44.dp))
        }
    }
}

@Composable
private fun EffekteKnopf(neige: () -> Float, onClick: () -> Unit) {
    val ia = remember { MutableInteractionSource() }
    val gedrueckt by ia.collectIsPressedAsState()
    val s by animateFloatAsState(if (gedrueckt) 0.96f else 1f, spring(), label = "s")
    Box(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer { scaleX = s; scaleY = s; translationX = neige() * 12f }
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Kupfer.copy(alpha = 0.20f), Kupfer.copy(alpha = 0.08f))))
            .border(1.dp, Kupfer.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable(interactionSource = ia, indication = null) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text("\u2728  Effekte einstellen", color = Kupfer, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

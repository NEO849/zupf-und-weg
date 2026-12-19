package com.f3datasolutions.zupfundweg.ansichten

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.f3datasolutions.zupfundweg.dienste.EffektEinstellungen
import com.f3datasolutions.zupfundweg.dienste.PlatzhalterFoto
import com.f3datasolutions.zupfundweg.grafik.FotoGlFlaeche

private val Tintenpetrol = Color(0xFF0B2127)
private val Nebelweiss = Color(0xFFE9E3D8)
private val Jade = Color(0xFF6FC3A1)
private val Kupfer = Color(0xFFC98A5B)

/**
 * Effekte einstellen: oben eine LIVE-Vorschau der Gummihaut (ein Platzhalter-Foto, das man
 * direkt anfassen kann), darunter drei einfache Regler. Weil die Simulation die Werte in
 * jedem Frame liest, veraendert jeder Reglerzug die Haut sofort sichtbar. Wird beim
 * Verlassen gespeichert.
 */
@Composable
fun EffekteBildschirm(onZurueck: () -> Unit) {
    val ctx = LocalContext.current
    val vorschau = remember { FotoGlFlaeche(ctx, -1, null) { PlatzhalterFoto.erzeuge(it) } }

    var weichheit by remember { mutableFloatStateOf(EffektEinstellungen.weichheit) }
    var tempo by remember { mutableFloatStateOf(EffektEinstellungen.tempo) }
    var woelbung by remember { mutableFloatStateOf(EffektEinstellungen.woelbungRoh) }

    val lebenszyklus = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lebenszyklus, vorschau) {
        val beobachter = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> vorschau.onResume()
                Lifecycle.Event.ON_PAUSE -> { vorschau.onPause(); EffektEinstellungen.speichere(ctx) }
                else -> {}
            }
        }
        lebenszyklus.addObserver(beobachter)
        onDispose {
            lebenszyklus.removeObserver(beobachter)
            vorschau.onPause()
            vorschau.freigeben()
            EffektEinstellungen.speichere(ctx)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Tintenpetrol)
            .padding(horizontal = 22.dp)
    ) {
        Spacer(Modifier.height(44.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "\u2039 Zurück",
                color = Nebelweiss.copy(alpha = 0.85f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onZurueck() }.padding(horizontal = 6.dp, vertical = 4.dp)
            )
            Spacer(Modifier.fillMaxWidth().weight(1f))
            Text("Effekte", color = Nebelweiss, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.fillMaxWidth().weight(1f))
            Text(
                "Zurücksetzen",
                color = Kupfer,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                    EffektEinstellungen.zuruecksetzen()
                    weichheit = EffektEinstellungen.weichheit
                    tempo = EffektEinstellungen.tempo
                    woelbung = EffektEinstellungen.woelbungRoh
                }.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(300.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, Jade.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
        ) {
            AndroidView(factory = { vorschau }, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Zieh am Foto, um die Wirkung zu spüren",
            color = Nebelweiss.copy(alpha = 0.55f),
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth(),
        )

        Spacer(Modifier.height(20.dp))
        Regler("Weichheit", weichheit) { weichheit = it; EffektEinstellungen.weichheit = it }
        Regler("Tempo", tempo) { tempo = it; EffektEinstellungen.tempo = it }
        Regler("Wölbung", woelbung) { woelbung = it; EffektEinstellungen.woelbungRoh = it }
    }
}

@Composable
private fun Regler(name: String, wert: Float, onWert: (Float) -> Unit) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, color = Nebelweiss, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text("${(wert * 100).toInt()}%", color = Jade, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = wert,
            onValueChange = onWert,
            colors = SliderDefaults.colors(
                thumbColor = Jade,
                activeTrackColor = Jade,
                inactiveTrackColor = Nebelweiss.copy(alpha = 0.18f)
            )
        )
    }
}

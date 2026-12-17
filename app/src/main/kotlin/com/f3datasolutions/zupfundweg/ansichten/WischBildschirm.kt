package com.f3datasolutions.zupfundweg.ansichten

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.f3datasolutions.zupfundweg.grafik.FotoGlFlaeche
import com.f3datasolutions.zupfundweg.grafik.GefuehlsWerte
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Tintenpetrol = Color(0xFF0B2127)
private val Nebelweiss = Color(0xFFE9E3D8)
private val Jadegruen = Color(0xFF6FC3A1)
private val Kupfer = Color(0xFFC98A5B)

/**
 * Prototyp-Bildschirm: die Gummi-Membran als Hintergrund (OpenGL ueber AndroidView, weil
 * Compose selbst kein OpenGL rendert), darueber der animierte Titel, der Entscheidungs-
 * Zaehler, die grossen Tasten und der Rueckgaengig-Knopf (nur nach Loeschen, 1,5 s sichtbar).
 */
@Composable
fun WischBildschirm() {
    val ctx = LocalContext.current
    val flaeche = remember { FotoGlFlaeche(ctx) }

    var behalten by remember { mutableIntStateOf(0) }
    var rueckSichtbar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var versteckJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        flaeche.beiEntscheidung = { loeschen, anzahlBehalten ->
            behalten = anzahlBehalten
            if (loeschen) {
                rueckSichtbar = true
                versteckJob?.cancel()
                versteckJob = scope.launch {
                    delay(GefuehlsWerte.RUECK_SICHTBAR_MS)
                    rueckSichtbar = false
                }
            }
        }
        flaeche.onResume()
        onDispose {
            versteckJob?.cancel()
            flaeche.onPause()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Tintenpetrol)
    ) {
        AndroidView(factory = { flaeche }, modifier = Modifier.fillMaxSize())

        // Titel oben mit Spiegel-Reflex
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 52.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            TitelReflex()
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Behalten: $behalten",
                color = Nebelweiss.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Rueckgaengig-Knopf (nur nach Loeschen, 1,5 s)
        AnimatedVisibility(
            visible = rueckSichtbar,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 21.dp, bottom = 108.dp),
            enter = fadeIn(tween(300)) + scaleIn(initialScale = 0.8f, animationSpec = tween(300)),
            exit = fadeOut(tween(250)) + scaleOut(targetScale = 0.8f, animationSpec = tween(250))
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(Kupfer.copy(alpha = 0.16f))
                    .border(1.dp, Kupfer.copy(alpha = 0.85f), RoundedCornerShape(11.dp))
                    .clickable {
                        flaeche.macheRueckgaengig()
                        rueckSichtbar = false
                        versteckJob?.cancel()
                    }
                    .padding(horizontal = 13.dp, vertical = 9.dp)
            ) {
                Text("\u21B6 Zurück", color = Kupfer, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Grosse Tasten unten
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = 22.dp, end = 22.dp, bottom = 34.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            GrosseTaste("Löschen", Kupfer, Modifier.weight(1f)) { flaeche.tasteLoeschen() }
            GrosseTaste("Behalten", Jadegruen, Modifier.weight(1f)) { flaeche.tasteBehalten() }
        }
    }
}

@Composable
private fun GrosseTaste(text: String, farbe: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(farbe.copy(alpha = 0.16f))
            .border(1.2.dp, farbe.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = farbe, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

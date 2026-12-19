package com.f3datasolutions.zupfundweg.ansichten

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.f3datasolutions.zupfundweg.dienste.FortschrittSpeicher
import com.f3datasolutions.zupfundweg.dienste.FotoGalerie
import com.f3datasolutions.zupfundweg.dienste.Zeitraum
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
 * Der Wisch-Bildschirm mit echten Galerie-Fotos: Gummi-Membran als Hintergrund, oben die
 * Kopfzeile (zurueck, Zeitraum, Behalten-Zaehler, Loeschen-Chip), unten die grossen Tasten
 * und der Rueckgaengig-Knopf. Geloescht wird nie direkt - vorgemerkte Fotos wandern auf
 * Wunsch in den System-Papierkorb (widerrufbar).
 */
@Composable
fun WischBildschirm(
    zeitraum: Zeitraum,
    fotos: List<FotoGalerie.Eintrag>,
    speicher: FortschrittSpeicher,
    onFortschritt: () -> Unit,
    onZurueck: () -> Unit,
    onLoeschen: (List<Uri>, (Boolean) -> Unit) -> Unit
) {
    val ctx = LocalContext.current
    val resolver = ctx.contentResolver
    val flaeche = remember(fotos) {
        FotoGlFlaeche(ctx, fotos.size, fotos.map { it.uri }, fotos.map { it.id }) { i ->
            FotoGalerie.dekodiere(resolver, fotos[i].uri, 1080)
        }
    }

    var behalten by remember { mutableIntStateOf(0) }
    var vorgemerkt by remember(fotos) { mutableIntStateOf(speicher.papierkorbIds().size) }
    var fertig by remember { mutableStateOf(fotos.isEmpty()) }
    var rueckSichtbar by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var versteckJob by remember { mutableStateOf<Job?>(null) }

    val lebenszyklus = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lebenszyklus, flaeche) {
        flaeche.beiStatus = { b, _ -> behalten = b }
        flaeche.beiFertig = { fertig = true }
        flaeche.beiFotoEntschieden = { id, loeschen ->
            if (loeschen) speicher.merkePapierkorb(id) else speicher.merkeBehalten(id)
            vorgemerkt = speicher.papierkorbIds().size
            onFortschritt()
        }
        flaeche.beiFotoWiderruf = { id ->
            speicher.widerrufe(id)
            vorgemerkt = speicher.papierkorbIds().size
            onFortschritt()
        }
        flaeche.beiEntscheidung = { loeschen ->
            if (loeschen) {
                rueckSichtbar = true
                versteckJob?.cancel()
                versteckJob = scope.launch {
                    delay(GefuehlsWerte.RUECK_SICHTBAR_MS)
                    rueckSichtbar = false
                }
            }
        }
        val beobachter = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> flaeche.onResume()
                Lifecycle.Event.ON_PAUSE -> flaeche.onPause()
                else -> {}
            }
        }
        lebenszyklus.addObserver(beobachter)
        onDispose {
            lebenszyklus.removeObserver(beobachter)
            versteckJob?.cancel()
            // Callbacks loesen, damit eine noch in der Queue haengende GL-Meldung nicht mehr
            // in bereits entsorgten Compose-State schreibt (defensiv, kein Crash-Pfad).
            flaeche.beiStatus = null
            flaeche.beiFertig = null
            flaeche.beiEntscheidung = null
            flaeche.beiFotoEntschieden = null
            flaeche.beiFotoWiderruf = null
            flaeche.onPause()
            flaeche.freigeben()
        }
    }

    fun loescheVorgemerkte() {
        val idSnapshot = speicher.papierkorbIds()
        if (idSnapshot.isEmpty()) return
        // Ab Loesch-Start ist der 1,5-s-Rueckgaengig-Knopf veraltet (das Foto wandert in den
        // System-Papierkorb) -> ausblenden und Timer abbrechen, damit kein In-App-Undo darauf zeigt.
        rueckSichtbar = false
        versteckJob?.cancel()
        val basis = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val uris = idSnapshot.map { ContentUris.withAppendedId(basis, it) }
        onLoeschen(uris) { ok -> if (ok) vorgemerkt = speicher.papierkorbIds().size }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Tintenpetrol)
    ) {
        AndroidView(factory = { flaeche }, modifier = Modifier.fillMaxSize())

        // Kopfzeile
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 44.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "\u2039 Menü",
                color = Nebelweiss.copy(alpha = 0.9f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { onZurueck() }.padding(horizontal = 6.dp, vertical = 4.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(zeitraum.anzeige, color = Nebelweiss, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("Behalten: $behalten", color = Nebelweiss.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            AnimatedVisibility(
                visible = vorgemerkt > 0,
                enter = fadeIn(tween(220)) + scaleIn(initialScale = 0.85f, animationSpec = tween(220)),
                exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.85f, animationSpec = tween(200))
            ) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Kupfer.copy(alpha = 0.18f))
                        .border(1.dp, Kupfer.copy(alpha = 0.85f), RoundedCornerShape(12.dp))
                        .clickable { loescheVorgemerkte() }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text("$vorgemerkt zum Löschen", color = Kupfer, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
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

        // Fertig-Overlay
        if (fertig) {
            FertigOverlay(
                vorgemerkt = vorgemerkt,
                onLoeschen = { loescheVorgemerkte() },
                onZurueck = onZurueck
            )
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

@Composable
private fun FertigOverlay(vorgemerkt: Int, onLoeschen: () -> Unit, onZurueck: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Tintenpetrol.copy(alpha = 0.82f))
            // Overlay schluckt alle Taps (ohne Ripple), sonst fallen sie auf die Tasten/GL-Flaeche
            // darunter durch und loesen Entscheidungen hinter dem Deck-Ende aus.
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Text("Alle Fotos durch", color = Nebelweiss, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Schön aufgeräumt \u2764",
                color = Jadegruen,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(28.dp))
            if (vorgemerkt > 0) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Kupfer.copy(alpha = 0.18f))
                        .border(1.2.dp, Kupfer.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                        .clickable { onLoeschen() }
                        .padding(horizontal = 24.dp, vertical = 13.dp)
                ) {
                    Text("$vorgemerkt Fotos in den Papierkorb", color = Kupfer, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(14.dp))
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Jadegruen.copy(alpha = 0.16f))
                    .border(1.2.dp, Jadegruen.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                    .clickable { onZurueck() }
                    .padding(horizontal = 24.dp, vertical = 13.dp)
            ) {
                Text("Zurück zum Menü", color = Jadegruen, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

package com.f3datasolutions.zupfundweg

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.f3datasolutions.zupfundweg.ansichten.EffekteBildschirm
import com.f3datasolutions.zupfundweg.ansichten.MenueBildschirm
import com.f3datasolutions.zupfundweg.ansichten.WischBildschirm
import com.f3datasolutions.zupfundweg.dienste.EffektEinstellungen
import com.f3datasolutions.zupfundweg.dienste.FotoGalerie
import com.f3datasolutions.zupfundweg.dienste.Zeitraum
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val Tintenpetrol = Color(0xFF0B2127)
private val Nebelweiss = Color(0xFFE9E3D8)
private val Jade = Color(0xFF6FC3A1)

/**
 * Einstiegspunkt + Navigation. Fragt zuerst die Foto-Berechtigung, laedt die Galerie und
 * fuehrt zwischen Menue, Wisch-Bildschirm und Effekten. Das Loeschen laeuft ausschliesslich
 * ueber den System-Papierkorb (MediaStore.createTrashRequest) - widerrufbar, nie direkt.
 */
class HauptAktivitaet : ComponentActivity() {
    override fun onCreate(zustand: Bundle?) {
        super.onCreate(zustand)
        EffektEinstellungen.lade(this)
        setContent { App() }
    }
}

private enum class Schirm { MENUE, WISCH, EFFEKTE }

@Composable
private fun App() {
    val ctx = LocalContext.current
    val berechtigung = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    var hatZugriff by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, berechtigung) == PackageManager.PERMISSION_GRANTED)
    }
    val fragLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> hatZugriff = ok }

    var alle by remember { mutableStateOf<List<FotoGalerie.Eintrag>>(emptyList()) }
    var geladen by remember { mutableStateOf(false) }
    val jetzt = remember { System.currentTimeMillis() }
    LaunchedEffect(hatZugriff) {
        if (hatZugriff) {
            val liste = withContext(Dispatchers.IO) { FotoGalerie.ladeAlle(ctx.contentResolver) }
            alle = liste; geladen = true
        }
    }
    val zaehlung = remember(alle) { FotoGalerie.zaehle(alle, jetzt) }

    var nachLoeschen by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val loeschLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        nachLoeschen?.invoke(res.resultCode == Activity.RESULT_OK)
        nachLoeschen = null
    }
    fun papierkorb(uris: List<Uri>, fertig: (Boolean) -> Unit) {
        if (uris.isEmpty()) { fertig(false); return }
        try {
            val pi = MediaStore.createTrashRequest(ctx.contentResolver, uris, true)
            nachLoeschen = fertig
            loeschLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } catch (_: Exception) { fertig(false) }
    }

    var schirm by remember { mutableStateOf(Schirm.MENUE) }
    var zeitraum by remember { mutableStateOf(Zeitraum.ALLE) }

    if (!hatZugriff) {
        BerechtigungsBildschirm { fragLauncher.launch(berechtigung) }
        return
    }
    if (!geladen) {
        LadeBildschirm()
        return
    }

    BackHandler(enabled = schirm != Schirm.MENUE) { schirm = Schirm.MENUE }

    when (schirm) {
        Schirm.MENUE -> MenueBildschirm(
            zaehlung = zaehlung,
            onWaehle = { zeitraum = it; schirm = Schirm.WISCH },
            onEffekte = { schirm = Schirm.EFFEKTE }
        )
        Schirm.WISCH -> {
            val fotos = remember(zeitraum, alle) { FotoGalerie.filter(alle, zeitraum, jetzt) }
            WischBildschirm(
                zeitraum = zeitraum,
                fotos = fotos,
                onZurueck = { schirm = Schirm.MENUE },
                onLoeschen = { uris, cb -> papierkorb(uris, cb) }
            )
        }
        Schirm.EFFEKTE -> EffekteBildschirm(onZurueck = { schirm = Schirm.MENUE })
    }
}

@Composable
private fun BerechtigungsBildschirm(onFreigeben: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Tintenpetrol).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Zupf & Weg", color = Nebelweiss, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
        Spacer()
        Text(
            "Damit du deine Erinnerungen aufräumen kannst, braucht die App Zugriff auf deine Fotos. " +
                "Sie bleibt komplett auf dem Handy – nichts wird ins Internet geladen.",
            color = Nebelweiss.copy(alpha = 0.75f),
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )
        Spacer()
        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(Jade.copy(alpha = 0.16f))
                .border(1.2.dp, Jade.copy(alpha = 0.9f), RoundedCornerShape(14.dp))
                .clickable { onFreigeben() }
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Text("Fotos freigeben", color = Jade, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LadeBildschirm() {
    Box(Modifier.fillMaxSize().background(Tintenpetrol), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Jade)
    }
}

@Composable
private fun Spacer() {
    androidx.compose.foundation.layout.Spacer(Modifier.height(20.dp))
}

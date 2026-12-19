package com.f3datasolutions.zupfundweg

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.f3datasolutions.zupfundweg.ansichten.EffekteBildschirm
import com.f3datasolutions.zupfundweg.ansichten.MenueBildschirm
import com.f3datasolutions.zupfundweg.ansichten.WischBildschirm
import com.f3datasolutions.zupfundweg.dienste.EffektEinstellungen
import com.f3datasolutions.zupfundweg.dienste.FortschrittSpeicher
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

// Bild-Zugriff vorhanden? Ab A14 zaehlt auch der Teil-Zugriff ("nur ausgewaehlte Fotos",
// READ_MEDIA_VISUAL_USER_SELECTED) als Zugriff - sonst Sackgasse trotz erteilter Auswahl.
// Auf A13 (Zielgeraet) existiert diese Permission nicht -> Pruefung liefert dort nur denied, harmlos.
private fun hatMedienZugriff(ctx: Context): Boolean {
    fun erteilt(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    return when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
            erteilt(Manifest.permission.READ_MEDIA_IMAGES) ||
                erteilt(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> erteilt(Manifest.permission.READ_MEDIA_IMAGES)
        else -> erteilt(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    val berechtigung = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE

    var hatZugriff by remember {
        mutableStateOf(hatMedienZugriff(ctx))
    }
    val prefs = remember { ctx.getSharedPreferences("zupf_berecht", Context.MODE_PRIVATE) }
    var schonGefragt by remember { mutableStateOf(prefs.getBoolean("je_gefragt", false)) }
    val fragLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        hatZugriff = hatMedienZugriff(ctx); schonGefragt = true   // Teil-Zugriff zaehlt mit (A14+)
    }

    // Beim Zurueckkommen (z. B. aus den System-Einstellungen) die Berechtigung neu pruefen,
    // damit die Nutzerin nicht in einer Sackgasse haengen bleibt.
    val lebenszyklus = LocalLifecycleOwner.current
    DisposableEffect(lebenszyklus) {
        val beobachter = LifecycleEventObserver { _, ereignis ->
            if (ereignis == Lifecycle.Event.ON_RESUME) {
                hatZugriff = hatMedienZugriff(ctx)
            }
        }
        lebenszyklus.lifecycle.addObserver(beobachter)
        onDispose { lebenszyklus.lifecycle.removeObserver(beobachter) }
    }

    // Merkt dauerhaft, welche Fotos schon entschieden sind (behalten/loeschen). fortschrittVersion
    // wird nach jeder Entscheidung/Loeschung erhoeht -> loest ein Neuzaehlen der Menue-Zahlen aus.
    val speicher = remember { FortschrittSpeicher(ctx) }
    var fortschrittVersion by remember { mutableIntStateOf(0) }

    var alle by remember { mutableStateOf<List<FotoGalerie.Eintrag>>(emptyList()) }
    var zaehlung by remember { mutableStateOf<Map<Zeitraum, Int>>(emptyMap()) }
    var geladen by remember { mutableStateOf(false) }
    val jetzt = remember { System.currentTimeMillis() }
    LaunchedEffect(hatZugriff) {
        if (hatZugriff) {
            // Laden auf dem Hintergrund-Thread - nie auf dem UI-Thread, sonst ruckelt es
            // bei sehr grossen Galerien beim Fertigladen.
            val liste = withContext(Dispatchers.IO) { FotoGalerie.ladeAlle(ctx.contentResolver) }
            alle = liste; geladen = true
        }
    }
    // Menue-Zahlen = NOCH NICHT entschiedene Fotos je Zeitraum (frisch nach jeder Runde).
    LaunchedEffect(alle, fortschrittVersion) {
        if (geladen) {
            zaehlung = withContext(Dispatchers.IO) {
                FotoGalerie.zaehle(alle.filterNot { speicher.istErledigt(it.id) }, jetzt)
            }
        }
    }

    // Grosse Loesch-Mengen koennen das Binder-Transaktionslimit (~1 MB) EINER createTrashRequest
    // sprengen -> deshalb in Bloecken, je Block ein System-Dialog, Teilerfolge werden gezaehlt.
    val loeschBlockGroesse = 500
    var nachLoeschen by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    var zuLoeschen by remember { mutableStateOf<List<Uri>>(emptyList()) }       // Block im aktuellen Dialog
    var warteschlange by remember { mutableStateOf<List<Uri>>(emptyList()) }    // noch offene Bloecke
    var irgendErfolg by remember { mutableStateOf(false) }
    var starteNaechstenBlock: () -> Unit = {}
    val loeschLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val ok = res.resultCode == Activity.RESULT_OK
        if (ok) {
            val ids = zuLoeschen.mapNotNull { runCatching { ContentUris.parseId(it) }.getOrNull() }.toSet()
            alle = alle.filterNot { it.id in ids }     // sind jetzt im System-Papierkorb -> aus der Liste
            speicher.entferne(ids)                      // und aus der Buchfuehrung nehmen
            fortschrittVersion++                        // Menue-Zahlen aktualisieren
            irgendErfolg = true
        }
        zuLoeschen = emptyList()
        if (ok && warteschlange.isNotEmpty()) {
            starteNaechstenBlock()                      // naechsten Block zur Bestaetigung zeigen
        } else {                                        // alle Bloecke durch ODER Nutzerin hat abgebrochen
            warteschlange = emptyList()
            nachLoeschen?.invoke(irgendErfolg)
            nachLoeschen = null
        }
    }
    starteNaechstenBlock = sb@{
        val block = warteschlange.take(loeschBlockGroesse)
        warteschlange = warteschlange.drop(block.size)
        if (block.isEmpty()) {                          // nichts mehr offen -> abschliessen
            nachLoeschen?.invoke(irgendErfolg); nachLoeschen = null
            return@sb
        }
        zuLoeschen = block
        try {
            val pi = MediaStore.createTrashRequest(ctx.contentResolver, block, true)
            loeschLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } catch (_: Exception) {                        // Block fehlgeschlagen -> ueberspringen, weiter
            zuLoeschen = emptyList()
            starteNaechstenBlock()
        }
    }
    fun papierkorb(uris: List<Uri>, fertig: (Boolean) -> Unit) {
        if (nachLoeschen != null) return               // Reentrancy-Schutz: laeuft schon ein Dialog
        if (uris.isEmpty()) { fertig(false); return }
        nachLoeschen = fertig
        irgendErfolg = false
        warteschlange = uris
        starteNaechstenBlock()
    }

    // rememberSaveable mit explizitem Saver (Enum-Name als String = garantiert bundle-faehig):
    // Schirm/Zeitraum ueberleben auch Prozess-Tod (Speicherdruck im Hintergrund), nicht nur
    // Rotation. Der Foto-Fortschritt haengt ohnehin am FortschrittSpeicher; hier geht es nur um
    // die zuletzt gesehene Position. Fallback auf den Default, falls der Name mal nicht passt.
    val schirmSaver = Saver<Schirm, String>(save = { it.name },
        restore = { runCatching { Schirm.valueOf(it) }.getOrDefault(Schirm.MENUE) })
    val zeitraumSaver = Saver<Zeitraum, String>(save = { it.name },
        restore = { runCatching { Zeitraum.valueOf(it) }.getOrDefault(Zeitraum.ALLE) })
    var schirm by rememberSaveable(stateSaver = schirmSaver) { mutableStateOf(Schirm.MENUE) }
    var zeitraum by rememberSaveable(stateSaver = zeitraumSaver) { mutableStateOf(Zeitraum.ALLE) }

    if (!hatZugriff) {
        val activity = ctx as? Activity
        val dauerhaftAbgelehnt = schonGefragt && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, berechtigung)
        BerechtigungsBildschirm(
            dauerhaftAbgelehnt = dauerhaftAbgelehnt,
            onFreigeben = {
                prefs.edit().putBoolean("je_gefragt", true).apply()
                fragLauncher.launch(berechtigung)
            },
            onEinstellungen = {
                val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", ctx.packageName, null))
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ctx.startActivity(i)
            }
        )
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
            // Deck = Fotos im Zeitraum OHNE die bereits entschiedenen. Bewusst nur auf "zeitraum"
            // gemerkt (nicht auf "alle"), damit das Loeschen mitten in der Runde das Deck nicht
            // neu aufbaut; bei jedem Neu-Betreten wird frisch (ohne Erledigte) gefiltert.
            val fotos = remember(zeitraum) {
                FotoGalerie.filter(alle, zeitraum, jetzt).filterNot { speicher.istErledigt(it.id) }
            }
            WischBildschirm(
                zeitraum = zeitraum,
                fotos = fotos,
                speicher = speicher,
                onFortschritt = { fortschrittVersion++ },
                onZurueck = { schirm = Schirm.MENUE },
                onLoeschen = { uris, cb -> papierkorb(uris, cb) }
            )
        }
        Schirm.EFFEKTE -> EffekteBildschirm(onZurueck = { schirm = Schirm.MENUE })
    }
}

@Composable
private fun BerechtigungsBildschirm(
    dauerhaftAbgelehnt: Boolean,
    onFreigeben: () -> Unit,
    onEinstellungen: () -> Unit
) {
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
                .clickable { if (dauerhaftAbgelehnt) onEinstellungen() else onFreigeben() }
                .padding(horizontal = 28.dp, vertical = 14.dp)
        ) {
            Text(
                if (dauerhaftAbgelehnt) "Einstellungen öffnen" else "Fotos freigeben",
                color = Jade, fontSize = 16.sp, fontWeight = FontWeight.Bold
            )
        }
        if (dauerhaftAbgelehnt) {
            Spacer()
            Text(
                "Du hast den Zugriff abgelehnt. Bitte erlaube dort „Fotos und Medien“ – " +
                    "sobald du zurückkommst, geht es automatisch weiter.",
                color = Nebelweiss.copy(alpha = 0.6f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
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

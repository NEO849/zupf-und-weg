package com.f3datasolutions.zupfundweg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Die Markenfarben auch in Compose verfuegbar (spaeter in ein eigenes Theme ausgelagert).
private val Tintenpetrol = Color(0xFF0B2127)
private val Nebelweiss = Color(0xFFE9E3D8)

/**
 * Einstiegspunkt der App. Im Geruest zeigt sie nur den Titel – damit ist bewiesen,
 * dass die gesamte Build- und Signierkette bis zur lauffaehigen APK funktioniert.
 * Das eigentliche Gummi-Foto (GLSurfaceView) kommt im Prototyp-Schritt hinzu.
 */
class HauptAktivitaet : ComponentActivity() {
    override fun onCreate(zustand: Bundle?) {
        super.onCreate(zustand)
        setContent { StartGeruest() }
    }
}

@Composable
private fun StartGeruest() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Tintenpetrol)
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Zupf & Weg",
            color = Nebelweiss,
            fontSize = 44.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Für mein Schatzi, damit die schönen Erinnerungen bleiben",
            color = Nebelweiss.copy(alpha = 0.75f),
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 12.dp)
        )
    }
}

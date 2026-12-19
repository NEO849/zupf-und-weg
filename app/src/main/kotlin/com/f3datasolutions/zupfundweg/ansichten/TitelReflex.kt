package com.f3datasolutions.zupfundweg.ansichten

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.f3datasolutions.zupfundweg.R

// Farben exakt wie der glanz-text-Effekt auf f3-data-solutions.com
private val Nebelweiss = Color(0xFFE4DDD1)
private val Kupfer = Color(0xFFE0A65A)

/**
 * Titel "Zupf & Weg" in der weichen Schrift Quicksand mit dem exakten Spiegel-Reflex
 * von f3-data-solutions.com: ein schraeges Lichtband (Nebelweiss -> Kupfer -> weisser Kern
 * -> Kupfer -> Nebelweiss) wandert in ~1,4 s durch die Schrift, danach einige Sekunden Ruhe.
 * Umgesetzt als animierter, auf den Text geclippter Farbverlauf (das Compose-Pendant
 * zu background-clip:text).
 */
@Composable
fun TitelReflex(modifier: Modifier = Modifier) {
    val quicksand = remember { FontFamily(Font(R.font.quicksand_semibold, FontWeight.SemiBold)) }
    var breite by remember { mutableIntStateOf(1) }

    val trans = rememberInfiniteTransition(label = "glanz")
    // 5,5 s Gesamtzyklus wie auf der Webseite (linear; die 1,4-s-Wanderung steckt im Mapping unten)
    val t by trans.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(5500, easing = LinearEasing), RepeatMode.Restart),
        label = "t"
    )

    val bandPx = with(LocalDensity.current) { 150.dp.toPx() }
    // Ueber abgeleiteten Zustand: waehrend der ~45% Ruhephase (sweep==0) bleibt der Wert
    // KONSTANT -> keine Neuzusammensetzung; nur waehrend der 1,4-s-Wanderung wird neu gebaut.
    val offset by remember(bandPx) {
        derivedStateOf {
            val sweep = if (t < 0.55f) 1f - (t / 0.55f) else 0f
            -bandPx + sweep * (breite + bandPx)
        }
    }

    val brush = Brush.linearGradient(
        0.00f to Nebelweiss, 0.38f to Nebelweiss,
        0.46f to Kupfer, 0.50f to Color.White, 0.54f to Kupfer,
        0.62f to Nebelweiss, 1.00f to Nebelweiss,
        start = Offset(offset, 0f), end = Offset(offset + bandPx, 0f),
        tileMode = TileMode.Clamp
    )

    Text(
        text = "Zupf & Weg",
        modifier = modifier.onSizeChanged { if (it.width > 0) breite = it.width },
        style = TextStyle(
            brush = brush,
            fontFamily = quicksand,
            fontWeight = FontWeight.SemiBold,
            fontSize = 34.sp,
            letterSpacing = 0.5.sp
        )
    )
}

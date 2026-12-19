package com.f3datasolutions.zupfundweg.ansichten

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val NebelweissK = Color(0xFFE9E3D8)

/**
 * Eine "lebende" Glaskarte: fuehlt sich an wie ein schwebendes Glasplaettchen.
 * Sie atmet (leichtes Auf/Ab), kaskadiert beim Erscheinen gestaffelt herein, ueber sie
 * wandert ein Schimmer-Band, auf Druck federt sie leicht ein, und sie neigt/parallaxt
 * mit dem Handy. Bewusst zurueckhaltend - edel, nicht kitschig.
 *
 * FLUESSIGKEIT: Alle dauerlaufenden Animationswerte (atem, schimmer, eintritt, neige) werden
 * ausschliesslich INNERHALB der graphicsLayer-/drawBehind-Lambdas gelesen. Dadurch loest ihre
 * Aenderung nur die Zeichen-/Layer-Phase aus, NICHT die teure Neuzusammensetzung der Karte.
 * neige kommt als () -> Float (deferred read), damit die Karte skippbar bleibt.
 */
@Composable
fun GlasKarte(
    titel: String,
    untertitel: String,
    akzent: Color,
    indexImStapel: Int,
    neige: () -> Float,
    onClick: () -> Unit
) {
    val interaktion = remember { MutableInteractionSource() }
    val gedrueckt by interaktion.collectIsPressedAsState()
    val druck by animateFloatAsState(
        if (gedrueckt) 0.965f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 650f), label = "druck"
    )

    val eintritt = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(90L + indexImStapel * 80L)
        eintritt.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 230f))
    }

    val takt = rememberInfiniteTransition(label = "karte$indexImStapel")
    val atem by takt.animateFloat(
        -1f, 1f,
        infiniteRepeatable(tween(2600 + indexImStapel * 170, easing = LinearEasing), RepeatMode.Reverse),
        label = "atem"
    )
    val schimmer = takt.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(4200, delayMillis = indexImStapel * 520, easing = LinearEasing), RepeatMode.Restart),
        label = "schimmer"
    )

    val bandPx = with(LocalDensity.current) { 130.dp.toPx() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(86.dp)
            .graphicsLayer {
                val e = eintritt.value
                alpha = e
                translationY = (1f - e) * 48f + atem * 4f
                translationX = neige() * 20f
                scaleX = druck * (0.93f + 0.07f * e)
                scaleY = druck * (0.93f + 0.07f * e)
                rotationZ = neige() * 0.9f
            }
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.verticalGradient(
                    listOf(akzent.copy(alpha = 0.22f), akzent.copy(alpha = 0.06f), Color.White.copy(alpha = 0.02f))
                )
            )
            .border(1.2.dp, akzent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaktion, indication = null) { onClick() }
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        // Wanderndes Schimmer-Band: Animationswert erst in der Zeichenphase gelesen (kein Recompose).
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val off = -bandPx + schimmer.value * (size.width + bandPx)
                    drawRect(
                        brush = Brush.linearGradient(
                            0f to Color.Transparent,
                            0.5f to Color.White.copy(alpha = 0.07f),
                            1f to Color.Transparent,
                            start = Offset(off, 0f), end = Offset(off + bandPx, 0f)
                        )
                    )
                }
        )
        Column {
            Text(titel, color = NebelweissK, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Text(untertitel, color = akzent.copy(alpha = 0.92f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        Text("›", color = akzent, fontSize = 28.sp, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

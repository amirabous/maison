package com.amy.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.SubcomposeAsyncImage
import com.amy.app.data.Urls
import com.amy.app.ui.theme.AmyColors
import com.amy.app.ui.theme.AmyType
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// The soft gradient "photos" of the mockups (.mood--salon, .mood--linen…), drawn exactly
// like the website's CSS: one linear gradient + one soft elliptic light on top.

private data class Light(val rx: Float, val ry: Float, val cx: Float, val cy: Float, val color: Color)
private data class Mood(val light: Light, val angle: Float, val stops: List<Pair<Float, Color>>)

private val MOODS = mapOf(
    "salon" to Mood(Light(.42f, .60f, .74f, .28f, Color(255, 224, 178).copy(alpha = .55f)), 180f,
        listOf(0f to Color(0xFF2E2822), .6f to Color(0xFF1B1814), 1f to Color(0xFF0E0D0C))),
    "stone" to Mood(Light(.60f, .50f, .30f, .30f, Color(236, 226, 208).copy(alpha = .9f)), 160f,
        listOf(0f to Color(0xFFCFC4B2), .7f to Color(0xFF8D8170), 1f to Color(0xFF5E554A))),
    "walnut" to Mood(Light(.50f, .45f, .65f, .35f, Color(214, 170, 120).copy(alpha = .45f)), 200f,
        listOf(0f to Color(0xFF4A3528), .75f to Color(0xFF22180F), 1f to Color(0xFF22180F))),
    "linen" to Mood(Light(.55f, .50f, .50f, .30f, Color(255, 250, 240).copy(alpha = .95f)), 180f,
        listOf(0f to Color(0xFFE2DBCF), 1f to Color(0xFFB9AE9C))),
    "moss" to Mood(Light(.50f, .40f, .40f, .30f, Color(214, 206, 170).copy(alpha = .45f)), 170f,
        listOf(0f to Color(0xFF3D4033), .8f to Color(0xFF1D1F18), 1f to Color(0xFF1D1F18))),
    "dusk" to Mood(Light(.40f, .50f, .20f, .25f, Color(240, 196, 150).copy(alpha = .5f)), 190f,
        listOf(0f to Color(0xFF5A4A3D), .7f to Color(0xFF2A221C), 1f to Color(0xFF14110E))),
)

private fun DrawScope.paintMood(mood: Mood) {
    val w = size.width
    val h = size.height
    // CSS linear-gradient(angle): 0deg points up, 90deg points right.
    val rad = Math.toRadians(mood.angle.toDouble())
    val dx = sin(rad).toFloat()
    val dy = -cos(rad).toFloat()
    val half = (abs(w * dx) + abs(h * dy)) / 2
    val c = Offset(w / 2, h / 2)
    drawRect(Brush.linearGradient(*mood.stops.toTypedArray(), start = c - Offset(dx * half, dy * half), end = c + Offset(dx * half, dy * half)))
    // The soft light: a radial gradient squashed into an ellipse, fading out at 70 %.
    val l = mood.light
    val rx = l.rx * w
    val ry = l.ry * h
    val center = Offset(l.cx * w, l.cy * h)
    scale(1f, ry / rx, pivot = center) {
        drawCircle(
            Brush.radialGradient(0f to l.color, .7f to l.color.copy(alpha = 0f), 1f to l.color.copy(alpha = 0f), center = center, radius = rx),
            radius = rx,
            center = center,
        )
    }
}

/** Paints one of the mood gradients behind the content. */
fun Modifier.mood(name: String): Modifier {
    val mood = MOODS[name] ?: return this.background(AmyColors.Paper)
    return this.drawBehind { paintMood(mood) }
}

fun isDarkMood(name: String) = name in setOf("walnut", "moss", "dusk", "salon")

private val BY_COLOR = mapOf("bone" to "linen", "sand" to "stone", "walnut" to "walnut", "moss" to "moss", "clay" to "dusk", "ink" to "salon")
private val ALL = listOf("linen", "stone", "walnut", "dusk", "moss")

/** Until a piece has a real photo, it gets the gradient matching its colour (same rule as the website's moodFor()). */
fun moodFor(id: String, color: String? = null): String {
    color?.lowercase()?.let { BY_COLOR[it] }?.let { return it }
    return ALL[id.sumOf { it.code } % ALL.size]
}

/**
 * A photo from the Amy API (or the mood gradient while there is none / while it loads).
 * Photo links are fixed for the phone first (localhost → the Mac).
 */
@Composable
fun Photo(
    url: String?,
    modifier: Modifier = Modifier,
    fallbackMood: String = "linen",
    contentScale: ContentScale = ContentScale.Crop,
    credit: String? = null,
    /** false for cut-outs (transparent PNGs): no gradient behind them, only the piece. */
    backdrop: Boolean = true,
) {
    Box(if (backdrop || url.isNullOrBlank()) modifier.mood(fallbackMood) else modifier) {
        if (!url.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = Urls.forPhone(url),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = contentScale,
            )
        }
        if (credit != null && url.isNullOrBlank()) {
            Text(
                credit.uppercase(),
                Modifier.align(Alignment.BottomStart).padding(16.dp),
                style = AmyType.caps(10.sp).copy(color = if (isDarkMood(fallbackMood)) AmyColors.BoneSoft else AmyColors.TextMuted),
            )
        }
    }
}

/** A round portrait, or the first letter of the name. */
@Composable
fun Avatar(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, dark: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape).background(if (dark) AmyColors.BoneFaint else AmyColors.Paper),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = Urls.forPhone(url),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                name.take(1).uppercase(),
                style = AmyType.display((size.value * 0.45f).sp).copy(color = if (dark) AmyColors.Bone else AmyColors.Ink),
            )
        }
    }
}

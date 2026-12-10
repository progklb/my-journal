package app.myjournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.Celebration
import app.myjournal.data.Defaults
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val SHOW_MS = 2800

/**
 * Plays over the whole app without catching touches. A finished goal fires
 * star fountains from both bottom corners; a perfect week gets spinning rays
 * and confetti in every area's colour.
 */
@Composable
fun BoxScope.CelebrationOverlay(c: Celebration?, onDone: () -> Unit) {
    if (c == null) return
    val t = LocalJournalTheme.current
    key(c.id) {
        val p = remember { Animatable(0f) }
        var show by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            show = true
            launch { p.animateTo(1f, tween(SHOW_MS, easing = LinearEasing)) }
            delay(SHOW_MS.toLong())
            show = false
            delay(300)
            onDone()
        }
        val gold = Color(0xFFFFD54F)
        val colors = if (c.kind == Celebration.Kind.Goal) listOf(gold, t.accent, t.accent2)
        else Defaults.categories.map { Color(it.color) }
        val bits = remember { List(if (c.kind == Celebration.Kind.Goal) 70 else 130) { Bit(Random.nextFloat(), Random.nextFloat(), Random.nextFloat(), Random.nextFloat()) } }

        Canvas(Modifier.matchParentSize()) {
            if (c.kind == Celebration.Kind.Goal) stars(p.value, bits, colors) else {
                rays(p.value, t.accent, t.accent2)
                rain(p.value, bits, colors)
            }
        }
        AnimatedVisibility(
            show, Modifier.align(Alignment.Center).padding(24.dp),
            enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), initialScale = 2.2f) + fadeIn(tween(120)),
            exit = scaleOut(targetScale = 0.8f) + fadeOut(),
        ) {
            val shape = RoundedCornerShape(t.radius)
            Column(
                Modifier
                    .graphicsLayer { rotationZ = if (t.shoutyHeadings) -4f else 0f }
                    .background(t.card, shape)
                    .border(4.dp, t.accent2, shape)
                    .padding(horizontal = 28.dp, vertical = 18.dp)
                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val title = if (c.kind == Celebration.Kind.Goal) "★ ${c.title} ★" else "🤘 ${c.title} 🤘"
                Text(
                    if (t.shoutyHeadings) title.uppercase() else title,
                    color = t.accent, fontFamily = t.headingFont, fontWeight = FontWeight.Black, fontSize = 28.sp,
                    lineHeight = 34.sp, textAlign = TextAlign.Center,
                )
                Text(c.detail, color = t.text, fontSize = 17.sp, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Four random numbers in 0..1 that decide one particle's path. */
private class Bit(val a: Float, val b: Float, val c: Float, val d: Float)

private fun DrawScope.stars(p: Float, bits: List<Bit>, colors: List<Color>) {
    bits.forEachIndexed { i, b ->
        val local = ((p - b.d * 0.35f) / 0.65f)
        if (local <= 0f || local >= 1f) return@forEachIndexed
        val left = i % 2 == 0
        val vx = (0.1f + b.a * 0.6f) * size.width * (if (left) 1 else -1)
        val x = (if (left) 0f else size.width) + vx * local
        val y = size.height - (1.3f + b.b * 1.1f) * size.height * local + 1.7f * size.height * local * local
        val r = (7f + b.c * 12f) * density
        rotate(local * 540f * (if (left) 1 else -1), Offset(x, y)) {
            drawPath(star(Offset(x, y), r), colors[i % colors.size].copy(alpha = (1f - local) * 0.6f + 0.4f * (if (local < 0.9f) 1f else 0f)))
        }
    }
}

private fun star(c: Offset, r: Float) = Path().apply {
    for (k in 0 until 10) {
        val a = -PI / 2 + k * PI / 5
        val rad = if (k % 2 == 0) r else r * 0.45f
        val x = c.x + (cos(a) * rad).toFloat()
        val y = c.y + (sin(a) * rad).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.rays(p: Float, one: Color, two: Color) {
    val strength = (minOf(p * 6f, (1f - p) * 4f, 1f)).coerceAtLeast(0f) * 0.28f
    if (strength <= 0f) return
    val reach = size.maxDimension
    rotate(p * 70f, center) {
        for (k in 0 until 12) {
            val a = k * 2 * PI / 12
            val w = PI / 22
            val path = Path().apply {
                moveTo(center.x, center.y)
                lineTo(center.x + (cos(a - w) * reach).toFloat(), center.y + (sin(a - w) * reach).toFloat())
                lineTo(center.x + (cos(a + w) * reach).toFloat(), center.y + (sin(a + w) * reach).toFloat())
                close()
            }
            drawPath(path, (if (k % 2 == 0) one else two).copy(alpha = strength))
        }
    }
}

private fun DrawScope.rain(p: Float, bits: List<Bit>, colors: List<Color>) {
    val fade = ((1f - p) * 5f).coerceIn(0f, 1f)
    bits.forEachIndexed { i, b ->
        val y = (-0.15f - b.b * 0.8f + p * (1.5f + b.c * 0.8f)) * size.height
        val x = b.a * size.width + sin(p * 9f + b.d * 6.28f) * 24f * density
        val s = (6f + b.c * 7f) * density
        rotate(p * 720f * (b.d - 0.5f) * 2f, Offset(x, y)) {
            drawRect(colors[i % colors.size].copy(alpha = fade), Offset(x - s / 2, y - s / 4), Size(s, s / 2))
        }
    }
}

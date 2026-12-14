package app.myjournal.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.myjournal.JournalViewModel
import app.myjournal.data.Defaults
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A branch from (x0,y0) to (x1,y1) in 0..1 space (y down), [w] its thickness as a share of the width. */
private class Branch(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val w: Float)
/** A spot a leaf can grow: position and the direction it points, in degrees. */
private class Spot(val x: Float, val y: Float, val angle: Float)

/** The same tree every time: branches, and leaf spots shuffled so leaves spread over the crown as they arrive. */
private val tree: Pair<List<Branch>, List<Spot>> = run {
    val rnd = Random(7)
    val branches = mutableListOf<Branch>()
    val spots = mutableListOf<Spot>()
    fun grow(x: Float, y: Float, a: Double, len: Float, w: Float, depth: Int) {
        val x1 = x + (cos(a) * len).toFloat()
        val y1 = y - (sin(a) * len).toFloat() * 1.15f
        branches += Branch(x, y, x1, y1, w)
        if (depth >= 4) repeat(if (depth == 4) 2 else 3) {
            val k = 0.35f + rnd.nextFloat() * 0.65f
            val deg = Math.toDegrees(a).toFloat()
            spots += Spot(x + (x1 - x) * k + (rnd.nextFloat() - 0.5f) * 0.02f, y + (y1 - y) * k + (rnd.nextFloat() - 0.5f) * 0.02f,
                -deg + (rnd.nextFloat() - 0.5f) * 110f)
        }
        if (depth == 8) return
        val n = if (depth < 2) 2 else if (rnd.nextFloat() < 0.3f) 3 else 2
        repeat(n) { i ->
            val spread = 0.38 + rnd.nextDouble() * 0.25
            val turn = (i - (n - 1) / 2.0) * spread * 1.3 + (rnd.nextDouble() - 0.5) * 0.25
            grow(x1, y1, a + turn, len * (0.72f + rnd.nextFloat() * 0.1f), w * 0.68f, depth + 1)
        }
    }
    grow(0.5f, 0.98f, Math.PI / 2, 0.2f, 0.045f, 0)
    branches to spots.shuffled(rnd)
}

/** Each logged mood is a leaf in its colour, oldest first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoodTree(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    var year by rememberSaveable { mutableStateOf(false) }
    val from = if (year) vm.today.withDayOfYear(1) else vm.today.withDayOfMonth(1)
    val moods = remember(vm.journal.days, from, vm.today) {
        vm.journal.days.entries
            .filter { (k, e) -> e.mood in 1..Defaults.moodNames.size && k >= from.toString() && k <= vm.today.toString() }
            .sortedBy { it.key }.map { it.value.mood }
    }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(year) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(1400, easing = FastOutSlowInEasing))
    }
    val (branches, spots) = tree
    val bark = Color(0xFF7A5234)

    JCard {
        SpacedRow {
            Heading("Mood tree", Modifier.weight(1f))
            JButton("Month", filled = !year) { year = false }
            JButton("Year", filled = year) { year = true }
        }
        Muted(if (moods.isEmpty()) "Pick a colour on Today and your first leaf grows here."
        else "${moods.size} ${if (moods.size == 1) "leaf" else "leaves"} " + if (year) "this year" else "this month")
        Spacer(Modifier.height(8.dp))
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.25f)
                .semantics {
                    contentDescription = "Mood tree: " + Defaults.moodOrder.map { "${moods.count { m -> m == it }} ${Defaults.moodNames[it - 1]}" }.joinToString()
                },
        ) {
            val w = size.width
            val h = size.height
            // The trunk and branches grow first, then the leaves pop on.
            val wood = (grow.value / 0.4f).coerceAtMost(1f)
            branches.forEachIndexed { i, b ->
                if (i > wood * branches.size) return@forEachIndexed
                drawLine(bark, Offset(b.x0 * w, b.y0 * h), Offset(b.x1 * w, b.y1 * h), (b.w * w).coerceAtLeast(1.2f), StrokeCap.Round)
            }
            drawLine(bark.copy(alpha = 0.4f), Offset(w * 0.3f, h * 0.985f), Offset(w * 0.7f, h * 0.985f), 3.dp.toPx(), StrokeCap.Round)
            val leafLen = (if (moods.size > 120) 11 else if (moods.size > 40) 14 else 18).dp.toPx()
            val shown = ((grow.value - 0.35f) / 0.65f).coerceIn(0f, 1f) * moods.size
            moods.forEachIndexed { i, m ->
                val s = ((shown - i) / 3f).coerceIn(0f, 1f)
                if (s <= 0f) return@forEachIndexed
                val spot = spots[i % spots.size]
                val c = Offset(spot.x * w, spot.y * h)
                rotate(spot.angle, c) {
                    val l = leafLen * s
                    drawOval(Color(Defaults.moodColors[m - 1]), Offset(c.x, c.y - l * 0.22f), Size(l, l * 0.44f))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Defaults.moodOrder.forEach { v ->
                SpacedRow(gap = 6.dp) {
                    Box(Modifier.size(12.dp).background(Color(Defaults.moodColors[v - 1]), CircleShape))
                    Muted("${Defaults.moodNames[v - 1]} ${moods.count { it == v }}")
                }
            }
        }
    }
}

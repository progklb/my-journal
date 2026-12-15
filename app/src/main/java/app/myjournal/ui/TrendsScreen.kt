package app.myjournal.ui

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.Defaults
import app.myjournal.data.Logic
import java.time.format.TextStyle
import java.util.Locale

private val shortDate = java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

@Composable
fun TrendsScreen(vm: JournalViewModel, wide: Boolean) {
    // This calendar week or month, so the grid fills in from the left as the days go by.
    // Stats count only the days so far.
    val period = remember(vm.today, vm.range) { Logic.periodDays(vm.today, vm.range) }
    val days = remember(period, vm.today) { period.filter { it <= vm.today } }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SpacedRow(Modifier.padding(bottom = 6.dp)) {
            Heading(
                if (vm.range == 7) "This week · " + period.first().format(shortDate) + " – " + period.last().format(shortDate)
                else vm.today.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                Modifier.weight(1f), size = 17.sp,
            )
            RangeToggle(vm.range, vm::pickRange)
        }
        Stats(vm, days)
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.55f)) { HabitGrid(vm, period) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoodTree(vm)
                    ByArea(vm, days)
                    WeightChart(vm)
                }
            }
        } else {
            HabitGrid(vm, period)
            MoodTree(vm)
            ByArea(vm, days)
            WeightChart(vm)
        }
    }
}

/** Week / Month switch with a sliding highlight. */
@Composable
private fun RangeToggle(range: Int, onPick: (Int) -> Unit) {
    val t = LocalJournalTheme.current
    val segW = 84.dp
    val x by animateDpAsState(if (range == 7) 0.dp else segW, spring(Spring.DampingRatioMediumBouncy), label = "seg")
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(8.dp))
    Box(
        Modifier
            .clip(shape)
            .background(t.card)
            .border(t.borderWidth, t.border, shape)
            .height(44.dp)
            .width(segW * 2)
    ) {
        Box(Modifier.offset(x = x).width(segW).fillMaxHeight().background(t.accent, shape))
        Row {
            listOf(7 to "Week", 30 to "Month").forEach { (r, label) ->
                Box(
                    Modifier
                        .width(segW)
                        .fillMaxHeight()
                        .selectable(range == r, role = Role.Tab) { onPick(r) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (range == r) t.onAccent else t.text, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun Stats(vm: JournalViewModel, days: List<java.time.LocalDate>) {
    val j = vm.journal
    val completion = Logic.completion(j, Logic.active(j), days)
    val logged = Logic.daysLogged(j, days)
    val mood = Logic.averageMood(j, days)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatCard(Modifier.weight(1f), "completion") { CountUp(completion, "%") }
        StatCard(Modifier.weight(1f), "days logged") { CountUp(logged, "") }
        StatCard(Modifier.weight(1f), "avg mood") {
            if (mood == 0) BigStat("–") else SpacedRow {
                Box(Modifier.size(20.dp).background(Color(Defaults.moodColors[mood - 1]), CircleShape))
                BigStat(Defaults.moodNames[mood - 1])
            }
        }
    }
}

@Composable
private fun StatCard(modifier: Modifier, label: String, value: @Composable () -> Unit) {
    JCard(modifier) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            value()
            Muted(label)
        }
    }
}

@Composable
private fun BigStat(text: String) {
    val t = LocalJournalTheme.current
    Text(text, color = t.text, fontSize = 26.sp, fontWeight = FontWeight.Bold, fontFamily = t.headingFont)
}

/** Numbers tick up to their value rather than appearing. */
@Composable
private fun CountUp(value: Int, suffix: String) {
    val shown by animateIntAsState(value, tween(700, easing = FastOutSlowInEasing), label = "count")
    BigStat("$shown$suffix")
}

private val CELL = 18.dp
private val GAP = 3.dp

@Composable
private fun HabitGrid(vm: JournalViewModel, days: List<java.time.LocalDate>) {
    val t = LocalJournalTheme.current
    val j = vm.journal
    val active = Logic.active(j)
    // Cells sweep in left to right whenever the range changes.
    val sweep = remember { Animatable(0f) }
    LaunchedEffect(vm.range) {
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
    }
    fun reveal(col: Int): Float = ((sweep.value * (days.size + 6) - col) / 6f).coerceIn(0f, 1f)

    JCard {
        Heading("Habit grid")
        Spacer(Modifier.height(8.dp))
        Column(Modifier.horizontalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GAP)) {
            Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.Bottom) {
                Spacer(Modifier.width(NAME_W))
                days.forEach { d ->
                    val label = if (days.size == 7)
                        d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) + d.dayOfMonth
                    else d.dayOfMonth.toString()
                    Text(label, Modifier.width(CELL), color = if (d == vm.today) t.text else t.muted, fontSize = 9.sp, textAlign = TextAlign.Center, maxLines = 1)
                }
                Text("%", Modifier.width(34.dp), color = t.muted, fontSize = 10.sp, textAlign = TextAlign.End)
                Text("🔥", Modifier.width(34.dp), fontSize = 10.sp, textAlign = TextAlign.End)
            }
            active.forEach { h ->
                val color = Color(Defaults.category(h.category).color)
                val pct = Logic.habitPercent(j, h, days.filter { it <= vm.today })
                val streak = Logic.streakLabel(j, h, vm.today)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(GAP),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = "${h.title}: $pct percent, streak $streak"
                    },
                ) {
                    Row(Modifier.width(NAME_W), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            h.title.substringBefore(" ("), Modifier.weight(1f, fill = false), color = t.text, fontSize = 13.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (h.target < 7) Text(" ${h.target}×/wk", color = t.muted, fontSize = 11.sp, maxLines = 1)
                    }
                    days.forEachIndexed { i, d ->
                        val done = Logic.isDone(j, d, h.id)
                        val ahead = d > vm.today
                        Box(
                            Modifier
                                .size(CELL)
                                .graphicsLayer { val r = reveal(i); alpha = r * if (ahead) 0.35f else 1f; scaleX = 0.4f + 0.6f * r; scaleY = scaleX }
                                .then(if (d == vm.today) Modifier.border(1.5.dp, t.text, RoundedCornerShape(4.dp)) else Modifier)
                                .background(if (done) color else t.border, RoundedCornerShape(4.dp))
                        )
                    }
                    Text("$pct", Modifier.width(34.dp), color = t.text, fontSize = 13.sp, textAlign = TextAlign.End)
                    Text(streak, Modifier.width(34.dp), color = t.text, fontSize = 13.sp, textAlign = TextAlign.End)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically) {
                Text("Mood", Modifier.width(NAME_W), color = t.text, fontSize = 13.sp)
                days.forEach { d ->
                    val m = j.days[d.toString()]?.mood ?: 0
                    Box(Modifier.width(CELL).height(CELL), contentAlignment = Alignment.Center) {
                        if (m in 1..Defaults.moodNames.size) Box(Modifier.size(12.dp).background(Color(Defaults.moodColors[m - 1]), CircleShape))
                    }
                }
            }
        }
    }
}

private val NAME_W = 150.dp

@Composable
private fun ByArea(vm: JournalViewModel, days: List<java.time.LocalDate>) {
    val t = LocalJournalTheme.current
    val active = Logic.active(vm.journal)
    JCard {
        Heading("By area")
        Spacer(Modifier.height(8.dp))
        Defaults.categories.forEach { cat ->
            val hs = active.filter { it.category == cat.key }
            if (hs.isEmpty()) return@forEach
            val p = Logic.completion(vm.journal, hs, days)
            SpacedRow(Modifier.padding(bottom = 8.dp)) {
                Text(cat.label, Modifier.width(100.dp), color = t.text, fontSize = 14.sp)
                ProgressBar(p / 100f, Modifier.weight(1f), color = Color(cat.color), height = 10.dp)
                Muted("$p%", Modifier.width(40.dp))
            }
        }
    }
}


@Composable
private fun WeightChart(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val unit = vm.journal.weightUnit
    val goal = Logic.fromKg(vm.journal.weightGoal, unit)
    val pts = remember(vm.journal.days, unit) { Logic.weighIns(vm.journal).map { it.first to Logic.fromKg(it.second, unit) } }
    JCard {
        Heading("Weight (towards ${Logic.oneDp(goal)} $unit)")
        Spacer(Modifier.height(8.dp))
        if (pts.size < 2) {
            Muted("Log your weight on at least two days to see the trend.")
            return@JCard
        }
        // The line draws itself in, then the dots pop on behind it.
        val draw = remember { Animatable(0f) }
        LaunchedEffect(pts) {
            draw.snapTo(0f)
            draw.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        }
        val values = pts.map { it.second }
        val lo = minOf(goal, values.min()) - 1
        val hi = maxOf(goal, values.max()) + 1
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f)
                    .semantics { contentDescription = "Weight chart, ${Logic.oneDp(values.first())} to ${Logic.oneDp(values.last())} $unit" }
            ) {
                val pad = 10.dp.toPx()
                val w = size.width - pad * 2
                val h = size.height - pad * 2
                fun x(i: Int) = pad + i * w / (values.size - 1)
                fun y(v: Double) = (pad + h - (v - lo) / (hi - lo) * h).toFloat()
                drawLine(
                    t.muted, Offset(pad, y(goal)), Offset(size.width - pad, y(goal)),
                    strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
                )
                val path = Path().apply {
                    values.forEachIndexed { i, v -> if (i == 0) moveTo(x(i), y(v)) else lineTo(x(i), y(v)) }
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * draw.value, partial, true)
                drawPath(partial, t.accent2.copy(alpha = 0.35f), style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(partial, t.accent, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                values.forEachIndexed { i, v ->
                    val at = i.toFloat() / (values.size - 1)
                    val s = ((draw.value - at) * 8f).coerceIn(0f, 1f)
                    if (s > 0f) drawCircle(t.accent, 3.5.dp.toPx() * s, Offset(x(i), y(v)))
                }
            }
        }
        Muted("${Logic.oneDp(values.first())} $unit → ${Logic.oneDp(values.last())} $unit (${values.size} weigh-ins)")
    }
}

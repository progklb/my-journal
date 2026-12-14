package app.myjournal.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.Goal
import app.myjournal.data.Logic
import java.text.NumberFormat
import java.time.LocalDate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

private val periods = listOf("m", "q", "y")
private fun periodLabel(p: String) = when (p) { "m" -> "monthly"; "q" -> "quarterly"; else -> "yearly" }
private fun dueLabel(due: String) = when {
    due.isEmpty() -> "every year"
    due.length == 4 -> "in $due"
    else -> "in " + Logic.quarterLabel(due)
}

/** Years or quarters a goal can be set for: from now on, plus the goal's own if it's older. */
private fun dueOptions(period: String, today: LocalDate, current: String): List<String> {
    val opts = if (period == "q") (0L until 12L).map { Logic.quarterKey(today.plusMonths(it * 3)) }
    else listOf("") + (0..5).map { (today.year + it).toString() }
    return if (current in opts || current.isEmpty() && period == "q") opts else listOf(current) + opts
}

private val quarterMonths = listOf("Jan–Mar", "Apr–Jun", "Jul–Sep", "Oct–Dec")
private val nf = NumberFormat.getIntegerInstance()

@Composable
fun GoalsScreen(vm: JournalViewModel, wide: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SpacedRow(Modifier.padding(bottom = 4.dp)) {
            Muted(if (vm.editing) "Editing goals" else "Tap + / − to track progress", Modifier.weight(1f))
            JButton(if (vm.editing) "Done" else "✎ Edit", filled = vm.editing) { vm.toggleEdit() }
        }
        AnimatedContent(
            vm.editing,
            transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(150))).using(SizeTransform(clip = false)) },
            label = "goalsEdit",
        ) { editing ->
            if (editing) JCard { GoalEditor(vm) } else GoalBoard(vm, wide)
        }
    }
}

/**
 * Goals for now (this month, quarter and year) are always open. Goals set for a
 * later year, or a later quarter of this one, sit in a folded card per year, and
 * finished periods go in a folded "Earlier" card.
 */
@Composable
private fun GoalBoard(vm: JournalViewModel, wide: Boolean) {
    val today = vm.today
    val goals = vm.journal.goals
    val byWhen = goals.groupBy { Logic.goalWhen(it, today) }
    val now = byWhen[Logic.When.Now].orEmpty()
    val month = now.filter { it.monthly }
    val quarter = now.filter { it.period == "q" }
    val year = now.filter { it.period == "y" }
    val later = byWhen[Logic.When.Later].orEmpty().groupBy { Logic.goalSpan(it, today).first.year }.toSortedMap()
    val past = byWhen[Logic.When.Past].orEmpty()
    val q = Logic.quarterKey(today)

    @Composable fun monthCard() = GoalSection(vm, "This month", month)
    @Composable fun quarterCard() = GoalSection(vm, "This quarter · ${Logic.quarterLabel(q)}", quarter, "No goals for this quarter.")
    @Composable fun yearCard() = GoalSection(vm, "This year · ${today.year}", year)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { monthCard(); quarterCard() }
            Column(Modifier.weight(1f)) { yearCard() }
        } else {
            monthCard(); quarterCard(); yearCard()
        }
        later.forEach { (y, gs) ->
            key(y) { FoldCard(vm, if (y == today.year) "Later in $y" else "$y", gs) { GoalsByPeriod(vm, gs, wide) } }
        }
        if (past.isNotEmpty()) FoldCard(vm, "Earlier", past) {
            past.sortedByDescending { Logic.goalSpan(it, today).first }.forEach { g ->
                key(g.id) {
                    Muted(if (g.period == "q") Logic.quarterLabel(g.due) else g.due, Modifier.padding(bottom = 2.dp))
                    GoalCounter(vm, g)
                }
            }
        }
    }
}

@Composable
private fun GoalSection(vm: JournalViewModel, title: String, goals: List<Goal>, empty: String = "No goals yet. Tap Edit to add one.") {
    JCard {
        Heading(title)
        Spacer(Modifier.height(10.dp))
        if (goals.isEmpty()) Muted(empty)
        goals.forEach { g -> key(g.id) { GoalCounter(vm, g) } }
    }
}

/** A year's goals: the whole-year ones first, then each quarter. On tablets they sit side by side. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalsByPeriod(vm: JournalViewModel, gs: List<Goal>, wide: Boolean) {
    val groups = buildList {
        gs.filter { it.period == "y" }.takeIf { it.isNotEmpty() }?.let { add("Whole year" to it) }
        gs.filter { it.period == "q" }.groupBy { it.due }.toSortedMap().forEach { (due, l) ->
            add("Q${due.last()} · ${quarterMonths[due.last() - '1']}" to l)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = if (wide && groups.size > 1) 2 else 1
        val w = (maxWidth - 24.dp * (cols - 1)) / cols
        FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            groups.forEach { (title, l) ->
                Column(Modifier.width(w)) {
                    Muted(title, Modifier.padding(bottom = 6.dp))
                    l.forEach { g -> key(g.id) { GoalCounter(vm, g) } }
                }
            }
        }
    }
}

@Composable
private fun FoldCard(vm: JournalViewModel, title: String, gs: List<Goal>, content: @Composable () -> Unit) {
    val t = LocalJournalTheme.current
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val done = gs.count { Logic.goalValue(vm.journal, it, vm.today) >= it.target }
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "fold")
    JCard {
        SpacedRow(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(t.radius.coerceAtLeast(6.dp)))
                .clickable(role = Role.Button, onClickLabel = if (open) "Fold" else "Unfold") { open = !open }
                .defaultMinSize(minHeight = 44.dp)
                .semantics(mergeDescendants = true) { stateDescription = if (open) "unfolded" else "folded" },
        ) {
            Text("›", Modifier.graphicsLayer { rotationZ = turn }, color = t.muted, fontSize = 20.sp)
            Heading(title, Modifier.weight(1f))
            Muted("${gs.size} ${if (gs.size == 1) "goal" else "goals"}" + if (done > 0) " · $done done" else "")
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 10.dp)) { content() }
        }
    }
}

@Composable
private fun GoalCounter(vm: JournalViewModel, g: Goal) {
    val t = LocalJournalTheme.current
    val v = Logic.goalValue(vm.journal, g, vm.today)
    val pc = (v * 100.0 / g.target).coerceAtMost(100.0)
    SpacedRow(Modifier.padding(bottom = 12.dp), gap = 10.dp) {
        JButton("−", textSize = 20.sp, description = "Decrease ${g.label} by ${nf.format(g.step)}") { vm.bump(g, -1) }
        JButton("+", textSize = 20.sp, description = "Increase ${g.label} by ${nf.format(g.step)}") { vm.bump(g, 1) }
        Column(Modifier.weight(1f)) {
            Row {
                // Labels are plain text in Compose, so there's nothing to escape (spec item 8.4).
                Text(g.label, Modifier.weight(1f), color = t.text, fontSize = 15.sp)
                // The number rolls up or down depending on the direction of the change.
                AnimatedContent(
                    v,
                    transitionSpec = {
                        val up = targetState > initialState
                        (slideInVertically(spring(Spring.DampingRatioMediumBouncy)) { if (up) it else -it } + fadeIn())
                            .togetherWith(slideOutVertically { if (up) -it else it } + fadeOut())
                            .using(SizeTransform(clip = true))
                    },
                    label = "counter",
                ) { n -> Muted("${nf.format(n)} / ${nf.format(g.target)}") }
                AnimatedVisibility(
                    pc >= 100,
                    enter = scaleIn(spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium), initialScale = 0f) + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) { Text(" ✅", fontSize = 13.sp) }
            }
            Spacer(Modifier.height(4.dp))
            ProgressBar((pc / 100).toFloat())
            Logic.pace(vm.journal, g, vm.today)?.let { p ->
                Text(
                    (if (p.behind) "Behind pace" else "On track") + " · ${nf.format(p.toGo)} to go" +
                        (if (p.behind) ", " + (if (p.daysLeft == 0) "last day" else if (p.daysLeft == 1) "1 day left" else "${p.daysLeft} days left") else ""),
                    Modifier.padding(top = 2.dp),
                    color = if (p.behind) t.accent2 else t.muted, fontSize = 12.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalEditor(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    var reorder by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JButton(if (reorder) "✎ Edit details" else "⇅ Reorder") { reorder = !reorder }
        if (reorder) {
            Muted("Drag ≡ to change the order.")
            listOf("m" to "Monthly", "q" to "Quarterly", "y" to "Yearly").forEach { (p, title) ->
                val gs = vm.journal.goals.filter { it.period == p }
                if (gs.isNotEmpty()) {
                    Muted(title)
                    ReorderList(gs.map { ReorderItem(it.id, it.label + if (it.due.isEmpty()) "" else "  ·  " + dueLabel(it.due).removePrefix("in ")) }, vm::reorderGoals)
                }
            }
            return@Column
        }
        Muted("Rename goals, set targets, and choose monthly, quarterly or yearly and when they're due. Tap ✕ then “Sure?” to delete.")
        vm.journal.goals.forEach { g ->
            key(g.id) {
                Column(
                    Modifier
                        .border(1.dp, t.border, RoundedCornerShape(t.radius.coerceAtLeast(8.dp)))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    JTextField(g.label, { vm.renameGoal(g.id, it) }, Modifier.fillMaxWidth(), placeholder = "Goal name")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TargetField(g) { vm.setGoalTarget(g.id, it) }
                        Picker(g.period, periods, ::periodLabel, description = "Period") { vm.setGoalPeriod(g.id, it) }
                        if (!g.monthly) Picker(g.due, dueOptions(g.period, vm.today, g.due), ::dueLabel, description = "When") {
                            vm.setGoalDue(g.id, it)
                        }
                        DeleteButton(vm, g.id) { vm.deleteGoal(g.id) }
                    }
                }
            }
        }
        NewGoalRow(vm)
    }
}

/**
 * Target box. Like the web version's onchange, the value is applied when it
 * parses to a positive number, so a half-typed field doesn't reset to 1.
 */
@Composable
private fun TargetField(g: Goal, onSet: (Long) -> Unit) {
    var text by remember(g.id) { mutableStateOf(g.target.toString()) }
    JTextField(
        text,
        { v ->
            text = v.filter { it.isDigit() }.take(9)
            text.toLongOrNull()?.takeIf { it >= 1 }?.let(onSet)
        },
        Modifier.width(130.dp),
        label = "Target",
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewGoalRow(vm: JournalViewModel) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("1") }
    var period by remember { mutableStateOf("m") }
    var due by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        JTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "New goal…")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JTextField(
                target, { v -> target = v.filter { it.isDigit() }.take(9) }, Modifier.width(130.dp),
                label = "Target", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Picker(period, periods, ::periodLabel, description = "New goal period") { period = it; due = vm.defaultDue(it) }
            if (period != "m") Picker(due, dueOptions(period, vm.today, due), ::dueLabel, description = "New goal due") { due = it }
            JButton("Add", filled = true) {
                if (name.isNotBlank()) {
                    vm.addGoal(name, target.toLongOrNull() ?: 1, period, due)
                    name = ""; target = "1"
                }
            }
        }
    }
}

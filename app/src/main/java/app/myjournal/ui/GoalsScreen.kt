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

private val periods = listOf("m", "y")
private fun periodLabel(p: String) = if (p == "m") "monthly" else "yearly"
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
            when {
                editing -> JCard { GoalEditor(vm) }
                wide -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) { GoalSection(vm, "m", "This month") }
                    Column(Modifier.weight(1f)) { GoalSection(vm, "y", "This year") }
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GoalSection(vm, "m", "This month")
                    GoalSection(vm, "y", "This year")
                }
            }
        }
    }
}

@Composable
private fun GoalSection(vm: JournalViewModel, period: String, title: String) {
    JCard {
        Heading(title)
        Spacer(Modifier.height(10.dp))
        val goals = vm.journal.goals.filter { it.period == period }
        if (goals.isEmpty()) Muted("No goals yet. Tap Edit to add one.")
        goals.forEach { g -> key(g.id) { GoalCounter(vm, g) } }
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
            listOf("m" to "This month", "y" to "This year").forEach { (p, title) ->
                val gs = vm.journal.goals.filter { it.period == p }
                if (gs.isNotEmpty()) {
                    Muted(title)
                    ReorderList(gs.map { ReorderItem(it.id, it.label) }, vm::reorderGoals)
                }
            }
            return@Column
        }
        Muted("Rename goals, set targets and choose monthly or yearly. Tap ✕ then “Sure?” to delete.")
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        JTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "New goal…")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JTextField(
                target, { v -> target = v.filter { it.isDigit() }.take(9) }, Modifier.width(130.dp),
                label = "Target", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Picker(period, periods, ::periodLabel, description = "New goal period") { period = it }
            JButton("Add", filled = true) {
                if (name.isNotBlank()) {
                    vm.addGoal(name, target.toLongOrNull() ?: 1, period)
                    name = ""; target = "1"
                }
            }
        }
    }
}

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
import app.myjournal.data.GoalExtra
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import app.myjournal.data.Logic
import java.text.NumberFormat
import androidx.compose.ui.Alignment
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
    due.length == 4 -> "by end of $due"
    else -> "in " + Logic.quarterLabel(due)
}

/** Years or quarters a goal can be set for: from now on, plus the goal's own if it's older. */
private fun dueOptions(period: String, today: LocalDate, current: String): List<String> {
    val opts = if (period == "q") (0L until 12L).map { Logic.quarterKey(today.plusMonths(it * 3)) }
    else listOf("") + (0..5).map { (today.year + it).toString() }
    return if (current in opts || current.isEmpty() && period == "q") opts else listOf(current) + opts
}

/**
 * One choice for both period and due date, so the year is right there when adding a goal:
 * "m" every month, "y" every year, "y:2027" by the end of 2027, "q:2027-Q2" in that quarter.
 */
private fun whenOptions(today: LocalDate): List<String> =
    listOf("m", "y") + (0..5).map { "y:${today.year + it}" } + (0L until 8L).map { "q:" + Logic.quarterKey(today.plusMonths(it * 3)) }

private fun whenLabel(w: String): String = when {
    w == "m" -> "every month"
    w == "y" -> "every year"
    w.startsWith("y:") -> "by end of ${w.drop(2)}"
    else -> w.drop(2).let { "${Logic.quarterLabel(it)} (${quarterMonths[it.last() - '1']})" }
}

private val quarterMonths = listOf("Jan–Mar", "Apr–Jun", "Jul–Sep", "Oct–Dec")
private val nf = NumberFormat.getIntegerInstance()

@Composable
fun GoalsScreen(vm: JournalViewModel, wide: Boolean) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SpacedRow(Modifier.padding(bottom = 4.dp)) {
            Muted(if (vm.editing) "Editing goals" else "Tap + / − to track progress", Modifier.weight(1f))
            if (!vm.editing) JButton(if (adding) "Cancel" else "＋ New goal", filled = !adding) { adding = !adding }
            JButton(if (vm.editing) "Done" else "✎ Edit", filled = vm.editing) { vm.toggleEdit() }
        }
        AnimatedContent(
            vm.editing,
            transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(150))).using(SizeTransform(clip = false)) },
            label = "goalsEdit",
        ) { editing ->
            if (editing) JCard { GoalEditor(vm) } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AnimatedVisibility(adding, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    JCard {
                        Heading("New goal")
                        Spacer(Modifier.height(10.dp))
                        AddGoalForm(vm, "m") { adding = false }
                    }
                }
                GoalBoard(vm, wide)
            }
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
    @Composable fun yearCard() = GoalSection(vm, "This year · ${today.year}", year, addFor = "y:${today.year}")

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { monthCard(); quarterCard() }
            Column(Modifier.weight(1f)) { yearCard() }
        } else {
            monthCard(); quarterCard(); yearCard()
        }
        later.forEach { (y, gs) ->
            key(y) {
                FoldCard(vm, if (y == today.year) "Later in $y" else "$y", gs) {
                    GoalsByPeriod(vm, gs, wide)
                    AddGoalButton(vm, "y:$y", "＋ Add a goal for $y")
                }
            }
        }
        PlanAhead(vm)
        GoalHistory(vm)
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
private fun GoalSection(vm: JournalViewModel, title: String, goals: List<Goal>, empty: String = "No goals yet.", addFor: String? = null) {
    JCard {
        Heading(title)
        Spacer(Modifier.height(10.dp))
        if (goals.isEmpty()) Muted(empty, Modifier.padding(bottom = 8.dp))
        goals.forEach { g -> key(g.id) { GoalCounter(vm, g) } }
        if (addFor != null) AddGoalButton(vm, addFor, "＋ Add a goal for this year")
    }
}

/** A button that opens the add form right where it is, already set to [preset]. */
@Composable
private fun AddGoalButton(vm: JournalViewModel, preset: String, text: String) {
    var open by rememberSaveable(preset) { mutableStateOf(false) }
    AnimatedContent(open, label = "addHere") { o ->
        if (o) Column(Modifier.padding(top = 6.dp)) { AddGoalForm(vm, preset) { open = false } }
        else JButton(text) { open = true }
    }
}

/** Always there, so a year with no goals yet can still be planned. The year is picked in "When". */
@Composable
private fun PlanAhead(vm: JournalViewModel) {
    JCard {
        Heading("Plan ahead")
        Spacer(Modifier.height(6.dp))
        Muted("Add a goal for a later year or quarter: pick it under the target. Each year gets its own card, folded away until you open it.")
        AddGoalForm(vm, "y:${vm.today.year + 1}", Modifier.padding(top = 10.dp)) {}
    }
}

/** Name, target, and when it's due, in one row. [onDone] runs after a goal is added or on Cancel. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddGoalForm(vm: JournalViewModel, preset: String, modifier: Modifier = Modifier, onDone: () -> Unit) {
    var name by rememberSaveable(preset) { mutableStateOf("") }
    var target by rememberSaveable(preset) { mutableStateOf("1") }
    var due by rememberSaveable(preset) { mutableStateOf(preset) }
    var more by rememberSaveable(preset) { mutableStateOf(false) }
    var why by rememberSaveable(preset) { mutableStateOf("") }
    var steps by rememberSaveable(preset) { mutableStateOf("") }
    var focus by rememberSaveable(preset) { mutableStateOf(false) }
    val opts = whenOptions(vm.today).let { if (due in it) it else listOf(due) + it }
    val full = vm.journal.focus[vm.focusWeek].orEmpty().size >= 3
    fun add() {
        if (name.isBlank()) return
        val (p, d) = Logic.parseWhen(due)
        vm.addGoalWithDetails(name, target.toLongOrNull() ?: 1, p, d, why, steps, focus && !full)
        vm.toast = "Added “${name.trim()}”, ${whenLabel(due)}."
        name = ""; target = "1"; why = ""; steps = ""; focus = false; more = false
        onDone()
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "Goal name, e.g. Run a half marathon")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JTextField(
                target, { v -> target = v.filter { it.isDigit() }.take(9) }, Modifier.width(120.dp),
                label = "Target", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Picker(due, opts, ::whenLabel, Modifier.align(Alignment.CenterVertically), description = "When it's due") { due = it }
            JButton(if (more) "▾ Why, steps, focus" else "▸ Why, steps, focus", Modifier.align(Alignment.CenterVertically)) { more = !more }
            JButton("Add", Modifier.align(Alignment.CenterVertically), filled = true) { add() }
        }
        AnimatedVisibility(more, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JTextField(why, { why = it }, Modifier.fillMaxWidth(), placeholder = "Why does this goal matter to you?", singleLine = false)
                JTextField(steps, { steps = it }, Modifier.fillMaxWidth(), placeholder = "Steps, one per line (optional)", singleLine = false, minLines = 3)
                JButton(
                    if (focus) "📌 Focusing on it this week ✓" else "📌 Focus on it this week", filled = focus,
                ) { if (full && !focus) vm.toast = "You already have 3 goals in this week's focus." else focus = !focus }
            }
        }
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
private fun FoldCard(vm: JournalViewModel, title: String, gs: List<Goal>, summary: String? = null, content: @Composable () -> Unit) {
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
            Muted(summary ?: ("${gs.size} ${if (gs.size == 1) "goal" else "goals"}" + if (done > 0) " · $done done" else ""))
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 10.dp)) { content() }
        }
    }
}

@Composable
internal fun GoalCounter(vm: JournalViewModel, g: Goal, details: Boolean = true) {
    val t = LocalJournalTheme.current
    var open by rememberSaveable(g.id) { mutableStateOf(false) }
    val extra = vm.journal.goalExtras[g.id] ?: GoalExtra()
    val pinned = g.id in vm.journal.focus[vm.focusWeek].orEmpty()
    val v = Logic.goalValue(vm.journal, g, vm.today)
    val pc = (v * 100.0 / g.target).coerceAtMost(100.0)
    Column(Modifier.padding(bottom = 12.dp)) {
    SpacedRow(gap = 10.dp) {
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
            if (extra.why.isNotBlank()) Text("Why: " + extra.why, Modifier.padding(top = 2.dp), color = t.muted, fontSize = 12.sp, fontStyle = FontStyle.Italic)
            val bits = listOfNotNull(
                "📌 Focus this week".takeIf { pinned && details },
                extra.steps.takeIf { it.isNotEmpty() }?.let { s -> "${s.count { it.done }}/${s.size} steps" },
            )
            if (details) Text(
                (bits + if (open) "▾ Hide" else if (bits.isEmpty()) "▸ Add a why, steps or focus" else "▸ Details").joinToString("  ·  "),
                Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClickLabel = if (open) "Hide details" else "Show details") { open = !open }
                    .padding(vertical = 4.dp),
                color = t.accent, fontSize = 12.sp,
            ) else if (bits.isNotEmpty()) Muted(bits.joinToString("  ·  "), size = 12.sp)
        }
    }
    AnimatedVisibility(open && details, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
        GoalDetails(vm, g, extra, pinned)
    }
    }
}

/** The why, the steps and the weekly pin for one goal. */
@Composable
private fun GoalDetails(vm: JournalViewModel, g: Goal, extra: GoalExtra, pinned: Boolean) {
    val t = LocalJournalTheme.current
    var step by rememberSaveable(g.id) { mutableStateOf("") }
    fun add() { if (step.isNotBlank()) { vm.addGoalStep(g.id, step); step = "" } }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JTextField(extra.why, { vm.setGoalWhy(g.id, it) }, Modifier.fillMaxWidth(), placeholder = "Why does this goal matter to you?", singleLine = false)
        if (extra.steps.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            extra.steps.forEach { s ->
                key(s.id) {
                    SpacedRow(gap = 6.dp) {
                        Row(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .toggleable(s.done, role = Role.Checkbox) { vm.toggleGoalStep(g.id, s.id) }
                                .defaultMinSize(minHeight = 40.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(if (s.done) "☑" else "☐", color = if (s.done) t.accent else t.muted, fontSize = 18.sp)
                            Text(
                                s.text, Modifier.padding(start = 8.dp), color = if (s.done) t.muted else t.text, fontSize = 14.sp,
                                textDecoration = if (s.done) TextDecoration.LineThrough else null,
                            )
                        }
                        DeleteButton(vm, s.id) { vm.deleteGoalStep(g.id, s.id) }
                    }
                }
            }
        }
        SpacedRow {
            JTextField(
                step, { step = it }, Modifier.weight(1f), placeholder = "Add a step…",
                keyboard = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
            )
            JButton("Add") { add() }
        }
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            JButton(if (pinned) "📌 Unpin from this week" else "📌 Focus on this week", filled = !pinned) { vm.toggleFocus(g.id) }
            // Move to another month, year or quarter; progress so far goes with it.
            val w = Logic.whenOf(g)
            SpacedRow(gap = 6.dp) {
                Muted("Due")
                Picker(w, whenOptions(vm.today).let { if (w in it) it else listOf(w) + it }, ::whenLabel, description = "Move to another year or quarter") {
                    vm.moveGoal(g.id, it); vm.toast = "“${g.label}” is now due ${whenLabel(it)}."
                }
            }
        }
    }
}

/** Past months and years of each goal, with how often it was hit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalHistory(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val rows = vm.journal.goals.map { it to Logic.goalHistory(vm.journal, it, vm.today) }.filter { it.second.isNotEmpty() }
    if (rows.isEmpty()) return
    val all = rows.flatMap { it.second }
    FoldCard(vm, "History", emptyList(), summary = "${all.count { it.hit }} of ${all.size} hit · ${all.count { it.hit } * 100 / all.size}%") {
        rows.forEach { (g, past) ->
            key(g.id) {
                val hits = past.count { it.hit }
                SpacedRow {
                    Text(g.label, Modifier.weight(1f), color = t.text, fontSize = 15.sp)
                    Muted("$hits of ${past.size} · ${hits * 100 / past.size}%")
                }
                FlowRow(Modifier.padding(top = 6.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    past.forEach { p ->
                        Chip((if (p.hit) "✓ " else "") + "${p.label}  ${nf.format(p.value)}/${nf.format(g.target)}", if (p.hit) t.accent else t.muted)
                    }
                }
            }
        }
        Muted("Measured against each goal's current target.")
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
                        if (!g.monthly) Picker(g.due, dueOptions(g.period, vm.today, g.due), ::dueLabel, description = "Which year or quarter") {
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

@Composable
private fun NewGoalRow(vm: JournalViewModel) {
    Column(Modifier.padding(top = 4.dp)) {
        Muted("New goal", Modifier.padding(bottom = 6.dp))
        AddGoalForm(vm, "m") {}
    }
}

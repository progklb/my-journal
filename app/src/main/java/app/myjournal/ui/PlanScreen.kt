package app.myjournal.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.Logic
import app.myjournal.data.PlanItem
import app.myjournal.data.Prompt
import app.myjournal.data.Prompts
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import java.time.DayOfWeek
import java.time.YearMonth
import app.myjournal.data.key
import app.myjournal.data.toDate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import java.util.Locale

private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val dayName = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())

/**
 * Two lists: a to-do list that keeps going until things are ticked off, and a
 * plan for tomorrow. Tomorrow's plan shows up on Today when the day comes.
 */
@Composable
fun PlanScreen(vm: JournalViewModel, wide: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { TodoCard(vm) }
                Column(Modifier.weight(1f)) { DayPlanCard(vm) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { BrainDumpCard(vm) }
                Column(Modifier.weight(1f)) { MonthReviewCard(vm) }
            }
        } else {
            TodoCard(vm)
            DayPlanCard(vm)
            BrainDumpCard(vm)
            MonthReviewCard(vm)
        }
    }
}

private val weekDay = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

/** Sunday's brain dump. It opens on this week; ‹ › look back at earlier ones. */
@Composable
private fun BrainDumpCard(vm: JournalViewModel) {
    var back by rememberSaveable { mutableIntStateOf(0) }
    val start = Logic.weekStart(vm.today).minusWeeks(back.toLong())
    val sunday = start.plusDays(6)
    val week = start.key()
    val answers = vm.journal.brainDumps[week].orEmpty()
    PromptCard(
        title = "Sunday brain dump",
        period = if (back == 0) "This week · Sunday ${sunday.format(weekDay)}" else "Week of ${start.format(weekDay)}",
        intro = if (vm.today.dayOfWeek == DayOfWeek.SUNDAY && back == 0) "It's Sunday: empty your head before the new week."
        else "Best done on Sunday, but it's here whenever you need it.",
        prompts = Prompts.brainDump, answers = answers,
        onBack = { back++ }, onForward = if (back > 0) ({ back-- }) else null,
        onAnswer = { p, v -> vm.setBrainDump(week, p, v) }, toTodos = vm,
        icon = "🧠", due = vm.dumpDay,
    )
}

/** The month review. In the first three days of a month it opens on the month just gone. */
@Composable
private fun MonthReviewCard(vm: JournalViewModel) {
    val default = if (vm.today.dayOfMonth <= 3) 1 else 0
    var back by rememberSaveable { mutableIntStateOf(default) }
    val month = YearMonth.from(vm.today).minusMonths(back.toLong())
    val key = month.toString()
    val left = vm.today.lengthOfMonth() - vm.today.dayOfMonth
    PromptCard(
        title = "Month review",
        period = month.format(monthName),
        intro = when {
            back == 0 && left <= 2 -> "The month's nearly done. Time to look back."
            back == 0 -> "Fill it in at the end of the month ($left days to go)."
            else -> "Looking back at ${month.format(monthName)}."
        },
        prompts = Prompts.monthReview, answers = vm.journal.monthReviews[key].orEmpty(),
        onBack = { back++ }, onForward = if (back > 0) ({ back-- }) else null,
        onAnswer = { p, v -> vm.setMonthReview(key, p, v) },
        icon = "🗓", due = vm.reviewTime,
    )
}

/** Each line written becomes a one-tap to-do; lines already on the list show as added. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinesToTodos(vm: JournalViewModel, answer: String) {
    val t = LocalJournalTheme.current
    val lines = answer.lines().map { it.trim().trimStart('-', '*', '•', ' ') }.filter { it.isNotEmpty() }
    if (lines.isEmpty()) return
    val onList = vm.journal.todos.map { it.text }.toSet()
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.distinct().forEach { line ->
            val added = line in onList
            val shape = RoundedCornerShape(50)
            Text(
                (if (added) "✓ " else "＋ ") + line,
                Modifier
                    .clip(shape)
                    .border(1.dp, if (added) t.border else t.accent, shape)
                    .clickable(enabled = !added, role = Role.Button, onClickLabel = "Add to to-do list") {
                        vm.addTodo(line); vm.toast = "Added to your to-do list."
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                color = if (added) t.muted else t.accent, fontSize = 13.sp, maxLines = 2,
            )
        }
    }
}

@Composable
private fun PromptCard(
    title: String, period: String, intro: String,
    prompts: List<Prompt>, answers: Map<String, String>,
    onBack: () -> Unit, onForward: (() -> Unit)?,
    onAnswer: (String, String) -> Unit,
    toTodos: JournalViewModel? = null,
    icon: String = "",
    /** Open by itself when due; otherwise folded to one line until tapped. */
    due: Boolean = false,
) {
    val t = LocalJournalTheme.current
    val done = prompts.count { answers[it.id].orEmpty().isNotBlank() }
    var open by rememberSaveable(title, due) { mutableStateOf(due) }
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "fold")
    JCard(Modifier.animateContentSize()) {
        SpacedRow(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(t.radius.coerceAtLeast(6.dp)))
                .clickable(role = Role.Button, onClickLabel = if (open) "Fold" else "Open") { open = !open }
                .defaultMinSize(minHeight = 44.dp),
        ) {
            Text("›", Modifier.graphicsLayer { rotationZ = turn }, color = t.muted, fontSize = 20.sp)
            Heading("$icon $title".trim(), Modifier.weight(1f))
            Muted(if (open) "$done/${prompts.size}" else "$done of ${prompts.size} answered")
        }
        if (!open) return@JCard
        Spacer(Modifier.height(6.dp))
        SpacedRow {
            JButton("‹", description = "Earlier", textSize = 20.sp, onClick = onBack)
            Text(period, Modifier.weight(1f), color = t.text, fontSize = 15.sp, textAlign = TextAlign.Center)
            if (onForward != null) JButton("›", description = "Later", textSize = 20.sp, onClick = onForward)
            else Spacer(Modifier.size(48.dp))
        }
        Muted(intro, Modifier.padding(vertical = 6.dp))
        prompts.forEach { p ->
            key(period, p.id) {
                Text(p.text, Modifier.padding(top = 8.dp, bottom = 4.dp), color = t.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                JTextField(
                    answers[p.id].orEmpty(), { onAnswer(p.id, it) }, Modifier.fillMaxWidth(),
                    placeholder = p.hint, singleLine = false, minLines = 3,
                )
                if (toTodos != null) LinesToTodos(toTodos, answers[p.id].orEmpty())
            }
        }
    }
}

@Composable
private fun TodoCard(vm: JournalViewModel) {
    val items = vm.journal.todos
    val open = items.filterNot { it.done }
    val done = items.filter { it.done }
    JCard(Modifier.animateContentSize()) {
        SpacedRow {
            Heading("To do", Modifier.weight(1f))
            Muted(if (items.isEmpty()) "" else "${done.size}/${items.size} done")
        }
        Spacer(Modifier.height(10.dp))
        AddRow(vm, "Add a to-do…") { text, goal -> vm.addTodo(text, goal) }
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) Muted("Nothing to do. Nice.")
        (open + done).forEach { key(it.id) { ItemRow(vm, it) } }
        if (done.isNotEmpty()) Muted("Ticked to-dos clear away tomorrow.", Modifier.padding(top = 4.dp))
    }
}

/**
 * Plan any day: a week strip to pick the day (tomorrow to start with), and that
 * day's list. Unfinished plans carry over to today by themselves.
 */
@Composable
private fun DayPlanCard(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    var picked by rememberSaveable { mutableStateOf(vm.today.plusDays(1).toEpochDay()) }
    val day = LocalDate.ofEpochDay(picked)
    var weekOf by rememberSaveable { mutableStateOf(Logic.weekStart(day).toEpochDay()) }
    val start = LocalDate.ofEpochDay(weekOf)
    val items = vm.journal.plans.filter { it.date == day.key() }
    val title = when (day) {
        vm.today -> "Today's plan"
        vm.today.plusDays(1) -> "Tomorrow's plan"
        else -> "Plan for " + day.format(shortDay)
    }
    JCard(Modifier.animateContentSize()) {
        Heading(title)
        Muted(day.format(dayName), Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        // The week strip: a dot under each day shows how much is planned.
        SpacedRow(gap = 4.dp) {
            JButton("‹", description = "Previous week", textSize = 20.sp) { weekOf -= 7 }
            for (i in 0L until 7L) {
                val d = start.plusDays(i)
                val n = vm.journal.plans.count { it.date == d.key() && !it.done }
                val sel = d == day
                val shape = RoundedCornerShape(t.radius.coerceAtLeast(8.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (sel) t.accent else Color.Transparent)
                        .border(if (d == vm.today) 2.dp else 1.dp, if (d == vm.today) t.accent2 else t.border, shape)
                        .selectable(sel, role = Role.Tab) { picked = d.toEpochDay() }
                        .semantics(mergeDescendants = true) { contentDescription = "${d.format(dayName)}, $n planned" }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val ink = if (sel) t.onAccent else t.text
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), color = ink.copy(alpha = 0.7f), fontSize = 11.sp)
                    Text(d.dayOfMonth.toString(), color = ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(if (n == 0) " " else "•".repeat(n.coerceAtMost(3)), color = if (sel) t.onAccent else t.accent, fontSize = 11.sp, lineHeight = 11.sp)
                }
            }
            JButton("›", description = "Next week", textSize = 20.sp) { weekOf += 7 }
        }
        Spacer(Modifier.height(10.dp))
        if (day >= vm.today) AddRow(vm, if (day == vm.today.plusDays(1)) "Add to tomorrow…" else "Add to this day…") { text, goal -> vm.addPlan(text, day, goal) }
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) Muted(if (day < vm.today) "Nothing was planned for this day." else "Nothing planned yet. What would make this a good day?")
        items.forEach { key(it.id) { ItemRow(vm, it) } }
        Spacer(Modifier.height(6.dp))
        Muted("Each day's plan shows at the top of Today. Anything left unticked moves on to the next day.")
    }
}

/** Text, an optional goal it counts towards, and Add. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddRow(vm: JournalViewModel, hint: String, onAdd: (String, String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf("") }
    val goals = vm.journal.goals.filter { Logic.goalWhen(it, vm.today) == Logic.When.Now }
    fun add() { if (text.isNotBlank()) { onAdd(text, goal); text = ""; goal = "" } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        JTextField(
            text, { text = it }, Modifier.fillMaxWidth(), placeholder = hint,
            keyboard = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (goals.isNotEmpty()) Picker(
                goal, listOf("") + goals.map { it.id },
                { id -> goals.firstOrNull { it.id == id }?.let { "🎯 " + it.label } ?: "🎯 Counts towards a goal?" },
                description = "Goal this counts towards",
            ) { goal = it }
            JButton("Add", filled = true) { add() }
        }
    }
}

@Composable
private fun ItemRow(vm: JournalViewModel, item: PlanItem) {
    val t = LocalJournalTheme.current
    val check by animateFloatAsState(if (item.done) 1f else 0f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium), label = "tick")
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(8.dp))
    AnimatedVisibility(true, enter = fadeIn() + scaleIn(initialScale = 0.9f)) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .border(1.dp, t.border, shape)
                    .toggleable(item.done, role = Role.Checkbox) { vm.toggleItem(item.id) }
                    .defaultMinSize(minHeight = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier.size(22.dp).border(2.dp, if (item.done) t.accent else t.muted, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✓", color = t.accent, fontSize = 15.sp, modifier = Modifier.graphicsLayer { scaleX = check; scaleY = check })
                }
                Column(Modifier.weight(1f).graphicsLayer { alpha = if (item.done) 0.55f else 1f }) {
                    Text(
                        item.text, color = t.text, fontSize = 15.sp,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    )
                    val goal = vm.journal.goals.firstOrNull { it.id == item.goal }
                    val notes = listOfNotNull(
                        goal?.let { "🎯 " + it.label + if (item.done) " +" + it.step else "" },
                        item.from.takeIf { it.isNotEmpty() }?.let { "↪ carried over from " + it.toDate().format(shortDay) },
                    )
                    if (notes.isNotEmpty()) Text(notes.joinToString("  ·  "), color = t.muted, fontSize = 12.sp)
                }
            }
            DeleteButton(vm, item.id) { vm.deleteItem(item.id) }
        }
    }
}

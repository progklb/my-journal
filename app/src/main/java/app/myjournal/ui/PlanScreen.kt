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
import java.time.format.DateTimeFormatter
import java.util.Locale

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
                Column(Modifier.weight(1f)) { TomorrowCard(vm) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) { BrainDumpCard(vm) }
                Column(Modifier.weight(1f)) { MonthReviewCard(vm) }
            }
        } else {
            TodoCard(vm)
            TomorrowCard(vm)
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
    ) { p, v -> vm.setBrainDump(week, p, v) }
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
    ) { p, v -> vm.setMonthReview(key, p, v) }
}

@Composable
private fun PromptCard(
    title: String, period: String, intro: String,
    prompts: List<Prompt>, answers: Map<String, String>,
    onBack: () -> Unit, onForward: (() -> Unit)?,
    onAnswer: (String, String) -> Unit,
) {
    val t = LocalJournalTheme.current
    val done = prompts.count { answers[it.id].orEmpty().isNotBlank() }
    JCard(Modifier.animateContentSize()) {
        SpacedRow {
            Heading(title, Modifier.weight(1f))
            Muted("$done/${prompts.size}")
        }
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
        AddRow("Add a to-do…", vm::addTodo)
        Spacer(Modifier.height(10.dp))
        if (items.isEmpty()) Muted("Nothing to do. Nice.")
        (open + done).forEach { key(it.id) { ItemRow(vm, it) } }
        if (done.isNotEmpty()) JButton("Clear ${done.size} done", Modifier.padding(top = 4.dp)) { vm.clearDoneTodos() }
    }
}

@Composable
private fun TomorrowCard(vm: JournalViewModel) {
    val tomorrow = vm.today.plusDays(1)
    val plan = vm.journal.plans.filter { it.date == tomorrow.key() }
    val today = vm.journal.plans.filter { it.date == vm.today.key() }
    JCard(Modifier.animateContentSize()) {
        Heading("Tomorrow's plan")
        Muted(tomorrow.format(dayName), Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        AddRow("Add to tomorrow…") { vm.addPlan(it, tomorrow) }
        Spacer(Modifier.height(10.dp))
        if (plan.isEmpty()) Muted("Nothing planned yet. What would make tomorrow a good day?")
        plan.forEach { key(it.id) { ItemRow(vm, it) } }
        Spacer(Modifier.height(6.dp))
        Muted("Tomorrow, these show at the top of Today.")
        if (today.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            SpacedRow {
                Heading("Today's plan", Modifier.weight(1f))
                Muted("${today.count { it.done }}/${today.size} done")
            }
            Spacer(Modifier.height(10.dp))
            today.forEach { key(it.id) { ItemRow(vm, it) } }
        }
    }
}

@Composable
private fun AddRow(hint: String, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun add() { if (text.isNotBlank()) { onAdd(text); text = "" } }
    SpacedRow {
        JTextField(
            text, { text = it }, Modifier.weight(1f), placeholder = hint,
            keyboard = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() }),
        )
        JButton("Add", filled = true) { add() }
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
                Text(
                    item.text, Modifier.weight(1f).graphicsLayer { alpha = if (item.done) 0.55f else 1f },
                    color = t.text, fontSize = 15.sp,
                    textDecoration = if (item.done) TextDecoration.LineThrough else null,
                )
            }
            DeleteButton(vm, item.id) { vm.deleteItem(item.id) }
        }
    }
}

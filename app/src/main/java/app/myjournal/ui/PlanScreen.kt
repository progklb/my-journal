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
import app.myjournal.data.PlanItem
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
    if (wide) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) { TodoCard(vm) }
        Column(Modifier.weight(1f)) { TomorrowCard(vm) }
    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TodoCard(vm)
        TomorrowCard(vm)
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

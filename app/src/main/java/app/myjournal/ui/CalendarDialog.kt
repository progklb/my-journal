package app.myjournal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.myjournal.JournalViewModel
import app.myjournal.data.Logic
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** A month at a glance: each day is tinted by how many habits were ticked. Tap one to open it. */
@Composable
fun CalendarDialog(vm: JournalViewModel, onClose: () -> Unit) =
    DatePickerDialog(vm, vm.viewed, showProgress = true, onPick = vm::viewDay, onClose = onClose)

/** The same month grid, for choosing a date. [showProgress] tints days by habits ticked. */
@Composable
fun DatePickerDialog(vm: JournalViewModel, selected: LocalDate, showProgress: Boolean, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val t = LocalJournalTheme.current
    val shown = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()) }
    var month by remember { mutableStateOf(YearMonth.from(selected)) }
    fun open(d: LocalDate) { onPick(d); onClose() }

    Dialog(onDismissRequest = onClose) {
        JCard(Modifier.widthIn(max = 420.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SpacedRow {
                    JButton("‹", description = "Previous month", textSize = 24.sp) { month = month.minusMonths(1) }
                    Heading(month.format(shown), Modifier.weight(1f).padding(horizontal = 4.dp))
                    JButton("›", description = "Next month", textSize = 24.sp) { month = month.plusMonths(1) }
                }
                Spacer(Modifier.height(10.dp))
                Row {
                    DayOfWeek.entries.forEach {
                        Text(
                            it.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f),
                            color = t.muted, fontSize = 12.sp, textAlign = TextAlign.Center,
                        )
                    }
                }
                // Always six rows, so the card doesn't jump about between months.
                val first = month.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
                for (w in 0 until 6) Row {
                    for (d in 0 until 7) {
                        val day = first.plusDays((w * 7 + d).toLong())
                        Box(Modifier.weight(1f).aspectRatio(1f)) {
                            if (YearMonth.from(day) == month) DayCell(vm, day, selected, showProgress) { open(day) }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                SpacedRow {
                    JButton("Today", filled = true) { open(vm.today) }
                    Spacer(Modifier.weight(1f))
                    JButton("Close", onClick = onClose)
                }
            }
        }
    }
}

@Composable
private fun DayCell(vm: JournalViewModel, day: LocalDate, selectedDay: LocalDate, showProgress: Boolean, onClick: () -> Unit) {
    val t = LocalJournalTheme.current
    val p = if (showProgress) Logic.todayProgress(vm.journal, day) else Logic.TodayProgress(0, 0)
    val isSelected = day == selectedDay
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(6.dp))
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .padding(2.dp)
            .clip(shape)
            .background(if (isSelected) t.accent else t.accent.copy(alpha = 0.45f * p.fraction))
            .border(2.dp, if (day == vm.today) t.accent2 else Color.Transparent, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = isSelected
                contentDescription = if (showProgress) "$day, ${p.percent} percent" else day.toString()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.dayOfMonth.toString(), color = if (isSelected) t.onAccent else t.text, fontSize = 14.sp,
            fontWeight = if (isSelected || day == vm.today) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

package app.myjournal.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.Defaults
import app.myjournal.data.Logic
import app.myjournal.data.Review
import app.myjournal.data.key
import app.myjournal.data.toDate
import java.time.DayOfWeek

/**
 * The weekly review: on Sundays, a short look back at the week. If Sunday was
 * missed, Monday offers it once more for the week just gone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewCard(vm: JournalViewModel) {
    val j = vm.journal
    val lastWeek = Logic.weekStart(vm.today).minusWeeks(1)
    val week = when {
        vm.viewed.dayOfWeek == DayOfWeek.SUNDAY && vm.viewed <= vm.today -> vm.weekKey(vm.viewed)
        vm.viewed == vm.today && vm.today.dayOfWeek == DayOfWeek.MONDAY &&
            j.reviews[lastWeek.key()]?.closed != true &&
            Logic.daysLogged(j, (0L..6L).map { lastWeek.plusDays(it) }) > 0 -> lastWeek.key()
        else -> return
    }
    key(week) {
        val snaps = rememberSnapActions(vm, week)
        val start = week.toDate()
        val days = (0L..6L).map { start.plusDays(it) }
        val review = j.reviews[week] ?: Review()
        val active = Logic.active(j)
        val best = active.firstOrNull { it.id == review.best } ?: Logic.bestHabit(j, start)

        JCard {
            SpacedRow {
                Heading("Week in review", Modifier.weight(1f))
                if (review.closed) JButton("✎ Edit", description = "Edit weekly review") { vm.updateReview(week) { it.copy(closed = false) } }
            }
            AnimatedContent(review.closed, label = "review") { closed ->
                if (closed) {
                    val saved = j.habits.firstOrNull { it.id == review.best }?.title
                    val parts = listOfNotNull(saved?.let { "Best habit: $it" }, review.focus.takeIf { it.isNotBlank() }?.let { "Next: $it" })
                    Muted(if (parts.isEmpty()) "Skipped this week." else parts.joinToString("  ·  "))
                } else Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val mood = Logic.averageMood(j, days)
                    val perfect = days.count { Logic.todayProgress(j, it).percent == 100 }
                    Muted(
                        "${Logic.completion(j, active, days)}% of habits done" +
                            (if (mood > 0) ", mostly ${Defaults.moodNames[mood - 1].lowercase()}" else "") +
                            (if (perfect > 0) ", $perfect full ${if (perfect == 1) "day" else "days"}" else "") + "."
                    )
                    val t = LocalJournalTheme.current
                    if (active.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Best habit", Modifier.align(Alignment.CenterVertically), color = t.text, fontSize = 15.sp)
                        Picker(best ?: active.first(), active, { it.title }, description = "Best habit of the week") { h ->
                            vm.updateReview(week) { it.copy(best = h.id) }
                        }
                    }
                    JTextField(
                        review.focus, { f -> vm.updateReview(week) { it.copy(focus = f) } }, Modifier.fillMaxWidth(),
                        placeholder = "One thing to focus on next week", label = "Next week's focus",
                    )
                    Spacer(Modifier.height(2.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        JButton("Finish review", filled = true) {
                            vm.updateReview(week) { it.copy(best = (best ?: active.firstOrNull())?.id.orEmpty(), closed = true) }
                        }
                        if (j.snaps[week] == null) {
                            JButton("📷 Take snap") { snaps.take() }
                            JButton("🖼 Pick snap") { snaps.pick() }
                        }
                        JButton("Skip") { vm.updateReview(week) { Review(closed = true) } }
                    }
                }
            }
        }
    }
}

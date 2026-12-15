package app.myjournal.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.myjournal.JournalViewModel
import app.myjournal.data.DayEntry
import app.myjournal.data.Defaults
import app.myjournal.data.Habit
import app.myjournal.data.Logic
import app.myjournal.data.key
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val dayFormat = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
private val habitInk = Color(0xFF1F2937)

@Composable
fun TodayScreen(vm: JournalViewModel, wide: Boolean) {
    if (wide) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DateHeader(vm)
            Glance(vm, wide)
            ReviewCard(vm)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.15f)) { HabitsCard(vm) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { DayCard(vm) }
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DateHeader(vm)
            Glance(vm, wide)
            ReviewCard(vm)
            HabitsCard(vm)
            DayCard(vm)
        }
    }
}

@Composable
private fun DateHeader(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    var drag by remember { mutableStateOf(0f) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    if (calendar) CalendarDialog(vm) { calendar = false }
    JCard(
        Modifier.pointerInput(Unit) {
            // Swipe the date card left or right to change day.
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (abs(drag) > 80f) vm.shiftDay(if (drag < 0) 1 else -1)
                    drag = 0f
                },
                onDragCancel = { drag = 0f },
            ) { _, dx -> drag += dx }
        }
    ) {
        SpacedRow {
            JButton("‹", description = "Previous day", textSize = 24.sp) { vm.shiftDay(-1) }
            AnimatedContent(
                targetState = vm.viewed,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (slideInHorizontally(tween(260)) { it / 2 * dir } + fadeIn(tween(260)))
                        .togetherWith(slideOutHorizontally(tween(200)) { -it / 2 * dir } + fadeOut(tween(160)))
                },
                label = "date",
            ) { day ->
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        day.format(dayFormat) + "\u00A0▾",
                        Modifier
                            .clip(RoundedCornerShape(t.radius.coerceAtLeast(6.dp)))
                            .clickable(role = Role.Button, onClickLabel = "Pick a day from the calendar") { calendar = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        color = t.text, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                        fontFamily = t.headingFont, textAlign = TextAlign.Center,
                    )
                    when {
                        day == vm.today -> Muted("Today")
                        else -> Text(
                            "Back to today",
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(role = Role.Button) { vm.goToToday() }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            color = t.accent, fontSize = 13.sp,
                        )
                    }
                }
            }
            JButton("›", description = "Next day", textSize = 24.sp) { vm.shiftDay(1) }
        }
    }
}

@Composable
private fun HabitsCard(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val j = vm.journal
    val p = Logic.todayProgress(j, vm.viewed)

    // Fire confetti when the user's own tap completes the day.
    var burst by remember { mutableIntStateOf(0) }
    var lastKey by remember { mutableStateOf(vm.viewed.key() to p.percent) }
    LaunchedEffect(vm.viewed, p.percent) {
        val (k, prev) = lastKey
        if (k == vm.viewed.key() && prev < 100 && p.percent == 100 && p.total > 0) burst++
        lastKey = vm.viewed.key() to p.percent
    }

    Box {
        JCard {
            SpacedRow {
                Heading("Habits", Modifier.weight(1f))
                AnimatedContent(p, label = "count", transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.7f)).togetherWith(fadeOut())
                }) { Muted("${it.done}/${it.total} · ${it.percent}%") }
                JButton(if (vm.editing) "Done" else "✎ Edit", filled = vm.editing) { vm.toggleEdit() }
            }
            Spacer(Modifier.height(8.dp))
            ProgressBar(p.fraction)
            Spacer(Modifier.height(10.dp))
            AnimatedContent(
                vm.editing,
                transitionSpec = { fadeIn(tween(220)).togetherWith(fadeOut(tween(150))).using(SizeTransform(clip = false)) },
                label = "habitsEdit",
            ) { editing ->
                if (editing) HabitEditor(vm) else HabitList(vm)
            }
        }
        ConfettiBurst(burst, Modifier.matchParentSize())
    }
}

/** This week's focus from the last review, and weekly habits that are running out of days. */
/**
 * Today at a glance: the day's plan, this week's focus goals, reminders and
 * habits running short, in one card. With nothing to show it's a single link
 * to pick this week's focus.
 */
@Composable
private fun Glance(vm: JournalViewModel, wide: Boolean) {
    val t = LocalJournalTheme.current
    val j = vm.journal
    val onToday = vm.viewed == vm.today
    val lastWeek = vm.weekKey(vm.viewed.minusWeeks(1))
    val note = j.reviews[lastWeek]?.focus.orEmpty()
    val tight = if (onToday) Logic.needsAttention(j, vm.today) else emptyList()
    val planned = j.plans.filter { it.date == vm.viewed.key() }
    val goals = vm.focusGoals()
    val dump = onToday && vm.dumpPending
    val review = onToday && vm.reviewPending
    if (note.isBlank() && tight.isEmpty() && planned.isEmpty() && goals.isEmpty() && !dump && !review) {
        Text(
            "📌 Pick this week's focus goals",
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button) { vm.selectTab(app.myjournal.Tab.Goals) }
                .padding(horizontal = 4.dp, vertical = 8.dp),
            color = t.accent, fontSize = 14.sp,
        )
        return
    }
    @Composable fun label(text: String) = Text(text, Modifier.padding(top = 6.dp, bottom = 2.dp), color = t.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    @Composable fun link(text: String, onClick: () -> Unit) = Text(
        text, Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        color = t.accent, fontSize = 14.sp,
    )
    JCard(Modifier.animateContentSize()) {
        Heading(if (onToday) "Today at a glance" else "At a glance")
        if (dump || review) {
            Spacer(Modifier.height(4.dp))
            if (dump) link("🧠 It's Sunday: time for a brain dump ›") { vm.selectTab(app.myjournal.Tab.Plan) }
            if (review) link("🗓 Month review for ${vm.reviewMonth.month.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())} is ready ›") {
                vm.selectTab(app.myjournal.Tab.Plan)
            }
        }
        // On wide screens the plan and the week's focus sit side by side.
        @Composable fun planPart() {
            label("PLAN · ${planned.count { it.done }}/${planned.size} done")
            planned.forEach { p ->
                key(p.id) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .toggleable(p.done, role = Role.Checkbox) { vm.toggleItem(p.id) }
                            .defaultMinSize(minHeight = 40.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (p.done) "☑" else "☐", color = if (p.done) t.accent else t.muted, fontSize = 18.sp)
                        Text(
                            p.text, Modifier.padding(start = 8.dp), color = if (p.done) t.muted else t.text, fontSize = 14.sp,
                            textDecoration = if (p.done) TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
        }
        @Composable fun focusPart() {
            label("THIS WEEK'S FOCUS")
            if (note.isNotBlank()) Text("🎯 $note", color = t.text, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            goals.forEach { g ->
                key(g.id) {
                    val v = Logic.goalValue(j, g, vm.today)
                    SpacedRow(Modifier.padding(vertical = 2.dp)) {
                        Text(g.label, Modifier.width(150.dp), color = t.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ProgressBar((v.toFloat() / g.target).coerceAtMost(1f), Modifier.weight(1f))
                        Muted("$v/${g.target}")
                        JButton("+", textSize = 18.sp, description = "Increase ${g.label}") { vm.bump(g, 1) }
                    }
                }
            }
            if (goals.isEmpty()) link("📌 Pick this week's focus goals ›") { vm.selectTab(app.myjournal.Tab.Goals) }
        }
        val hasPlan = planned.isNotEmpty()
        val hasFocus = goals.isNotEmpty() || note.isNotBlank()
        if (wide && hasPlan && hasFocus) Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) { planPart() }
            Column(Modifier.weight(1f)) { focusPart() }
        } else {
            if (hasPlan) planPart()
            if (hasFocus) focusPart() else link("📌 Pick this week's focus goals ›") { vm.selectTab(app.myjournal.Tab.Goals) }
        }
        if (tight.isNotEmpty()) {
            label("RUNNING SHORT")
            tight.forEach {
                val days = if (it.daysLeft == 1) "last day" else "${it.daysLeft} days left"
                Text("⏳ ${it.habit.title}: ${it.count}/${it.habit.target} this week, $days", color = t.text, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun HabitList(vm: JournalViewModel) {
    val j = vm.journal
    val entry = j.days[vm.viewed.key()] ?: DayEntry()
    val active = Logic.active(j)
    Column {
        if (active.isEmpty()) Muted("No active habits. Tap Edit to add or resume some.")
        Defaults.categories.forEach { cat ->
            val hs = active.filter { it.category == cat.key }
            if (hs.isEmpty()) return@forEach
            val doneCount = hs.count { it.id in entry.habits }
            // A finished area folds itself away; tapping its name overrides that for the day.
            val open = vm.areaOpen["${vm.viewed.key()}|${cat.key}"] ?: (doneCount < hs.size)
            key(cat.key, vm.viewed) {
                AreaHeader(cat.label, doneCount, hs.size, open) { vm.setAreaOpen(cat.key, !open) }
                // The pause on the way out lets the tick's own animation finish first.
                AnimatedVisibility(
                    open,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically(tween(260, delayMillis = 450)) + fadeOut(tween(200, delayMillis = 450)),
                ) {
                    Column {
                        // Ticked habits fold into a "✓ n done" line; tapping it shows them again.
                        val showKey = "${vm.viewed.key()}|${cat.key}|done"
                        val showDone = vm.areaOpen[showKey] ?: false
                        hs.forEach { h ->
                            key(h.id) {
                                val ticked = h.id in entry.habits
                                AnimatedVisibility(
                                    !ticked || showDone,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically(tween(260, delayMillis = 450)) + fadeOut(tween(200, delayMillis = 450)),
                                ) {
                                    HabitRow(
                                        h, Color(cat.color), ticked, Logic.weekCount(j, h.id, vm.viewed),
                                        Logic.streak(j, h, vm.viewed),
                                    ) { vm.toggleHabit(h.id) }
                                }
                            }
                        }
                        if (doneCount > 0) Text(
                            if (showDone) "Hide done" else "✓ $doneCount done · show",
                            Modifier
                                .padding(bottom = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button) { vm.setAreaOpen(cat.key + "|done", !showDone) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            color = LocalJournalTheme.current.muted, fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        val paused = j.habits.count { it.paused }
        if (paused > 0) Muted("⏸ $paused paused (resume in Edit)", Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun AreaHeader(label: String, done: Int, total: Int, open: Boolean, onToggle: () -> Unit) {
    val t = LocalJournalTheme.current
    val turn by animateFloatAsState(if (open) 90f else 0f, label = "fold")
    SpacedRow(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(t.radius.coerceAtLeast(6.dp)))
            .clickable(role = Role.Button, onClickLabel = if (open) "Fold" else "Unfold", onClick = onToggle)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 4.dp)
            .semantics(mergeDescendants = true) { stateDescription = if (open) "unfolded" else "folded" },
    ) {
        Text("›", Modifier.graphicsLayer { rotationZ = turn }, color = t.muted, fontSize = 18.sp)
        Muted(label, Modifier.weight(1f))
        if (done == total) Text("✓ $done/$total", color = t.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        else Muted("$done/$total")
    }
}

/** 🔥, then 🔥🔥, then a badge that glows. Dark pill so it reads on every pastel. */
@Composable
private fun Flames(s: Logic.Streak) {
    if (s.tier == 0) return
    val pulse = if (s.tier < 3) 0f else rememberInfiniteTransition(label = "glow")
        .animateFloat(0.25f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse").value
    val pill = RoundedCornerShape(50)
    Text(
        "🔥".repeat(s.tier.coerceAtMost(2)) + " ${s.count}" + (if (s.weekly) "w" else ""),
        Modifier
            .drawBehind {
                if (pulse > 0f) for (k in 1..3) {
                    val g = k * 3.dp.toPx()
                    drawRoundRect(
                        Color(0xFFFF7A00).copy(alpha = pulse * 0.5f / k), Offset(-g, -g),
                        Size(size.width + 2 * g, size.height + 2 * g), CornerRadius(size.height),
                    )
                }
            }
            .background(habitInk, pill)
            .border(if (s.tier == 3) 2.dp else 0.dp, if (s.tier == 3) Color(0xFFFFC107) else Color.Transparent, pill)
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .semantics { contentDescription = "${s.count} ${if (s.weekly) "week" else "day"} streak" },
        color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1,
    )
}

@Composable
private fun HabitRow(h: Habit, color: Color, done: Boolean, weekCount: Int, streak: Logic.Streak, onToggle: () -> Unit) {
    val t = LocalJournalTheme.current
    val alpha by animateFloatAsState(if (done) 1f else 0.55f, tween(220), label = "alpha")
    val checkScale by animateFloatAsState(
        if (done) 1f else 0f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMedium), label = "check",
    )
    // A short "punch" each time the row flips.
    var punch by remember { mutableStateOf(false) }
    val rowScale by animateFloatAsState(if (punch) 0.96f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "punch",
        finishedListener = { punch = false })
    val shape = RoundedCornerShape(t.radius.coerceAtLeast(8.dp))
    val weekly = h.target < 7
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .graphicsLayer { scaleX = rowScale; scaleY = rowScale; this.alpha = alpha }
            .clip(shape)
            .background(color)
            .border(if (done) 2.dp else 1.dp, if (done) habitInk.copy(alpha = 0.6f) else Color.Transparent, shape)
            .toggleable(done, role = Role.Checkbox) { punch = true; onToggle() }
            .semantics {
                stateDescription = if (done) "done" else "not done"
                val run = if (streak.tier > 0) ", ${streak.count} ${if (streak.weekly) "week" else "day"} streak" else ""
                contentDescription = h.title + (if (weekly) ", $weekCount of ${h.target} this week" else "") + run
            }
            .defaultMinSize(minHeight = 46.dp)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            Modifier
                .size(22.dp)
                .border(2.dp, habitInk, RoundedCornerShape(if (t.radius < 6.dp) 3.dp else 6.dp))
                .background(if (done) Color.White.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "✓", color = habitInk, fontWeight = FontWeight.Black, fontSize = 15.sp,
                modifier = Modifier.graphicsLayer { scaleX = checkScale; scaleY = checkScale; rotationZ = (1 - checkScale) * -40f },
            )
        }
        Text(h.title, Modifier.weight(1f), color = habitInk, fontSize = 15.sp)
        if (weekly) {
            val met = weekCount >= h.target
            Text("$weekCount/${h.target} this week" + if (met) " ✓" else "", color = habitInk, fontSize = 12.sp,
                fontWeight = if (met) FontWeight.Bold else FontWeight.Normal)
        }
        Flames(streak)
    }
}

private val frequencies = listOf(7, 6, 5, 4, 3, 2, 1)
private fun freqLabel(n: Int) = if (n == 7) "daily" else "$n×/week"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HabitEditor(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    var reorder by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        JButton(if (reorder) "✎ Edit details" else "⇅ Reorder") { reorder = !reorder }
        if (reorder) {
            Muted("Drag ≡ to change the order within an area.")
            Defaults.categories.forEach { cat ->
                val hs = vm.journal.habits.filter { it.category == cat.key }
                if (hs.isNotEmpty()) {
                    Muted(cat.label)
                    ReorderList(hs.map { ReorderItem(it.id, it.title, Color(cat.color)) }, vm::reorderHabits)
                }
            }
            return@Column
        }
        Muted("Rename, move or remove habits. Tap ✕ then “Sure?” to delete.")
        vm.journal.habits.forEach { h ->
            key(h.id) {
                Column(
                    Modifier
                        .graphicsLayer { alpha = if (h.paused) 0.55f else 1f }
                        .border(1.dp, t.border, RoundedCornerShape(t.radius.coerceAtLeast(8.dp)))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SpacedRow {
                        Box(Modifier.size(12.dp).background(Color(Defaults.category(h.category).color), RoundedCornerShape(3.dp)))
                        JTextField(h.title, { vm.renameHabit(h.id, it) }, Modifier.weight(1f), placeholder = "Habit name")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Picker(Defaults.category(h.category), Defaults.categories, { it.label }, description = "Category") {
                            vm.setHabitCategory(h.id, it.key)
                        }
                        Picker(h.target, frequencies, ::freqLabel, description = "Frequency") { vm.setHabitWeekly(h.id, it) }
                        JButton(if (h.paused) "▶ Resume" else "⏸ Pause") { vm.togglePause(h.id) }
                        DeleteButton(vm, h.id) { vm.deleteHabit(h.id) }
                    }
                }
            }
        }
        NewHabitRow(vm)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewHabitRow(vm: JournalViewModel) {
    var name by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf(Defaults.categories[0]) }
    var freq by remember { mutableIntStateOf(7) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        JTextField(name, { name = it }, Modifier.fillMaxWidth(), placeholder = "New habit…")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Picker(cat, Defaults.categories, { it.label }, description = "New habit category") { cat = it }
            Picker(freq, frequencies, ::freqLabel, description = "New habit frequency") { freq = it }
            JButton("Add", filled = true) {
                if (name.isNotBlank()) { vm.addHabit(name, cat.key, freq); name = "" }
            }
        }
    }
}

/** ✕ then "Sure?" — the app never uses blocking dialogs, like the web version. */
@Composable
fun DeleteButton(vm: JournalViewModel, id: String, onDelete: () -> Unit) {
    AnimatedContent(vm.armed == id, label = "del", transitionSpec = {
        (fadeIn() + scaleIn(initialScale = 0.6f)).togetherWith(fadeOut())
    }) { armed ->
        if (armed) JButton("Sure?", filled = true, description = "Confirm delete", onClick = onDelete)
        else JButton("✕", description = "Delete") { vm.armDelete(id) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayCard(vm: JournalViewModel) {
    val t = LocalJournalTheme.current
    val e = vm.journal.days[vm.viewed.key()] ?: DayEntry()
    JCard {
        Heading("How was today?")
        // The journal comes first; mood and weight follow.
        Spacer(Modifier.height(10.dp))
        JTextField(
            e.note, vm::setNote, Modifier.fillMaxWidth(),
            placeholder = "A few lines about your day: wins, struggles, what you’re grateful for…",
            singleLine = false, minLines = 6, label = "Journal",
        )
        Spacer(Modifier.height(14.dp))
        Muted("Pick a colour. Each day adds a leaf in that colour to your mood tree on Trends.", Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(8.dp))
        // Wraps onto a second row on narrow screens; each choice keeps the same width.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Defaults.moodOrder.forEach { v ->
                val i = v - 1
                val selected = e.mood == v
                val color = Color(Defaults.moodColors[i])
                val scale by animateFloatAsState(
                    if (selected) 1.18f else 1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMediumLow), label = "mood",
                )
                val leaf by animateFloatAsState(if (selected) 1f else 0f, spring(Spring.DampingRatioHighBouncy), label = "moodLeaf")
                Column(
                    Modifier
                        .clip(RoundedCornerShape(t.radius.coerceAtLeast(10.dp)))
                        .toggleable(selected, role = Role.RadioButton) { vm.setMood(v) }
                        .semantics(mergeDescendants = true) { contentDescription = "Mood: ${Defaults.moodNames[i]}" }
                        .width(66.dp)
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (selected || e.mood == 0) 1f else 0.45f }
                            .background(color, CircleShape)
                            .border(3.dp, if (selected) t.text else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        // A leaf sprouts on the picked colour: it's the one added to the tree on Trends.
                        Text("🍃", fontSize = 20.sp, modifier = Modifier.graphicsLayer { scaleX = leaf; scaleY = leaf; rotationZ = (1 - leaf) * -90f })
                    }
                    Text(
                        Defaults.moodNames[i], Modifier.padding(top = 4.dp), color = if (selected) t.text else t.muted, fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        SpacedRow {
            val unit = vm.journal.weightUnit
            // The text as typed. In pounds it can't be rebuilt from the stored kilograms mid-edit.
            var typed by remember(vm.viewed, unit) { mutableStateOf(Logic.showWeight(e.weight, unit)) }
            LaunchedEffect(e.weight) {
                if (Logic.storeWeight(typed, unit) != e.weight) typed = Logic.showWeight(e.weight, unit)
            }
            Text("Weight ($unit)", color = t.text)
            JTextField(
                typed,
                { v ->
                    // Digits and one decimal point, stored as a string like the web version.
                    val clean = v.replace(',', '.').filter { it.isDigit() || it == '.' }
                    if (clean.count { it == '.' } <= 1 && clean.length <= 6) {
                        typed = clean
                        vm.setWeight(Logic.storeWeight(clean, unit))
                    }
                },
                Modifier.width(120.dp),
                placeholder = if (unit == "kg") "e.g. 68.5" else "e.g. 151",
                keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            Muted("goal ${Logic.oneDp(Logic.fromKg(vm.journal.weightGoal, unit))}")
        }
    }
}

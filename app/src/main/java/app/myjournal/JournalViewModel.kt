package app.myjournal

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.myjournal.data.DayEntry
import app.myjournal.data.Goal
import app.myjournal.data.Habit
import app.myjournal.data.Journal
import app.myjournal.data.Logic
import app.myjournal.data.PlanItem
import app.myjournal.data.Review
import app.myjournal.data.Snap
import app.myjournal.data.SnapStore
import app.myjournal.data.Store
import app.myjournal.data.key
import app.myjournal.data.toDate
import app.myjournal.ui.JournalTheme
import app.myjournal.ui.Themes
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** A full-screen celebration. [id] makes each one distinct so repeats replay. */
data class Celebration(val kind: Kind, val title: String, val detail: String, val id: Long = System.nanoTime()) {
    enum class Kind { Goal, PerfectWeek }
}

enum class Tab(val label: String) { Today("Today"), Goals("Goals"), Plan("Plan"), Trends("Trends") }

/**
 * Holds the journal and all UI state that has to survive rotation (tab, viewed
 * day, edit mode). Every change is saved, debounced a little so typing a note
 * doesn't write the file on each keystroke, and flushed when the app goes to
 * the background.
 */
class JournalViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val saveLock = Mutex()
    private var pendingSave: Job? = null

    var journal by mutableStateOf(Journal()); private set
    var today: LocalDate by mutableStateOf(LocalDate.now()); private set
    var viewed: LocalDate by mutableStateOf(today); private set
    var tab by mutableStateOf(Tab.Today); private set
    var editing by mutableStateOf(false); private set
    /** Id of the habit or goal whose ✕ was tapped once (two-step delete). */
    var armed by mutableStateOf(""); private set
    var range by mutableStateOf(7); private set
    var settingsOpen by mutableStateOf(false); private set
    var themeId by mutableStateOf(store.themeId); private set
    /** When on, [darkThemeId] or [lightThemeId] is used to match the device. */
    var followSystem by mutableStateOf(store.followSystem); private set
    var darkThemeId by mutableStateOf(store.darkThemeId); private set
    var lightThemeId by mutableStateOf(store.lightThemeId); private set
    /** Year shown on the Year in snaps wall, or null when it's closed. */
    var snapsYear by mutableStateOf<Int?>(null); private set
    var celebration by mutableStateOf<Celebration?>(null)
    /** Areas folded or unfolded by hand, keyed "day|area". Otherwise finished areas fold. */
    var areaOpen by mutableStateOf<Map<String, Boolean>>(emptyMap()); private set
    /** Shown as a persistent banner: storage is not working. */
    var storageWarning by mutableStateOf<String?>(null); private set
    /** One-off message for the snackbar. */
    var toast by mutableStateOf<String?>(null)

    init {
        store.load()
            .onSuccess { loaded -> if (loaded != null) { journal = loaded; carryOver() } else save() }
            .onFailure {
                val moved = store.quarantine()
                storageWarning = "Your saved journal couldn't be read, so the app started fresh." +
                    (moved?.let { " The old file was kept as $it." } ?: "")
            }
    }

    // ---- navigation ------------------------------------------------------

    fun selectTab(t: Tab) { tab = t; editing = false; armed = ""; snapsYear = null }
    fun toggleEdit() { editing = !editing; armed = "" }
    fun openSettings(open: Boolean) { settingsOpen = open }
    fun activeTheme(systemDark: Boolean): JournalTheme =
        Themes.byId(if (!followSystem) themeId else if (systemDark) darkThemeId else lightThemeId)

    /** With "match device" on, a theme is filed as the dark or light choice by its own brightness. */
    fun pickTheme(th: JournalTheme) {
        if (!followSystem) { themeId = th.id; store.themeId = th.id }
        else fileTheme(th)
    }

    private fun fileTheme(th: JournalTheme) {
        if (th.dark) { darkThemeId = th.id; store.darkThemeId = th.id }
        else { lightThemeId = th.id; store.lightThemeId = th.id }
    }

    fun matchSystem(on: Boolean) {
        if (on) fileTheme(Themes.byId(themeId))
        followSystem = on
        store.followSystem = on
    }

    fun openSnaps(year: Int?) { snapsYear = year }
    fun viewDay(day: LocalDate) { viewed = day }
    fun setAreaOpen(area: String, open: Boolean) { areaOpen = areaOpen + ("${viewed.key()}|$area" to open) }
    fun pickRange(r: Int) { range = r }
    fun shiftDay(by: Long) { viewed = viewed.plusDays(by) }
    fun goToToday() { viewed = today }

    /** Android back: close settings, then leave edit mode, then go to Today. False means exit. */
    fun back(): Boolean = when {
        settingsOpen -> { settingsOpen = false; true }
        snapsYear != null -> { snapsYear = null; true }
        editing -> { editing = false; armed = ""; true }
        tab != Tab.Today -> { selectTab(Tab.Today); true }
        else -> false
    }

    /** "Today" is recomputed on every resume, so an app left open overnight moves on. */
    fun refreshToday() {
        val now = LocalDate.now()
        if (now != today) {
            if (viewed == today) viewed = now
            today = now
            carryOver()
        }
    }

    // ---- today -----------------------------------------------------------

    private fun updateDay(f: (DayEntry) -> DayEntry) {
        val k = viewed.key()
        val e = journal.days[k] ?: DayEntry()
        journal = journal.copy(days = LinkedHashMap(journal.days).apply { put(k, f(e)) })
        save()
    }

    fun toggleHabit(id: String) {
        val wasPerfect = Logic.perfectWeek(journal, viewed)
        updateDay { e -> e.copy(habits = if (id in e.habits) e.habits - id else e.habits + id) }
        if (!wasPerfect && Logic.perfectWeek(journal, viewed)) {
            celebration = Celebration(Celebration.Kind.PerfectWeek, "Perfect week", "Every habit hit its target")
        }
    }

    fun setMood(m: Int) = updateDay { e -> e.copy(mood = if (e.mood == m) 0 else m) }
    fun setNote(n: String) = updateDay { it.copy(note = n) }
    fun setWeight(w: String) = updateDay { it.copy(weight = w) }

    // ---- habits ----------------------------------------------------------

    private fun updateHabits(f: (MutableList<Habit>) -> Unit) {
        journal = journal.copy(habits = journal.habits.toMutableList().also(f))
        save()
    }

    private fun editHabit(id: String, f: (Habit) -> Habit) =
        updateHabits { l -> l.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { l[it] = f(l[it]) } }

    fun renameHabit(id: String, t: String) = editHabit(id) { it.copy(title = t) }
    fun setHabitCategory(id: String, c: String) = editHabit(id) { it.copy(category = c) }
    fun setHabitWeekly(id: String, w: Int) = editHabit(id) { it.copy(weekly = w) }
    fun togglePause(id: String) = editHabit(id) { it.copy(paused = !it.paused) }
    fun addHabit(t: String, c: String, w: Int) {
        if (t.isBlank()) return
        updateHabits { it.add(Habit(Logic.newId("h"), c, t.trim(), w)) }
    }

    /** Puts the given habits in this order, leaving every other habit where it is. */
    fun reorderHabits(ids: List<String>) = updateHabits { l -> reorder(l, ids) { it.id } }
    fun reorderGoals(ids: List<String>) = updateGoals { l -> reorder(l, ids) { it.id } }

    private fun <T> reorder(l: MutableList<T>, ids: List<String>, id: (T) -> String) {
        val byId = l.associateBy(id)
        val slots = l.indices.filter { id(l[it]) in ids }
        val ordered = ids.mapNotNull { byId[it] }
        if (slots.size == ordered.size) slots.forEachIndexed { n, slot -> l[slot] = ordered[n] }
    }

    fun armDelete(id: String) { armed = id }
    fun deleteHabit(id: String) { armed = ""; updateHabits { l -> l.removeAll { it.id == id } } }

    // ---- goals -----------------------------------------------------------

    private fun updateGoals(f: (MutableList<Goal>) -> Unit) {
        journal = journal.copy(goals = journal.goals.toMutableList().also(f))
        save()
    }

    private fun editGoal(id: String, f: (Goal) -> Goal) =
        updateGoals { l -> l.indexOfFirst { it.id == id }.takeIf { it >= 0 }?.let { l[it] = f(l[it]) } }

    fun bump(g: Goal, dir: Int) {
        val k = Logic.goalKey(g, today)
        val before = journal.counters[k] ?: 0L
        val v = (before + dir * g.step).coerceAtLeast(0)
        journal = journal.copy(counters = LinkedHashMap(journal.counters).apply { put(k, v) })
        save()
        if (before < g.target && v >= g.target) {
            celebration = Celebration(Celebration.Kind.Goal, "Goal smashed", g.label)
        }
    }

    fun renameGoal(id: String, l: String) = editGoal(id) { it.copy(label = l) }
    fun setGoalTarget(id: String, t: Long) = editGoal(id) {
        val n = t.coerceAtLeast(1); it.copy(target = n, step = Goal.stepFor(n))
    }
    /** A new period starts at the current quarter or year. */
    fun setGoalPeriod(id: String, p: String) = editGoal(id) {
        if (it.period == p) it else it.copy(period = p, due = defaultDue(p))
    }
    fun setGoalDue(id: String, due: String) = editGoal(id) { it.copy(due = due) }
    fun defaultDue(p: String) = when (p) { "q" -> Logic.quarterKey(today); "y" -> today.year.toString(); else -> "" }
    /** Returns the new goal's id, or null when the name is blank. */
    fun addGoal(l: String, t: Long, p: String, due: String): String? {
        if (l.isBlank()) return null
        val n = t.coerceAtLeast(1)
        val id = Logic.newId("g")
        updateGoals { it.add(Goal(id, l.trim(), n, p, Goal.stepFor(n), if (p == "m") "" else due)) }
        return id
    }

    /** New goal with its why, steps (one per line) and an optional pin for this week. */
    fun addGoalWithDetails(l: String, t: Long, p: String, due: String, why: String, steps: String, focus: Boolean): String? {
        val id = addGoal(l, t, p, due) ?: return null
        val list = steps.lines().map { it.trim().trimStart('-', '*', '•', ' ') }.filter { it.isNotEmpty() }
        if (why.isNotBlank() || list.isNotEmpty()) editExtra(id) {
            app.myjournal.data.GoalExtra(why.trim(), list.mapIndexed { i, s -> PlanItem(Logic.newId("s") + i, s) })
        }
        if (focus) toggleFocus(id)
        return id
    }

    /**
     * Moves a goal to another period ("m", "y", "y:2027" or "q:2027-Q2"). Progress so far
     * moves with it, unless the new period already has some.
     */
    fun moveGoal(id: String, w: String) {
        val g = journal.goals.firstOrNull { it.id == id } ?: return
        val (p, d) = Logic.parseWhen(w)
        val moved = g.copy(period = p, due = d)
        if (moved == g) return
        val from = Logic.goalKey(g, today)
        val to = Logic.goalKey(moved, today)
        val c = LinkedHashMap(journal.counters)
        if ((c[to] ?: 0L) == 0L && (c[from] ?: 0L) > 0L) { c[to] = c.remove(from)!! }
        journal = journal.copy(counters = c)
        editGoal(id) { moved }
    }
    // ---- why, steps and weekly focus ----------------------------------------

    private fun editExtra(id: String, f: (app.myjournal.data.GoalExtra) -> app.myjournal.data.GoalExtra) {
        val m = LinkedHashMap(journal.goalExtras)
        m[id] = f(m[id] ?: app.myjournal.data.GoalExtra())
        journal = journal.copy(goalExtras = m); save()
    }
    fun setGoalWhy(id: String, why: String) = editExtra(id) { it.copy(why = why) }
    fun addGoalStep(id: String, text: String) {
        if (text.isBlank()) return
        editExtra(id) { it.copy(steps = it.steps + PlanItem(Logic.newId("s"), text.trim())) }
    }
    fun toggleGoalStep(id: String, step: String) =
        editExtra(id) { e -> e.copy(steps = e.steps.map { if (it.id == step) it.copy(done = !it.done) else it }) }
    fun deleteGoalStep(id: String, step: String) { armed = ""; editExtra(id) { e -> e.copy(steps = e.steps.filterNot { it.id == step }) } }

    val focusWeek: String get() = Logic.weekStart(today).key()
    fun focusGoals(): List<Goal> = journal.focus[focusWeek].orEmpty().mapNotNull { id -> journal.goals.firstOrNull { it.id == id } }
    /** Pins or unpins a goal for this week; at most three. */
    fun toggleFocus(id: String) {
        val cur = journal.focus[focusWeek].orEmpty()
        val next = when {
            id in cur -> cur - id
            cur.size >= 3 -> { toast = "You can focus on 3 goals a week. Unpin one first."; return }
            else -> cur + id
        }
        journal = journal.copy(focus = LinkedHashMap(journal.focus).apply { put(focusWeek, next) }); save()
    }

    fun deleteGoal(id: String) { armed = ""; updateGoals { l -> l.removeAll { it.id == id } } }

    // ---- export / import -------------------------------------------------

    fun exportJson(): String = journal.toJson().toString(2)

    /** Zip of gj.json plus every snap photo. */
    fun exportZip(out: java.io.OutputStream) = snapStore.writeZip(out, exportJson(), journal.snaps.values.map { it.file })

    /**
     * Imports either a plain gj JSON file (web or app export) or a zip backup with photos.
     * A JSON file without snaps keeps the photos already in the app, so importing
     * web data never wipes them.
     */
    fun importBytes(bytes: ByteArray) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    if (SnapStore.isZip(bytes)) {
                        val zip = snapStore.readZip(bytes)
                        val j = Journal.parse(zip.json)
                        snapStore.writePhotos(zip.photos)
                        j to zip.photos.size
                    } else {
                        val j = Journal.parse(String(bytes, Charsets.UTF_8))
                        // Likewise for the other app-only data the web version doesn't know about.
                        val cur = journal
                        val hasWeight = org.json.JSONObject(String(bytes, Charsets.UTF_8)).has("x")
                        j.copy(
                            snaps = j.snaps.ifEmpty { cur.snaps },
                            reviews = j.reviews.ifEmpty { cur.reviews },
                            todos = if (j.todos.isEmpty() && j.plans.isEmpty()) cur.todos else j.todos,
                            plans = if (j.todos.isEmpty() && j.plans.isEmpty()) cur.plans else j.plans,
                            brainDumps = j.brainDumps.ifEmpty { cur.brainDumps },
                            monthReviews = j.monthReviews.ifEmpty { cur.monthReviews },
                            goalExtras = j.goalExtras.ifEmpty { cur.goalExtras },
                            focus = j.focus.ifEmpty { cur.focus },
                            weightGoal = if (hasWeight) j.weightGoal else cur.weightGoal,
                            weightUnit = if (hasWeight) j.weightUnit else cur.weightUnit,
                        ) to 0
                    }
                }
            }.onSuccess { (j, photos) ->
                journal = j
                viewed = today
                editing = false
                save()
                withContext(Dispatchers.IO) { snapStore.prune(j.snaps.values.map { it.file }.toSet()) }
                toast = "Imported ${j.days.size} days, ${j.habits.size} habits and ${j.goals.size} goals" +
                    (if (photos > 0) " with $photos photos." else ".")
            }.onFailure { toast = "Import failed: ${it.message}" }
        }
    }

    // ---- snap of the week ------------------------------------------------

    val snapStore = SnapStore(app)
    /** Week key (its Monday) while a photo is being copied in. */
    var snapBusy by mutableStateOf<String?>(null); private set

    fun weekKey(day: LocalDate): String = Logic.weekStart(day).key()

    fun addSnap(uri: android.net.Uri, week: String) {
        snapBusy = week
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { snapStore.importImage(uri, week) } }
                .onSuccess { name ->
                    val old = journal.snaps[week]
                    journal = journal.copy(snaps = LinkedHashMap(journal.snaps).apply {
                        put(week, Snap(name, old?.caption.orEmpty()))
                    })
                    save()
                    old?.let { withContext(Dispatchers.IO) { snapStore.delete(it.file) } }
                }
                .onFailure { toast = "Couldn't add that photo: ${it.message}" }
            snapBusy = null
        }
    }

    fun setSnapCaption(week: String, caption: String) {
        val s = journal.snaps[week] ?: return
        journal = journal.copy(snaps = LinkedHashMap(journal.snaps).apply { put(week, s.copy(caption = caption)) })
        save()
    }

    fun removeSnap(week: String) {
        armed = ""
        val s = journal.snaps[week] ?: return
        journal = journal.copy(snaps = LinkedHashMap(journal.snaps).apply { remove(week) })
        save()
        viewModelScope.launch(Dispatchers.IO) { snapStore.delete(s.file) }
    }

    /** Jumps to Today showing the given day (used by the snaps strip on Trends). */
    fun openDay(day: LocalDate) {
        settingsOpen = false
        selectTab(Tab.Today)
        viewed = day
    }

    /** Saves a collage of one year's snaps as a JPEG at [uri]. */
    fun exportCollage(uri: android.net.Uri, year: Int) {
        val theme = currentTheme
        val snaps = Logic.snapsIn(journal, year)
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val bmp = snapStore.collage(
                        "$year in snaps", snaps.map { (week, s) -> week.toDate() to s.file },
                        theme.bg.toArgb(), theme.text.toArgb(), theme.accent.toArgb(),
                    )
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                        check(bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)) { "the picture couldn't be written" }
                    }
                    bmp.recycle()
                }
            }.onSuccess { toast = "Collage saved." }
                .onFailure { toast = "Couldn't save the collage: ${it.message}" }
        }
    }

    /** The theme on screen, so the collage matches it. Set by the activity. */
    var currentTheme: JournalTheme = Themes.byId(themeId)

    // ---- plan tab --------------------------------------------------------

    fun addTodo(text: String, goal: String = "") {
        if (text.isBlank()) return
        journal = journal.copy(todos = journal.todos + PlanItem(Logic.newId("t"), text.trim(), goal = goal)); save()
    }
    fun addPlan(text: String, date: LocalDate, goal: String = "") {
        if (text.isBlank()) return
        journal = journal.copy(plans = journal.plans + PlanItem(Logic.newId("p"), text.trim(), date.key(), goal = goal)); save()
    }

    /** Unfinished plans from earlier days move to today, remembering the day they were first planned for. */
    private fun carryOver() {
        val t = today.key()
        // To-dos ticked before today clear away; ones ticked before this existed get today's date first.
        if (journal.todos.any { it.done && it.date < t }) {
            journal = journal.copy(todos = journal.todos.mapNotNull {
                when {
                    !it.done -> it
                    it.date.isEmpty() -> it.copy(date = t)
                    it.date < t -> null
                    else -> it
                }
            })
            save()
        }
        if (journal.plans.none { !it.done && it.date < t }) return
        journal = journal.copy(plans = journal.plans.map {
            if (!it.done && it.date < t) it.copy(date = t, from = it.from.ifEmpty { it.date }) else it
        })
        save()
    }
    private fun editItems(f: (PlanItem) -> PlanItem?) {
        journal = journal.copy(todos = journal.todos.mapNotNull(f), plans = journal.plans.mapNotNull(f)); save()
    }
    /**
     * Ticking an item linked to a goal adds a step to the goal; unticking takes it back.
     * A to-do remembers the day it was ticked in its date, so it can clear away the next day.
     */
    fun toggleItem(id: String) {
        val item = (journal.todos + journal.plans).firstOrNull { it.id == id } ?: return
        val isTodo = journal.todos.any { it.id == id }
        editItems {
            if (it.id != id) it
            else if (isTodo) it.copy(done = !it.done, date = if (it.done) "" else today.key())
            else it.copy(done = !it.done)
        }
        journal.goals.firstOrNull { it.id == item.goal }?.let { bump(it, if (item.done) -1 else 1) }
    }
    fun deleteItem(id: String) { armed = ""; editItems { if (it.id == id) null else it } }
    /** [week] is its Monday's key. */
    fun setBrainDump(week: String, prompt: String, text: String) {
        journal = journal.copy(brainDumps = journal.brainDumps.withAnswer(week, prompt, text)); save()
    }
    /** [month] is "YYYY-MM". */
    fun setMonthReview(month: String, prompt: String, text: String) {
        journal = journal.copy(monthReviews = journal.monthReviews.withAnswer(month, prompt, text)); save()
    }
    private fun Map<String, Map<String, String>>.withAnswer(k: String, p: String, v: String) =
        LinkedHashMap(this).apply { put(k, (get(k) ?: emptyMap()) + (p to v)) }

    fun clearDoneTodos() { journal = journal.copy(todos = journal.todos.filterNot { it.done }); save() }

    /** Sunday is brain dump day. */
    val dumpDay: Boolean get() = today.dayOfWeek == java.time.DayOfWeek.SUNDAY
    /** The month review is due in the last 3 days of a month and the first 3 of the next. */
    val reviewTime: Boolean get() = today.dayOfMonth <= 3 || today.lengthOfMonth() - today.dayOfMonth <= 2
    val reviewMonth: java.time.YearMonth
        get() = java.time.YearMonth.from(today).let { if (today.dayOfMonth <= 3) it.minusMonths(1) else it }
    val dumpPending: Boolean get() = dumpDay && journal.brainDumps[weekKey(today)].orEmpty().values.none { it.isNotBlank() }
    val reviewPending: Boolean get() = reviewTime && journal.monthReviews[reviewMonth.toString()].orEmpty().values.none { it.isNotBlank() }

    // ---- weekly review and weight settings -------------------------------

    fun updateReview(week: String, f: (Review) -> Review) {
        val r = f(journal.reviews[week] ?: Review())
        journal = journal.copy(reviews = LinkedHashMap(journal.reviews).apply { put(week, r) })
        save()
    }

    fun chooseWeightUnit(u: String) { journal = journal.copy(weightUnit = u); save() }
    fun chooseWeightGoal(kg: Double) { journal = journal.copy(weightGoal = kg); save() }

    // ---- persistence -----------------------------------------------------

    private fun save() {
        pendingSave?.cancel()
        pendingSave = viewModelScope.launch(Dispatchers.IO) {
            delay(250)
            writeNow()
        }
    }

    private suspend fun writeNow() = saveLock.withLock {
        val snapshot = journal
        store.save(snapshot)
            .onSuccess { if (storageWarning?.startsWith("Saving") == true) storageWarning = null }
            .onFailure { storageWarning = "Saving failed (${it.message}). Changes may be lost: export a backup from Settings." }
    }

    /** Called when the app goes to the background so nothing typed is lost. */
    fun flush() {
        if (pendingSave?.isActive == true) {
            pendingSave?.cancel()
            runBlocking(Dispatchers.IO) { writeNow() }
        }
    }

    override fun onCleared() = flush()
}

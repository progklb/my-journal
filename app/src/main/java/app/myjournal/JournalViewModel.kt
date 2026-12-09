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
import app.myjournal.data.Snap
import app.myjournal.data.SnapStore
import app.myjournal.data.Store
import app.myjournal.data.key
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class Tab(val label: String) { Today("Today"), Goals("Goals"), Trends("Trends") }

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
    /** Shown as a persistent banner: storage is not working. */
    var storageWarning by mutableStateOf<String?>(null); private set
    /** One-off message for the snackbar. */
    var toast by mutableStateOf<String?>(null)

    init {
        store.load()
            .onSuccess { loaded -> if (loaded != null) journal = loaded else save() }
            .onFailure {
                val moved = store.quarantine()
                storageWarning = "Your saved journal couldn't be read, so the app started fresh." +
                    (moved?.let { " The old file was kept as $it." } ?: "")
            }
    }

    // ---- navigation ------------------------------------------------------

    fun selectTab(t: Tab) { tab = t; editing = false; armed = "" }
    fun toggleEdit() { editing = !editing; armed = "" }
    fun openSettings(open: Boolean) { settingsOpen = open }
    fun setTheme(id: String) { themeId = id; store.themeId = id }
    fun pickRange(r: Int) { range = r }
    fun shiftDay(by: Long) { viewed = viewed.plusDays(by) }
    fun goToToday() { viewed = today }

    /** Android back: close settings, then leave edit mode, then go to Today. False means exit. */
    fun back(): Boolean = when {
        settingsOpen -> { settingsOpen = false; true }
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
        }
    }

    // ---- today -----------------------------------------------------------

    private fun updateDay(f: (DayEntry) -> DayEntry) {
        val k = viewed.key()
        val e = journal.days[k] ?: DayEntry()
        journal = journal.copy(days = LinkedHashMap(journal.days).apply { put(k, f(e)) })
        save()
    }

    fun toggleHabit(id: String) = updateDay { e ->
        e.copy(habits = if (id in e.habits) e.habits - id else e.habits + id)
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
        val v = ((journal.counters[k] ?: 0L) + dir * g.step).coerceAtLeast(0)
        journal = journal.copy(counters = LinkedHashMap(journal.counters).apply { put(k, v) })
        save()
    }

    fun renameGoal(id: String, l: String) = editGoal(id) { it.copy(label = l) }
    fun setGoalTarget(id: String, t: Long) = editGoal(id) {
        val n = t.coerceAtLeast(1); it.copy(target = n, step = Goal.stepFor(n))
    }
    fun setGoalPeriod(id: String, p: String) = editGoal(id) { it.copy(period = p) }
    fun addGoal(l: String, t: Long, p: String) {
        if (l.isBlank()) return
        val n = t.coerceAtLeast(1)
        updateGoals { it.add(Goal(Logic.newId("g"), l.trim(), n, p, Goal.stepFor(n))) }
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
                        (if (j.snaps.isEmpty()) j.copy(snaps = journal.snaps) else j) to 0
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

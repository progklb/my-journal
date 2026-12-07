package app.myjournal.data

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.roundToInt

/** Day keys are local-time ISO dates, like the web version. */
fun LocalDate.key(): String = toString()
fun String.toDate(): LocalDate = LocalDate.parse(this)

/** The business rules from the spec, kept pure so they're easy to test. */
object Logic {
    fun isDone(j: Journal, day: LocalDate, id: String) = j.days[day.key()]?.habits?.contains(id) == true

    fun active(j: Journal) = j.habits.filter { !it.paused }

    /** Weeks run Monday to Sunday. */
    fun weekStart(day: LocalDate): LocalDate = day.minusDays((day.dayOfWeek.value - DayOfWeek.MONDAY.value).toLong())

    fun weekCount(j: Journal, id: String, day: LocalDate): Int {
        val s = weekStart(day)
        return (0L until 7L).count { isDone(j, s.plusDays(it), id) }
    }

    /** Consecutive days ending today, or yesterday if today isn't ticked yet. */
    fun dailyStreak(j: Journal, id: String, today: LocalDate): Int {
        var k = if (isDone(j, today, id)) today else today.minusDays(1)
        var s = 0
        while (isDone(j, k, id)) { s++; k = k.minusDays(1) }
        return s
    }

    /** Consecutive Mon-Sun weeks meeting the target, ending this week if met, else last week. */
    fun weeklyStreak(j: Journal, h: Habit, today: LocalDate): Int {
        var s = weekStart(today)
        if (weekCount(j, h.id, s) < h.target) s = s.minusWeeks(1)
        var c = 0
        while (c < 520 && weekCount(j, h.id, s) >= h.target) { c++; s = s.minusWeeks(1) }
        return c
    }

    fun streakLabel(j: Journal, h: Habit, today: LocalDate): String =
        if (h.target < 7) "${weeklyStreak(j, h, today)}w" else dailyStreak(j, h.id, today).toString()

    data class TodayProgress(val done: Int, val total: Int) {
        val percent: Int get() = if (total == 0) 0 else (done * 100.0 / total).roundToInt()
        val fraction: Float get() = if (total == 0) 0f else done.toFloat() / total
    }

    fun todayProgress(j: Journal, day: LocalDate): TodayProgress {
        val a = active(j)
        val ticked = j.days[day.key()]?.habits.orEmpty()
        return TodayProgress(a.count { it.id in ticked }, a.size)
    }

    fun rangeDays(today: LocalDate, range: Int): List<LocalDate> = (range - 1 downTo 0).map { today.minusDays(it.toLong()) }

    private fun expected(h: Habit, range: Int) = h.target * range / 7.0

    fun doneIn(j: Journal, h: Habit, days: List<LocalDate>) = days.count { isDone(j, it, h.id) }

    /** min(daysDone, target × range / 7) — the capped contribution used by trends. */
    fun capped(j: Journal, h: Habit, days: List<LocalDate>) = min(doneIn(j, h, days).toDouble(), expected(h, days.size))

    fun completion(j: Journal, habits: List<Habit>, days: List<LocalDate>): Int {
        val den = habits.sumOf { expected(it, days.size) }
        if (den == 0.0) return 0
        return min(100, (habits.sumOf { capped(j, it, days) } / den * 100).roundToInt())
    }

    fun habitPercent(j: Journal, h: Habit, days: List<LocalDate>): Int =
        min(100, (doneIn(j, h, days) / expected(h, days.size) * 100).roundToInt())

    fun daysLogged(j: Journal, days: List<LocalDate>) = days.count { j.days[it.key()]?.habits?.isNotEmpty() == true }

    /** Average mood as a 1..5 index, or 0 when none logged. */
    fun averageMood(j: Journal, days: List<LocalDate>): Int {
        val m = days.mapNotNull { j.days[it.key()]?.mood?.takeIf { v -> v > 0 } }
        return if (m.isEmpty()) 0 else (m.average()).roundToInt().coerceIn(1, 5)
    }

    /** The last 60 weigh-ins, oldest first. */
    fun weighIns(j: Journal): List<Pair<String, Double>> =
        j.days.entries
            .mapNotNull { (k, e) -> e.weight.toDoubleOrNull()?.takeIf { it > 0 }?.let { k to it } }
            .sortedBy { it.first }
            .takeLast(60)

    fun goalKey(g: Goal, today: LocalDate): String {
        val t = today.key()
        return (if (g.monthly) t.substring(0, 7) else t.substring(0, 4)) + ":" + g.id
    }

    fun goalValue(j: Journal, g: Goal, today: LocalDate) = j.counters[goalKey(g, today)] ?: 0L

    fun newId(prefix: String) = prefix + java.lang.Long.toString(System.currentTimeMillis(), 36)
}

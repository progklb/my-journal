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

    /** Every day of this calendar week (Monday first) for 7, or of this month otherwise, future days included. */
    fun periodDays(today: LocalDate, range: Int): List<LocalDate> {
        val start = if (range == 7) weekStart(today) else today.withDayOfMonth(1)
        val n = if (range == 7) 7 else today.lengthOfMonth()
        return (0 until n).map { start.plusDays(it.toLong()) }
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
        val m = days.mapNotNull { j.days[it.key()]?.mood?.takeIf { v -> v > 0 }?.let { v -> Defaults.moodScore[v - 1] } }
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
        return (if (g.monthly) t.substring(0, 7) else g.due.ifEmpty { t.substring(0, 4) }) + ":" + g.id
    }

    fun quarter(day: LocalDate) = (day.monthValue - 1) / 3 + 1
    fun quarterKey(day: LocalDate) = "${day.year}-Q${quarter(day)}"

    /** "2027-Q2" as "Q2 2027". */
    fun quarterLabel(key: String) = "Q${key.last()} ${key.take(4)}"

    /** First and last day of the period a goal counts in, as seen on [today]. */
    fun goalSpan(g: Goal, today: LocalDate): Pair<LocalDate, LocalDate> {
        val start = when {
            g.monthly -> today.withDayOfMonth(1)
            g.period == "q" -> LocalDate.of(g.due.take(4).toInt(), (g.due.last() - '1') * 3 + 1, 1)
            g.due.isNotEmpty() -> LocalDate.of(g.due.toInt(), 1, 1)
            else -> today.withDayOfYear(1)
        }
        val end = when {
            g.monthly -> start.plusMonths(1)
            g.period == "q" -> start.plusMonths(3)
            else -> start.plusYears(1)
        }.minusDays(1)
        return start to end
    }

    /** Where a goal sits on the Goals page relative to [today]. */
    enum class When { Now, Later, Past }

    fun goalWhen(g: Goal, today: LocalDate): When {
        val (start, end) = goalSpan(g, today)
        return when { today < start -> When.Later; today > end -> When.Past; else -> When.Now }
    }

    fun goalValue(j: Journal, g: Goal, today: LocalDate) = j.counters[goalKey(g, today)] ?: 0L

    /** "m", "y", "y:2027" or "q:2027-Q2" as a period and due. */
    fun parseWhen(w: String): Pair<String, String> = when {
        w == "m" -> "m" to ""
        w == "y" -> "y" to ""
        w.startsWith("y:") -> "y" to w.drop(2)
        else -> "q" to w.drop(2)
    }
    fun whenOf(g: Goal): String = when {
        g.monthly -> "m"
        g.due.isEmpty() -> "y"
        else -> g.period + ":" + g.due
    }

    data class Past(val label: String, val value: Long, val hit: Boolean)

    /**
     * Finished periods of a goal, oldest first: every month since the first one with
     * progress for a monthly goal, every year for a repeating yearly goal, and the one
     * period of a dated goal once it's over. Measured against today's target.
     */
    fun goalHistory(j: Journal, g: Goal, today: LocalDate): List<Past> {
        fun row(label: String, k: String) = (j.counters[k] ?: 0L).let { Past(label, it, it >= g.target) }
        val tail = ":" + g.id
        val seen = j.counters.keys.filter { it.endsWith(tail) }.map { it.removeSuffix(tail) }
        return when {
            g.monthly -> {
                val first = seen.filter { Regex("""\d{4}-\d{2}""").matches(it) }.minOrNull() ?: return emptyList()
                val out = mutableListOf<Past>()
                var m = java.time.YearMonth.parse(first)
                val now = java.time.YearMonth.from(today)
                while (m < now) {
                    out += row(m.format(java.time.format.DateTimeFormatter.ofPattern("MMM yy")), "$m$tail")
                    m = m.plusMonths(1)
                }
                out.takeLast(12)
            }
            g.due.isEmpty() -> {
                val first = seen.filter { Journal.YEAR_KEY.matches(it) }.minOfOrNull { it.toInt() } ?: return emptyList()
                (first until today.year).map { row(it.toString(), "$it$tail") }
            }
            goalWhen(g, today) == When.Past -> listOf(row(if (g.period == "q") quarterLabel(g.due) else g.due, g.due + tail))
            else -> emptyList()
        }
    }

    // ---- streak flames ---------------------------------------------------

    data class Streak(val count: Int, val weekly: Boolean) {
        /** 0 none, 1 flame, 2 flames, 3 glowing badge. Weekly habits count weeks, so their steps are shorter. */
        val tier: Int get() = if (weekly) tierOf(2, 4, 12) else tierOf(3, 7, 30)
        private fun tierOf(a: Int, b: Int, c: Int) = when { count >= c -> 3; count >= b -> 2; count >= a -> 1; else -> 0 }
    }

    fun streak(j: Journal, h: Habit, day: LocalDate) =
        if (h.target < 7) Streak(weeklyStreak(j, h, day), true) else Streak(dailyStreak(j, h.id, day), false)

    // ---- weeks -----------------------------------------------------------

    /** Every active habit met its target in the week containing [day]. */
    fun perfectWeek(j: Journal, day: LocalDate): Boolean {
        val a = active(j)
        return a.isNotEmpty() && a.all { weekCount(j, it.id, day) >= it.target }
    }

    data class Attention(val habit: Habit, val count: Int, val daysLeft: Int)

    /**
     * Weekly habits that are still reachable but getting tight: every remaining day is
     * needed, or there's one spare day and the week is past its midpoint. Targets that
     * can no longer be met are left out, since nagging wouldn't help.
     */
    fun needsAttention(j: Journal, today: LocalDate): List<Attention> = active(j).filter { it.target < 7 }.mapNotNull { h ->
        val count = weekCount(j, h.id, today)
        val remaining = h.target - count
        val daysLeft = 8 - today.dayOfWeek.value - (if (isDone(j, today, h.id)) 1 else 0)
        val slack = daysLeft - remaining
        if (remaining > 0 && (slack == 0 || (slack == 1 && daysLeft <= 4))) Attention(h, count, daysLeft) else null
    }

    /** The active habit that got closest to its target this week, for the review's suggestion. */
    fun bestHabit(j: Journal, weekStart: LocalDate): Habit? = active(j)
        .filter { weekCount(j, it.id, weekStart) > 0 }
        .maxByOrNull { min(1.0, weekCount(j, it.id, weekStart).toDouble() / it.target) }

    /** Snaps whose week starts in [year], oldest first. */
    fun snapsIn(j: Journal, year: Int) = j.snaps.entries.filter { it.key.startsWith("$year-") }.sortedBy { it.key }

    // ---- goal pacing -----------------------------------------------------

    data class Pace(val behind: Boolean, val toGo: Long, val daysLeft: Int)

    /**
     * Compares progress with how much of the month or year has gone. Behind means at least
     * one full step short of an even pace, or unfinished in the last 15% of the period.
     * Null once the goal is met.
     */
    fun pace(j: Journal, g: Goal, today: LocalDate): Pace? {
        val v = goalValue(j, g, today)
        if (v >= g.target || goalWhen(g, today) != When.Now) return null
        val (start, end) = goalSpan(g, today)
        val day = (today.toEpochDay() - start.toEpochDay() + 1).toInt()
        val len = (end.toEpochDay() - start.toEpochDay() + 1).toInt()
        val elapsed = day.toDouble() / len
        return Pace(v + g.step <= g.target * elapsed || elapsed >= 0.85, g.target - v, len - day)
    }

    // ---- weight units ----------------------------------------------------

    private const val LB_PER_KG = 2.2046226218

    fun fromKg(kg: Double, unit: String) = if (unit == "lb") kg * LB_PER_KG else kg
    fun toKg(v: Double, unit: String) = if (unit == "lb") v / LB_PER_KG else v

    /** One decimal at most, without a trailing ".0". */
    fun oneDp(v: Double): String = String.format(java.util.Locale.US, "%.1f", v).removeSuffix(".0")

    /** Stored kg text as shown in [unit]. Kilograms are shown exactly as typed. */
    fun showWeight(kg: String, unit: String): String =
        if (unit == "kg") kg else kg.toDoubleOrNull()?.let { oneDp(fromKg(it, unit)) }.orEmpty()

    /** Typed text in [unit] as the kg string to store. */
    fun storeWeight(text: String, unit: String): String =
        if (unit == "kg") text
        else text.toDoubleOrNull()?.let { String.format(java.util.Locale.US, "%.2f", toKg(it, unit)) }.orEmpty()

    fun newId(prefix: String) = prefix + java.lang.Long.toString(System.currentTimeMillis(), 36)
}

package app.myjournal

import app.myjournal.data.DayEntry
import app.myjournal.data.Goal
import app.myjournal.data.Habit
import app.myjournal.data.Journal
import app.myjournal.data.Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LogicTest {
    private fun j(vararg ticks: Pair<String, String>, habits: List<Habit> = listOf(Habit("a", "health", "A"))): Journal {
        val days = LinkedHashMap<String, DayEntry>()
        ticks.forEach { (d, id) -> days[d] = (days[d] ?: DayEntry()).let { it.copy(habits = it.habits + id) } }
        return Journal(days = days, habits = habits)
    }

    @Test fun weekRunsMondayToSunday() {
        // 2026-12-06 is a Sunday, 2026-12-07 a Monday.
        assertEquals(LocalDate.of(2026, 11, 30), Logic.weekStart(LocalDate.of(2026, 12, 6)))
        assertEquals(LocalDate.of(2026, 12, 7), Logic.weekStart(LocalDate.of(2026, 12, 7)))
        val data = j("2026-12-05" to "a", "2026-12-06" to "a", "2026-12-07" to "a")
        assertEquals(2, Logic.weekCount(data, "a", LocalDate.of(2026, 12, 6)))
        assertEquals(1, Logic.weekCount(data, "a", LocalDate.of(2026, 12, 7)))
    }

    @Test fun dailyStreakAllowsTodayUnticked() {
        val today = LocalDate.of(2026, 12, 7)
        val data = j("2026-12-04" to "a", "2026-12-05" to "a", "2026-12-06" to "a")
        assertEquals(3, Logic.dailyStreak(data, "a", today))
        assertEquals(0, Logic.dailyStreak(data, "a", today.plusDays(2)))
    }

    @Test fun weeklyStreak() {
        val h = Habit("a", "health", "A", weekly = 2)
        val data = j("2026-11-24" to "a", "2026-11-25" to "a", "2026-12-01" to "a", "2026-12-03" to "a", habits = listOf(h))
        // Current week (from Mon 7 Dec) not met, so count back from last week: 2 weeks.
        assertEquals(2, Logic.weeklyStreak(data, h, LocalDate.of(2026, 12, 7)))
    }

    @Test fun trendsCompletionCapsWeeklyHabits() {
        val h = Habit("a", "health", "A", weekly = 1)
        val today = LocalDate.of(2026, 12, 7)
        val days = Logic.rangeDays(today, 7)
        val data = j("2026-12-05" to "a", "2026-12-06" to "a", habits = listOf(h))
        assertEquals(100, Logic.completion(data, listOf(h), days))
    }

    @Test fun goalStep() {
        assertEquals(1000, Goal.stepFor(10000))
        assertEquals(10, Goal.stepFor(100))
        assertEquals(1, Goal.stepFor(99))
    }

    @Test fun goalKeysByMonthAndYear() {
        val d = LocalDate.of(2026, 12, 7)
        assertEquals("2026-12:reel", Logic.goalKey(Goal("reel", "Reels", 2, "m", 1), d))
        assertEquals("2026:bk", Logic.goalKey(Goal("bk", "Books", 6, "y", 1), d))
    }

    @Test fun exportImportRoundTrips() {
        val web = """{"d":{"2026-12-07":{"h":["cal","ex"],"n":"Good <b>day</b>","m":4,"w":"68.5"}},
            "g":{"2026-12:sav":3000,"2026:bk":2},
            "H":[{"id":"cal","c":"health","t":"Tracked calories"},{"id":"h1","c":"fin","t":"Budget","w":3,"p":true}],
            "G":[["sav","Saved",10000,"m",1000],["bk","Books & <i>stuff</i>",6,"y",1]]}"""
        val a = Journal.parse(web)
        val out = a.toJson().toString(2)
        val b = Journal.parse(out)
        assertEquals(a, b)
        assertEquals(out, b.toJson().toString(2))
        assertEquals(3, b.habits[1].weekly)
        assertTrue(b.habits[1].paused)
    }

    @Test fun snapsRoundTripAndStayOutOfWebFormat() {
        val noSnaps = Journal.parse("""{"d":{},"g":{}}""")
        assertTrue(!noSnaps.toJson().has("s"))
        val withSnap = Journal.parse("""{"d":{},"s":{"2026-12-07":{"f":"2026-12-07-abc.jpg","c":"Trail day"}}}""")
        assertEquals("Trail day", withSnap.snaps["2026-12-07"]?.caption)
        assertEquals(withSnap, Journal.parse(withSnap.toJson().toString()))
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsSnapPathTricks() {
        Journal.parse("""{"d":{},"s":{"2026-12-07":{"f":"../gj.json"}}}""")
    }

    @Test fun missingHabitsAndGoalsGetDefaults() {
        val a = Journal.parse("""{"d":{},"g":{}}""")
        assertEquals(11, a.habits.size)
        assertEquals(13, a.goals.size)
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsNonJournal() {
        Journal.parse("""{"hello":1}""")
    }
}

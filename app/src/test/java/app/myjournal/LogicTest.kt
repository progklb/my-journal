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

    @Test fun streakTiers() {
        assertEquals(listOf(0, 1, 2, 3), listOf(2, 3, 7, 30).map { Logic.Streak(it, false).tier })
        assertEquals(listOf(0, 1, 2, 3), listOf(1, 2, 4, 12).map { Logic.Streak(it, true).tier })
    }

    @Test fun perfectWeekNeedsEveryTarget() {
        val hs = listOf(Habit("a", "health", "A", weekly = 1), Habit("b", "fin", "B", weekly = 2), Habit("c", "fin", "C", paused = true))
        val sunday = LocalDate.of(2026, 12, 13)
        assertTrue(Logic.perfectWeek(j("2026-12-07" to "a", "2026-12-08" to "b", "2026-12-13" to "b", habits = hs), sunday))
        assertTrue(!Logic.perfectWeek(j("2026-12-07" to "a", "2026-12-06" to "b", "2026-12-13" to "b", habits = hs), sunday))
        assertTrue(!Logic.perfectWeek(j(habits = emptyList()), sunday))
    }

    @Test fun needsAttentionOnlyWhenTightAndReachable() {
        val hs = listOf(Habit("a", "fin", "A", weekly = 4))
        val thursday = LocalDate.of(2026, 12, 10)
        // 1 of 4 with Thu-Sun left: three needed in four days.
        assertEquals(listOf(Logic.Attention(hs[0], 1, 4)), Logic.needsAttention(j("2026-12-07" to "a", habits = hs), thursday))
        // Today already ticked leaves three days.
        assertEquals(3, Logic.needsAttention(j("2026-12-10" to "a", habits = hs), thursday).single().daysLeft)
        // Comfortable, met, or out of reach: no hint.
        assertTrue(Logic.needsAttention(j("2026-12-07" to "a", "2026-12-08" to "a", habits = hs), thursday).isEmpty())
        assertTrue(Logic.needsAttention(j(habits = hs), LocalDate.of(2026, 12, 11)).isEmpty())
        assertTrue(Logic.needsAttention(j(habits = hs), LocalDate.of(2026, 12, 7)).isEmpty())
    }

    @Test fun goalPace() {
        val g = Goal("s", "Saved", 10000, "m", 1000)
        fun at(v: Long, day: Int) = Logic.pace(Journal(counters = mapOf("2026-12:s" to v)), g, LocalDate.of(2026, 12, day))
        assertEquals(Logic.Pace(false, 7000, 21), at(3000, 10))
        assertEquals(Logic.Pace(true, 8000, 21), at(2000, 10))
        assertTrue(at(9000, 30)!!.behind)
        assertEquals(null, at(10000, 10))
    }

    @Test fun weightUnits() {
        assertEquals("150", Logic.showWeight(Logic.storeWeight("150", "lb"), "lb"))
        assertEquals("68.50", Logic.storeWeight("68.50", "kg"))
        assertEquals("", Logic.storeWeight(".", "lb"))
        assertEquals("132.3", Logic.oneDp(Logic.fromKg(60.0, "lb")))
    }

    @Test fun reviewsAndWeightSettingsRoundTrip() {
        val plain = Journal.parse("""{"d":{}}""").toJson()
        assertTrue(!plain.has("r") && !plain.has("x"))
        val a = Journal.parse("""{"d":{},"r":{"2026-12-07":{"b":"rd","f":"Sleep","x":true}},"x":{"wg":62.5,"wu":"lb"}}""")
        assertEquals("Sleep", a.reviews["2026-12-07"]?.focus)
        assertEquals(62.5, a.weightGoal, 0.0)
        assertEquals(a, Journal.parse(a.toJson().toString()))
    }

    @Test fun datedAndQuarterlyGoals() {
        val d = LocalDate.of(2026, 12, 14)
        val q = Goal("q", "Q", 3, "q", 1, "2027-Q2")
        val y = Goal("y", "Y", 6, "y", 1, "2027")
        assertEquals("2027-Q2:q", Logic.goalKey(q, d))
        assertEquals("2027:y", Logic.goalKey(y, d))
        assertEquals(LocalDate.of(2027, 4, 1) to LocalDate.of(2027, 6, 30), Logic.goalSpan(q, d))
        assertEquals(Logic.When.Later, Logic.goalWhen(q, d))
        assertEquals(Logic.When.Now, Logic.goalWhen(q, LocalDate.of(2027, 6, 30)))
        assertEquals(Logic.When.Past, Logic.goalWhen(Goal("o", "O", 1, "y", 1, "2025"), d))
        assertEquals(null, Logic.pace(Journal(), q, d))
        // Day 45 of 91 with nothing done is behind; the old every-year goals keep their keys.
        assertTrue(Logic.pace(Journal(), q, LocalDate.of(2027, 5, 15))!!.behind)
        assertEquals("2026:bk", Logic.goalKey(Goal("bk", "Books", 6, "y", 1), d))
        assertEquals("2026-Q4", Logic.quarterKey(d))
        val j = Journal(goals = listOf(q, y, Goal("bk", "Books", 6, "y", 1)))
        val back = Journal.parse(j.toJson().toString())
        assertEquals(j.goals, back.goals)
        assertEquals(5, j.toJson().getJSONArray("G").getJSONArray(2).length())
    }

    @Test fun planItemsRoundTripAndStayOptional() {
        assertTrue(!Journal.parse("""{"d":{}}""").toJson().has("p"))
        val j = Journal(todos = listOf(app.myjournal.data.PlanItem("t1", "Book MOT", done = true)),
            plans = listOf(app.myjournal.data.PlanItem("p1", "Ride", "2026-12-15")))
        assertEquals(j, Journal.parse(j.toJson().toString()))
    }

    @Test fun promptAnswersRoundTripAndDropBlanks() {
        val j = Journal(brainDumps = mapOf("2026-12-14" to mapOf("mind" to "Lots")), monthReviews = mapOf("2026-12" to mapOf("high" to "Enduro")))
        assertEquals(j, Journal.parse(j.toJson().toString()))
        val blank = Journal(brainDumps = mapOf("2026-12-14" to mapOf("mind" to " ")))
        assertTrue(!blank.toJson().has("b"))
    }

    @Test fun extraPositiveMoodsKeepAndAverageOnTheFiveScale() {
        val j = Journal.parse("""{"d":{"2026-12-13":{"h":[],"m":8},"2026-12-14":{"h":[],"m":6}}}""")
        assertEquals(8, j.days["2026-12-13"]?.mood)
        // Proud counts as 5 and Calm as 4, so the average rounds to Great (5)... 4.5 rounds up.
        assertEquals(5, Logic.averageMood(j, listOf(LocalDate.of(2026, 12, 13), LocalDate.of(2026, 12, 14))))
    }

    @Test fun planItemGoalAndCarryOverRoundTrip() {
        val j = Journal(plans = listOf(app.myjournal.data.PlanItem("p1", "Ride", "2026-12-15", goal = "xc", from = "2026-12-12")))
        assertEquals(j, Journal.parse(j.toJson().toString()))
        assertEquals(4, Journal(todos = listOf(app.myjournal.data.PlanItem("t", "x"))).toJson().getJSONObject("p").getJSONArray("t").getJSONArray(0).length())
    }

    @Test fun goalExtrasFocusAndHistory() {
        val g = app.myjournal.data.Goal("bk", "Books", 2, "m", 1)
        val j = Journal(
            goals = listOf(g),
            counters = mapOf("2026-10:bk" to 3L, "2026-12:bk" to 1L),
            goalExtras = mapOf("bk" to app.myjournal.data.GoalExtra("Read more", listOf(app.myjournal.data.PlanItem("s1", "Pick a book", done = true)))),
            focus = mapOf("2026-12-14" to listOf("bk")),
        )
        assertEquals(j, Journal.parse(j.toJson().toString()))
        val h = Logic.goalHistory(j, g, LocalDate.of(2026, 12, 14))
        assertEquals(listOf(true, false), h.map { it.hit })
        assertEquals(listOf(3L, 0L), h.map { it.value })
    }
}

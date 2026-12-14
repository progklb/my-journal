package app.myjournal.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The whole journal, in the same shape as the web version's `gj` object so an
 * export from either one can be imported into the other:
 *
 * ```
 * { d: { "YYYY-MM-DD": { h: [habitId], n: "note", m: 0-5, w: "68.5" } },
 *   g: { "YYYY-MM:goalId": n, "YYYY:goalId": n },
 *   H: [ { id, c, t, w?, p? } ],
 *   G: [ [ id, label, target, "m"|"y", step ] ] }
 * ```
 */
data class Journal(
    val days: Map<String, DayEntry> = emptyMap(),
    val counters: Map<String, Long> = emptyMap(),
    val habits: List<Habit> = Defaults.habits,
    val goals: List<Goal> = Defaults.goals,
    /** Snap of the week, keyed by the Monday that starts the week. App-only: the web version ignores it. */
    val snaps: Map<String, Snap> = emptyMap(),
    /** Sunday reviews, keyed by the Monday that starts the week. App-only, like [snaps]. */
    val reviews: Map<String, Review> = emptyMap(),
    /** Always in kilograms, whatever unit is shown. */
    val weightGoal: Double = Defaults.WEIGHT_GOAL,
    /** Display unit, "kg" or "lb". Weights themselves are stored in kilograms. */
    val weightUnit: String = "kg",
    /** The Plan tab: a to-do list, and plans for particular days. App-only. */
    val todos: List<PlanItem> = emptyList(),
    val plans: List<PlanItem> = emptyList(),
    /** Sunday brain dumps keyed by the week's Monday, then prompt id → answer. App-only. */
    val brainDumps: Map<String, Map<String, String>> = emptyMap(),
    /** Month reviews keyed "YYYY-MM", then prompt id → answer. App-only. */
    val monthReviews: Map<String, Map<String, String>> = emptyMap(),
    /** A goal's "why" and steps, keyed by goal id. App-only, so the web's goal list stays as it was. */
    val goalExtras: Map<String, GoalExtra> = emptyMap(),
    /** Up to three pinned goal ids per week, keyed by the week's Monday. App-only. */
    val focus: Map<String, List<String>> = emptyMap(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("d", JSONObject().also { o -> days.forEach { (k, v) -> o.put(k, v.toJson()) } })
        put("g", JSONObject().also { o -> counters.forEach { (k, v) -> o.put(k, v) } })
        put("H", JSONArray().also { a -> habits.forEach { a.put(it.toJson()) } })
        put("G", JSONArray().also { a -> goals.forEach { a.put(it.toJson()) } })
        // Only written when there are snaps, so data without photos stays byte-identical to the web format.
        if (snaps.isNotEmpty()) put("s", JSONObject().also { o -> snaps.forEach { (k, v) -> o.put(k, v.toJson()) } })
        if (todos.isNotEmpty() || plans.isNotEmpty()) put("p", JSONObject()
            .put("t", JSONArray().also { a -> todos.forEach { a.put(it.toJson()) } })
            .put("p", JSONArray().also { a -> plans.forEach { a.put(it.toJson()) } }))
        fun answers(m: Map<String, Map<String, String>>) = JSONObject().also { o ->
            m.forEach { (k, a) -> if (a.values.any { it.isNotBlank() }) o.put(k, JSONObject(a.filterValues { it.isNotBlank() })) }
        }
        answers(brainDumps).takeIf { it.length() > 0 }?.let { put("b", it) }
        answers(monthReviews).takeIf { it.length() > 0 }?.let { put("mr", it) }
        goalExtras.filterValues { !it.isEmpty() }.takeIf { it.isNotEmpty() }?.let { m ->
            put("ge", JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, v.toJson()) } })
        }
        focus.filterValues { it.isNotEmpty() }.takeIf { it.isNotEmpty() }?.let { m ->
            put("wf", JSONObject().also { o -> m.forEach { (k, v) -> o.put(k, JSONArray(v)) } })
        }
        if (reviews.isNotEmpty()) put("r", JSONObject().also { o -> reviews.forEach { (k, v) -> o.put(k, v.toJson()) } })
        if (weightGoal != Defaults.WEIGHT_GOAL || weightUnit != "kg") {
            put("x", JSONObject().put("wg", weightGoal).put("wu", weightUnit))
        }
    }

    companion object {
        /**
         * Parses a `gj` object. Missing `H` or `G` are filled from the defaults,
         * like the web version does on load. Throws [IllegalArgumentException]
         * with a readable message when the shape is wrong, so import can say why.
         */
        fun fromJson(o: JSONObject): Journal {
            val d = LinkedHashMap<String, DayEntry>()
            o.optJSONObject("d")?.let { dj ->
                for (k in dj.keys()) {
                    require(DATE.matches(k)) { "Day key \"$k\" is not a YYYY-MM-DD date" }
                    val e = dj.optJSONObject(k) ?: throw IllegalArgumentException("Day $k is not an object")
                    d[k] = DayEntry.fromJson(e)
                }
            } ?: require(!o.has("d") || o.isNull("d")) { "\"d\" must be an object" }

            val g = LinkedHashMap<String, Long>()
            o.optJSONObject("g")?.let { gj ->
                for (k in gj.keys()) {
                    val v = gj.opt(k)
                    require(v is Number) { "Goal counter \"$k\" is not a number" }
                    g[k] = v.toLong()
                }
            }

            val habits = if (o.has("H") && !o.isNull("H")) {
                val a = o.optJSONArray("H") ?: throw IllegalArgumentException("\"H\" must be a list of habits")
                (0 until a.length()).map { i ->
                    Habit.fromJson(a.optJSONObject(i) ?: throw IllegalArgumentException("Habit #${i + 1} is not an object"))
                }
            } else Defaults.habits

            val goals = if (o.has("G") && !o.isNull("G")) {
                val a = o.optJSONArray("G") ?: throw IllegalArgumentException("\"G\" must be a list of goals")
                (0 until a.length()).map { i ->
                    Goal.fromJson(a.optJSONArray(i) ?: throw IllegalArgumentException("Goal #${i + 1} is not a list"))
                }
            } else Defaults.goals

            val snaps = LinkedHashMap<String, Snap>()
            o.optJSONObject("s")?.let { sj ->
                for (k in sj.keys()) {
                    require(DATE.matches(k)) { "Snap key \"$k\" is not a YYYY-MM-DD date" }
                    val e = sj.optJSONObject(k) ?: throw IllegalArgumentException("Snap $k is not an object")
                    snaps[k] = Snap.fromJson(e)
                }
            }

            val reviews = LinkedHashMap<String, Review>()
            o.optJSONObject("r")?.let { rj ->
                for (k in rj.keys()) {
                    require(DATE.matches(k)) { "Review key \"$k\" is not a YYYY-MM-DD date" }
                    reviews[k] = Review.fromJson(rj.optJSONObject(k) ?: throw IllegalArgumentException("Review $k is not an object"))
                }
            }
            val x = o.optJSONObject("x")
            val goal = x?.optDouble("wg", Defaults.WEIGHT_GOAL)?.takeIf { it > 0 && it < 1000 } ?: Defaults.WEIGHT_GOAL
            val unit = if (x?.optString("wu") == "lb") "lb" else "kg"

            val pj = o.optJSONObject("p")
            fun items(k: String) = pj?.optJSONArray(k)?.let { a -> (0 until a.length()).map { PlanItem.fromJson(a.getJSONArray(it)) } }.orEmpty()

            fun answers(k: String): Map<String, Map<String, String>> = o.optJSONObject(k)?.let { m ->
                m.keys().asSequence().associateWith { p ->
                    val a = m.optJSONObject(p) ?: throw IllegalArgumentException("\"$k\" entry $p is not an object")
                    a.keys().asSequence().associateWith { a.optString(it) }
                }
            }.orEmpty()

            val extras = o.optJSONObject("ge")?.let { m ->
                m.keys().asSequence().associateWith { GoalExtra.fromJson(m.getJSONObject(it)) }
            }.orEmpty()
            val focus = o.optJSONObject("wf")?.let { m ->
                m.keys().asSequence().associateWith { k -> m.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) } } }
            }.orEmpty()
            return Journal(d, g, habits, goals, snaps, reviews, goal, unit, items("t"), items("p"), answers("b"), answers("mr"), extras, focus)
        }

        fun parse(text: String): Journal {
            val o = try {
                JSONObject(text)
            } catch (e: Exception) {
                throw IllegalArgumentException("That file isn't journal data (not a JSON object).")
            }
            require(o.has("d") || o.has("H") || o.has("G") || o.has("g")) {
                "That JSON doesn't look like journal data (no d, g, H or G)."
            }
            return fromJson(o)
        }

        internal val YEAR_KEY = Regex("""\d{4}""")
        internal val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    }
}

data class DayEntry(
    val habits: List<String> = emptyList(),
    val note: String = "",
    val mood: Int = 0,
    val weight: String = "",
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("h", JSONArray(habits))
        put("n", note)
        put("m", mood)
        put("w", weight)
    }

    companion object {
        fun fromJson(o: JSONObject): DayEntry {
            val h = o.optJSONArray("h")
            val ids = if (h == null) emptyList() else (0 until h.length()).map { h.get(it).toString() }
            // Weight may arrive as a number from hand-edited files; the web app stores a string.
            val w = when (val raw = o.opt("w")) {
                null, JSONObject.NULL -> ""
                is String -> raw
                else -> raw.toString()
            }
            return DayEntry(ids, o.optString("n", ""), o.optInt("m", 0).let { if (it in 0..Defaults.moodNames.size) it else 0 }, w)
        }
    }
}

data class Habit(
    val id: String,
    val category: String,
    val title: String,
    /** Weekly target, 1..7. Null means daily (7), as in the web data. */
    val weekly: Int? = null,
    val paused: Boolean = false,
) {
    val target: Int get() = weekly ?: 7

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("c", category)
        put("t", title)
        weekly?.let { put("w", it) }
        if (paused) put("p", true)
    }

    companion object {
        fun fromJson(o: JSONObject): Habit {
            val id = o.optString("id").ifEmpty { throw IllegalArgumentException("A habit has no id") }
            val w = if (o.has("w") && !o.isNull("w")) o.optInt("w", 7).coerceIn(1, 7) else null
            return Habit(id, o.optString("c", "personal"), o.optString("t", ""), w, o.optBoolean("p", false))
        }
    }
}

data class Goal(
    val id: String,
    val label: String,
    val target: Long,
    /** "m" monthly, "q" quarterly or "y" yearly. */
    val period: String,
    val step: Long,
    /**
     * When it's due: "2027" for a yearly goal, "2027-Q2" for a quarterly one. Empty for
     * monthly goals and for yearly goals that repeat every year (the only kind before v0.4).
     */
    val due: String = "",
) {
    val monthly: Boolean get() = period == "m"

    fun toJson(): JSONArray = JSONArray().apply {
        put(id); put(label); put(target); put(period); put(step)
        // Only goals with a set year or quarter carry a sixth item, so older data is written unchanged.
        if (due.isNotEmpty()) put(due)
    }

    companion object {
        val YEAR = Regex("""\d{4}""")
        val QUARTER = Regex("""\d{4}-Q[1-4]""")

        fun stepFor(target: Long): Long = if (target >= 100) Math.round(target / 10.0) else 1

        fun fromJson(a: JSONArray): Goal {
            require(a.length() >= 4) { "A goal needs id, label, target and period" }
            val target = (a.opt(2) as? Number)?.toLong()?.coerceAtLeast(1)
                ?: throw IllegalArgumentException("Goal \"${a.optString(1)}\" has no numeric target")
            val period = a.optString(3)
            require(period == "m" || period == "q" || period == "y") { "Goal \"${a.optString(1)}\" period must be m, q or y" }
            val step = (a.opt(4) as? Number)?.toLong()?.takeIf { it > 0 } ?: stepFor(target)
            val due = a.optString(5, "")
            when (period) {
                "q" -> require(QUARTER.matches(due)) { "Goal \"${a.optString(1)}\" needs a quarter like 2027-Q2" }
                "y" -> require(due.isEmpty() || YEAR.matches(due)) { "Goal \"${a.optString(1)}\" has an invalid year \"$due\"" }
            }
            return Goal(a.optString(0), a.optString(1), target, period, step, if (period == "m") "" else due)
        }
    }
}

/** A weekly photo. [file] is a name inside the app's snaps folder, never a path. */
data class Snap(val file: String, val caption: String = "") {
    fun toJson(): JSONObject = JSONObject().apply {
        put("f", file)
        if (caption.isNotEmpty()) put("c", caption)
    }

    companion object {
        val FILE = Regex("""[A-Za-z0-9._-]+\.jpg""")

        fun fromJson(o: JSONObject): Snap {
            val f = o.optString("f")
            require(FILE.matches(f)) { "Snap file name \"$f\" isn't valid" }
            return Snap(f, o.optString("c", ""))
        }
    }
}

/** A to-do (no date) or a plan for a day ([date] as YYYY-MM-DD). */
data class GoalExtra(val why: String = "", val steps: List<PlanItem> = emptyList()) {
    fun isEmpty() = why.isBlank() && steps.isEmpty()
    fun toJson(): JSONObject = JSONObject().put("w", why).put("s", JSONArray().also { a -> steps.forEach { a.put(it.toJson()) } })

    companion object {
        fun fromJson(o: JSONObject) = GoalExtra(
            o.optString("w", ""),
            o.optJSONArray("s")?.let { a -> (0 until a.length()).map { PlanItem.fromJson(a.getJSONArray(it)) } }.orEmpty(),
        )
    }
}

data class PlanItem(
    val id: String,
    val text: String,
    val date: String = "",
    val done: Boolean = false,
    /** Goal id: ticking the item adds one step to that goal. */
    val goal: String = "",
    /** The day it was first planned for, when unfinished plans were carried forward. */
    val from: String = "",
) {
    fun toJson(): JSONArray = JSONArray().put(id).put(text).put(date).put(done).also {
        if (goal.isNotEmpty() || from.isNotEmpty()) it.put(goal).put(from)
    }

    companion object {
        fun fromJson(a: JSONArray): PlanItem {
            val date = a.optString(2, "")
            require(date.isEmpty() || Journal.DATE.matches(date)) { "Plan date \"$date\" is not a YYYY-MM-DD date" }
            return PlanItem(a.optString(0), a.optString(1), date, a.optBoolean(3, false), a.optString(4, ""), a.optString(5, ""))
        }
    }
}

/** A Sunday look back: the best habit (an id), next week's focus, and whether it's finished or skipped. */
data class Review(val best: String = "", val focus: String = "", val closed: Boolean = false) {
    fun toJson(): JSONObject = JSONObject().put("b", best).put("f", focus).put("x", closed)

    companion object {
        fun fromJson(o: JSONObject) = Review(o.optString("b", ""), o.optString("f", ""), o.optBoolean("x", false))
    }
}

data class Category(val key: String, val label: String, val color: Long)

object Defaults {
    val categories = listOf(
        Category("health", "Health", 0xFF9FCDEA),
        Category("career", "Career", 0xFFF0B6BD),
        Category("fin", "Finance", 0xFFBFE0A8),
        Category("social", "Social", 0xFFCFC3F2),
        Category("personal", "Personal", 0xFFE6CFA8),
        Category("env", "Environment", 0xFFE3B3EE),
        Category("hobby", "Hobbies", 0xFFF6DC7C),
    )

    fun category(key: String): Category = categories.firstOrNull { it.key == key } ?: categories[4]

    val habits = listOf(
        Habit("cal", "health", "Tracked calories"),
        Habit("ex", "health", "Exercise (run / ride / workout)"),
        Habit("cnt", "career", "Content, CPD or seminar work"),
        Habit("trk", "fin", "Tracked spending"),
        Habit("ns", "fin", "No-spend day"),
        Habit("soc", "social", "Connected with family or friends"),
        Habit("rd", "personal", "Read"),
        Habit("sk", "personal", "Skin routine"),
        Habit("tidy", "env", "Cleaning schedule / tidy"),
        Habit("pl", "env", "Plants & gardening"),
        Habit("hob", "hobby", "Hobby time (MTB, moto, art)"),
    )

    val goals = listOf(
        Goal("reel", "Reels", 2, "m", 1),
        Goal("web", "Webinars", 2, "m", 1),
        Goal("pod", "Podcast episodes", 4, "m", 1),
        Goal("own", "Owner questions post", 1, "m", 1),
        Goal("pole", "Pole work post", 1, "m", 1),
        Goal("sav", "Saved (target 10K)", 10000, "m", 1000),
        Goal("bk", "Books read", 6, "y", 1),
        Goal("xc", "XC races", 6, "y", 1),
        Goal("end", "Enduros", 3, "y", 1),
        Goal("car", "Car prints made", 5, "y", 1),
        Goal("trail", "3 day trail ride", 1, "y", 1),
        Goal("sem", "Polework seminar", 1, "y", 1),
        Goal("meet", "Yearly meetups", 1, "y", 1),
    )

    val moods = listOf("😞", "😕", "😐", "🙂", "😄")
    /** Mood is picked as a colour; each logged day adds a leaf of that colour to the mood tree. */
    /**
     * Index + 1 is the stored mood value. 1-5 are the web version's scale; 6-9 are
     * extra positive moods added in the app, so stored values never change meaning.
     */
    val moodNames = listOf("Rough", "Low", "Okay", "Good", "Great", "Calm", "Grateful", "Proud", "Excited")
    val moodColors = listOf(
        0xFF6B7A99, 0xFF9B7FE0, 0xFFF2B33D, 0xFF5CC46A, 0xFFFF5FA2,
        0xFF2EC4B6, 0xFFC9E265, 0xFFFF9F1C, 0xFF3FA9FF,
    )
    /** Where each mood sits on the 1-5 scale, for averages. */
    val moodScore = listOf(1, 2, 3, 4, 5, 4, 4, 5, 5)
    /** Picker order: the harder days, then the good ones. */
    val moodOrder = listOf(1, 2, 3, 6, 4, 7, 8, 5, 9)
    const val WEIGHT_GOAL = 60.0
}

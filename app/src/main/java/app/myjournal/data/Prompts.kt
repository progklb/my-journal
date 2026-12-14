package app.myjournal.data

/**
 * The questions for the Sunday brain dump and the month review. Answers are saved
 * against each prompt's id, so the wording can change without losing anything
 * already written. Give a new prompt a new id.
 */
data class Prompt(val id: String, val text: String, val hint: String = "")

object Prompts {
    // Placeholder prompts: Kev is supplying the real ones.
    val brainDump = listOf(
        Prompt("mind", "What's on your mind right now?", "Get it all out, no order needed"),
        Prompt("open", "What's still unfinished?", "Loose ends, half-done jobs"),
        Prompt("worry", "What's worrying you, big or small?"),
        Prompt("ideas", "Ideas you don't want to lose"),
        Prompt("next", "What matters most next week?"),
    )

    val monthReview = listOf(
        Prompt("high", "What were the highlights of the month?"),
        Prompt("miss", "What didn't go to plan?"),
        Prompt("learn", "What did you learn?"),
        Prompt("goals", "How did your goals go?"),
        Prompt("change", "One thing to do differently next month"),
    )
}

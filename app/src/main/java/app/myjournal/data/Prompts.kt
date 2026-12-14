package app.myjournal.data

/**
 * The questions for the Sunday brain dump and the month review. Answers are saved
 * against each prompt's id, so the wording can change without losing anything
 * already written. Give a new prompt a new id.
 */
data class Prompt(val id: String, val text: String, val hint: String = "")

object Prompts {
    val brainDump = listOf(
        Prompt("mind", "What's on my mind right now?", "Get it all out, no order needed"),
        Prompt("overthink", "Things I'm overthinking"),
        Prompt("avoid", "Things I'm avoiding"),
        Prompt("ideas", "Ideas"),
    )

    val monthReview = listOf(
        Prompt("done", "What did I accomplish?"),
        Prompt("differently", "What would I do differently?"),
        Prompt("event", "Most significant event"),
        Prompt("improve", "What do I want to improve on?"),
        Prompt("challenge", "What was my biggest challenge?"),
        Prompt("focus", "What will I focus on next month?"),
    )
}

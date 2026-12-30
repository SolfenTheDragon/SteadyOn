package dev.steadyon.domain

private val onlyWhatNotToDo = Regex(
    """^(i will |i'll |i )?((not|never|don't|dont|do not|won't|wont|no)\b|(stop|quit) \w+ing\b)""",
)

/** Something after a pause or a "but" is most likely what they will do instead. */
private val somethingElse = Regex("""([,;:.]|\bbut\b)\s*\w""")

/**
 * Whether a plan says only what not to do, such as "not smoke". Plans worded like that made strong habits stronger in
 * experiments, while naming a replacement helped (docs/GENERALIZING_RESEARCH.md).
 *
 * English only, and only a guess, so the app may suggest something but must never refuse to save.
 */
fun saysOnlyWhatNotToDo(response: String): Boolean {
    val text = response.trim().lowercase().replace('\u2019', '\'')
    return onlyWhatNotToDo.containsMatchIn(text) && !somethingElse.containsMatchIn(text)
}

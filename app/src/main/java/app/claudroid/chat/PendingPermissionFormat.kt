package app.claudroid.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Display formatting for the inline remote-permission cards.
 *
 * The payloads come from a remote daemon and are treated as untrusted input: a
 * malformed ask still renders a skip-only card instead of failing the chat. These
 * functions are pure so the wire rules stay unit-testable without Compose.
 *
 * The rules mirror `flutter/lib/models/remote.dart` one-for-one. The one deliberate
 * difference is multi-select answer order: Dart's `Set` preserves tap order, while
 * [askAnswerText] keeps the option order so the same selection always produces the
 * same answer string.
 */
object PendingPermissionFormat {

    /** The Claude Code tool that carries questions for the user, not a tool approval. */
    const val ASK_USER_QUESTION = "AskUserQuestion"

    /** Longest summary shown before the ellipsis; commands and paths need room. */
    const val SUMMARY_LIMIT = 280

    private val summaryKeys = listOf(
        "command",
        "file_path",
        "path",
        "pattern",
        "url",
        "query",
        "description",
    )

    // Dart's `\s` also matches the CJK ideographic space, which Java's default
    // character class does not. The explicit ranges keep the two summaries identical.
    private val whitespace = Regex("[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000]+")

    /** A custom host title when present, otherwise a readable tool fallback. */
    fun heading(permission: PendingPermission): String {
        val custom = permission.title?.trim().orEmpty()
        return custom.ifEmpty { "主机请求运行 ${permission.toolName}" }
    }

    /**
     * A short, human-readable digest of the tool input. Commands and paths are what
     * the user must actually judge; everything else is compacted raw JSON.
     */
    fun summary(inputJson: String): String {
        val raw = inputJson.trim()
        if (raw.isEmpty()) return ""
        val decoded = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
            ?: return clip(raw)
        for (key in summaryKeys) {
            val value = decoded.stringOrNull(key)?.trim().orEmpty()
            if (value.isNotEmpty()) return clip(value)
        }
        // Dart picks the first present key and only then checks its type; a numeric
        // `content` therefore falls through to the raw JSON instead of `new_string`.
        val content = decoded["content"] ?: decoded["new_string"]
        val text = (content as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        return if (text.isNotEmpty()) clip(text) else clip(raw)
    }

    /** Milliseconds until the host deadline; a non-positive deadline means no timer. */
    fun remainingMs(expiresAt: Long, now: Long): Long =
        if (expiresAt <= 0L) 0L else expiresAt - now

    internal fun clip(value: String): String {
        val collapsed = value.replace(whitespace, " ").trim()
        return if (collapsed.length <= SUMMARY_LIMIT) {
            collapsed
        } else {
            collapsed.take(SUMMARY_LIMIT) + "…"
        }
    }
}

/** One selectable option of an [AskQuestion]. */
data class AskQuestionOption(
    val label: String,
    val description: String = "",
    val preview: String = "",
)

/** One question in the input of an `AskUserQuestion` tool call. */
data class AskQuestion(
    val question: String,
    val header: String = "",
    val multiSelect: Boolean = false,
    val options: List<AskQuestionOption> = emptyList(),
)

/**
 * Parsed `input` of an `AskUserQuestion` tool call.
 *
 * Answers go back keyed by the exact question text, so parsing has to preserve the
 * question string verbatim while dropping structurally unusable entries. At most four
 * questions with at most four options each are kept, matching the Flutter client.
 */
data class AskUserQuestionInput(val questions: List<AskQuestion>) {

    companion object {

        fun tryParse(inputJson: String): AskUserQuestionInput? {
            val raw = inputJson.trim()
            if (raw.isEmpty()) return null
            val decoded = runCatching { Json.parseToJsonElement(raw) }.getOrNull() as? JsonObject
                ?: return null
            val rawQuestions = decoded["questions"] as? JsonArray ?: return null
            val questions = rawQuestions.take(4).mapNotNull { item ->
                val obj = item as? JsonObject ?: return@mapNotNull null
                val question = obj.stringOrNull("question")?.trim().orEmpty()
                if (question.isEmpty()) return@mapNotNull null
                val options = (obj["options"] as? JsonArray)
                    ?.take(4)
                    ?.mapNotNull { entry ->
                        val option = entry as? JsonObject ?: return@mapNotNull null
                        val label = option.stringOrNull("label")?.trim().orEmpty()
                        if (label.isEmpty()) return@mapNotNull null
                        AskQuestionOption(
                            label = label,
                            description = option.stringOrNull("description")?.trim().orEmpty(),
                            preview = option.stringOrNull("preview")?.trim().orEmpty(),
                        )
                    }
                    .orEmpty()
                // A question with no usable option can never be answered, so the whole
                // question is dropped rather than rendered as an empty block.
                if (options.isEmpty()) return@mapNotNull null
                AskQuestion(
                    question = question,
                    header = obj.stringOrNull("header")?.trim().orEmpty(),
                    // A JSON string "true" is not a boolean; the CLI always sends a real
                    // boolean here, so anything else stays single-select.
                    multiSelect = obj.booleanOrNull("multiSelect") == true,
                    options = options,
                )
            }
            return questions.takeIf { it.isNotEmpty() }?.let(::AskUserQuestionInput)
        }
    }
}

/** The local answer state for one question while the card is on screen. */
data class AskAnswer(
    val selected: Set<String> = emptySet(),
    val otherSelected: Boolean = false,
    val otherText: String = "",
)

/**
 * The answer string for one question, or an empty string while it is unanswered.
 *
 * Multi-select answers are comma-separated labels in option order. The "其他" text
 * participates only when it is selected and non-blank; a single-select question never
 * keeps more than one option even if the caller passes a larger set.
 */
fun askAnswerText(question: AskQuestion, answer: AskAnswer): String {
    val labels = if (question.multiSelect) {
        question.options.filter { it.label in answer.selected }.map { it.label }
    } else {
        question.options.firstOrNull { it.label in answer.selected }?.let { listOf(it.label) }
            ?: emptyList()
    }
    val parts = labels.toMutableList()
    if (answer.otherSelected) {
        val other = answer.otherText.trim()
        if (other.isNotEmpty()) parts += other
    }
    return parts.joinToString(", ")
}

/**
 * The complete `updatedInput.answers` map, or null when any question is unanswered.
 * The UI uses the same function for its submit-enabled state and for submission, so
 * the two can never disagree.
 */
fun buildAskAnswers(
    questions: List<AskQuestion>,
    answers: List<AskAnswer>,
): Map<String, String>? {
    if (questions.isEmpty() || questions.size != answers.size) return null
    val result = LinkedHashMap<String, String>(questions.size)
    for (index in questions.indices) {
        val text = askAnswerText(questions[index], answers[index])
        if (text.isEmpty()) return null
        result[questions[index].question] = text
    }
    return result
}

/** String values only; numbers, booleans and JSON null must not leak into labels. */
private fun JsonObject.stringOrNull(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

/** A real JSON boolean only; a string "true" must stay false like Dart's `== true`. */
private fun JsonObject.booleanOrNull(key: String): Boolean? {
    val primitive = this[key] as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.booleanOrNull
}

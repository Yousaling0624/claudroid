package app.claudroid.data

import kotlinx.serialization.json.Json

/**
 * Lossy ageing for idle local sessions.
 *
 * Thinking blocks are display-only: `--resume` reads the CLI's own transcript,
 * never this JSON, so dropping them cannot break a conversation. Text, tool
 * calls and errors are kept so an old session still reads like it happened.
 */
object SessionCompaction {
    /**
     * Returns [text] with every [Block.Thinking] removed, or null when there is
     * nothing to strip or the JSON cannot be parsed (caller keeps the original).
     */
    fun stripThinking(json: Json, text: String): String? {
        val session = runCatching {
            json.decodeFromString(ChatSession.serializer(), text)
        }.getOrNull() ?: return null
        var removed = 0
        val messages = session.messages.map { message ->
            val kept = message.blocks.filterNot { it is Block.Thinking }
            removed += message.blocks.size - kept.size
            message.copy(blocks = kept)
        }
        if (removed == 0) return null
        return json.encodeToString(ChatSession.serializer(), session.copy(messages = messages))
    }
}

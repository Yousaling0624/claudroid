package app.claudroid.chat

import app.claudroid.core.WebSources
import app.claudroid.data.Block
import app.claudroid.data.ChatMessage
import app.claudroid.data.Role

/**
 * Plain-text views of a transcript shared by search, the copy action and the
 * Android share sheet. These rules deliberately ignore thinking and tool blocks:
 * they are the model's working state, not the answer the user wants to search,
 * copy or send.
 *
 * The behaviour mirrors `flutter/lib/ui/chat_search.dart` and
 * `flutter/lib/ui/conversation_export.dart` so the two frontends export the same
 * transcript text.
 */
object ChatTextFormat {

    /** Visible prose only: text and error blocks, in their original order. */
    fun messagePlainText(message: ChatMessage): String = buildList {
        message.blocks.forEach { block ->
            when (block) {
                is Block.Text -> add(block.text)
                is Block.Error -> add(block.text)
                else -> Unit
            }
        }
    }.joinToString("\n")

    /**
     * Messages whose visible prose contains [query], case-insensitively. A blank
     * query returns the original list so the search bar can open without hiding
     * everything before the user types. System notices are never search hits.
     */
    fun searchMessages(messages: List<ChatMessage>, query: String): List<ChatMessage> {
        val needle = query.trim()
        if (needle.isEmpty()) return messages
        return messages.filter { message ->
            message.role != Role.SYSTEM &&
                messagePlainText(message).contains(needle, ignoreCase = true)
        }
    }

    /**
     * The text one reply contributes to the clipboard or the system share sheet:
     * text blocks only, with trailing source lists stripped and blank blocks
     * dropped. Blocks are joined the same way the transcript stacks them.
     */
    fun replyPlainText(message: ChatMessage): String =
        message.blocks
            .filterIsInstance<Block.Text>()
            .map { WebSources.stripTrailingSources(it.text).trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    /**
     * A plain-text transcript suitable for the clipboard: user and assistant
     * prose in message order. System notices, thinking, tool payloads and error
     * details stay out of the export.
     */
    fun conversationToText(messages: List<ChatMessage>): String =
        messages.mapNotNull { message ->
            val speaker = when (message.role) {
                Role.USER -> "你"
                Role.ASSISTANT -> "Claudroid"
                Role.SYSTEM -> return@mapNotNull null
            }
            val text = replyPlainText(message)
            text.takeIf { it.isNotEmpty() }?.let { "$speaker：$it" }
        }.joinToString("\n\n")
}

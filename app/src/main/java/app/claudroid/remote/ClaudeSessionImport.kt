package app.claudroid.remote

import app.claudroid.data.Block
import app.claudroid.data.ChatMessage
import app.claudroid.data.ChatSession
import app.claudroid.data.Role
import java.util.UUID

/**
 * Maps a host CLI transcript to a chat session (the pure half of
 * `hosts.importClaudeSession`). Keeping it free of `AppContainer` lets the
 * bridge plugin and unit tests share one implementation: storage, upsert and
 * controller reload stay with the caller.
 */
object ClaudeSessionImport {

    /**
     * Builds the session that [detail] becomes. [existing] is the session already
     * bound to `(hostId, claudeSessionId)`, if any; re-importing refreshes that
     * session instead of adding another copy to the drawer. [now] is injected so
     * timestamp fallbacks are deterministic in tests.
     */
    fun build(
        hostId: String,
        detail: ClaudeSessionDetail,
        existing: ChatSession?,
        now: Long,
    ): ChatSession {
        val messages = detail.messages.mapNotNull { message ->
            val blocks = message.blocks.mapNotNull { block ->
                when (block.kind) {
                    "text" -> block.text?.takeIf { it.isNotBlank() }?.let { Block.Text(it) }
                    "thinking" -> block.text?.takeIf { it.isNotBlank() }?.let { Block.Thinking(it) }
                    "tool" -> Block.Tool(
                        id = block.id ?: UUID.randomUUID().toString(),
                        name = block.name ?: "tool",
                        input = block.input.orEmpty(),
                        output = block.output,
                        isError = block.isError,
                        running = false,
                    )
                    else -> null
                }
            }
            if (blocks.isEmpty()) {
                null
            } else {
                ChatMessage(
                    role = if (message.role == "user") Role.USER else Role.ASSISTANT,
                    ts = message.ts.takeIf { it > 0 } ?: now,
                    blocks = blocks,
                )
            }
        }
        if (messages.isEmpty()) throw IllegalStateException("这个会话没有可导入的消息。")
        // `claudeSessionId` is what lets the next turn `--resume` the same CLI
        // conversation, so "import" and "continue" are the same binding.
        val fallbackTitle = existing?.title?.takeIf { it.isNotBlank() } ?: "Claude 会话"
        return ChatSession(
            id = existing?.id ?: UUID.randomUUID().toString(),
            title = detail.title.ifBlank { fallbackTitle },
            createdAt = existing?.createdAt ?: now,
            model = detail.model,
            hostId = hostId,
            remoteCwd = detail.cwd.ifBlank { null },
            claudeSessionId = detail.id,
            messages = messages,
        )
    }
}

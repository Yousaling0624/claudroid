package app.claudroid.data

import app.claudroid.core.AttachmentRefs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class Role { USER, ASSISTANT, SYSTEM }

@Serializable
sealed interface Block {
    @Serializable
    @SerialName("text")
    data class Text(val text: String) : Block

    @Serializable
    @SerialName("thinking")
    data class Thinking(val text: String) : Block

    /** A tool call card: name + collapsible input/output. */
    @Serializable
    @SerialName("tool")
    data class Tool(
        val id: String,
        val name: String,
        val input: String,
        val output: String? = null,
        val isError: Boolean = false,
        val running: Boolean = true,
    ) : Block

    @Serializable
    @SerialName("error")
    data class Error(val text: String) : Block
}

@Serializable
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: Role,
    val blocks: List<Block> = emptyList(),
    val ts: Long = System.currentTimeMillis(),
    val costUsd: Double? = null,
    val durationMs: Long? = null,
    val streaming: Boolean = false,
    /**
     * Display label of the model that answered this turn, frozen when the turn
     * started. The assistant header reads it instead of the live settings label,
     * so switching tiers later does not rewrite the signatures of past answers.
     * Null for messages written before this field existed; the UI falls back to
     * the current label.
     */
    val model: String? = null,
)

@Serializable
data class ChatSession(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "新对话",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** session_id reported by the CLI; used for `--resume`. */
    val claudeSessionId: String? = null,
    val model: String? = null,
    /** Remote host bound at creation; null means the local PRoot engine. */
    val hostId: String? = null,
    /** Working directory on [hostId]; null means the host's configured default. */
    val remoteCwd: String? = null,
    val messages: List<ChatMessage> = emptyList(),
) {
    /** True once anything worth showing was recorded; empty aborted sessions are litter. */
    val hasContent: Boolean
        get() = messages.any { it.blocks.isNotEmpty() }

    /**
     * The resume card's one-liner. Only visible prose counts: reasoning, tool
     * JSON and error details stay behind their disclosures, and the newest
     * answer with no prose falls back to the user's last message instead of
     * leaking what the model was thinking.
     */
    val preview: String
        get() = messages.asReversed().firstNotNullOfOrNull { message ->
            if (message.role != Role.ASSISTANT && message.role != Role.USER) {
                return@firstNotNullOfOrNull null
            }
            message.blocks
                .filterIsInstance<Block.Text>()
                .map { block ->
                    // The drawer shows the message, not the CLI's wire format.
                    AttachmentRefs.strip(block.text).ifEmpty {
                        if (AttachmentRefs.names(block.text).isNotEmpty()) "附件" else ""
                    }
                }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .replace(Regex("\\s+"), " ")
                .takeIf { it.isNotEmpty() }
        } ?: "还没有消息"
}

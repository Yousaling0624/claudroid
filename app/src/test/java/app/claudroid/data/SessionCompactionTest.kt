package app.claudroid.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionCompactionTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private fun encode(vararg messages: ChatMessage): String =
        json.encodeToString(ChatSession.serializer(), ChatSession(messages = messages.toList()))

    private fun decode(text: String): ChatSession =
        json.decodeFromString(ChatSession.serializer(), text)

    @Test
    fun `drops thinking blocks and keeps everything else`() {
        val text = encode(
            ChatMessage(
                role = Role.USER,
                blocks = listOf(Block.Text("帮我看看")),
                ts = 1,
            ),
            ChatMessage(
                role = Role.ASSISTANT,
                blocks = listOf(
                    Block.Thinking("先读文件"),
                    Block.Text("我来检查。"),
                    Block.Tool(id = "tool-1", name = "Read", input = "{}", output = "body", running = false),
                    Block.Error("一个小错误"),
                ),
                ts = 2,
                costUsd = 0.01,
                durationMs = 1200,
            ),
        )

        val pruned = decode(SessionCompaction.stripThinking(json, text)!!)
        assertEquals(2, pruned.messages.size)
        assertEquals(listOf<Block>(Block.Text("帮我看看")), pruned.messages[0].blocks)
        val assistant = pruned.messages[1]
        assertEquals(
            listOf(Block.Text::class, Block.Tool::class, Block.Error::class),
            assistant.blocks.map { it::class },
        )
        assertEquals(Block.Tool(id = "tool-1", name = "Read", input = "{}", output = "body", running = false), assistant.blocks[1])
        assertEquals(0.01, assistant.costUsd!!, 0.0)
        assertEquals(1200L, assistant.durationMs)
        assertEquals(2L, assistant.ts)
        assertEquals(listOf("帮我看看", "我来检查。"), pruned.messages.flatMap { m -> m.blocks.filterIsInstance<Block.Text>().map { it.text } })
    }

    @Test
    fun `returns null when there is nothing to strip`() {
        val text = encode(ChatMessage(role = Role.USER, blocks = listOf(Block.Text("只 有 文 本"))))
        assertNull(SessionCompaction.stripThinking(json, text))
    }

    @Test
    fun `returns null for unparsable json`() {
        assertNull(SessionCompaction.stripThinking(json, "{not json"))
    }
}

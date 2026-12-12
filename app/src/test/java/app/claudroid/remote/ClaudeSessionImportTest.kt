package app.claudroid.remote

import app.claudroid.data.Block
import app.claudroid.data.ChatSession
import app.claudroid.data.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeSessionImportTest {

    private fun message(
        role: String = "user",
        ts: Long = 1_700_000_000_000,
        blocks: List<ClaudeWireBlock> = listOf(ClaudeWireBlock("text", text = "hi")),
    ) = ClaudeWireMessage(role = role, ts = ts, blocks = blocks)

    private fun detail(
        id: String = "cli-1",
        title: String = "",
        cwd: String = "",
        model: String? = null,
        messages: List<ClaudeWireMessage> = listOf(message()),
    ) = ClaudeSessionDetail(id = id, cwd = cwd, title = title, model = model, messages = messages)

    @Test
    fun `maps text thinking and tool blocks in order`() {
        val detail = detail(
            messages = listOf(
                message(
                    role = "assistant",
                    blocks = listOf(
                        ClaudeWireBlock("thinking", text = "先读文件"),
                        ClaudeWireBlock("text", text = "答案"),
                        ClaudeWireBlock(
                            "tool",
                            id = "tool-1",
                            name = "Read",
                            input = "{}",
                            output = "body",
                            isError = true,
                        ),
                    ),
                ),
            ),
        )
        val session = ClaudeSessionImport.build("host-1", detail, existing = null, now = 1_000L)
        val imported = session.messages.single()
        assertEquals(Role.ASSISTANT, imported.role)
        assertEquals(1_700_000_000_000L, imported.ts)
        assertEquals(Block.Thinking("先读文件"), imported.blocks[0])
        assertEquals(Block.Text("答案"), imported.blocks[1])
        val tool = imported.blocks[2] as Block.Tool
        assertEquals("tool-1", tool.id)
        assertEquals("Read", tool.name)
        assertEquals("{}", tool.input)
        assertEquals("body", tool.output)
        assertTrue(tool.isError)
        assertFalse(tool.running)
    }

    @Test
    fun `drops unknown and blank blocks and messages left empty`() {
        val detail = detail(
            messages = listOf(
                message(blocks = listOf(ClaudeWireBlock("image", text = "raw"))),
                message(blocks = listOf(ClaudeWireBlock("text", text = "   "))),
                message(blocks = listOf(ClaudeWireBlock("thinking"))),
                message(blocks = listOf(ClaudeWireBlock("text", text = "kept"))),
            ),
        )
        val session = ClaudeSessionImport.build("host-1", detail, existing = null, now = 1_000L)
        assertEquals(1, session.messages.size)
        assertEquals(Block.Text("kept"), session.messages.single().blocks.single())
    }

    @Test
    fun `fills tool defaults and gives id-less tools distinct ids`() {
        val detail = detail(
            messages = listOf(
                message(
                    blocks = listOf(
                        ClaudeWireBlock("tool"),
                        ClaudeWireBlock("tool", name = ""),
                    ),
                ),
            ),
        )
        val tools = ClaudeSessionImport.build("host-1", detail, existing = null, now = 1_000L)
            .messages.single().blocks.map { it as Block.Tool }
        assertEquals("tool", tools[0].name)
        assertEquals("", tools[0].input)
        assertNull(tools[0].output)
        assertFalse(tools[0].isError)
        assertFalse(tools[0].running)
        assertTrue(tools[0].id.isNotEmpty())
        assertTrue(tools[1].id.isNotEmpty())
        assertNotEquals(tools[0].id, tools[1].id)
        // A blank name is preserved as-is, exactly like the old inline mapping.
        assertEquals("", tools[1].name)
    }

    @Test
    fun `falls back to now and maps roles`() {
        val detail = detail(
            messages = listOf(
                message(role = "user", ts = 0),
                message(role = "assistant", ts = 5_000L),
                message(role = "system", ts = 0),
            ),
        )
        val messages = ClaudeSessionImport.build("host-1", detail, existing = null, now = 9_000L).messages
        assertEquals(Role.USER, messages[0].role)
        assertEquals("a missing timestamp takes now", 9_000L, messages[0].ts)
        assertEquals(Role.ASSISTANT, messages[1].role)
        assertEquals(5_000L, messages[1].ts)
        assertEquals(Role.ASSISTANT, messages[2].role)
        assertEquals(9_000L, messages[2].ts)
    }

    @Test
    fun `refuses transcripts with nothing to import`() {
        val empty = assertThrows(IllegalStateException::class.java) {
            ClaudeSessionImport.build(
                "host-1",
                detail(messages = emptyList()),
                existing = null,
                now = 1_000L,
            )
        }
        assertEquals("这个会话没有可导入的消息。", empty.message)

        assertThrows(IllegalStateException::class.java) {
            ClaudeSessionImport.build(
                "host-1",
                detail(messages = listOf(message(blocks = listOf(ClaudeWireBlock("image"))))),
                existing = null,
                now = 1_000L,
            )
        }
    }

    @Test
    fun `falls back from the transcript title to the existing one`() {
        val existing = ChatSession(id = "session-1", title = "旧标题", createdAt = 111L)

        val preferred = ClaudeSessionImport.build("host-1", detail(title = "新标题"), existing, now = 9_000L)
        assertEquals("新标题", preferred.title)

        val reused = ClaudeSessionImport.build("host-1", detail(title = "  "), existing, now = 9_000L)
        assertEquals("旧标题", reused.title)

        val blankExisting = ClaudeSessionImport.build(
            "host-1",
            detail(title = ""),
            ChatSession(id = "session-2", title = " "),
            now = 9_000L,
        )
        assertEquals("Claude 会话", blankExisting.title)

        val fresh = ClaudeSessionImport.build("host-1", detail(), existing = null, now = 9_000L)
        assertEquals("Claude 会话", fresh.title)
    }

    @Test
    fun `reuses the id and creation time of the existing session`() {
        val existing = ChatSession(id = "session-1", title = "旧标题", createdAt = 111L)
        val session = ClaudeSessionImport.build("host-1", detail(title = ""), existing, now = 999L)
        assertEquals("session-1", session.id)
        assertEquals(111L, session.createdAt)
    }

    @Test
    fun `creates a new session and binds the host transcript`() {
        val session = ClaudeSessionImport.build(
            hostId = "host-1",
            detail = detail(id = "cli-9", cwd = "/work/demo", model = "claude-sonnet-5-5"),
            existing = null,
            now = 777L,
        )
        assertTrue(session.id.isNotEmpty())
        assertEquals(777L, session.createdAt)
        assertEquals("host-1", session.hostId)
        assertEquals("cli-9", session.claudeSessionId)
        assertEquals("/work/demo", session.remoteCwd)
        assertEquals("claude-sonnet-5-5", session.model)
    }

    @Test
    fun `leaves the remote cwd unbound when blank`() {
        val session = ClaudeSessionImport.build(
            "host-1",
            detail(cwd = "  "),
            existing = null,
            now = 1L,
        )
        assertNull(session.remoteCwd)
    }
}

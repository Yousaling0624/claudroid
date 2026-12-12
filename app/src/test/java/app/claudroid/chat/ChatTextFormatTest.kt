package app.claudroid.chat

import app.claudroid.data.Block
import app.claudroid.data.ChatMessage
import app.claudroid.data.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatTextFormatTest {

    private fun message(role: Role, vararg blocks: Block) =
        ChatMessage(role = role, blocks = blocks.toList())

    // ------------------------------------------------------------ message plain text

    @Test
    fun messagePlainTextKeepsTextAndErrorsInBlockOrder() {
        val message = message(
            Role.ASSISTANT,
            Block.Text("第一段"),
            Block.Thinking("内部推理"),
            Block.Error("工具失败"),
            Block.Text("第二段"),
        )
        assertEquals("第一段\n工具失败\n第二段", ChatTextFormat.messagePlainText(message))
    }

    @Test
    fun messagePlainTextOmitsToolPayloads() {
        val message = message(
            Role.ASSISTANT,
            Block.Tool(id = "t1", name = "Bash", input = """{"command":"ls"}""", output = "a b c"),
        )
        assertEquals("", ChatTextFormat.messagePlainText(message))
    }

    // ---------------------------------------------------------------- search

    @Test
    fun searchIsCaseInsensitive() {
        val messages = listOf(
            message(Role.ASSISTANT, Block.Text("Hello Kotlin")),
            message(Role.USER, Block.Text("无关内容")),
        )
        assertEquals(listOf(messages[0]), ChatTextFormat.searchMessages(messages, "hello"))
        assertEquals(listOf(messages[0]), ChatTextFormat.searchMessages(messages, "KOTLIN"))
    }

    @Test
    fun blankQueryReturnsTheOriginalList() {
        val messages = listOf(message(Role.USER, Block.Text("任意内容")))
        assertSame(messages, ChatTextFormat.searchMessages(messages, "   "))
        assertSame(messages, ChatTextFormat.searchMessages(messages, ""))
    }

    @Test
    fun systemMessagesAreNeverSearchHits() {
        val messages = listOf(
            message(Role.SYSTEM, Block.Error("连接失败，请重试")),
            message(Role.ASSISTANT, Block.Text("连接已恢复")),
        )
        assertEquals(
            listOf(messages[1]),
            ChatTextFormat.searchMessages(messages, "连接"),
        )
    }

    @Test
    fun thinkingAndToolBlocksDoNotParticipateInSearch() {
        val messages = listOf(
            message(
                Role.ASSISTANT,
                Block.Thinking("secret plan"),
                Block.Tool(id = "t1", name = "Bash", input = """{"command":"ls"}""", output = "secret"),
            ),
            message(Role.ASSISTANT, Block.Text("真正可见的回答")),
        )
        assertTrue(ChatTextFormat.searchMessages(messages, "secret").isEmpty())
        assertTrue(ChatTextFormat.searchMessages(messages, "Bash").isEmpty())
        assertEquals(listOf(messages[1]), ChatTextFormat.searchMessages(messages, "可见"))
    }

    @Test
    fun searchMatchesErrorText() {
        val message = message(Role.ASSISTANT, Block.Error("请求失败，请检查网络"))
        assertEquals(listOf(message), ChatTextFormat.searchMessages(listOf(message), "检查网络"))
    }

    // ------------------------------------------------------------ reply plain text

    @Test
    fun replyPlainTextStripsTrailingSourcesAndDropsBlankBlocks() {
        val message = message(
            Role.ASSISTANT,
            Block.Text("答案正文\n\nSources:\n- [来源](https://example.com/a)\n- https://example.com/b"),
            Block.Text("   "),
            Block.Thinking("思考过程不算"),
            Block.Error("错误提示不算"),
            Block.Text("第二段\n\nLinks:\n1. https://example.com/c"),
        )
        assertEquals("答案正文\n\n第二段", ChatTextFormat.replyPlainText(message))
    }

    @Test
    fun replyPlainTextIgnoresNonTextBlocks() {
        val message = message(
            Role.ASSISTANT,
            Block.Thinking("思考"),
            Block.Tool(id = "t1", name = "Read", input = """{"file_path":"/tmp/a"}"""),
            Block.Error("错误"),
        )
        assertEquals("", ChatTextFormat.replyPlainText(message))
    }

    // ------------------------------------------------------------ conversation export

    @Test
    fun conversationToTextUsesSpeakerLabelsInMessageOrder() {
        val messages = listOf(
            message(Role.USER, Block.Text("你好")),
            message(Role.ASSISTANT, Block.Text("你好，有什么可以帮你？")),
            message(Role.USER, Block.Text("帮我总结一下")),
            message(Role.ASSISTANT, Block.Text("好的。\n\nSources:\n- [链接](https://example.com)")),
        )
        assertEquals(
            "你：你好\n\n" +
                "Claudroid：你好，有什么可以帮你？\n\n" +
                "你：帮我总结一下\n\n" +
                "Claudroid：好的。",
            ChatTextFormat.conversationToText(messages),
        )
    }

    @Test
    fun conversationToTextSkipsSystemEmptyAndNonProseMessages() {
        val messages = listOf(
            message(Role.SYSTEM, Block.Error("系统错误")),
            message(Role.USER, Block.Text("   ")),
            message(Role.ASSISTANT, Block.Thinking("只在思考")),
            message(Role.ASSISTANT, Block.Tool(id = "t1", name = "Bash", input = "{}")),
            message(Role.USER, Block.Text("唯一有内容的一条")),
            message(Role.ASSISTANT, Block.Error("错误不导出")),
        )
        assertEquals("你：唯一有内容的一条", ChatTextFormat.conversationToText(messages))
    }

    @Test
    fun emptyTranscriptExportsEmptyString() {
        assertEquals("", ChatTextFormat.conversationToText(emptyList()))
    }
}

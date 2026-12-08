package app.claudroid.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RemoteProtocolTest {

    @Test
    fun `decodes a cli event from the daemon`() {
        val event = RemoteJson.json.decodeFromString(
            RemoteEvent.serializer(),
            """{"kind":"cli","seq":7,"turnId":"t-1","owner":"device","line":"{\"type\":\"result\"}"}""",
        )
        val cli = event as RemoteEvent.Cli
        assertEquals(7L, cli.seq)
        assertEquals("t-1", cli.turnId)
        assertTrue(cli.line.contains("\"result\""))
    }

    @Test
    fun `decodes a permission event with tool input`() {
        val event = RemoteJson.json.decodeFromString(
            RemoteEvent.serializer(),
            """{"kind":"permission","seq":8,"turnId":"t-1","owner":"device",
               "requestId":"req-1","toolUseID":"tool-1","toolName":"Bash",
               "input":{"command":"ls"},"suggestions":[{"type":"allow"}],
               "title":"运行命令","expiresAt":1700000000000}""",
        )
        val permission = event as RemoteEvent.Permission
        assertEquals("req-1", permission.requestId)
        assertEquals("Bash", permission.toolName)
        assertEquals("运行命令", permission.title)
        assertNotNull(permission.input)
        assertTrue(permission.input.toString().contains("ls"))
        assertTrue(permission.suggestions.toString().contains("allow"))
    }

    @Test
    fun `permission answers survive the request body`() {
        val body = RemotePermissionBody(
            requestId = "req-q",
            behavior = "allow",
            answers = mapOf("Which library?" to "A, B"),
        )
        val payload = RemoteJson.json.encodeToString(RemotePermissionBody.serializer(), body)
        assertTrue(payload.contains("\"answers\""))
        assertTrue(payload.contains("Which library?"))
        assertTrue(payload.contains("A, B"))

        val plain = RemoteJson.json.encodeToString(
            RemotePermissionBody.serializer(),
            RemotePermissionBody(requestId = "req-1", behavior = "deny"),
        )
        assertTrue("null answers must not reach the daemon", !plain.contains("answers"))
    }

    @Test
    fun `decodes turn and tunnel events`() {        val turn = RemoteJson.json.decodeFromString(
            RemoteEvent.serializer(),
            """{"kind":"turn","seq":9,"turnId":"t-1","owner":"d","phase":"done","exitCode":0}""",
        ) as RemoteEvent.Turn
        assertEquals("done", turn.phase)
        assertEquals(0, turn.exitCode)

        val tunnel = RemoteJson.json.decodeFromString(
            RemoteEvent.serializer(),
            """{"kind":"tunnel","seq":10,"tunnel":{"mode":"quick","state":"up",
               "url":"https://x.trycloudflare.com","changedAt":1}}""",
        ) as RemoteEvent.Tunnel
        assertEquals("up", tunnel.tunnel.state)
        assertEquals("https://x.trycloudflare.com", tunnel.tunnel.url)
    }

    @Test
    fun `normalises host addresses`() {
        assertEquals("http://host:8787", RemoteClient.normalizeBaseUrl("host:8787"))
        assertEquals("https://example.com/prefix", RemoteClient.normalizeBaseUrl("https://example.com/prefix/"))
        assertEquals("http://127.0.0.1:8787", RemoteClient.normalizeBaseUrl(" http://127.0.0.1:8787/ "))
    }

    @Test
    fun `turn requests opt into concurrent turns`() {
        val payload = RemoteJson.json.encodeToString(
            RemoteTurnBody.serializer(),
            RemoteTurnBody(cwd = "/work", prompt = "hi"),
        )
        assertTrue("daemon needs the opt-in flag", payload.contains("\"concurrent\":true"))
    }

    @Test
    fun `health reports the host concurrency limit`() {
        val health = RemoteJson.json.decodeFromString(
            RemoteHealth.serializer(),
            """{"protocol":1,"maxConcurrentTurns":3}""",
        )
        assertEquals(3, health.maxConcurrentTurns)

        val legacy = RemoteJson.json.decodeFromString(
            RemoteHealth.serializer(),
            """{"protocol":1}""",
        )
        assertEquals("old daemons only run one turn", 1, legacy.maxConcurrentTurns)
    }

    @Test
    fun `rejects unsafe or ambiguous host addresses`() {
        listOf("", "ftp://example.com", "https://example.com?x=1", "https://example.com#f").forEach { raw ->
            try {
                RemoteClient.normalizeBaseUrl(raw)
                fail("expected rejection for $raw")
            } catch (_: RemoteException) {
                // expected
            }
        }
    }

    @Test
    fun `claude session detail decodes the host transcript`() {
        val raw = """
            {"id":"251b9870-6af1-4039-a248-fdeeb9dffcd3","cwd":"/work/demo","title":"修 bug",
             "updatedAt":1700000000000,"size":2048,"model":"claude-sonnet-5-5",
             "messages":[{"role":"assistant","ts":1700000000000,
               "blocks":[{"kind":"thinking","text":"先读文件"},
                         {"kind":"tool","id":"tool-1","name":"Read","input":"{}","output":"body","isError":false}]}]}
        """.trimIndent()
        val detail = RemoteJson.json.decodeFromString(ClaudeSessionDetail.serializer(), raw)
        assertEquals("/work/demo", detail.cwd)
        assertEquals("claude-sonnet-5-5", detail.model)
        val blocks = detail.messages.single().blocks
        assertEquals(listOf("thinking", "tool"), blocks.map { it.kind })
        assertEquals("body", blocks[1].output)
        assertEquals("Read", blocks[1].name)
    }

    @Test
    fun `friendly errors never echo a token`() {
        val message = RemoteClient.friendlyNetworkError(RemoteException("配对已失效", 401))
        assertEquals("配对已失效", message)
    }
}

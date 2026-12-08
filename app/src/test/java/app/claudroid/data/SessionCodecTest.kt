package app.claudroid.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SessionCodecTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `gzip round trip keeps the transcript byte for byte`() {
        val file = File(temp.root, "s1.json.gz")
        val text = """{"id":"s1","title":"压缩","messages":[{"role":"ASSISTANT","blocks":[{"type":"thinking","text":"想一想"}]}]}"""
        SessionCodec.writeGzip(file, text)
        assertTrue(SessionCodec.isCompressed(file))
        assertEquals(text, SessionCodec.read(file))
    }

    @Test
    fun `plain files stay readable for old installs`() {
        val file = File(temp.root, "s2.json")
        file.writeText("""{"id":"s2"}""")
        assertFalse(SessionCodec.isCompressed(file))
        assertEquals("""{"id":"s2"}""", SessionCodec.read(file))
    }

    @Test
    fun `session id accepts both suffixes and rejects unrelated names`() {
        assertEquals("abc", SessionCodec.sessionId("abc.json"))
        assertEquals("abc", SessionCodec.sessionId("abc.json.gz"))
        assertNull(SessionCodec.sessionId("abc.json.tmp"))
        assertNull(SessionCodec.sessionId("notes.txt"))
        assertNull(SessionCodec.sessionId(".json"))
    }

    @Test
    fun `only old local sessions are compacted`() {
        val cutoff = 1_000L
        assertTrue("local and untouched past the window", SessionCodec.shouldCompress(null, 999L, cutoff))
        assertFalse("recently edited", SessionCodec.shouldCompress(null, 1_001L, cutoff))
        assertFalse("remote transcripts belong on the host", SessionCodec.shouldCompress("host-1", 999L, cutoff))
    }
}

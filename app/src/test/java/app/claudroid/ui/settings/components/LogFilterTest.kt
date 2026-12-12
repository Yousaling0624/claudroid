package app.claudroid.ui.settings.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFilterTest {

    private val lines = listOf(
        "10:00:00 · engine: ready",
        "10:00:01 ✕ install failed",
        "",
        "10:00:02 · proot: READY",
    )

    @Test
    fun `blank query keeps every line including blanks`() {
        assertSame(lines, filterLogLines(lines, ""))
        assertSame(lines, filterLogLines(lines, "   "))
    }

    @Test
    fun `matching is case insensitive`() {
        assertEquals(
            listOf("10:00:00 · engine: ready", "10:00:02 · proot: READY"),
            filterLogLines(lines, "ready"),
        )
    }

    @Test
    fun `no match returns an empty list`() {
        assertTrue(filterLogLines(lines, "not-there").isEmpty())
    }

    @Test
    fun `the whole query is one needle`() {
        assertEquals(
            listOf("10:00:01 ✕ install failed"),
            filterLogLines(lines, " install failed "),
        )
        assertTrue(filterLogLines(lines, "install failed").isNotEmpty())
        assertTrue(filterLogLines(lines, "engine ready").isEmpty())
    }
}

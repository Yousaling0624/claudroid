package app.claudroid.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteTurnHandleTest {

    @Test
    fun `cancel before the daemon answers is replayed when the id arrives`() {
        val handle = RemoteTurnHandle()
        assertNull("no id yet", handle.cancel())
        assertTrue("attach must report the earlier cancel", handle.attach("turn-1"))
        assertEquals("turn-1", handle.currentTurnId())
        assertTrue(handle.isCancelled())
    }

    @Test
    fun `cancel after the id is known targets that turn`() {
        val handle = RemoteTurnHandle()
        assertFalse(handle.attach("turn-2"))
        assertEquals("turn-2", handle.cancel())
        assertTrue(handle.isCancelled())
    }

    @Test
    fun `handles are independent`() {
        val first = RemoteTurnHandle().apply { attach("turn-a") }
        val second = RemoteTurnHandle().apply { attach("turn-b") }
        first.cancel()
        assertTrue(first.isCancelled())
        assertFalse(second.isCancelled())
        assertEquals("turn-b", second.currentTurnId())
    }
}

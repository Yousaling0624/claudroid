package app.claudroid.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingMessagesTest {

    @Test
    fun `messages leave in the order they were sent`() {
        val queue = PendingMessages()
        queue.add("first")
        queue.add("second")
        queue.add("third")

        assertEquals(listOf("first", "second", "third"), queue.snapshot().map { it.text })
        assertEquals("first", queue.poll()?.text)
        assertEquals("second", queue.poll()?.text)
        assertEquals(1, queue.count())
        assertEquals("third", queue.poll()?.text)
        assertNull(queue.poll())
    }

    @Test
    fun `capacity rejects extra messages without dropping older ones`() {
        val queue = PendingMessages(capacity = 2)
        assertTrue(queue.add("a") != null)
        assertTrue(queue.add("b") != null)
        assertNull(queue.add("c"))

        assertEquals(listOf("a", "b"), queue.snapshot().map { it.text })
        assertEquals(2, queue.count())
    }

    @Test
    fun `remove targets one message by id`() {
        val queue = PendingMessages()
        val keep = queue.add("keep")!!
        val drop = queue.add("drop")!!

        assertEquals(drop, queue.remove(drop.id))
        assertNull(queue.remove(drop.id))
        assertEquals(listOf(keep), queue.snapshot())
    }

    @Test
    fun `clear returns the dropped messages and empties the queue`() {
        val queue = PendingMessages()
        queue.add("a")
        queue.add("b")

        assertEquals(listOf("a", "b"), queue.clear().map { it.text })
        assertEquals(0, queue.count())
        assertTrue(queue.snapshot().isEmpty())
    }

    @Test
    fun `snapshot is a copy that cannot mutate the queue`() {
        val queue = PendingMessages()
        queue.add("a")
        val snapshot = queue.snapshot()

        assertEquals(1, snapshot.size)
        assertEquals(1, queue.count())
        queue.poll()
        assertEquals(1, snapshot.size)
    }
}

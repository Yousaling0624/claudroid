package app.claudroid.chat

import java.util.UUID

/** A user message accepted while another turn is still running. */
data class PendingMessage(val id: String, val text: String)

/**
 * Bounded FIFO for messages submitted during a running turn.
 *
 * The same CLI session cannot be resumed twice, so a follow-up cannot be a second
 * turn; it waits here until the current turn settles. Kept out of [ChatController]
 * so ordering, capacity and cancellation stay pure and unit-tested; the controller
 * mirrors [snapshot] into a StateFlow for the composer.
 *
 * Thread-safe: `send` may arrive from the platform channel while the turn
 * coroutine drains on `Dispatchers.Default`.
 */
class PendingMessages(private val capacity: Int = DEFAULT_CAPACITY) {
    private val items = ArrayDeque<PendingMessage>()

    /** Stores one message, or returns null when the queue is full. */
    @Synchronized
    fun add(text: String): PendingMessage? {
        if (items.size >= capacity) return null
        val message = PendingMessage(id = UUID.randomUUID().toString(), text = text)
        items.addLast(message)
        return message
    }

    @Synchronized
    fun poll(): PendingMessage? = items.removeFirstOrNull()

    /** Drops one queued message, e.g. when the user cancels it in the composer. */
    @Synchronized
    fun remove(id: String): PendingMessage? {
        val iterator = items.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.id == id) {
                iterator.remove()
                return item
            }
        }
        return null
    }

    @Synchronized
    fun snapshot(): List<PendingMessage> = items.toList()

    @Synchronized
    fun clear(): List<PendingMessage> {
        val copy = items.toList()
        items.clear()
        return copy
    }

    @Synchronized
    fun count(): Int = items.size

    companion object {
        /** Small enough to stay glanceable, large enough for a burst of follow-ups. */
        const val DEFAULT_CAPACITY = 8
    }
}

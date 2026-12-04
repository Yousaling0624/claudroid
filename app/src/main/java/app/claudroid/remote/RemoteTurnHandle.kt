package app.claudroid.remote

/**
 * Identity of one remote turn while `POST /v1/turns` is still in flight.
 *
 * Stop may be pressed before the daemon answers with the turn id, and another
 * session on the same host may already be running. The handle keeps cancellation
 * attached to this turn only; once the id arrives, [RemoteHostManager.runTurn]
 * sees the earlier cancel and stops exactly that turn.
 */
class RemoteTurnHandle {

    private val lock = Any()
    private var turnId: String? = null
    private var cancelled = false

    fun currentTurnId(): String? = synchronized(lock) { turnId }

    fun isCancelled(): Boolean = synchronized(lock) { cancelled }

    /**
     * Binds the daemon's turn id to this handle. Returns true when a cancel landed
     * while the POST was in flight, so the caller must cancel the daemon turn now.
     */
    fun attach(id: String): Boolean = synchronized(lock) {
        turnId = id
        cancelled
    }

    /** Marks the turn cancelled and returns the id when it is already known. */
    fun cancel(): String? = synchronized(lock) {
        cancelled = true
        turnId
    }
}

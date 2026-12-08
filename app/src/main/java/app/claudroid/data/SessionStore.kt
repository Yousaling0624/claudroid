package app.claudroid.data

import android.content.Context
import app.claudroid.core.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Transcripts live as one JSON file per session. A chat app of this size does not
 * need a database, and a plain file keeps backup / export trivial.
 *
 * Idle local sessions may be stored gzip-compressed (`<id>.json.gz`) by
 * [compactOld]; reads accept both formats, and any session that is written again
 * goes back to plain JSON so a running turn never pays decompression cost.
 */
class SessionStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    private val _sessions = MutableStateFlow<List<ChatSession>>(emptyList())
    val sessions: StateFlow<List<ChatSession>> = _sessions.asStateFlow()

    /**
     * Sessions created from the UI but not written yet. They carry the chosen remote
     * host (`hostId`/`remoteCwd`) until the first turn persists them, without showing
     * empty conversations in the drawer.
     */
    private val drafts = mutableMapOf<String, ChatSession>()

    /** Serialises writes and background compaction so a session cannot lose an edit. */
    private val ioLock = Mutex()

    private val dir: File get() = Paths.sessions(context)

    suspend fun load() = withContext(Dispatchers.IO) {
        val files = dir.listFiles().orEmpty()
        // A plain file is the live copy; a leftover `.gz` for the same id only counts
        // when the plain file is gone (interrupted compaction, restored backup).
        val byId = LinkedHashMap<String, File>()
        files.filter { it.name.endsWith(SessionCodec.PLAIN_SUFFIX) }.forEach { file ->
            SessionCodec.sessionId(file.name)?.let { byId[it] = file }
        }
        files.filter { it.name.endsWith(SessionCodec.GZIP_SUFFIX) }.forEach { file ->
            SessionCodec.sessionId(file.name)?.let { byId.putIfAbsent(it, file) }
        }
        val list = byId.values
            .mapNotNull { f ->
                runCatching {
                    json.decodeFromString(ChatSession.serializer(), SessionCodec.read(f))
                }.getOrNull()
            }
            .sortedByDescending { it.updatedAt }
        _sessions.value = list
    }

    fun find(id: String): ChatSession? =
        synchronized(drafts) { drafts[id] } ?: _sessions.value.firstOrNull { it.id == id }

    suspend fun upsert(session: ChatSession) = withContext(Dispatchers.IO) {
        synchronized(drafts) { drafts.remove(session.id) }
        val stamped = session.copy(updatedAt = System.currentTimeMillis())
        val rest = _sessions.value.filterNot { it.id == stamped.id }
        _sessions.value = (listOf(stamped) + rest).sortedByDescending { it.updatedAt }
        ioLock.withLock {
            val file = File(dir, "${stamped.id}${SessionCodec.PLAIN_SUFFIX}")
            val tmp = File(dir, "${stamped.id}${SessionCodec.PLAIN_SUFFIX}.tmp")
            tmp.writeText(json.encodeToString(ChatSession.serializer(), stamped))
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
            // The session is live again: never leave the compressed copy behind.
            File(dir, "${stamped.id}${SessionCodec.GZIP_SUFFIX}").delete()
        }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        synchronized(drafts) { drafts.remove(id) }
        _sessions.value = _sessions.value.filterNot { it.id == id }
        ioLock.withLock {
            File(dir, "$id${SessionCodec.PLAIN_SUFFIX}").delete()
            File(dir, "$id${SessionCodec.GZIP_SUFFIX}").delete()
        }
    }

    /**
     * Ageing sweep for local sessions untouched for [days] days: thinking blocks are
     * dropped (see [SessionCompaction]) and the file is gzip-compressed. Returns how
     * many sessions were rewritten. `days <= 0` disables the sweep. Remote-bound
     * sessions are skipped because their full transcript belongs on the host.
     *
     * Only one file is rewritten at a time, under [ioLock], so a concurrent
     * [upsert] either happens before (and pushes `updatedAt` past the cutoff) or
     * after (and rewrites the plain file).
     */
    suspend fun compactOld(days: Int): Int = withContext(Dispatchers.IO) {
        if (days <= 0) return@withContext 0
        val cutoff = System.currentTimeMillis() - days * 24L * 60L * 60L * 1000L
        ioLock.withLock {
            var compacted = 0
            dir.listFiles()
                .orEmpty()
                .filter { it.name.endsWith(SessionCodec.PLAIN_SUFFIX) }
                .forEach { file ->
                    val id = SessionCodec.sessionId(file.name) ?: return@forEach
                    val text = file.readText()
                    val session = runCatching {
                        json.decodeFromString(ChatSession.serializer(), text)
                    }.getOrNull() ?: return@forEach
                    if (!SessionCodec.shouldCompress(session.hostId, session.updatedAt, cutoff)) {
                        return@forEach
                    }
                    val pruned = SessionCompaction.stripThinking(json, text) ?: text
                    if (replaceWithGzip(id, pruned, deletePlain = true)) compacted++
                }
            compacted
        }
    }

    /**
     * Manual sweep: compacts every local session now, ignoring the idle threshold and
     * the auto-compaction switch. Already-compressed files are re-read so a lossless
     * `.json.gz` from an older build also loses its thinking blocks; untouched files
     * are left alone. Remote-bound sessions are skipped. Returns files rewritten.
     */
    suspend fun compactAll(): Int = withContext(Dispatchers.IO) {
        ioLock.withLock {
            var compacted = 0
            dir.listFiles()
                .orEmpty()
                .filter {
                    it.name.endsWith(SessionCodec.PLAIN_SUFFIX) || it.name.endsWith(SessionCodec.GZIP_SUFFIX)
                }
                .forEach { file ->
                    val id = SessionCodec.sessionId(file.name) ?: return@forEach
                    val text = runCatching { SessionCodec.read(file) }.getOrNull() ?: return@forEach
                    val session = runCatching {
                        json.decodeFromString(ChatSession.serializer(), text)
                    }.getOrNull() ?: return@forEach
                    if (session.hostId != null) return@forEach
                    val pruned = SessionCompaction.stripThinking(json, text)
                    val compressed = file.name.endsWith(SessionCodec.GZIP_SUFFIX)
                    if (compressed && pruned == null) return@forEach
                    if (replaceWithGzip(id, pruned ?: text, deletePlain = !compressed)) compacted++
                }
            compacted
        }
    }

    /**
     * Writes `<id>.json.gz` through a temp file and reports success. The gzip file is
     * replaced atomically on a POSIX filesystem; the plain copy is removed only after
     * the rename succeeded so an interrupted sweep never loses the session.
     */
    private fun replaceWithGzip(id: String, text: String, deletePlain: Boolean): Boolean {
        val gz = File(dir, "$id${SessionCodec.GZIP_SUFFIX}")
        val tmp = File(dir, "$id${SessionCodec.GZIP_SUFFIX}.tmp")
        return runCatching {
            SessionCodec.writeGzip(tmp, text)
            if (!tmp.renameTo(gz)) {
                gz.delete()
                tmp.renameTo(gz)
            }
            if (deletePlain) File(dir, "$id${SessionCodec.PLAIN_SUFFIX}").delete()
            true
        }.getOrElse {
            tmp.delete()
            false
        }
    }

    suspend fun rename(id: String, title: String) {
        find(id)?.let { upsert(it.copy(title = title)) }
    }

    /**
     * Empty sessions are not written to disk; [drafts] keeps their host binding until
     * `ChatController.persist()` runs on the first turn.
     */
    fun newSession(model: String?, hostId: String? = null, remoteCwd: String? = null): ChatSession {
        val session = ChatSession(model = model, hostId = hostId, remoteCwd = remoteCwd)
        synchronized(drafts) { drafts[session.id] = session }
        return session
    }
}

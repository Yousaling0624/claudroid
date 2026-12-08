package app.claudroid.data

import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * On-disk format rules for session transcripts.
 *
 * Sessions are still one JSON document per file, but an idle file may be stored
 * gzip-compressed as `<id>.json.gz`. The codec itself is lossless: [read] picks the
 * decoder from the suffix, and `SessionStore` always writes plain JSON for the session
 * currently being edited. The lossy step (dropping thinking blocks) lives in
 * [SessionCompaction] and only runs during the ageing sweep.
 */
object SessionCodec {

    const val PLAIN_SUFFIX = ".json"
    const val GZIP_SUFFIX = ".json.gz"

    /** Session id for a transcript file name, or null for unrelated files. */
    fun sessionId(name: String): String? {
        val id = when {
            name.endsWith(GZIP_SUFFIX) -> name.removeSuffix(GZIP_SUFFIX)
            name.endsWith(PLAIN_SUFFIX) -> name.removeSuffix(PLAIN_SUFFIX)
            else -> return null
        }
        return id.takeIf { it.isNotBlank() && !it.contains('/') && !it.contains('\\') }
    }

    fun isCompressed(file: File): Boolean = file.name.endsWith(GZIP_SUFFIX)

    fun read(file: File): String =
        if (isCompressed(file)) {
            GZIPInputStream(file.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
            file.readText()
        }

    fun writeGzip(file: File, text: String) {
        GZIPOutputStream(file.outputStream()).bufferedWriter(Charsets.UTF_8).use { it.write(text) }
    }

    /**
     * Only local, idle sessions are worth compressing. Remote-bound sessions keep
     * their transcript on the host; compressing the local summary would not recover
     * meaningful space and would complicate the remote-history migration.
     */
    fun shouldCompress(hostId: String?, updatedAt: Long, cutoff: Long): Boolean =
        hostId == null && updatedAt < cutoff
}

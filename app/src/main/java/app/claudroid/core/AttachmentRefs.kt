package app.claudroid.core

import java.io.File

/**
 * The `@attachments/<name>` convention shared by the composer, the transcript, the
 * remote uploader and the CLI itself.
 *
 * The prompt is the wire format: Claude Code resolves `@attachments/foo.jpg` against
 * its working directory, and [app.claudroid.chat.ChatController] scans the same token
 * to upload remote attachments. The UI parses it back out so the reader never sees the
 * raw path in a bubble.
 */
object AttachmentRefs {

    /** Same sanitised filenames `Attachments.import` produces (no spaces or slash). */
    const val PREFIX = "attachments/"

    private val REF = Regex("""@attachments/([A-Za-z0-9._\-一-龥]+)""")

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
    )

    /** Attachment names in first-appearance order, without duplicates. */
    fun names(text: String): List<String> =
        REF.findAll(text).map { it.groupValues[1] }.distinct().toList()

    /** Workspace-relative refs (`attachments/<name>`) in first-appearance order. */
    fun refs(text: String): List<String> = names(text).map { PREFIX + it }

    /**
     * Removes every attachment token and tidies only the whitespace the removal
     * created. A line that existed solely to carry tokens disappears, while blank
     * lines the user wrote between paragraphs stay intact.
     */
    fun strip(text: String): String {
        if (!REF.containsMatchIn(text)) return text.trim()
        val kept = ArrayList<String>()
        for (line in text.lines()) {
            if (!REF.containsMatchIn(line)) {
                kept.add(line)
                continue
            }
            val cleaned = REF.replace(line, "")
                .replace(Regex("[ \\t]{2,}"), " ")
                .trim()
            if (cleaned.isNotEmpty()) kept.add(cleaned)
        }
        return kept.joinToString("\n").trim()
    }

    /**
     * Produces the prompt text the CLI should receive: the visible draft followed by
     * one line of attachment references. The draft stays untouched until send, so the
     * composer can show chips instead of paths.
     */
    fun append(text: String, refs: List<String>): String {
        if (refs.isEmpty()) return text
        val line = refs.distinct().joinToString(" ") { "@$it" }
        return if (text.isBlank()) line else text.trimEnd() + "\n" + line
    }

    fun isImage(name: String): Boolean =
        name.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS

    /**
     * Resolves `attachments/<name>` under [workspace], refusing anything that is not
     * a direct child of the attachments folder. Session JSON and remote history are
     * untrusted input, so a stale or crafted ref must never escape the workspace.
     */
    fun resolve(workspace: File, ref: String): File? {
        val name = ref.substringAfterLast('/')
        if (name.isEmpty() || name == "." || name == "..") return null
        val dir = File(workspace, "attachments")
        val target = File(dir, name)
        return runCatching {
            if (target.canonicalFile.parentFile == dir.canonicalFile && target.isFile) {
                target
            } else {
                null
            }
        }.getOrNull()
    }
}

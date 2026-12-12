package app.claudroid.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AttachmentRefsTest {

    @Test
    fun `names reads inline and standalone refs in order`() {
        val text = "看图 @attachments/a.jpg\n@attachments/报告.pdf"
        assertEquals(listOf("a.jpg", "报告.pdf"), AttachmentRefs.names(text))
    }

    @Test
    fun `names does not repeat a reference`() {
        val text = "@attachments/a.jpg 和 @attachments/a.jpg"
        assertEquals(listOf("a.jpg"), AttachmentRefs.names(text))
    }

    @Test
    fun `refs keeps the workspace prefix`() {
        assertEquals(
            listOf("attachments/a.jpg"),
            AttachmentRefs.refs("看一下 @attachments/a.jpg"),
        )
    }

    @Test
    fun `strip removes a standalone ref line`() {
        assertEquals(
            "看看这个",
            AttachmentRefs.strip("看看这个\n@attachments/a.jpg"),
        )
    }

    @Test
    fun `strip keeps paragraph breaks the user wrote`() {
        assertEquals(
            "第一段\n\n第二段",
            AttachmentRefs.strip("第一段\n\n第二段\n@attachments/a.jpg"),
        )
    }

    @Test
    fun `strip collapses the gap left by an inline ref`() {
        assertEquals(
            "看图 谢谢",
            AttachmentRefs.strip("看图 @attachments/a.jpg 谢谢"),
        )
    }

    @Test
    fun `strip drops leading and trailing spaces around a ref`() {
        assertEquals("你好", AttachmentRefs.strip("@attachments/a.jpg 你好"))
        assertEquals("你好", AttachmentRefs.strip("你好 @attachments/a.jpg "))
    }

    @Test
    fun `strip returns empty when the message only carried refs`() {
        assertEquals("", AttachmentRefs.strip("@attachments/a.jpg @attachments/b.png"))
    }

    @Test
    fun `strip leaves text without refs untouched`() {
        assertEquals("普通消息", AttachmentRefs.strip("普通消息"))
    }

    @Test
    fun `append puts refs on their own line`() {
        assertEquals(
            "看图\n@attachments/a.jpg @attachments/b.png",
            AttachmentRefs.append("看图\n", listOf("attachments/a.jpg", "attachments/b.png")),
        )
    }

    @Test
    fun `append uses refs alone when the draft is blank`() {
        assertEquals(
            "@attachments/a.jpg",
            AttachmentRefs.append("  ", listOf("attachments/a.jpg")),
        )
    }

    @Test
    fun `append is the identity without refs`() {
        assertEquals("只看文字", AttachmentRefs.append("只看文字", emptyList()))
    }

    @Test
    fun `isImage follows the extension case-insensitively`() {
        assertTrue(AttachmentRefs.isImage("photo.JPG"))
        assertTrue(AttachmentRefs.isImage("扫描.HEIC"))
        assertTrue(AttachmentRefs.isImage("anim.webp"))
        assertFalse(AttachmentRefs.isImage("notes.txt"))
        assertFalse(AttachmentRefs.isImage("no-extension"))
    }

    @Test
    fun `resolve accepts an existing direct child`() {
        val workspace = Files.createTempDirectory("attachment-refs").toFile()
        val dir = java.io.File(workspace, "attachments").apply { mkdirs() }
        val image = java.io.File(dir, "a.jpg").apply { writeText("x") }

        assertEquals(
            image.canonicalFile,
            AttachmentRefs.resolve(workspace, "attachments/a.jpg")?.canonicalFile,
        )
    }

    @Test
    fun `resolve rejects missing files and path escapes`() {
        val workspace = Files.createTempDirectory("attachment-refs").toFile()
        java.io.File(workspace, "attachments").mkdirs()
        java.io.File(workspace, "outside.jpg").writeText("x")

        assertNull(AttachmentRefs.resolve(workspace, "attachments/missing.jpg"))
        assertNull(AttachmentRefs.resolve(workspace, "attachments/.."))
        assertNull(AttachmentRefs.resolve(workspace, "attachments/../outside.jpg"))
        assertNull(AttachmentRefs.resolve(workspace, "etc/passwd"))
    }
}

package app.claudroid.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths

/**
 * PRoot's `--link2symlink` turns hard-linked files (unzip <-> zipinfo) into symlinks
 * whose targets are absolute host paths under the jail. Renaming `jail.new` over the
 * jail moves the tree out from under those targets; these tests pin the rewrite that
 * keeps the commands usable.
 */
class ToolchainLinksTest {

    private val old = "/data/user/0/app.claudroid/files/engine/jail.new"

    @Test
    fun `both link2symlink spellings are re-rooted`() {
        assertEquals(
            "/jail/usr/bin/.proot.l2s.unzip0001",
            Toolchain.rewriteL2sTarget("$old/usr/bin/.proot.l2s.unzip0001", old, "/jail"),
        )
        assertEquals(
            "/jail/usr/bin/.l2s.unzip0001",
            Toolchain.rewriteL2sTarget("$old/usr/bin/.l2s.unzip0001", old, "/jail"),
        )
    }

    @Test
    fun `only l2s stand-ins are touched`() {
        // A normal file below the old jail is not a hard-link stand-in.
        assertNull(Toolchain.rewriteL2sTarget("$old/usr/bin/git", old, "/jail"))
        // Prefix must end at a path boundary: jail.newer is a different tree.
        assertNull(Toolchain.rewriteL2sTarget("${old}er/usr/bin/.proot.l2s.x0001", old, "/jail"))
        // Relative targets do not point at the host jail.
        assertNull(Toolchain.rewriteL2sTarget("usr/bin/.proot.l2s.x0001", old, "/jail"))
        // Nothing to do when the path did not move.
        assertNull(Toolchain.rewriteL2sTarget("$old/usr/bin/.proot.l2s.x0001", old, old))
    }

    @Test
    fun `rewriting is idempotent`() {
        val moved = Toolchain.rewriteL2sTarget("$old/usr/bin/.proot.l2s.unzip0001", old, "/jail")
        assertEquals("/jail/usr/bin/.proot.l2s.unzip0001", moved)
        assertNull(Toolchain.rewriteL2sTarget(moved!!, old, "/jail"))
    }

    @Test
    fun `a walk re-roots the chain and leaves other links alone`() {
        val root = Files.createTempDirectory("claudroid-l2s").toFile()
        try {
            val new = root.canonicalPath.replace('\\', '/')
            val bin = File(root, "usr/bin").apply { mkdirs() }
            val command = File(bin, "unzip")
            val backing = File(bin, ".proot.l2s.unzip0001")
            val final = File(bin, ".proot.l2s.unzip0001.0002").apply { writeText("binary") }
            Files.createSymbolicLink(command.toPath(), Paths.get("$old/usr/bin/.proot.l2s.unzip0001"))
            Files.createSymbolicLink(backing.toPath(), Paths.get("$old/usr/bin/.proot.l2s.unzip0001.0002"))
            val elsewhere = File(root, "elsewhere")
            Files.createSymbolicLink(elsewhere.toPath(), Paths.get("/opt/other"))
            val relative = File(root, "relative")
            Files.createSymbolicLink(relative.toPath(), Paths.get("usr/bin/unzip"))
            val plain = File(root, "plain")
            Files.createSymbolicLink(plain.toPath(), Paths.get("$old/usr/bin/git"))

            val result = Toolchain.rewriteMovedLinks(root, old, new)

            assertEquals(2, result.rewritten)
            assertEquals(0, result.failed)
            assertEquals(
                "$new/usr/bin/.proot.l2s.unzip0001",
                Files.readSymbolicLink(command.toPath()).toString().replace('\\', '/'),
            )
            assertEquals(
                "$new/usr/bin/.proot.l2s.unzip0001.0002",
                Files.readSymbolicLink(backing.toPath()).toString().replace('\\', '/'),
            )
            // The command resolves to the backing file again.
            assertTrue(Files.isSameFile(command.toPath(), final.toPath()))
            assertEquals("/opt/other", Files.readSymbolicLink(elsewhere.toPath()).toString().replace('\\', '/'))
            assertEquals("usr/bin/unzip", Files.readSymbolicLink(relative.toPath()).toString().replace('\\', '/'))
            assertEquals("$old/usr/bin/git", Files.readSymbolicLink(plain.toPath()).toString().replace('\\', '/'))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `the root repair script skips mounted jails and names every moved path`() {
        val script = Toolchain.l2sRepairScript(
            "/data/adb/claudroid",
            listOf(
                "/data/adb/claudroid.new" to "/data/adb/claudroid",
                "/data/adb/claudroid.old" to "/data/adb/claudroid",
            ),
        )
        assertTrue(script.contains("mounted_under"))
        assertTrue(script.contains("L2S_REPAIR_SKIPPED_MOUNTED"))
        assertTrue(script.contains(".proot.l2s.*|.l2s.*"))
        assertTrue(script.contains("'/data/adb/claudroid.new'|'/data/adb/claudroid.new'/*"))
        assertTrue(script.contains("'/data/adb/claudroid.old'|'/data/adb/claudroid.old'/*"))
        assertTrue(script.contains("echo ${Toolchain.L2S_REPAIR_DONE}"))
    }
}

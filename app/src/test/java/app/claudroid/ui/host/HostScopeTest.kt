package app.claudroid.ui.host

import app.claudroid.data.ChatSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Host scoping is the only thing keeping local and per-host histories apart, so its
 * boundaries are pinned here. An empty host id is the local engine everywhere.
 */
class HostScopeTest {

    @Test
    fun `blank host ids normalize to local`() {
        assertNull(normalizeHostId(null))
        assertNull(normalizeHostId(""))
        assertNull(normalizeHostId("   "))
        assertEquals("host-a", normalizeHostId(" host-a "))
    }

    @Test
    fun `same host ignores surrounding whitespace and treats blank as local`() {
        assertTrue(sameHost(null, ""))
        assertTrue(sameHost("", "  "))
        assertTrue(sameHost("host-a", " host-a "))
        assertFalse(sameHost("host-a", "host-b"))
        assertFalse(sameHost(null, "host-a"))
    }

    @Test
    fun `local scope includes sessions without a host id`() {
        val local = ChatSession(title = "local")
        val legacy = ChatSession(title = "legacy", hostId = "")
        val remote = ChatSession(title = "remote", hostId = "host-a")
        val sessions = listOf(local, legacy, remote)

        assertEquals(listOf(local, legacy), sessionsForHost(sessions, null))
        assertEquals(listOf(local, legacy), sessionsForHost(sessions, "  "))
        assertEquals(listOf(remote), sessionsForHost(sessions, "host-a"))
        assertTrue(sessionsForHost(sessions, "host-b").isEmpty())
    }

    @Test
    fun `cwd label uses the basename and falls back to the host default`() {
        assertEquals("主机默认目录", remoteCwdLabel(null, null))
        assertEquals("主机默认目录", remoteCwdLabel("", "  "))
        assertEquals("project", remoteCwdLabel("/home/me/project", null))
        assertEquals("project", remoteCwdLabel(null, "/home/me/project/"))
        assertEquals("project", remoteCwdLabel(" /srv/project/ ", "/ignored"))
        assertEquals("项目", remoteCwdLabel("C:\\work\\项目", null))
        assertEquals("/", remoteCwdLabel("/", null))
        assertEquals("host", remoteCwdLabel(null, "host"))
    }

    @Test
    fun `parent path stops at the filesystem root`() {
        assertNull(remoteParentPath("/"))
        assertNull(remoteParentPath(""))
        assertNull(remoteParentPath("relative"))
        assertNull(remoteParentPath("C:\\"))
        assertEquals("/", remoteParentPath("/home"))
        assertEquals("/home", remoteParentPath("/home/me"))
        assertEquals("/home/me", remoteParentPath("/home/me/"))
        assertEquals("C:\\", remoteParentPath("C:\\work"))
        assertEquals("C:\\work", remoteParentPath("C:\\work\\project"))
    }

    @Test
    fun `paths stay inside their configured root`() {
        assertTrue(remotePathInside("/home/me/project", "/home/me/project"))
        assertTrue(remotePathInside("/home/me/project/src", "/home/me/project"))
        assertFalse(remotePathInside("/home/me/projects", "/home/me/project"))
        assertFalse(remotePathInside("/home/me", "/home/me/project"))
        assertTrue(remotePathInside("/srv/project", "/"))
        assertTrue(remotePathInside("/", "/"))
        assertTrue(remotePathInside("C:\\work\\app", "C:\\work"))
        assertTrue(remotePathInside("C:\\", "C:\\"))
        assertFalse(remotePathInside("C:\\workspace", "C:\\work"))
    }

    @Test
    fun `phase labels match the status dots`() {
        assertEquals("在线", remotePhaseLabel(app.claudroid.remote.RemotePhase.ONLINE))
        assertEquals("连接中", remotePhaseLabel(app.claudroid.remote.RemotePhase.CONNECTING))
        assertEquals("错误", remotePhaseLabel(app.claudroid.remote.RemotePhase.ERROR))
        assertEquals("离线", remotePhaseLabel(app.claudroid.remote.RemotePhase.OFFLINE))
    }
}

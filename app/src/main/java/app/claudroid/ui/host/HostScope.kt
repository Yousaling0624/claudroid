package app.claudroid.ui.host

import app.claudroid.data.ChatSession
import app.claudroid.remote.RemotePhase

/**
 * The current execution host scopes the app: the drawer and every new chat only
 * show that host's conversations.
 *
 * `null` (or an empty string) always means the local PRoot engine. Sessions written
 * before remote hosts existed have no `hostId`, so they belong to the local scope
 * instead of disappearing from both lists.
 */
fun normalizeHostId(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    return trimmed.ifEmpty { null }
}

fun sameHost(a: String?, b: String?): Boolean =
    normalizeHostId(a) == normalizeHostId(b)

fun sessionsForHost(sessions: List<ChatSession>, hostId: String?): List<ChatSession> {
    val scope = normalizeHostId(hostId)
    return sessions.filter { sameHost(it.hostId, scope) }
}

/** Human label for the connection dot; the dot itself uses the same mapping. */
fun remotePhaseLabel(phase: RemotePhase): String = when (phase) {
    RemotePhase.ONLINE -> "在线"
    RemotePhase.CONNECTING -> "连接中"
    RemotePhase.ERROR -> "错误"
    RemotePhase.OFFLINE -> "离线"
}

/**
 * The working-directory pill shows only the last path segment; the full path is long
 * and the pill has a narrow budget. An unset value means the host's own default.
 */
fun remoteCwdLabel(remoteCwd: String?, defaultCwd: String?): String {
    val path = remoteCwd?.trim()?.takeIf { it.isNotEmpty() }
        ?: defaultCwd?.trim()?.takeIf { it.isNotEmpty() }
        ?: return "主机默认目录"
    val clean = path.trimEnd('/', '\\')
    if (clean.isEmpty()) return path
    val cut = clean.indexOfLast { it == '/' || it == '\\' }
    return clean.substring(cut + 1).ifEmpty { clean }
}

/**
 * Parent directory of an absolute host path, or null at the root.
 *
 * `listFiles` returns entries only, so the picker has to derive the parent itself.
 * The daemon reports POSIX paths on Linux/macOS and backslash paths on Windows;
 * both separators count, and a drive root keeps its separator (`C:\`).
 */
fun remoteParentPath(path: String): String? {
    val clean = path.trim()
    if (clean.isEmpty()) return null
    // A path that ends in a separator is "inside" a directory whose own path is the
    // same text without the trailing separator: the parent of /home/me/ is /home/me.
    val trimmed = clean.trimEnd('/', '\\')
    if (trimmed.isEmpty()) return null
    if (trimmed.length == 2 && trimmed[1] == ':') return null
    if (trimmed != clean) return trimmed
    val cut = clean.indexOfLast { it == '/' || it == '\\' }
    if (cut < 0) return null
    val separator = clean[cut]
    val parent = clean.substring(0, cut)
    return when {
        parent.isEmpty() -> separator.toString()
        parent.length == 2 && parent[1] == ':' -> parent + separator
        else -> parent
    }
}

/**
 * True when [path] is [root] itself or below it. The picker uses this to stop
 * "up" at the allowed workspace roots instead of letting the bridge answer 403.
 */
fun remotePathInside(path: String, root: String): Boolean {
    val target = path.trimEnd('/', '\\')
    val base = root.trimEnd('/', '\\')
    if (base.isEmpty()) {
        // A bare separator root ("/") stays as its separator after trimming; anything
        // under it is inside. An empty root imposes no restriction.
        val separator = root.firstOrNull { it == '/' || it == '\\' } ?: return true
        return target.isEmpty() || path.startsWith(separator)
    }
    // No raw prefix check: it would accept a sibling such as /srv/project2 for the
    // root /srv/project, and the bridge would answer that walk with a 403.
    return target == base ||
        target.startsWith("$base/") ||
        target.startsWith("$base\\")
}


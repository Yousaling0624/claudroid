package app.claudroid.ui.settings.components

import java.net.URI

/**
 * Validation shared by the settings inputs. These live outside the page composables so
 * the rules can be pinned by JVM tests; the UI only renders the returned message.
 */

/**
 * Manual proxy for the CLI (`networkProxy`). Blank means "follow the system proxy";
 * anything else must resolve to an HTTP/HTTPS origin.
 *
 * Mirrors the Flutter validator and [app.claudroid.engine.EngineProxy.normalize]: a bare
 * `host:port` is accepted as `http://host:port` because that is what users type into
 * proxy fields, and the CLI's proxy environment only understands HTTP origins. SOCKS is
 * rejected explicitly instead of being forwarded as a dead environment value.
 */
internal fun validateNetworkProxy(raw: String): String? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    if (text.lowercase().startsWith("socks")) {
        return "只支持 HTTP/HTTPS 代理（Clash 请用混合端口）"
    }
    val withScheme = if ("://" in text) text else "http://$text"
    val uri = runCatching { URI(withScheme) }.getOrNull()
        ?: return "请填写 http://主机:端口"
    val scheme = uri.scheme?.lowercase()
    if (scheme != "http" && scheme != "https") return "请填写 http://主机:端口"
    if (uri.host.isNullOrBlank()) return "请填写 http://主机:端口"
    if (uri.port != -1 && uri.port !in 1..65535) return "端口需在 1-65535 之间"
    return null
}

/**
 * What the engine page shows for a stored proxy. Credentials stay out of the row so a
 * shoulder-surfer does not read the password from a settings list; the edit dialog still
 * shows the raw value.
 */
internal fun networkProxyLabel(proxy: String): String {
    val text = proxy.trim()
    return when {
        text.isEmpty() -> "自动（跟随系统）"
        '@' in text -> "已设置（含凭据）"
        else -> text
    }
}

/**
 * Claude working directory (`claudeWorkDir`). Despite the name it is a path relative to
 * the active workspace, not an absolute container path: [app.claudroid.core.ClaudeWorkDir]
 * maps anything with a leading `/` (or a Windows drive prefix) back to the workspace root,
 * which would silently ignore what the user typed. Blank means `/work` (the workspace
 * root). Double and trailing slashes are harmless because the resolver normalizes them.
 */
internal fun validateClaudeWorkDir(raw: String): String? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    if (text.startsWith("/") || text.startsWith("\\")) {
        return "请填写工作区内的相对路径，不要以 / 开头"
    }
    if (DRIVE_PREFIX.containsMatchIn(text)) {
        return "请填写工作区内的相对路径，不要使用盘符"
    }
    val segments = text.replace('\\', '/')
        .split('/')
        .filter { it.isNotEmpty() && it != "." }
    if (segments.any { it == ".." }) return "路径不能包含 .."
    return null
}

private val DRIVE_PREFIX = Regex("^[A-Za-z]:")

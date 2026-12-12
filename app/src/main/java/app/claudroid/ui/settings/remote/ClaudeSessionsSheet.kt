package app.claudroid.ui.settings.remote

import android.content.res.Configuration
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.remote.ClaudeSessionImport
import app.claudroid.remote.ClaudeSessionSummary
import app.claudroid.remote.RemoteException
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Lists the host's Claude Code transcripts and imports one as a local remote-bound
 * session. Import is also "continue": the existing `(hostId, claudeSessionId)` row
 * is refreshed in place instead of creating a duplicate.
 */
@Composable
internal fun ClaudeSessionsSheet(
    container: AppContainer,
    hostId: String,
    hostName: String,
    onDismiss: () -> Unit,
    onImported: (sessionId: String, title: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var sessions by remember { mutableStateOf<List<ClaudeSessionSummary>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var importingId by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<RemoteNotice?>(null) }

    fun load() {
        if (loading && sessions.isNotEmpty()) return
        loading = true
        error = null
        notice = null
        scope.launch {
            try {
                sessions = container.remote.claudeSessions(hostId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                error = e.message?.takeIf { it.isNotBlank() }
                    ?: "读取主机会话失败，请检查隧道与网络后重试。"
            } catch (e: Throwable) {
                error = "读取主机会话失败，请检查隧道与网络后重试。"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(hostId) { load() }

    fun import(summary: ClaudeSessionSummary) {
        if (importingId != null) return
        importingId = summary.id
        notice = null
        scope.launch {
            try {
                val detail = container.remote.claudeSession(hostId, summary.id)
                val existing = container.sessions.sessions.value.firstOrNull {
                    it.hostId == hostId && it.claudeSessionId == detail.id
                }
                val session = ClaudeSessionImport.build(
                    hostId = hostId,
                    detail = detail,
                    existing = existing,
                    now = System.currentTimeMillis(),
                )
                container.sessions.upsert(session)
                container.chatOrNull(session.id)?.reloadIfIdle()
                onImported(session.id, session.title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalStateException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() } ?: "这个会话没有可导入的消息。",
                    RemoteNotice.Tone.Danger,
                )
            } catch (e: RemoteException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() } ?: "导入失败，请检查隧道与网络后重试。",
                    RemoteNotice.Tone.Danger,
                )
            } catch (e: Throwable) {
                notice = RemoteNotice("导入失败，请检查隧道与网络后重试。", RemoteNotice.Tone.Danger)
            } finally {
                importingId = null
            }
        }
    }

    ClaudeSessionsContent(
        hostName = hostName,
        sessions = sessions,
        loading = loading,
        error = error,
        importingId = importingId,
        notice = notice,
        onRetry = ::load,
        onPick = ::import,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun ClaudeSessionsContent(
    hostName: String,
    sessions: List<ClaudeSessionSummary>,
    loading: Boolean,
    error: String?,
    importingId: String?,
    notice: RemoteNotice?,
    onRetry: () -> Unit,
    onPick: (ClaudeSessionSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = ClaudroidTheme.spacing
    RemoteSheet(
        title = "主机上的 Claude 会话",
        subtitle = "$hostName · 共 ${sessions.size} 条",
        onDismiss = onDismiss,
    ) {
        when {
            loading -> SettingsNote("正在读取主机上的 Claude 会话…")
            error != null -> {
                SettingsNote(error, tone = SettingsNoteTone.Danger)
                RemoteTextAction("重试", onRetry)
            }
            sessions.isEmpty() -> SettingsNote("主机上没有找到 Claude 会话。")
            else -> SettingsCard {
                sessions.forEach { session ->
                    SettingsItem(
                        title = session.title.ifBlank { "Claude 会话" },
                        subtitle = sessionSubtitle(session),
                        icon = AppIcons.Sparkle,
                        value = if (importingId == session.id) "导入中" else null,
                        enabled = importingId == null,
                        onClick = { onPick(session) },
                    )
                }
            }
        }
        notice?.let {
            SettingsNote(it.text, tone = it.tone.toNoteTone())
        }
        Spacer(Modifier.height(spacing.xs))
        SettingsNote(
            "导入后会在本机创建远程会话；再次导入同一主机上的同一会话会刷新内容，" +
                "不会重复创建。",
        )
    }
}

private fun sessionSubtitle(session: ClaudeSessionSummary): String {
    val parts = buildList {
        remoteBasename(session.cwd).takeIf { it.isNotEmpty() }?.let { add(it) }
        remoteSessionTimeLabel(session.updatedAt).takeIf { it.isNotEmpty() }?.let { add(it) }
        if (session.size > 0) add(remoteByteLabel(session.size))
    }
    return parts.joinToString(" · ")
}

private fun RemoteNotice.Tone.toNoteTone(): SettingsNoteTone = when (this) {
    RemoteNotice.Tone.Neutral -> SettingsNoteTone.Neutral
    RemoteNotice.Tone.Success -> SettingsNoteTone.Success
    RemoteNotice.Tone.Danger -> SettingsNoteTone.Danger
}

@Preview(
    name = "主机 Claude 会话 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "主机 Claude 会话 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun ClaudeSessionsPreview() {
    GlassPreviewHost {
        ClaudeSessionsContent(
            hostName = "开发机",
            sessions = listOf(
                ClaudeSessionSummary(
                    id = "cli-1",
                    cwd = "/home/dev/project",
                    title = "重写设置首页",
                    updatedAt = 1_800_000_000_000L,
                    size = 48_000,
                    model = "claude-sonnet-5-5",
                ),
                ClaudeSessionSummary(
                    id = "cli-2",
                    cwd = "/srv/projects/api",
                    title = "排查隧道超时",
                    updatedAt = 1_799_990_000_000L,
                    size = 12_800,
                ),
            ),
            loading = false,
            error = null,
            importingId = null,
            notice = null,
            onRetry = {},
            onPick = {},
            onDismiss = {},
        )
    }
}

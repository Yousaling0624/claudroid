package app.claudroid.ui.settings.remote

import android.content.res.Configuration
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.core.WorkspaceEntry
import app.claudroid.core.WorkspaceFiles
import app.claudroid.remote.RemoteException
import app.claudroid.remote.RemoteFileEntry
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.host.remoteParentPath
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Read-only browser over a host's allowed roots. Files are downloaded into the
 * cacheDir share area first; opening and sharing reuse the workspace MIME map.
 */
@Composable
fun RemoteFilesPage(
    container: AppContainer,
    hostId: String,
    onBack: () -> Unit,
) {
    val state by container.remote.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var resolvedHost by remember(hostId) { mutableStateOf<RemoteHostProfile?>(null) }
    var resolving by remember(hostId) { mutableStateOf(true) }
    var path by rememberSaveable(hostId) { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<RemoteFileEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<RemoteNotice?>(null) }
    var busyPath by remember { mutableStateOf<String?>(null) }
    var generation by remember { mutableIntStateOf(0) }
    // Composition-scoped, not saveable: after process death the entries are gone, so
    // the page must load the saved path again instead of restoring a "started" flag
    // with nothing on screen.
    var started by remember(hostId) { mutableStateOf(false) }

    LaunchedEffect(hostId) {
        resolvedHost = container.remote.host(hostId)
        resolving = false
    }

    val host = state.hosts.firstOrNull { it.id == hostId } ?: resolvedHost

    fun load(target: String?) {
        val generationAtStart = ++generation
        val effective = target ?: path
        if (effective.isNotBlank()) path = effective
        loading = true
        error = null
        notice = null
        scope.launch {
            try {
                val result = container.remote.listFiles(hostId, effective)
                if (generationAtStart != generation) return@launch
                entries = result
                loading = false
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                if (generationAtStart != generation) return@launch
                error = e.message?.takeIf { it.isNotBlank() }
                    ?: "读取目录失败，请检查隧道与网络后重试。"
                loading = false
            } catch (e: Throwable) {
                if (generationAtStart != generation) return@launch
                error = "读取目录失败，请检查隧道与网络后重试。"
                loading = false
            }
        }
    }

    LaunchedEffect(host?.id) {
        if (host != null && !started) {
            started = true
            val initial = host.defaultCwd.trim().ifBlank { host.workspaceRoots.firstOrNull().orEmpty() }
            load(initial)
        }
    }

    fun download(entry: RemoteFileEntry, share: Boolean) {
        if (busyPath != null) return
        busyPath = entry.path
        notice = null
        scope.launch {
            try {
                val file = container.remote.download(hostId, entry.path)
                val workspaceEntry = WorkspaceEntry(
                    file = file,
                    name = entry.name,
                    kind = WorkspaceFiles.kindOf(file),
                    size = file.length(),
                    modifiedAt = file.lastModified(),
                )
                val result = if (share) {
                    shareRemoteFile(context, workspaceEntry)
                } else {
                    openRemoteFile(context, workspaceEntry)
                }
                result.onFailure {
                    notice = RemoteNotice(
                        if (share) {
                            "无法分享该文件，请确认设备上有可分享的应用后重试。"
                        } else {
                            "没有能打开该文件的应用，可尝试分享。"
                        },
                        RemoteNotice.Tone.Danger,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "下载失败，请检查隧道与网络后重试。",
                    RemoteNotice.Tone.Danger,
                )
            } catch (e: Throwable) {
                notice = RemoteNotice("下载失败，请检查隧道与网络后重试。", RemoteNotice.Tone.Danger)
            } finally {
                busyPath = null
            }
        }
    }

    if (host == null) {
        SettingsScaffold(title = "主机文件", onBack = onBack) {
            SettingsNote(
                if (resolving) "正在读取主机…" else "这台主机已被删除。",
                tone = if (resolving) SettingsNoteTone.Neutral else SettingsNoteTone.Danger,
            )
        }
        return
    }

    RemoteFilesContent(
        hostName = remoteHostDisplayName(host),
        path = path,
        entries = entries,
        loading = loading,
        error = error,
        busyPath = busyPath,
        notice = notice,
        onBack = onBack,
        onRefresh = { load(null) },
        onOpenDir = { load(it) },
        onOpenFile = { download(it, share = false) },
        onShareFile = { download(it, share = true) },
    )
}

@Composable
internal fun RemoteFilesContent(
    hostName: String,
    path: String,
    entries: List<RemoteFileEntry>,
    loading: Boolean,
    error: String?,
    busyPath: String?,
    notice: RemoteNotice?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenDir: (String) -> Unit,
    onOpenFile: (RemoteFileEntry) -> Unit,
    onShareFile: (RemoteFileEntry) -> Unit,
) {
    val spacing = ClaudroidTheme.spacing
    val parent = remoteParentPath(path)
    val sorted = remember(entries) {
        entries.sortedWith(
            compareByDescending<RemoteFileEntry> { it.isDir }
                .thenBy { it.name.lowercase(Locale.ROOT) },
        )
    }

    SettingsScaffold(
        title = "主机文件 · $hostName",
        subtitle = "只读浏览主机允许的目录；打开或分享会先下载到本机缓存。",
        onBack = onBack,
    ) {
        SettingsSection("位置") {
            SettingsCard {
                SettingsItem(
                    title = "当前目录",
                    subtitle = path.ifBlank { "主机默认目录" },
                    icon = AppIcons.Folder,
                    trailing = {
                        RemoteTextAction("刷新", onRefresh, enabled = !loading)
                    },
                )
                if (parent != null) {
                    SettingsItem(
                        title = "上一级",
                        subtitle = parent,
                        icon = AppIcons.Back,
                        enabled = !loading,
                        onClick = { onOpenDir(parent) },
                    )
                }
            }
        }

        when {
            loading -> SettingsNote("正在读取目录…")
            error != null -> SettingsNote(
                "$error\n检查隧道与网络后点「刷新」重试。",
                tone = SettingsNoteTone.Danger,
            )
        }

        SettingsSection("目录内容") {
            if (!loading && error == null) {
                if (sorted.isEmpty()) {
                    SettingsNote("这个目录是空的。")
                } else {
                    SettingsCard {
                        sorted.forEach { entry ->
                            if (entry.isDir) {
                                SettingsItem(
                                    title = entry.name,
                                    icon = AppIcons.Folder,
                                    enabled = busyPath == null && !loading,
                                    onClick = { onOpenDir(entry.path) },
                                )
                            } else {
                                SettingsItem(
                                    title = entry.name,
                                    subtitle = fileSubtitle(entry),
                                    icon = AppIcons.File,
                                    enabled = busyPath == null,
                                    onClick = { onOpenFile(entry) },
                                    trailing = {
                                        RemoteTextAction(
                                            if (busyPath == entry.path) "下载中" else "分享",
                                            onClick = { onShareFile(entry) },
                                            enabled = busyPath == null,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        notice?.let {
            SettingsNote(it.text, tone = it.tone.toNoteTone())
        }
        SettingsNote("只能浏览主机配置里允许的目录。打开或分享会先下载到本机缓存。")
        Spacer(Modifier.height(spacing.xs))
    }
}

private fun fileSubtitle(entry: RemoteFileEntry): String {
    val size = if (entry.size <= 0) "空文件" else remoteByteLabel(entry.size)
    return "$size · ${remoteFileTime(entry.mtimeMs.toLong())}"
}

private fun RemoteNotice.Tone.toNoteTone(): SettingsNoteTone = when (this) {
    RemoteNotice.Tone.Neutral -> SettingsNoteTone.Neutral
    RemoteNotice.Tone.Success -> SettingsNoteTone.Success
    RemoteNotice.Tone.Danger -> SettingsNoteTone.Danger
}

@Preview(
    name = "主机文件 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "主机文件 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun RemoteFilesPreview() {
    GlassPreviewHost {
        RemoteFilesContent(
            hostName = "开发机",
            path = "/home/dev/project",
            entries = listOf(
                RemoteFileEntry(name = "docs", path = "/home/dev/project/docs", isDir = true),
                RemoteFileEntry(
                    name = "README.md",
                    path = "/home/dev/project/README.md",
                    size = 12_400,
                    mtimeMs = 1_800_000_000_000.0,
                ),
                RemoteFileEntry(
                    name = "build.log",
                    path = "/home/dev/project/build.log",
                    size = 2_400_000,
                    mtimeMs = 1_799_990_000_000.0,
                ),
            ),
            loading = false,
            error = null,
            busyPath = null,
            notice = null,
            onBack = {},
            onRefresh = {},
            onOpenDir = {},
            onOpenFile = {},
            onShareFile = {},
        )
    }
}

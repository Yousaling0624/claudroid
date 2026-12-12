package app.claudroid.ui.settings.remote

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.remote.RemoteException
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteRuntime
import app.claudroid.remote.RemoteTunnelStatus
import app.claudroid.ui.components.GhostButton
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.SettingsGlassDialog
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.SettingsType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Host list and entry point for every remote action. The actual pairing form lives
 * in [AddHostSheet]; detail and file routes are supplied by the settings shell.
 */
@Composable
fun RemoteHostsPage(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenHost: (hostId: String) -> Unit,
    onOpenFiles: (hostId: String) -> Unit,
) {
    val state by container.remote.state.collectAsState()
    val scope = rememberCoroutineScope()
    val frostedState = rememberPageGlass()

    // RemoteHostManager loads asynchronously at app start; make sure a page opened
    // before that finishes still sees the pairings from hosts.json.
    LaunchedEffect(Unit) { container.remote.load() }
    var showAdd by rememberSaveable { mutableStateOf(false) }
    var actionHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var busyHostId by remember { mutableStateOf<String?>(null) }
    var busyLabel by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<RemoteNotice?>(null) }

    fun runAction(host: RemoteHostProfile, label: String, block: suspend () -> RemoteNotice) {
        if (busyHostId != null) return
        busyHostId = host.id
        busyLabel = label
        notice = null
        scope.launch {
            try {
                notice = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() }
                        ?: "${label}失败，请检查网络与隧道后重试。",
                    RemoteNotice.Tone.Danger,
                )
            } catch (e: Throwable) {
                notice = RemoteNotice("${label}失败，请检查网络与隧道后重试。", RemoteNotice.Tone.Danger)
            } finally {
                busyHostId = null
                busyLabel = null
            }
        }
    }

    fun setDefault(host: RemoteHostProfile) {
        val isDefault = state.defaultHostId == host.id
        runAction(host, "切换默认主机") {
            container.remote.setDefault(if (isDefault) null else host.id)
            RemoteNotice(
                if (isDefault) {
                    "已切回本机：会话与设置恢复为本机"
                } else {
                    "已切换到「${remoteHostDisplayName(host)}」：会话与设置跟随这台主机"
                },
                RemoteNotice.Tone.Success,
            )
        }
    }

    fun test(host: RemoteHostProfile) {
        runAction(host, "测试连接") {
            val health = container.remote.test(host.id)
            val parts = buildList {
                add(health.hostName.ifBlank { remoteHostDisplayName(host) })
                if (health.daemonVersion.isNotBlank()) add("daemon ${health.daemonVersion}")
                health.claudeVersion?.takeIf { it.isNotBlank() }?.let { add("Claude $it") }
            }
            RemoteNotice("连接成功：${parts.joinToString(" · ")}", RemoteNotice.Tone.Success)
        }
    }

    fun rename(host: RemoteHostProfile, newName: String) {
        runAction(host, "重命名主机") {
            container.remote.updateHost(
                id = host.id,
                name = newName,
                baseUrl = null,
                accessClientId = null,
                accessSecret = null,
            )
            RemoteNotice("已重命名", RemoteNotice.Tone.Success)
        }
    }

    fun remove(host: RemoteHostProfile) {
        runAction(host, "删除主机") {
            container.remote.remove(host.id)
            RemoteNotice("已删除「${remoteHostDisplayName(host)}」", RemoteNotice.Tone.Success)
        }
    }

    val actionHost = state.hosts.firstOrNull { it.id == actionHostId }
    val renameHost = state.hosts.firstOrNull { it.id == renameHostId }
    val deleteHost = state.hosts.firstOrNull { it.id == deleteHostId }

    Box(Modifier.fillMaxSize()) {
        HostsPageContent(
            hosts = state.hosts,
            defaultHostId = state.defaultHostId,
            runtime = state.runtime,
            busyHostId = busyHostId,
            busyLabel = busyLabel,
            notice = notice,
            onBack = onBack,
            onOpenHost = onOpenHost,
            onActions = { actionHostId = it.id },
            onAdd = { showAdd = true },
        )

        if (actionHost != null) {
            HostActionsSheet(
                host = actionHost,
                isDefault = state.defaultHostId == actionHost.id,
                onDismiss = { actionHostId = null },
                onSetDefault = {
                    actionHostId = null
                    setDefault(actionHost)
                },
                onTest = {
                    actionHostId = null
                    test(actionHost)
                },
                onRename = {
                    actionHostId = null
                    renameHostId = actionHost.id
                },
                onOpenFiles = {
                    actionHostId = null
                    onOpenFiles(actionHost.id)
                },
                onDelete = {
                    actionHostId = null
                    deleteHostId = actionHost.id
                },
            )
        }

        if (showAdd) {
            AddHostSheet(
                container = container,
                onDismiss = { showAdd = false },
                onPaired = { hostId ->
                    showAdd = false
                    notice = RemoteNotice("主机已添加", RemoteNotice.Tone.Success)
                    onOpenHost(hostId)
                },
            )
        }

        if (renameHost != null) {
            var renameText by rememberSaveable(renameHost.id) { mutableStateOf(renameHost.name) }
            SettingsGlassDialog(
                title = "重命名主机",
                message = "只修改手机上的显示名称，不会改动主机配置。",
                onDismiss = { renameHostId = null },
                frostedState = frostedState,
            ) {
                SettingsInput(
                    label = "显示名称",
                    value = renameText,
                    onValueChange = { renameText = it.take(40) },
                    singleLine = true,
                )
                Spacer(Modifier.height(ClaudroidTheme.spacing.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GhostButton("取消", { renameHostId = null })
                    Spacer(Modifier.width(ClaudroidTheme.spacing.xs))
                    PrimaryButton(
                        "保存",
                        {
                            renameHostId = null
                            rename(renameHost, renameText.trim())
                        },
                        enabled = renameText.isNotBlank() && busyHostId == null,
                    )
                }
            }
        }

        if (deleteHost != null) {
            RemoteConfirmDialog(
                title = "删除远程主机？",
                message = "会删除本机保存的「${remoteHostDisplayName(deleteHost)}」设备令牌，" +
                    "并停止正在进行的远程回合。主机上的 Claude 配置与文件不受影响。",
                confirmLabel = "删除",
                destructive = true,
                frostedState = frostedState,
                onDismiss = { deleteHostId = null },
                onConfirm = {
                    deleteHostId = null
                    remove(deleteHost)
                },
            )
        }
    }
}

/** Stateless list body, shared by the page and its light/dark previews. */
@Composable
internal fun HostsPageContent(
    hosts: List<RemoteHostProfile>,
    defaultHostId: String?,
    runtime: Map<String, RemoteRuntime>,
    busyHostId: String?,
    busyLabel: String?,
    notice: RemoteNotice?,
    onBack: () -> Unit,
    onOpenHost: (String) -> Unit,
    onActions: (RemoteHostProfile) -> Unit,
    onAdd: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    SettingsScaffold(
        title = "远程主机",
        subtitle = "主机运行 claudroid-bridge，Claude Code 与登录态都在主机上；手机只负责界面与确认。",
        onBack = onBack,
    ) {
        SettingsSection(
            title = "已配对",
            description = "远程会话只使用主机自己的 Claude 登录、API Key 与模型配置。",
        ) {
            if (hosts.isEmpty()) {
                SettingsNote("还没有远程主机。先在主机上启动 claudroid-bridge，再点「添加远程主机」。")
            }
            SettingsCard {
                hosts.forEach { host ->
                    val phase = runtime[host.id]?.phase ?: RemotePhase.OFFLINE
                    val isDefault = defaultHostId == host.id
                    SettingsItem(
                        title = remoteHostDisplayName(host),
                        subtitle = host.baseUrl,
                        icon = AppIcons.Globe,
                        onClick = { onOpenHost(host.id) },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (busyHostId == host.id && busyLabel != null) {
                                    Text(
                                        "$busyLabel…",
                                        style = SettingsType.rowSubtitle,
                                        color = colors.textTertiary,
                                        maxLines = 1,
                                    )
                                } else {
                                    RemotePhaseLine(phase)
                                }
                                if (isDefault) {
                                    Spacer(Modifier.width(spacing.xxs))
                                    Text(
                                        "当前",
                                        style = SettingsType.rowSubtitle,
                                        color = colors.accent,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(spacing.xs))
                                RemoteTextAction("操作", onClick = { onActions(host) })
                            }
                        },
                    )
                }
                SettingsItem(
                    title = "添加远程主机",
                    subtitle = "扫码配对，或手动填写地址与 8 位配对码",
                    icon = AppIcons.Plus,
                    onClick = onAdd,
                )
            }
        }

        notice?.let {
            SettingsNote(it.text, tone = it.tone.toNoteTone())
        }

        SettingsNote(
            "主机 token 由 Android Keystore 加密保存在本机，不会进入备份、日志或界面。" +
                "远程会话不使用手机上的 API Key、Base URL 或代理设置。",
        )
    }
}

private fun RemoteNotice.Tone.toNoteTone(): SettingsNoteTone = when (this) {
    RemoteNotice.Tone.Neutral -> SettingsNoteTone.Neutral
    RemoteNotice.Tone.Success -> SettingsNoteTone.Success
    RemoteNotice.Tone.Danger -> SettingsNoteTone.Danger
}

/** Row overflow actions; a sheet keeps the list row itself aligned to one height. */
@Composable
private fun HostActionsSheet(
    host: RemoteHostProfile,
    isDefault: Boolean,
    onDismiss: () -> Unit,
    onSetDefault: () -> Unit,
    onTest: () -> Unit,
    onRename: () -> Unit,
    onOpenFiles: () -> Unit,
    onDelete: () -> Unit,
) {
    RemoteSheet(
        title = remoteHostDisplayName(host),
        subtitle = host.baseUrl,
        onDismiss = onDismiss,
    ) {
        SettingsCard {
            SettingsItem(
                title = if (isDefault) "切回本机" else "设为当前主机",
                subtitle = if (isDefault) "会话与设置恢复为本机" else "会话与设置跟随这台主机",
                icon = AppIcons.Check,
                onClick = onSetDefault,
            )
            SettingsItem(
                title = "测试连接",
                subtitle = "读取主机的健康状态与版本",
                icon = AppIcons.Refresh,
                onClick = onTest,
            )
            SettingsItem(
                title = "重命名",
                subtitle = "只改手机上的显示名称",
                icon = AppIcons.Edit,
                onClick = onRename,
            )
            SettingsItem(
                title = "浏览主机文件",
                subtitle = "只读浏览主机允许的目录",
                icon = AppIcons.Folder,
                onClick = onOpenFiles,
            )
            SettingsItem(
                title = "删除这台主机",
                subtitle = "只删除本机保存的设备令牌，不触碰主机端数据",
                icon = AppIcons.Trash,
                destructive = true,
                onClick = onDelete,
            )
        }
    }
}

private fun previewHost(
    id: String,
    name: String,
    baseUrl: String,
    hostName: String,
    permissionMode: String = "auto",
): RemoteHostProfile = RemoteHostProfile(
    id = id,
    name = name,
    baseUrl = baseUrl,
    tokenSealed = "",
    hostName = hostName,
    platform = "linux x64",
    protocol = 1,
    lastSeenAt = 1_800_000_000_000L,
    defaultCwd = "/home/dev/project",
    workspaceRoots = listOf("/home/dev"),
    tunnel = RemoteTunnelStatus(mode = "quick", state = "up", url = "https://demo.trycloudflare.com"),
    permissionMode = permissionMode,
)

@Preview(name = "远程主机列表 · 浅色", widthDp = 360, heightDp = 520, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "远程主机列表 · 深色", widthDp = 360, heightDp = 520, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HostsPagePreview() {
    GlassPreviewHost {
        HostsPageContent(
            hosts = listOf(
                previewHost("h1", "开发机", "https://claude.example.com", "devbox"),
                previewHost("h2", "办公室主机", "http://192.168.1.5:8787", "office"),
            ),
            defaultHostId = "h1",
            runtime = mapOf(
                "h1" to RemoteRuntime(RemotePhase.ONLINE),
                "h2" to RemoteRuntime(RemotePhase.ERROR, "与主机的连接已断开，正在重连…"),
            ),
            busyHostId = null,
            busyLabel = null,
            notice = null,
            onBack = {},
            onOpenHost = {},
            onActions = {},
            onAdd = {},
        )
    }
}

package app.claudroid.ui.settings.remote

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.remote.RemoteClient
import app.claudroid.remote.RemoteException
import app.claudroid.remote.RemoteHealth
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePermissionModes
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteRuntime
import app.claudroid.remote.RemoteTunnelStatus
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.WarmSwitch
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsDropdown
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsOption
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Local edit buffer for the detail form; secret is replacement-only, never read back. */
internal data class HostDetailDraft(
    val name: String = "",
    val baseUrl: String = "",
    val accessClientId: String = "",
    val accessSecret: String = "",
    val showSecret: Boolean = false,
)

/**
 * One host: live status, execution mode, tunnel, Access credentials and destructive
 * maintenance. The sealed host token is never displayed or editable.
 */
@Composable
fun RemoteHostDetailPage(
    container: AppContainer,
    hostId: String,
    onBack: () -> Unit,
    onOpenFiles: (hostId: String) -> Unit,
    onOpenSession: (sessionId: String) -> Unit = {},
) {
    val state by container.remote.state.collectAsState()
    val scope = rememberCoroutineScope()
    val frostedState = rememberPageGlass()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var resolving by remember(hostId) { mutableStateOf(true) }
    var notice by remember { mutableStateOf<RemoteNotice?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var busyAction by remember { mutableStateOf<String?>(null) }
    var showSessions by rememberSaveable { mutableStateOf(false) }
    var showDelete by rememberSaveable { mutableStateOf(false) }
    var nameDraft by rememberSaveable(hostId) { mutableStateOf("") }
    var baseUrlDraft by rememberSaveable(hostId) { mutableStateOf("") }
    var clientIdDraft by rememberSaveable(hostId) { mutableStateOf("") }
    var secretDraft by rememberSaveable(hostId) { mutableStateOf("") }
    var showSecret by rememberSaveable(hostId) { mutableStateOf(false) }
    var draftsLoaded by rememberSaveable(hostId) { mutableStateOf(false) }

    LaunchedEffect(hostId) {
        container.remote.host(hostId)
        resolving = false
        // Flutter refreshes the tunnel once on open: a host-side config change is
        // not pushed to a phone that is not running a turn. Failure stays silent;
        // the stored profile still has the last known tunnel status.
        try {
            container.remote.tunnel(hostId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
        }
    }

    val host = state.hosts.firstOrNull { it.id == hostId }
    LaunchedEffect(host?.id) {
        if (host != null && !draftsLoaded) {
            nameDraft = host.name
            baseUrlDraft = host.baseUrl
            clientIdDraft = host.accessClientId
            draftsLoaded = true
        }
    }

    if (host == null) {
        SettingsScaffold(title = "主机", onBack = onBack) {
            SettingsNote(
                if (resolving) "正在读取主机…" else "这台主机已被删除。",
                tone = if (resolving) SettingsNoteTone.Neutral else SettingsNoteTone.Danger,
            )
        }
        return
    }

    fun run(action: String, block: suspend () -> RemoteNotice) {
        if (busyAction != null) return
        busyAction = action
        notice = null
        scope.launch {
            try {
                notice = block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() } ?: "操作失败，请检查网络与隧道后重试。",
                    RemoteNotice.Tone.Danger,
                )
            } catch (e: Throwable) {
                notice = RemoteNotice("操作失败，请检查网络与隧道后重试。", RemoteNotice.Tone.Danger)
            } finally {
                busyAction = null
            }
        }
    }

    fun save() {
        val rawUrl = baseUrlDraft.trim()
        if (rawUrl.isBlank()) {
            formError = "主机地址不能为空"
            return
        }
        val normalized = try {
            RemoteClient.normalizeBaseUrl(rawUrl)
        } catch (e: RemoteException) {
            formError = e.message ?: "主机地址格式不正确"
            return
        }
        formError = null
        run("save") {
            container.remote.updateHost(
                id = hostId,
                name = nameDraft.trim(),
                baseUrl = normalized,
                accessClientId = clientIdDraft.trim(),
                accessSecret = secretDraft.takeIf { it.isNotBlank() },
            )
            secretDraft = ""
            RemoteNotice("已保存", RemoteNotice.Tone.Success)
        }
    }

    fun setDefault() {
        run("default") {
            val isDefault = state.defaultHostId == hostId
            container.remote.setDefault(if (isDefault) null else hostId)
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

    fun test() {
        run("test") {
            val health = container.remote.test(hostId)
            val parts = buildList {
                add(health.hostName.ifBlank { remoteHostDisplayName(host) })
                if (health.daemonVersion.isNotBlank()) add("daemon ${health.daemonVersion}")
                health.claudeVersion?.takeIf { it.isNotBlank() }?.let { add("Claude $it") }
            }
            RemoteNotice("连接成功：${parts.joinToString(" · ")}", RemoteNotice.Tone.Success)
        }
    }

    fun tunnel(action: String) {
        run("tunnel") {
            container.remote.tunnel(hostId, action)
            RemoteNotice(
                when (action) {
                    "start" -> "正在开启隧道"
                    "stop" -> "隧道已停止"
                    "restart" -> "正在重启隧道"
                    else -> "隧道状态已刷新"
                },
                RemoteNotice.Tone.Success,
            )
        }
    }

    fun refreshTunnel() {
        run("tunnel") {
            container.remote.tunnel(hostId)
            RemoteNotice("隧道状态已刷新", RemoteNotice.Tone.Success)
        }
    }

    fun copyTunnelUrl(url: String) {
        if (url.isBlank()) return
        clipboard.setText(AnnotatedString(url))
        notice = RemoteNotice("已复制隧道地址", RemoteNotice.Tone.Success)
    }

    fun openTunnelUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            notice = RemoteNotice(
                "没有能打开该地址的应用，可复制后在浏览器中打开。",
                RemoteNotice.Tone.Danger,
            )
        }
    }

    fun clearSecret() {
        run("secret") {
            container.remote.updateHost(
                id = hostId,
                name = null,
                baseUrl = null,
                accessClientId = null,
                accessSecret = "",
            )
            secretDraft = ""
            RemoteNotice("已清除 Access Secret", RemoteNotice.Tone.Success)
        }
    }

    fun renamePermission(mode: String) {
        if (mode == host.permissionMode) return
        run("permission") {
            container.remote.updateHost(
                id = hostId,
                name = null,
                baseUrl = null,
                accessClientId = null,
                accessSecret = null,
                permissionMode = mode,
            )
            RemoteNotice("权限模式已更新", RemoteNotice.Tone.Success)
        }
    }

    fun delete() {
        if (busyAction != null) return
        busyAction = "delete"
        notice = null
        scope.launch {
            try {
                container.remote.remove(hostId)
                // Leave only after the token and runtime are gone; navigating away
                // first would cancel this page's composition scope mid-request.
                onBack()
            } catch (e: CancellationException) {
                throw e
            } catch (e: RemoteException) {
                notice = RemoteNotice(
                    e.message?.takeIf { it.isNotBlank() } ?: "删除失败，请检查网络后重试。",
                    RemoteNotice.Tone.Danger,
                )
                busyAction = null
            } catch (e: Throwable) {
                notice = RemoteNotice("删除失败，请检查网络后重试。", RemoteNotice.Tone.Danger)
                busyAction = null
            }
        }
    }

    HostDetailContent(
        host = host,
        runtime = state.runtime[hostId] ?: RemoteRuntime(),
        isDefault = state.defaultHostId == hostId,
        busyAction = busyAction,
        notice = notice,
        formError = formError,
        draft = HostDetailDraft(
            name = nameDraft,
            baseUrl = baseUrlDraft,
            accessClientId = clientIdDraft,
            accessSecret = secretDraft,
            showSecret = showSecret,
        ),
        onBack = onBack,
        onDraftChange = { next ->
            nameDraft = next.name.take(40)
            baseUrlDraft = next.baseUrl.take(2048)
            clientIdDraft = next.accessClientId.take(2048)
            secretDraft = next.accessSecret.take(4096)
            showSecret = next.showSecret
        },
        onSave = ::save,
        onClearSecret = ::clearSecret,
        onTest = ::test,
        onSetDefault = ::setDefault,
        onPermissionMode = ::renamePermission,
        onTunnel = ::tunnel,
        onRefreshTunnel = ::refreshTunnel,
        onCopyTunnelUrl = { copyTunnelUrl(it) },
        onOpenTunnelUrl = { openTunnelUrl(it) },
        onOpenFiles = { onOpenFiles(hostId) },
        onOpenSessions = { showSessions = true },
        onDelete = { showDelete = true },
    )

    if (showSessions) {
        ClaudeSessionsSheet(
            container = container,
            hostId = hostId,
            hostName = remoteHostDisplayName(host),
            onDismiss = { showSessions = false },
            onImported = { sessionId, title ->
                showSessions = false
                notice = RemoteNotice("已导入「$title」", RemoteNotice.Tone.Success)
                onOpenSession(sessionId)
            },
        )
    }

    if (showDelete) {
        RemoteConfirmDialog(
            title = "删除远程主机？",
            message = "会删除本机保存的「${remoteHostDisplayName(host)}」设备令牌，" +
                "并停止正在进行的远程回合。主机上的 Claude 配置与文件不受影响。",
            confirmLabel = "删除",
            destructive = true,
            frostedState = frostedState,
            onDismiss = { showDelete = false },
            onConfirm = {
                showDelete = false
                delete()
            },
        )
    }
}

/** Stateless detail body used by the page and by both preview modes. */
@Composable
internal fun HostDetailContent(
    host: RemoteHostProfile,
    runtime: RemoteRuntime,
    isDefault: Boolean,
    busyAction: String?,
    notice: RemoteNotice?,
    formError: String?,
    draft: HostDetailDraft,
    onBack: () -> Unit,
    onDraftChange: (HostDetailDraft) -> Unit,
    onSave: () -> Unit,
    onClearSecret: () -> Unit,
    onTest: () -> Unit,
    onSetDefault: () -> Unit,
    onPermissionMode: (String) -> Unit,
    onTunnel: (String) -> Unit,
    onRefreshTunnel: () -> Unit,
    onCopyTunnelUrl: (String) -> Unit,
    onOpenTunnelUrl: (String) -> Unit,
    onOpenFiles: () -> Unit,
    onOpenSessions: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val spacing = ClaudroidTheme.spacing
    val phase = runtime.phase
    val health = runtime.health
    val tunnel = health?.tunnel ?: host.tunnel
    val tunnelBusy = busyAction == "tunnel"
    val tunnelOn = tunnel.state == "up" || tunnel.state == "starting"
    val supportedModes = health?.permissionModes.orEmpty()
    val permissionOptions = buildList {
        if (supportedModes.isEmpty() || host.permissionMode in supportedModes) {
            // keep the current value visible even when a host no longer advertises it
        } else {
            add(
                SettingsOption(
                    value = host.permissionMode,
                    label = RemotePermissionModes.label(host.permissionMode),
                    description = "主机当前不支持该模式，请改选其他模式",
                ),
            )
        }
        listOf(
            RemotePermissionModes.DEFAULT,
            RemotePermissionModes.AUTO,
            "acceptEdits",
            "plan",
            RemotePermissionModes.BYPASS,
        ).forEach { mode ->
            val advertised = supportedModes.isEmpty() || mode in supportedModes
            val bypassAllowed = mode != RemotePermissionModes.BYPASS ||
                host.allowBypassPermissions || host.permissionMode == RemotePermissionModes.BYPASS
            if (advertised && bypassAllowed) {
                add(
                    SettingsOption(
                        value = mode,
                        label = RemotePermissionModes.label(mode),
                        description = permissionDescription(mode),
                    ),
                )
            }
        }
    }

    SettingsScaffold(
        title = remoteHostDisplayName(host),
        subtitle = host.baseUrl,
        onBack = onBack,
    ) {
        SettingsSection("连接") {
            SettingsCard {
                SettingsItem(title = "状态", trailing = { RemotePhaseLine(phase) })
                SettingsItem(title = "主机名", value = host.hostName.ifBlank { "未报告" })
                if (host.platform.isNotBlank()) SettingsItem(title = "系统", value = host.platform)
                if (host.protocol > 0) SettingsItem(title = "协议版本", value = "v${host.protocol}")
                SettingsItem(title = "最后在线", value = remoteTimeLabel(host.lastSeenAt))
                SettingsItem(
                    title = if (busyAction == "test") "正在测试…" else "测试连接",
                    subtitle = "读取主机健康状态与版本",
                    icon = AppIcons.Refresh,
                    enabled = busyAction == null,
                    onClick = onTest,
                )
                SettingsItem(
                    title = if (isDefault) "切回本机" else "设为当前主机",
                    subtitle = if (isDefault) "会话与设置恢复为本机" else "会话与设置跟随这台主机",
                    icon = if (isDefault) AppIcons.Check else AppIcons.Sparkle,
                    enabled = busyAction == null,
                    onClick = onSetDefault,
                )
                SettingsItem(
                    title = "读取主机 Claude 会话",
                    subtitle = "导入后可继续在这台主机上对话",
                    icon = AppIcons.Sparkle,
                    enabled = busyAction == null,
                    onClick = onOpenSessions,
                )
                SettingsItem(
                    title = "浏览主机文件",
                    subtitle = "只读浏览主机允许的目录",
                    icon = AppIcons.Folder,
                    enabled = busyAction == null,
                    onClick = onOpenFiles,
                )
            }
            runtime.error?.let { SettingsNote(it, tone = SettingsNoteTone.Danger) }
            notice?.let { SettingsNote(it.text, tone = it.tone.toNoteTone()) }
        }

        SettingsSection(
            title = "执行",
            description = "权限模式只影响这台主机的远程回合，下次回合生效。远程会话仍使用主机自己的 " +
                "Claude 登录、API Key 和模型配置；手机不发送任何供应商凭据。",
        ) {
            SettingsCard {
                SettingsDropdown(
                    label = "权限模式",
                    value = host.permissionMode,
                    options = permissionOptions,
                    enabled = busyAction == null,
                    onSelect = onPermissionMode,
                )
                if (host.defaultCwd.isNotBlank()) {
                    SettingsItem(title = "默认工作目录", subtitle = host.defaultCwd)
                }
                if (host.workspaceRoots.isNotEmpty()) {
                    SettingsItem(
                        title = "允许的目录",
                        subtitle = host.workspaceRoots.joinToString("\n"),
                        subtitleMaxLines = 4,
                    )
                }
            }
            RemotePermissionModes
                .unsupportedReason(remoteHostDisplayName(host), host.permissionMode, supportedModes)
                ?.let { SettingsNote(it, tone = SettingsNoteTone.Danger) }
        }

        SettingsSection(
            title = "隧道",
            description = when (tunnel.mode) {
                "external" -> "隧道由主机上的部署服务维护，升级守护进程不会改变公网地址。"
                "named" -> "固定隧道的公网地址由主机上的 bridge 配置决定。"
                else -> "临时隧道的公网地址每次重启都会变化；长期使用请在主机上配置固定隧道。"
            },
        ) {
            SettingsCard {
                SettingsItem(title = "状态", value = tunnel.label)
                SettingsItem(title = "模式", value = remoteTunnelModeLabel(tunnel))
                tunnel.url?.takeIf { it.isNotBlank() }?.let { url ->
                    SettingsItem(
                        title = "公网地址",
                        subtitle = url,
                        trailing = { RemoteTextAction("复制", onClick = { onCopyTunnelUrl(url) }) },
                    )
                    SettingsItem(
                        title = "打开公网地址",
                        icon = AppIcons.Globe,
                        onClick = { onOpenTunnelUrl(url) },
                    )
                }
                if (tunnel.mode != "external") {
                    SettingsItem(
                        title = "隧道开关",
                        subtitle = when {
                            tunnel.state == "starting" -> "正在启动…"
                            tunnelOn -> "关闭会停止主机上的隧道"
                            else -> "开启后可从公网访问主机"
                        },
                        trailing = {
                            WarmSwitch(
                                checked = tunnelOn,
                                onCheckedChange = { wantUp ->
                                    if (!tunnelBusy) onTunnel(if (wantUp) "start" else "stop")
                                },
                            )
                        },
                    )
                    if (tunnelOn) {
                        SettingsItem(
                            title = if (tunnelBusy) "正在处理隧道…" else "重启隧道",
                            subtitle = "隧道异常时先尝试重启",
                            icon = AppIcons.Refresh,
                            enabled = !tunnelBusy,
                            onClick = { onTunnel("restart") },
                        )
                    }
                }
                SettingsItem(
                    title = "刷新隧道状态",
                    icon = AppIcons.Refresh,
                    enabled = !tunnelBusy,
                    onClick = onRefreshTunnel,
                )
            }
            tunnel.error?.takeIf { it.isNotBlank() }?.let {
                SettingsNote(it, tone = SettingsNoteTone.Danger)
            }
            if (tunnel.mode == "external") {
                SettingsNote("该隧道的启停由主机上的部署服务负责，App 内不提供开关。")
            }
        }

        SettingsSection(
            title = "访问保护",
            description = "只有隧道前面加了 Cloudflare Access 时才需要填写；两项要一起配置。",
        ) {
            SettingsCard {
                SettingsInput(
                    label = "Access Client ID",
                    value = draft.accessClientId,
                    onValueChange = { onDraftChange(draft.copy(accessClientId = it)) },
                    placeholder = "例如 xxxxx.access",
                    helper = if (host.accessClientId.isNotBlank()) "已配置；留空保存会清除" else "未配置",
                    enabled = busyAction == null,
                )
                SettingsInput(
                    label = "Access Client Secret",
                    value = draft.accessSecret,
                    onValueChange = { onDraftChange(draft.copy(accessSecret = it)) },
                    placeholder = if (host.accessSecretSealed.isNotBlank()) "已配置，输入新值可替换" else "未配置",
                    helper = if (host.accessSecretSealed.isNotBlank()) {
                        "已配置；留空保存则保持当前 Secret"
                    } else {
                        "填写后保存"
                    },
                    visualTransformation = if (draft.showSecret) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        RemoteTextAction(
                            if (draft.showSecret) "隐藏" else "显示",
                            onClick = { onDraftChange(draft.copy(showSecret = !draft.showSecret)) },
                        )
                    },
                    enabled = busyAction == null,
                )
                if (host.accessSecretSealed.isNotBlank()) {
                    SettingsItem(
                        title = "清除 Access Secret",
                        subtitle = "清除后需要重新填写才能通过 Cloudflare Access",
                        destructive = true,
                        enabled = busyAction == null,
                        onClick = onClearSecret,
                    )
                }
            }
        }

        SettingsSection("维护") {
            SettingsCard {
                SettingsInput(
                    label = "显示名称",
                    value = draft.name,
                    onValueChange = { onDraftChange(draft.copy(name = it)) },
                    placeholder = "例如「开发机」",
                    helper = "留空保存时保持当前名称",
                    enabled = busyAction == null,
                )
                SettingsInput(
                    label = "主机地址",
                    value = draft.baseUrl,
                    onValueChange = { onDraftChange(draft.copy(baseUrl = it)) },
                    placeholder = "https://claude.example.com",
                    error = formError,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    enabled = busyAction == null,
                )
            }
            Spacer(Modifier.height(spacing.sm))
            PrimaryButton(
                text = if (busyAction == "save") "正在保存…" else "保存名称与地址",
                onClick = onSave,
                enabled = busyAction == null,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(spacing.sm))
            SettingsCard {
                SettingsItem(
                    title = if (busyAction == "delete") "正在删除…" else "删除这台主机",
                    subtitle = "只删除本机保存的设备令牌，不触碰主机端数据",
                    icon = AppIcons.Trash,
                    destructive = true,
                    enabled = busyAction == null,
                    onClick = onDelete,
                )
            }
        }
    }
}

private fun RemoteNotice.Tone.toNoteTone(): SettingsNoteTone = when (this) {
    RemoteNotice.Tone.Neutral -> SettingsNoteTone.Neutral
    RemoteNotice.Tone.Success -> SettingsNoteTone.Success
    RemoteNotice.Tone.Danger -> SettingsNoteTone.Danger
}

private fun permissionDescription(mode: String): String? = when (mode) {
    RemotePermissionModes.DEFAULT -> "每个工具调用都转发到手机确认"
    RemotePermissionModes.AUTO -> "由主机上的 Claude Auto 模式审核敏感操作"
    "acceptEdits" -> "文件修改自动通过，其他工具调用需要确认"
    "plan" -> "只读规划，不执行修改"
    RemotePermissionModes.BYPASS -> "命令会在主机上直接执行，请确认主机可信"
    else -> null
}

private fun previewDetailHost(): RemoteHostProfile = RemoteHostProfile(
    id = "host-1",
    name = "开发机",
    baseUrl = "https://claude.example.com",
    tokenSealed = "",
    hostName = "devbox",
    platform = "linux x64",
    protocol = 1,
    lastSeenAt = 1_800_000_000_000L,
    defaultCwd = "/home/dev/project",
    workspaceRoots = listOf("/home/dev", "/srv/projects"),
    tunnel = RemoteTunnelStatus(mode = "quick", state = "up", url = "https://demo.trycloudflare.com"),
    permissionMode = RemotePermissionModes.AUTO,
    allowBypassPermissions = true,
)

private fun previewDetailRuntime(): RemoteRuntime = RemoteRuntime(
    phase = RemotePhase.ONLINE,
    health = RemoteHealth(
        protocol = 1,
        daemonVersion = "1.4.0",
        claudeVersion = "2.1.0",
        hostName = "devbox",
        platform = "linux x64",
        defaultCwd = "/home/dev/project",
        workspaceRoots = listOf("/home/dev", "/srv/projects"),
        permissionModes = listOf("default", "auto", "acceptEdits", "plan", "bypassPermissions"),
        allowBypassPermissions = true,
        tunnel = RemoteTunnelStatus(mode = "quick", state = "up", url = "https://demo.trycloudflare.com"),
    ),
)

@Preview(name = "主机详情 · 浅色", widthDp = 360, heightDp = 720, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Preview(name = "主机详情 · 深色", widthDp = 360, heightDp = 720, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HostDetailPreview() {
    GlassPreviewHost {
        HostDetailContent(
            host = previewDetailHost(),
            runtime = previewDetailRuntime(),
            isDefault = true,
            busyAction = null,
            notice = RemoteNotice("连接成功：devbox · daemon 1.4.0 · Claude 2.1.0", RemoteNotice.Tone.Success),
            formError = null,
            draft = HostDetailDraft(
                name = "开发机",
                baseUrl = "https://claude.example.com",
                accessClientId = "",
                accessSecret = "",
            ),
            onBack = {},
            onDraftChange = {},
            onSave = {},
            onClearSecret = {},
            onTest = {},
            onSetDefault = {},
            onPermissionMode = {},
            onTunnel = {},
            onRefreshTunnel = {},
            onCopyTunnelUrl = {},
            onOpenTunnelUrl = {},
            onOpenFiles = {},
            onOpenSessions = {},
            onDelete = {},
        )
    }
}

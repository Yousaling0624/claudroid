package app.claudroid.ui.home

import android.content.res.Configuration
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.core.AttachmentRefs
import app.claudroid.core.Attachments
import app.claudroid.data.AppSettings
import app.claudroid.data.Block
import app.claudroid.data.ChatMessage
import app.claudroid.data.ChatSession
import app.claudroid.data.Role
import app.claudroid.data.composerModelLabel
import app.claudroid.data.hasRemoteModel
import app.claudroid.data.remoteModelLabel
import app.claudroid.engine.EngineManager
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemotePhase
import app.claudroid.ui.components.BaseSlashCommands
import app.claudroid.ui.components.ClaudeComposer
import app.claudroid.ui.components.ClaudeMark
import app.claudroid.ui.components.FloatingTopBar
import app.claudroid.ui.components.FloatingTopBarHeight
import app.claudroid.ui.components.GlassSourceContent
import app.claudroid.ui.components.GlassState
import app.claudroid.ui.components.ModelDropdownMenu
import app.claudroid.ui.components.RemoteModelMenu
import app.claudroid.ui.components.OrganicHalo
import app.claudroid.ui.components.SlashAction
import app.claudroid.ui.components.glassSource
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.components.rememberAiSuggestions
import app.claudroid.ui.components.resolveAttachments
import app.claudroid.ui.components.sessionTimeLabel
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.claudroidBackground
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.host.HostPickerPanel
import app.claudroid.ui.host.HostSelectionBar
import app.claudroid.ui.host.RemoteCwdPickerPanel
import app.claudroid.ui.host.normalizeHostId
import app.claudroid.ui.host.remoteCwdLabel
import app.claudroid.ui.host.sameHost
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.AppType
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime

/**
 * Landing page: the floating bar, a quiet serif greeting and the glass composer.
 * History lives in the drawer; sending from here creates a session in MainActivity
 * and hands the first prompt to ChatScreen so the transcript is written exactly once.
 *
 * The greeting is one full-page content layer bound to the root glass state. The
 * engine hint, suggestion chips and composer sit on top as siblings, so the composer
 * samples the page instead of sitting inside its own source.
 */
@Composable
fun HomeScreen(
    container: AppContainer,
    resetKey: Int,
    onOpenDrawer: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onManageHosts: () -> Unit,
    onOpenSession: (String) -> Unit,
    onSend: (String, String?, String?) -> Unit,
) {
    val settings by container.settings.flow.collectAsState(initial = AppSettings())
    val engineState by container.engine.state.collectAsState()
    val remoteState by container.remote.state.collectAsState()
    val sessions by container.sessions.sessions.collectAsState()
    // A landing-page resume card only makes sense for a conversation with real
    // blocks; drafts and aborted empty sessions stay in the drawer.
    val recentSession = remember(sessions) {
        sessions.filter { it.hasContent }.maxByOrNull { it.updatedAt }
    }
    val suggestions = rememberAiSuggestions(settings, resetKey)
    var input by rememberSaveable { mutableStateOf("") }
    // Picked files stay beside the draft; send merges the `@attachments/...` line that
    // the CLI and the remote uploader expect. Until then the composer draws chips, so
    // the raw path never shows up in the text field.
    var pendingAttachments by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var attachmentEpoch by remember { mutableStateOf(0) }
    var attachmentError by remember { mutableStateOf<String?>(null) }
    var showModelMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val pageGlass = rememberPageGlass()
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    // The persisted default host is the single source of truth, so a switch from the
    // drawer, the picker or a restored process all land on the same pill. The cwd is a
    // draft-local value: it resets whenever the host actually changes.
    val hostId = normalizeHostId(remoteState.defaultHostId)
    val selectedHost = remoteState.hosts.firstOrNull { sameHost(it.id, hostId) }
    // Drafts follow the persisted default host, so the pill must name that host's
    // Claude model; only local mode reads AppSettings. While a remote health probe is
    // still in flight the label says "加载中…" and never decays to a local model id.
    val modelLabel = hostId
        ?.let { remoteModelLabel(it, remoteState) }
        ?: composerModelLabel(settings)
    var remoteCwd by rememberSaveable { mutableStateOf<String?>(null) }
    var lastHostId by rememberSaveable { mutableStateOf<String?>(null) }
    var hostPillBounds by remember { mutableStateOf<Rect?>(null) }
    var cwdPillBounds by remember { mutableStateOf<Rect?>(null) }
    var hostPickerOpen by remember { mutableStateOf(false) }
    var cwdPickerOpen by remember { mutableStateOf(false) }

    // Switching hosts clears remoteCwd above; the model label needs a health probe to
    // fill in. Fetch once per host when no persisted model exists yet.
    LaunchedEffect(hostId) {
        val id = hostId ?: return@LaunchedEffect
        if (hasRemoteModel(id, remoteState)) return@LaunchedEffect
        if (remoteState.runtime[id]?.phase == RemotePhase.CONNECTING) return@LaunchedEffect
        runCatching { container.remote.test(id) }
    }

    LaunchedEffect(hostId, remoteState.hosts) {
        if (lastHostId == hostId) return@LaunchedEffect
        // The manager publishes an empty state before its async load finishes, which is
        // indistinguishable from "local mode". Only trust the state once a host list or a
        // default has arrived: clearing on the pre-load frame would throw away a cwd
        // restored across rotation.
        val settled = remoteState.hosts.isNotEmpty() || remoteState.defaultHostId != null
        if (settled) {
            lastHostId = hostId
            remoteCwd = null
            cwdPickerOpen = false
        }
    }

    // "新对话" from the drawer/top bar must also drop a half-typed draft.
    LaunchedEffect(resetKey) {
        input = ""
        pendingAttachments = arrayListOf()
        attachmentEpoch++
        attachmentError = null
    }

    val workspaceDir = container.workspaces.activeDir()
    val attachmentItems = remember(pendingAttachments, workspaceDir) {
        resolveAttachments(workspaceDir, pendingAttachments)
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val epoch = attachmentEpoch
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    Attachments.import(context, uri, workspaceDir)
                }
                result.onSuccess { file ->
                    if (epoch == attachmentEpoch) {
                        val rel = Attachments.relativePath(workspaceDir, file)
                        if (rel !in pendingAttachments) {
                            pendingAttachments = ArrayList(pendingAttachments).apply { add(rel) }
                        }
                        attachmentError = null
                    }
                }.onFailure {
                    attachmentError = "附件导入失败：${it.message ?: "请换一个文件重试"}"
                }
            }
        }
    }

    fun submit() {
        val text = AttachmentRefs.append(input, pendingAttachments)
        if (text.isBlank()) return
        input = ""
        pendingAttachments = arrayListOf()
        attachmentEpoch++
        attachmentError = null
        // Local sends carry null/null; a remote cwd is only meaningful with a host.
        onSend(text, hostId, remoteCwd.takeIf { hostId != null })
    }

    val headerHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        FloatingTopBarHeight

    HomeScaffold(
        pageGlass = pageGlass,
        topBar = {
            FloatingTopBar(
                title = "Claudroid",
                subtitle = null,
                running = false,
                onOpenDrawer = onOpenDrawer,
                onNewChat = onNewChat,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
        content = {
            Spacer(Modifier.height(headerHeight))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(bottom = sizes.homeContentBottomInset),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GreetingMark()
                    Spacer(Modifier.height(sizes.welcomeGap))
                    Text(
                        remember { greetingForHour(LocalTime.now().hour) },
                        style = AppType.greeting,
                        color = ClaudroidTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(spacing.xs))
                    Text(
                        "今天想让 Claude 在这台手机上做什么？",
                        style = AppType.homeSubtitle,
                        color = ClaudroidTheme.colors.textSecondary,
                    )
                    recentSession?.let { session ->
                        Spacer(Modifier.height(spacing.md))
                        RecentSessionCard(
                            session = session,
                            onClick = { onOpenSession(session.id) },
                        )
                    }
                }
            }
        },
        bottom = {
            if (!engineState.ready) {
                EngineHint(engineState, onOpenSettings)
                Spacer(Modifier.height(spacing.xs))
            }
            attachmentError?.let {
                Text(
                    it,
                    style = AppType.hint,
                    color = ClaudroidTheme.colors.danger,
                    modifier = Modifier.padding(horizontal = spacing.lg, vertical = spacing.xxs),
                )
            }

            if (suggestions.items.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(
                            start = spacing.md,
                            end = spacing.md,
                            top = spacing.xxs,
                            bottom = spacing.xs,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    suggestions.items.forEach { hint ->
                        SuggestionChip(hint) { input = hint }
                    }
                }
            }

            // The execution target sits between the suggestion chips and the composer,
            // matching the v0.1.85 landing page: host, then (remote only) the directory.
            HostSelectionBar(
                host = selectedHost,
                phase = hostId?.let { remoteState.runtime[it]?.phase } ?: RemotePhase.OFFLINE,
                cwdLabel = remoteCwdLabel(remoteCwd, selectedHost?.defaultCwd),
                onHostBounds = { hostPillBounds = it },
                onCwdBounds = { cwdPillBounds = it },
                onChooseHost = {
                    focusManager.clearFocus()
                    hostPickerOpen = true
                },
                onChooseCwd = {
                    focusManager.clearFocus()
                    cwdPickerOpen = true
                },
            )
            Spacer(Modifier.height(spacing.xxs))

            ClaudeComposer(
                value = input,
                onValueChange = {
                    input = it
                    attachmentError = null
                },
                placeholder = "有什么可以帮你的？",
                running = false,
                onSend = ::submit,
                onStop = {},
                onAttach = { filePicker.launch(arrayOf("*/*")) },
                attachments = attachmentItems,
                onRemoveAttachment = { ref ->
                    pendingAttachments = ArrayList(pendingAttachments).apply { remove(ref) }
                },
                slashCommands = BaseSlashCommands,
                onSlashAction = { action ->
                    when (action) {
                        SlashAction.NEW_CHAT -> onNewChat()
                        SlashAction.MODEL -> showModelMenu = true
                        SlashAction.ATTACH -> filePicker.launch(arrayOf("*/*"))
                        SlashAction.WORKSPACE -> onOpenWorkspace()
                        SlashAction.SETTINGS -> onOpenSettings()
                        SlashAction.STOP,
                        SlashAction.RETRY,
                        SlashAction.PLAN,
                        SlashAction.PERMISSIONS,
                        SlashAction.HELP,
                        -> Unit
                    }
                },
                modelLabel = modelLabel,
                modelMenuOpen = showModelMenu,
                onModelClick = { showModelMenu = !showModelMenu },
                modelMenu = { offset ->
                    if (hostId != null) {
                        // The host's Claude config picks the model; local tiers do
                        // not apply to this draft.
                        RemoteModelMenu(
                            expanded = showModelMenu,
                            modelLabel = remoteModelLabel(hostId, remoteState),
                            hostName = selectedHost?.name,
                            offset = offset,
                            onDismiss = { showModelMenu = false },
                        )
                    } else {
                        ModelDropdownMenu(
                            expanded = showModelMenu,
                            settings = settings,
                            offset = offset,
                            onSelectTier = { tier ->
                                scope.launch {
                                    container.settings.edit { it.copy(activeTier = tier?.name ?: "") }
                                }
                            },
                            onSelectAuto = {
                                scope.launch {
                                    container.settings.edit { it.copy(activeTier = AppSettings.AUTO_MODEL) }
                                }
                            },
                            onManageTiers = onOpenSettings,
                            onDismiss = { showModelMenu = false },
                        )
                    }
                },
                frostedState = pageGlass,
            )
        },
        overlay = {
            if (hostPickerOpen) {
                HostPickerPanel(
                    anchor = hostPillBounds,
                    hosts = remoteState,
                    currentHostId = hostId,
                    onSelect = { id ->
                        hostPickerOpen = false
                        if (!sameHost(id, hostId)) {
                            // A host switch invalidates the draft's directory. Reset it
                            // here as well as in the state effect so the pill cannot
                            // flash the previous host's cwd.
                            remoteCwd = null
                            cwdPickerOpen = false
                            scope.launch { container.remote.setDefault(id) }
                        }
                    },
                    onDismiss = { hostPickerOpen = false },
                    onManageHosts = {
                        hostPickerOpen = false
                        onManageHosts()
                    },
                )
            }
            if (cwdPickerOpen && selectedHost != null) {
                val host = selectedHost
                RemoteCwdPickerPanel(
                    host = host,
                    anchor = cwdPillBounds,
                    initialPath = remoteCwd,
                    loadFiles = { path -> container.remote.listFiles(host.id, path) },
                    onSelect = { chosen ->
                        cwdPickerOpen = false
                        remoteCwd = chosen
                    },
                    onDismiss = { cwdPickerOpen = false },
                )
            }
        },
    )
}

/**
 * The page shell with the required glass layering: one full-page content column is
 * the only `.glassSource`; the bottom overlay, the top bar and the anchored pickers
 * are its siblings. [overlay] is mounted last so a host/directory picker draws above
 * both the bar and the composer without becoming part of the sampled content.
 *
 * Stateless on purpose so the previews can compose the landing page without an
 * [AppContainer].
 */
@Composable
private fun HomeScaffold(
    pageGlass: GlassState,
    topBar: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
    bottom: @Composable ColumnScope.() -> Unit,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .imePadding()
    ) {
        GlassSourceContent(pageGlass) {
            Column(
                Modifier
                    .fillMaxSize()
                    .glassSource(pageGlass)
                    // The sampled page must include the warm gradient and blooms, not just
                    // the transparent content column over the root background.
                    .claudroidBackground(),
                content = content,
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            content = bottom,
        )
        topBar()
        overlay()
    }
}

/**
 * The welcome mark keeps the halo + starburst silhouette in both themes; only the
 * paper material behind the starburst changes, so dark mode is not a different logo.
 */
@Composable
private fun GreetingMark() {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    Box(contentAlignment = Alignment.Center) {
        OrganicHalo(
            size = sizes.welcomeHalo,
            color = if (colors.dark) colors.accent.copy(alpha = 0.18f) else colors.accentSoft,
        )
        ClaudeMark(size = sizes.welcomeMark, color = colors.accent)
    }
}

@Composable
private fun SuggestionChip(text: String, onClick: () -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    Row(
        Modifier
            .pressFeedback(shape = shapes.fullShape)
            .clip(shapes.fullShape)
            .background(colors.surface)
            .border(sizes.hairline, colors.solidBorder, shapes.fullShape)
            .quietClickable(onClick = onClick)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = AppType.suggestionChip,
            color = colors.textSecondary,
            maxLines = 1,
        )
    }
}

/**
 * The landing page's quiet "continue" affordance: the newest conversation with
 * content. Solid paper + hairline, like the drawer rows, so it reads as content
 * rather than chrome.
 */
@Composable
private fun RecentSessionCard(session: ChatSession, onClick: () -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val preview = session.preview.trim()

    Row(
        Modifier
            .fillMaxWidth()
            .pressFeedback(shape = shapes.mediumShape)
            .clip(shapes.mediumShape)
            .background(colors.surface)
            .border(sizes.hairline, colors.solidBorder, shapes.mediumShape)
            .quietClickable(onClick = onClick)
            .padding(horizontal = spacing.sm, vertical = spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Sparkle,
            contentDescription = null,
            tint = colors.accent,
            modifier = Modifier.size(sizes.menuItemIcon),
        )
        Spacer(Modifier.width(spacing.xs))
        Column(Modifier.weight(1f)) {
            Text(
                session.title.ifBlank { "上次对话" },
                style = AppType.menuItem,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (preview.isNotEmpty()) {
                Text(
                    preview,
                    style = AppType.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(spacing.xs))
        Text(
            sessionTimeLabel(session.updatedAt),
            style = AppType.caption,
            color = colors.textTertiary,
            maxLines = 1,
        )
        Spacer(Modifier.width(spacing.xxs))
        Icon(
            AppIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.settingsChevron),
        )
    }
}

/** A quiet, tappable status row instead of a loud error card. */
@Composable
private fun EngineHint(state: EngineManager.State, onOpenSettings: () -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val message = when (state.phase) {
        EngineManager.Phase.Working -> "${state.stage}… ${(state.fraction * 100).toInt()}%"
        EngineManager.Phase.Failed -> "引擎初始化失败，点此查看原因"
        else -> "Claude Code 尚未就绪"
    }
    val dotColor = when {
        state.phase == EngineManager.Phase.Failed -> colors.danger
        else -> colors.accent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.md)
            .pressFeedback(shape = shapes.fullShape)
            .clip(shapes.fullShape)
            .background(colors.surfaceRaised)
            .quietClickable(onClick = onOpenSettings)
            .padding(horizontal = spacing.sm, vertical = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(sizes.engineDot)
                .clip(shapes.fullShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(sizes.engineDotGap))
        Text(
            message,
            style = AppType.hint,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(spacing.xs))
        Text(
            "去设置",
            style = AppType.hint,
            color = colors.textPrimary,
        )
    }
}

@Preview(
    name = "主页 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "主页 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomePreview() {
    GlassPreviewHost {
        val spacing = ClaudroidTheme.spacing
        val sizes = ClaudroidTheme.sizes
        val headerHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
            FloatingTopBarHeight
        HomeScaffold(
            pageGlass = rememberPageGlass(),
            topBar = {
                FloatingTopBar(
                    title = "Claudroid",
                    subtitle = null,
                    running = false,
                    onOpenDrawer = {},
                    onNewChat = {},
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            content = {
                Spacer(Modifier.height(headerHeight))
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(bottom = sizes.homeContentBottomInset),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = spacing.lg),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        GreetingMark()
                        Spacer(Modifier.height(sizes.welcomeGap))
                        Text(
                            "下午好",
                            style = AppType.greeting,
                            color = ClaudroidTheme.colors.textPrimary,
                        )
                        Spacer(Modifier.height(spacing.xs))
                        Text(
                            "今天想让 Claude 在这台手机上做什么？",
                            style = AppType.homeSubtitle,
                            color = ClaudroidTheme.colors.textSecondary,
                        )
                        Spacer(Modifier.height(spacing.md))
                        RecentSessionCard(
                            session = ChatSession(
                                title = "迁移设置页并补齐预览",
                                messages = listOf(
                                    ChatMessage(
                                        role = Role.ASSISTANT,
                                        blocks = listOf(
                                            Block.Text("把剩下的设置页迁移到新的设计系统，并补齐浅色与深色预览。"),
                                        ),
                                    ),
                                ),
                            ),
                            onClick = {},
                        )
                    }
                }
            },
            bottom = {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = spacing.md, vertical = spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                ) {
                    SuggestionChip("帮我总结这段代码") {}
                    SuggestionChip("写一份周报") {}
                    SuggestionChip("检查这台手机") {}
                }
                HostSelectionBar(
                    host = RemoteHostProfile(
                        id = "preview",
                        name = "工作室 Mac",
                        baseUrl = "https://mac.claudroid.example",
                        tokenSealed = "",
                        defaultCwd = "/Users/me/project",
                        workspaceRoots = listOf("/Users/me/project"),
                    ),
                    phase = RemotePhase.ONLINE,
                    cwdLabel = "project",
                    onHostBounds = {},
                    onCwdBounds = {},
                    onChooseHost = {},
                    onChooseCwd = {},
                )
                Spacer(Modifier.height(spacing.xxs))
                ClaudeComposer(
                    value = "",
                    onValueChange = {},
                    placeholder = "有什么可以帮你的？",
                    running = false,
                    onSend = {},
                    onStop = {},
                    onAttach = {},
                )
            },
        )
    }
}

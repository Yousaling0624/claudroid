package app.claudroid.ui.components

import android.content.res.Configuration
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.AppContainer
import app.claudroid.data.AppSettings
import app.claudroid.data.Block
import app.claudroid.data.ChatMessage
import app.claudroid.data.ChatSession
import app.claudroid.data.EngineMode
import app.claudroid.data.Role
import app.claudroid.engine.EngineManager
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.remote.RemoteHostsState
import app.claudroid.remote.RemotePhase
import app.claudroid.remote.RemoteRuntime
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.glass.GlassSurfaceStyle
import app.claudroid.ui.glass.glassSurface
import app.claudroid.ui.host.HostPickerPanel
import app.claudroid.ui.host.hostPhaseColor
import app.claudroid.ui.host.normalizeHostId
import app.claudroid.ui.host.sameHost
import app.claudroid.ui.host.sessionsForHost
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.LocalHapticsEnabled
import app.claudroid.ui.theme.LocalReduceMotion
import app.claudroid.ui.theme.LocalUiDensity
import app.claudroid.ui.theme.listScale
import kotlinx.coroutines.launch

/**
 * Claude-client style sidebar: history grouped by day, search, new chat, and the
 * execution target pinned at the bottom.
 *
 * The pane itself is Panel glass over the captured page. Everything read at length
 * (rows, the search field, the primary action) is solid paper; only the drawer, the
 * header and the footer capsules carry glass. The footer scopes history to the
 * selected host, and its status capsule is the quick host switcher.
 */
@Composable
fun AppDrawer(
    container: AppContainer,
    currentSessionId: String?,
    drawerOpen: Boolean,
    onOpenSession: (String) -> Unit,
    onNewChat: () -> Unit,
    onSettings: () -> Unit,
    onWorkspace: () -> Unit,
    onManageHosts: () -> Unit,
    onClose: () -> Unit,
    onDeletedCurrent: () -> Unit,
    onSelectHost: (String?) -> Unit,
) {
    val sessions by container.sessions.sessions.collectAsState()
    val engineState by container.engine.state.collectAsState()
    val settings by container.settings.flow.collectAsState(initial = AppSettings())
    val remoteState by container.remote.state.collectAsState()
    LaunchedEffect(Unit) { container.sessions.load() }

    DrawerBody(
        sessions = sessions,
        engineState = engineState,
        engineMode = settings.engineMode,
        remoteState = remoteState,
        currentHostId = normalizeHostId(remoteState.defaultHostId),
        currentSessionId = currentSessionId,
        drawerOpen = drawerOpen,
        onOpenSession = onOpenSession,
        onNewChat = onNewChat,
        onSettings = onSettings,
        onWorkspace = onWorkspace,
        onManageHosts = onManageHosts,
        onClose = onClose,
        onSelectHost = onSelectHost,
        onDelete = { session ->
            onOpenSessionDelete(
                container = container,
                session = session,
                isCurrent = session.id == currentSessionId,
                onDeletedCurrent = onDeletedCurrent,
            )
        },
        onRename = { session, title ->
            // The store updates the StateFlow; the row title follows without local state.
            container.scope.launch { container.sessions.rename(session.id, title) }
        },
    )
}

/**
 * Opaque share of the drawer body. The pane keeps a little glass at the rim, but the
 * page behind it must not read through while the user scans history.
 */
private const val DrawerSurfaceAlpha = 0.88f

private fun onOpenSessionDelete(
    container: AppContainer,
    session: ChatSession,
    isCurrent: Boolean,
    onDeletedCurrent: () -> Unit,
) {
    container.closeChat(session.id)
    // Deletion is IO on the store; the drawer recomposes from the StateFlow.
    container.scope.launch { container.sessions.delete(session.id) }
    if (isCurrent) onDeletedCurrent()
}

@Composable
private fun DrawerBody(
    sessions: List<ChatSession>,
    engineState: EngineManager.State,
    engineMode: EngineMode,
    remoteState: RemoteHostsState,
    currentHostId: String?,
    currentSessionId: String?,
    drawerOpen: Boolean,
    onOpenSession: (String) -> Unit,
    onNewChat: () -> Unit,
    onSettings: () -> Unit,
    onWorkspace: () -> Unit,
    onManageHosts: () -> Unit,
    onClose: () -> Unit,
    onSelectHost: (String?) -> Unit,
    onDelete: (ChatSession) -> Unit,
    onRename: (ChatSession, String) -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val haptic = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var footerMenuAnchor by remember { mutableStateOf<Rect?>(null) }
    var renameTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }

    // The drawer content stays composed while the sheet is closed, so a picker or a
    // row dialog left open on the footer would reappear the next time the drawer opens.
    LaunchedEffect(drawerOpen) {
        if (!drawerOpen) {
            footerMenuAnchor = null
            renameTargetId = null
            deleteTargetId = null
        }
    }

    // Empty aborted sessions are litter, not history. Scoping comes first: the drawer
    // must never mix another host's conversations into the selected target.
    val groups = remember(sessions, query, currentHostId) {
        val scoped = sessionsForHost(sessions.filter { it.hasContent }, currentHostId)
        drawerGroups(filterSessions(scoped, query))
    }
    val currentHost = remoteState.hosts.firstOrNull { sameHost(it.id, currentHostId) }
    val drawerShape = RoundedCornerShape(topEnd = shapes.large, bottomEnd = shapes.large)

    // The wrapper owns the sheet width; the glass fills it. The face samples the
    // pane backdrop MainActivity provides (canvas + page), so the composer band the
    // page layer does not cover stays opaque instead of showing the live input bar.
    Box(
        Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.88f)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .glassSurface(GlassSurfaceStyle.Panel, drawerShape)
                // The pane is a reading surface, not a decoration: at 88% paper the
                // page text behind the drawer no longer shows through, while the
                // remaining translucency still reads as glass at the rim.
                .background(colors.surface.copy(alpha = DrawerSurfaceAlpha), drawerShape)
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header: a chrome capsule so the brand stays legible over the blurred page.
            // The wrapper fixes the capsule's height; the glass fills it.
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.sm, vertical = spacing.xs)
                    .height(sizes.drawerHeaderHeight)
            ) {
                Row(
                    Modifier
                        .fillMaxSize()
                        .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                        .padding(start = spacing.md, end = spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ClaudeMark(size = sizes.drawerBrandMark, color = colors.accent)
                    Spacer(Modifier.width(spacing.xs))
                    Text(
                        "Claudroid",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.textPrimary,
                    )
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier
                            .size(sizes.chromeButton)
                            .clip(shapes.fullShape)
                            .pressFeedback(shape = shapes.fullShape)
                            .quietClickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            AppIcons.Close,
                            contentDescription = "收起",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(sizes.menuItemIcon),
                        )
                    }
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.xs)
                    .height(sizes.drawerPrimaryHeight)
                    .pressFeedback(shape = shapes.mediumShape)
                    .clip(shapes.mediumShape)
                    .background(colors.accent)
                    .quietClickable(onClick = onNewChat)
                    .padding(horizontal = spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Plus,
                    contentDescription = null,
                    tint = colors.onAccent,
                    modifier = Modifier.size(sizes.menuItemIcon),
                )
                Spacer(Modifier.width(spacing.xs))
                Text(
                    "新对话",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.onAccent,
                )
            }

            DrawerSearch(query, { query = it })

            if (groups.isEmpty()) {
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = spacing.xl),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ClaudeMark(size = sizes.drawerEmptyMark, color = colors.textTertiary)
                    Spacer(Modifier.height(spacing.sm))
                    Text(
                        when {
                            query.isNotBlank() -> "没有找到相关对话"
                            currentHost != null -> "这台主机还没有对话"
                            else -> "还没有对话"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                    Spacer(Modifier.height(spacing.xxs))
                    Text(
                        when {
                            query.isNotBlank() -> "试试标题或消息里的关键词。"
                            currentHost != null -> "在这台主机上开始新对话。"
                            else -> "从上方「新对话」开始。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                    )
                }
            } else {
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = spacing.xs),
                ) {
                    groups.forEach { group ->
                        item(key = "group-${group.title}") {
                            Text(
                                group.title,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textTertiary,
                                modifier = Modifier.padding(
                                    start = spacing.lg,
                                    top = spacing.sm,
                                    bottom = spacing.xxs,
                                ),
                            )
                        }
                        items(group.sessions, key = { it.id }) { session ->
                            DrawerSessionRow(
                                session = session,
                                selected = session.id == currentSessionId,
                                onClick = { onOpenSession(session.id) },
                                onRename = { renameTargetId = session.id },
                                onDelete = { deleteTargetId = session.id },
                            )
                        }
                    }
                }
            }

            // One pinned footer line. All three controls share the same height so they
            // read as a single piece of chrome; the status capsule is the flexible one.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.sm, vertical = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (currentHost == null) {
                    DrawerLocalPill(
                        state = engineState,
                        mode = engineMode,
                        onOpen = { footerMenuAnchor = it },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    val phase = remoteState.runtime[currentHost.id]?.phase ?: RemotePhase.OFFLINE
                    DrawerHostPill(
                        name = currentHost.name.ifBlank { currentHost.baseUrl },
                        phase = phase,
                        onOpen = { footerMenuAnchor = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                DrawerFooterAction(
                    icon = AppIcons.Folder,
                    label = "工作区",
                    onClick = onWorkspace,
                )
                DrawerFooterAction(
                    icon = AppIcons.Settings,
                    label = "设置",
                    onClick = onSettings,
                )
            }
        }
        }

        footerMenuAnchor?.let { anchor ->
            HostPickerPanel(
                anchor = anchor,
                hosts = remoteState,
                currentHostId = currentHostId,
                onSelect = { id ->
                    footerMenuAnchor = null
                    onSelectHost(id)
                },
                onDismiss = { footerMenuAnchor = null },
                onManageHosts = {
                    footerMenuAnchor = null
                    onManageHosts()
                },
            )
        }

        val renameTarget = sessions.firstOrNull { it.id == renameTargetId }
        if (renameTarget != null) {
            var title by remember(renameTarget.id) { mutableStateOf(renameTarget.title) }
            ClaudeDialog(
                title = "重命名对话",
                message = "给这段对话起个名字；标题不能为空。",
                onDismiss = { renameTargetId = null },
            ) {
                SettingsInput(
                    label = "标题",
                    value = title,
                    onValueChange = { title = it.take(80) },
                    placeholder = "给这段对话起个名字",
                    singleLine = true,
                )
                Spacer(Modifier.height(spacing.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GhostButton("取消", { renameTargetId = null })
                    Spacer(Modifier.width(spacing.xs))
                    PrimaryButton(
                        "保存",
                        {
                            val trimmed = title.trim()
                            if (trimmed.isNotEmpty() && trimmed != renameTarget.title) {
                                onRename(renameTarget, trimmed)
                            }
                            renameTargetId = null
                        },
                        enabled = title.isNotBlank(),
                    )
                }
            }
        }

        val deleteTarget = sessions.firstOrNull { it.id == deleteTargetId }
        if (deleteTarget != null) {
            val title = deleteTarget.title.ifBlank { "新对话" }
            ClaudeDialog(
                title = "删除对话？",
                message = "「$title」及其消息会从本机删除，无法恢复。",
                onDismiss = { deleteTargetId = null },
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GhostButton("取消", { deleteTargetId = null })
                    Spacer(Modifier.width(spacing.xs))
                    PrimaryButton(
                        "删除",
                        {
                            deleteTargetId = null
                            onDelete(deleteTarget)
                        },
                        destructive = true,
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerSearch(value: String, onValueChange: (String) -> Unit) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.md, vertical = spacing.xs)
            .height(sizes.drawerSearchHeight)
            .clip(shapes.fullShape)
            .background(colors.surfaceRaised)
            .border(sizes.hairline, colors.solidBorder, shapes.fullShape)
            .padding(horizontal = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            AppIcons.Search,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(sizes.drawerSearchIcon),
        )
        Spacer(Modifier.width(spacing.xs))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    "搜索对话",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.accent),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Box(
                Modifier
                    .size(sizes.drawerMoreButton)
                    .clip(shapes.fullShape)
                    .quietClickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Close,
                    contentDescription = "清空搜索",
                    tint = colors.textTertiary,
                    modifier = Modifier.size(sizes.drawerRowIcon),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerSessionRow(
    session: ChatSession,
    selected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalHapticsEnabled.current
    val reduceMotion = LocalReduceMotion.current
    val density = LocalUiDensity.current
    val interaction = remember { MutableInteractionSource() }
    var menu by remember { mutableStateOf(false) }
    val background by animateColorAsState(
        targetValue = if (selected) {
            colors.surfaceRaised
        } else {
            colors.surfaceRaised.copy(alpha = 0f)
        },
        animationSpec = tween(if (reduceMotion) 0 else Motion.FAST, easing = Motion.EaseChrome),
        label = "drawer-row",
    )

    Box {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xs)
                .height(density.drawerRowHeight)
                .pressFeedback(shape = shapes.mediumShape)
                .clip(shapes.mediumShape)
                .background(background)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        onClick()
                    },
                    onLongClick = {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        menu = true
                    },
                )
                .padding(start = spacing.md, end = spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                session.title,
                style = MaterialTheme.typography.titleMedium.listScale(density.listFontScale),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(spacing.xs))
            Text(
                sessionTimeLabel(session.updatedAt),
                style = MaterialTheme.typography.labelSmall.listScale(density.listFontScale),
                color = colors.textTertiary,
            )
            // The row menu is a secondary action: it only takes space on the
            // selected conversation or while the long-press menu is open, so the
            // title gets the full width everywhere else.
            if (selected || menu) {
                Box(
                    Modifier
                        .size(sizes.drawerMoreButton)
                        .clip(shapes.fullShape)
                        .quietClickable { menu = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.More,
                        contentDescription = "对话选项",
                        tint = colors.textTertiary,
                        modifier = Modifier.size(sizes.drawerRowIcon),
                    )
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text("重命名", color = colors.textPrimary) },
                leadingIcon = {
                    Icon(AppIcons.Edit, contentDescription = null, tint = colors.textSecondary)
                },
                onClick = {
                    menu = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = { Text("删除对话", color = colors.danger) },
                leadingIcon = {
                    Icon(AppIcons.Trash, contentDescription = null, tint = colors.danger)
                },
                onClick = {
                    menu = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun DrawerLocalPill(
    state: EngineManager.State,
    mode: EngineMode,
    onOpen: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val dotColor = when {
        state.phase == EngineManager.Phase.Failed -> colors.danger
        state.ready -> colors.success
        state.phase == EngineManager.Phase.Working -> colors.accent
        else -> colors.textTertiary
    }
    DrawerStatusPill(
        label = state.engineLabel(mode),
        dotColor = dotColor,
        onOpen = onOpen,
        modifier = modifier,
    )
}

@Composable
private fun DrawerHostPill(
    name: String,
    phase: RemotePhase,
    onOpen: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    DrawerStatusPill(
        label = name,
        dotColor = hostPhaseColor(phase),
        onOpen = onOpen,
        modifier = modifier,
    )
}

@Composable
private fun DrawerStatusPill(
    label: String,
    dotColor: androidx.compose.ui.graphics.Color,
    onOpen: (Rect) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val haptic = LocalHapticFeedback.current
    var bounds by remember { mutableStateOf<Rect?>(null) }

    Box(
        modifier
            .height(sizes.drawerFooterHeight)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
    ) {
        Row(
            Modifier
                .fillMaxHeight()
                .pressFeedback(shape = shapes.fullShape)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable {
                    val anchor = bounds ?: return@quietClickable
                    onOpen(anchor)
                }
                .padding(horizontal = spacing.sm),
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
                label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DrawerFooterAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val haptic = LocalHapticFeedback.current

    Box(
        Modifier.size(sizes.drawerFooterHeight),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pressFeedback(shape = shapes.fullShape)
                .glassSurface(GlassSurfaceStyle.Chrome, shapes.fullShape)
                .quietClickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = colors.textSecondary,
                modifier = Modifier.size(sizes.menuItemIcon),
            )
        }
    }
}

// ---------------------------------------------------------------- preview
//
// The previews feed a stateless body directly: MainActivity owns the real container,
// and a fake one would let the drawer drift from how it composes in the app.

private fun previewHosts(): RemoteHostsState {
    val work = RemoteHostProfile(
        id = "host-work",
        name = "工作室 Mac",
        baseUrl = "https://mac.claudroid.example",
        tokenSealed = "",
        defaultCwd = "/Users/me/project",
        workspaceRoots = listOf("/Users/me/project"),
    )
    val home = RemoteHostProfile(
        id = "host-home",
        name = "家里的 Linux",
        baseUrl = "https://linux.claudroid.example",
        tokenSealed = "",
        defaultCwd = "/srv/project",
        workspaceRoots = listOf("/srv/project"),
    )
    return RemoteHostsState(
        hosts = listOf(work, home),
        defaultHostId = work.id,
        runtime = mapOf(
            work.id to RemoteRuntime(RemotePhase.ONLINE),
            home.id to RemoteRuntime(RemotePhase.OFFLINE),
        ),
    )
}

private fun previewSessions(): List<ChatSession> {
    val now = System.currentTimeMillis()
    fun session(id: String, title: String, agoMs: Long, hostId: String?): ChatSession =
        ChatSession(
            id = id,
            title = title,
            updatedAt = now - agoMs,
            hostId = hostId,
            messages = listOf(
                ChatMessage(role = Role.USER, blocks = listOf(Block.Text(title)))
            ),
        )
    val minute = 60_000L
    return listOf(
        session("s1", "重写会话抽屉", 8 * minute, "host-work"),
        session("s2", "检查 PRoot 启动日志", 96 * minute, "host-work"),
        session("s3", "整理设计令牌", 26 * 60 * minute, "host-work"),
        session("s4", "更早的主机对话", 9 * 24 * 60 * minute, "host-work"),
        session("s5", "旧的本地对话", 10 * 24 * 60 * minute, null),
    )
}

@Preview(
    name = "会话抽屉 · 浅色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "会话抽屉 · 深色",
    widthDp = 360,
    heightDp = 520,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SessionDrawerPreview() {
    GlassPreviewHost {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            DrawerBody(
                sessions = previewSessions(),
                engineState = EngineManager.State(
                    phase = EngineManager.Phase.Ready,
                    installedVersion = "2.0.0",
                    prootAvailable = true,
                ),
                engineMode = EngineMode.PROOT,
                remoteState = previewHosts(),
                currentHostId = "host-work",
                currentSessionId = "s2",
                drawerOpen = true,
                onOpenSession = {},
                onNewChat = {},
                onSettings = {},
                onWorkspace = {},
                onManageHosts = {},
                onClose = {},
                onSelectHost = {},
                onDelete = {},
                onRename = { _, _ -> },
            )
        }
    }
}

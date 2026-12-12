package app.claudroid.ui.host

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import app.claudroid.remote.RemoteFileEntry
import app.claudroid.remote.RemoteHostProfile
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.text.MiddleEllipsisText
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Lists the host's directories and returns the chosen absolute path.
 *
 * The bridge's listing endpoint returns entries only (no parent, no canonical cwd),
 * so the panel tracks the path itself. "Up" stops at the configured workspace roots:
 * the daemon would reject anything above them with a 403, and a disabled arrow is a
 * better answer than a network error. The result is a draft-local value; it is bound
 * to the session only when the next message is sent.
 */
@Composable
fun RemoteCwdPickerPanel(
    host: RemoteHostProfile,
    anchor: Rect?,
    initialPath: String?,
    loadFiles: suspend (String) -> List<RemoteFileEntry>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    val scope = rememberCoroutineScope()

    val start = remember(host.id, initialPath, host.defaultCwd, host.workspaceRoots) {
        initialPath?.trim()?.takeIf { it.isNotEmpty() }
            ?: host.defaultCwd.trim().takeIf { it.isNotEmpty() }
            ?: host.workspaceRoots.firstOrNull()?.trim().orEmpty()
    }
    var path by remember(host.id) { mutableStateOf(start) }
    var dirs by remember(host.id) { mutableStateOf<List<RemoteFileEntry>>(emptyList()) }
    var loading by remember(host.id) { mutableStateOf(false) }
    var error by remember(host.id) { mutableStateOf<String?>(null) }
    var generation by remember(host.id) { mutableIntStateOf(0) }

    fun load(target: String) {
        val clean = target.trim()
        if (clean.isEmpty()) {
            error = "这台主机没有配置工作目录。可以返回上一级，或到主机侧检查 claudroid-bridge 的工作区配置。"
            return
        }
        val request = ++generation
        // Show the directory the user is entering, not the previous one: a failed
        // listing must leave "retry" and "up" pointing at the same path.
        path = clean
        dirs = emptyList()
        loading = true
        error = null
        scope.launch {
            try {
                val listed = loadFiles(clean)
                if (request != generation) return@launch
                path = clean
                dirs = listed.filter { it.isDir }.sortedBy { it.name.lowercase() }
                loading = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (t: Throwable) {
                if (request != generation) return@launch
                loading = false
                error = "读取目录失败：${t.message ?: "请稍后重试"}。可以返回上一级或重试。"
            }
        }
    }

    LaunchedEffect(host.id) { load(start) }

    val parent = remoteParentPath(path)?.takeIf { candidate ->
        host.workspaceRoots.isEmpty() ||
            host.workspaceRoots.any { root -> remotePathInside(candidate, root) }
    }
    val canUse = !loading && path.isNotBlank() && error == null

    AnchoredPickerPanel(anchor = anchor, onDismiss = onDismiss) {
        Text(
            "选择主机目录",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            modifier = Modifier.padding(
                start = spacing.sm,
                end = spacing.sm,
                top = spacing.xs,
                bottom = spacing.xxs,
            ),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.sm)
                .height(sizes.pickerActionHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                AppIcons.Folder,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(sizes.menuItemIcon),
            )
            Spacer(Modifier.width(spacing.xs))
            MiddleEllipsisText(
                text = path.ifBlank { "未选择目录" },
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (loading) {
                Text(
                    "读取中…",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary,
                )
            } else {
                Row(
                    Modifier
                        .height(sizes.pickerActionHeight)
                        .clip(shapes.fullShape)
                        .pressFeedback(shape = shapes.fullShape, enabled = parent != null)
                        .quietClickable(enabled = parent != null) {
                            parent?.let(::load)
                        }
                        .padding(horizontal = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Back,
                        contentDescription = "上一级",
                        tint = if (parent != null) colors.textSecondary else colors.textTertiary,
                        modifier = Modifier.size(sizes.menuItemIcon),
                    )
                    Spacer(Modifier.width(spacing.xxs))
                    Text(
                        "上一级",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (parent != null) colors.textSecondary else colors.textTertiary,
                    )
                }
            }
        }

        error?.let { message ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.sm, vertical = spacing.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.danger,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(spacing.xs))
                Text(
                    "重试",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    modifier = Modifier
                        .clip(shapes.smallShape)
                        .pressFeedback(shape = shapes.smallShape)
                        .quietClickable { load(path) }
                        .padding(horizontal = spacing.xs, vertical = spacing.xxs),
                )
            }
        }

        if (loading && dirs.isEmpty()) {
            PickerLine("正在读取目录…")
        } else if (!loading && dirs.isEmpty() && error == null) {
            PickerLine("这个目录下没有子目录，可以直接使用当前目录。")
        }

        LazyColumn(
            Modifier
                .weight(1f, fill = false)
                .fillMaxWidth()
                .padding(horizontal = spacing.xs),
            verticalArrangement = Arrangement.spacedBy(spacing.xxs),
        ) {
            items(dirs, key = { it.path }) { dir ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = sizes.pickerDirRowHeight)
                        .clip(shapes.mediumShape)
                        .pressFeedback(shape = shapes.mediumShape, enabled = !loading)
                        .quietClickable(enabled = !loading) { load(dir.path) }
                        .padding(horizontal = spacing.sm, vertical = spacing.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        AppIcons.Folder,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(sizes.menuItemIcon),
                    )
                    Spacer(Modifier.width(spacing.xs))
                    Text(
                        dir.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = colors.textTertiary,
                        modifier = Modifier.size(sizes.titleChevron),
                    )
                }
            }
        }

        Text(
            "只能进入主机配置的允许目录。",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(horizontal = spacing.sm, vertical = spacing.xxs),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = spacing.xs, vertical = spacing.xxs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        ) {
            CwdAction(
                label = "取消",
                primary = false,
                enabled = true,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            CwdAction(
                label = "使用此目录",
                primary = true,
                enabled = canUse,
                onClick = { onSelect(path) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PickerLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = ClaudroidTheme.colors.textTertiary,
        modifier = Modifier.padding(horizontal = ClaudroidTheme.spacing.sm),
    )
}

@Composable
private fun CwdAction(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing

    Box(
        modifier
            .height(sizes.pickerActionHeight)
            .clip(shapes.fullShape)
            .then(
                if (primary) {
                    Modifier.background(
                        if (enabled) colors.accent else colors.accent.copy(alpha = 0.42f)
                    )
                } else {
                    Modifier
                }
            )
            .pressFeedback(shape = shapes.fullShape, enabled = enabled)
            .quietClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = when {
                primary && enabled -> colors.onAccent
                primary -> colors.onAccent.copy(alpha = 0.55f)
                else -> colors.textSecondary
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

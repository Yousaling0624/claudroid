package app.claudroid.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.claudroid.data.PermissionMode
import app.claudroid.ui.components.GhostButton
import app.claudroid.ui.components.GlassState
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.SettingsGlassDialog
import app.claudroid.ui.components.SlashCommand
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme

/** Destructive confirmation for the transcript menu's "清空对话上下文". */
@Composable
fun ClearConversationDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    frostedState: GlassState?,
) {
    val spacing = ClaudroidTheme.spacing
    SettingsGlassDialog(
        title = "清空对话上下文？",
        message = "当前对话的消息会被清空，无法恢复；工作区文件不受影响。",
        onDismiss = onDismiss,
        frostedState = frostedState,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GhostButton("取消", onDismiss)
            Spacer(Modifier.width(spacing.xs))
            PrimaryButton("清空", onConfirm, destructive = true)
        }
    }
}

/** `/permissions`: the same five modes and hints as the settings page. */
@Composable
fun PermissionModeDialog(
    current: PermissionMode,
    onSelect: (PermissionMode) -> Unit,
    onDismiss: () -> Unit,
    frostedState: GlassState?,
) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    SettingsGlassDialog(
        title = "权限模式",
        message = "决定 Claude 能直接执行哪些工具；修改后下一轮对话生效。",
        onDismiss = onDismiss,
        frostedState = frostedState,
    ) {
        Column(
            Modifier
                .heightIn(max = sizes.modelMenuMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsCard {
                PermissionMode.entries.forEach { mode ->
                    SettingsItem(
                        title = mode.label,
                        subtitle = mode.hint,
                        selected = mode == current,
                        trailing = if (mode == current) {
                            {
                                Icon(
                                    AppIcons.Check,
                                    contentDescription = null,
                                    tint = colors.accent,
                                    modifier = Modifier.size(sizes.settingsCheckIcon),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = { onSelect(mode) },
                        // The hints are the point of this list; do not clip AUTO's
                        // classifier explanation at the ordinary two-line row cap.
                        subtitleMaxLines = 4,
                    )
                }
            }
        }
    }
}

/** `/help`: every command currently offered by the palette, with its trigger. */
@Composable
fun SlashHelpDialog(
    commands: List<SlashCommand>,
    onDismiss: () -> Unit,
    frostedState: GlassState?,
) {
    val sizes = ClaudroidTheme.sizes
    val spacing = ClaudroidTheme.spacing
    SettingsGlassDialog(
        title = "斜杠命令",
        message = "输入 / 打开命令面板；也可以直接输入命令名。",
        onDismiss = onDismiss,
        frostedState = frostedState,
    ) {
        Column(
            Modifier
                .heightIn(max = sizes.modelMenuMaxHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            SettingsCard {
                commands.forEach { command ->
                    SettingsItem(
                        title = command.title,
                        subtitle = command.description,
                        icon = command.icon,
                        value = "/${command.key}",
                    )
                }
            }
        }
        Spacer(Modifier.height(spacing.xs))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            GhostButton("关闭", onDismiss)
        }
    }
}

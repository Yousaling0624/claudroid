package app.claudroid.ui.settings.backup

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import app.claudroid.backup.BackupConfig
import app.claudroid.backup.BackupKind
import app.claudroid.backup.BackupManager
import app.claudroid.backup.BackupPhase
import app.claudroid.backup.BackupStatus
import app.claudroid.backup.GithubConfig
import app.claudroid.backup.S3Config
import app.claudroid.backup.WebDavConfig
import app.claudroid.ui.components.WarmSwitch
import app.claudroid.ui.components.pressFeedback
import app.claudroid.ui.components.quietClickable
import app.claudroid.ui.glass.GlassPreviewHost
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsDropdown
import app.claudroid.ui.settings.components.SettingsInput
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsOption
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.AppIcons
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.SettingsType

/**
 * Stateless cards for the backup page, plus their previews.
 *
 * The page owns all state; these composables only render one fixed slice of it. That
 * keeps the four target variants and the busy state previewable without an
 * [app.claudroid.AppContainer]. Rows/fields are emitted directly inside [SettingsCard]
 * because its dividers are measured between direct children.
 */

/** Target picker plus exactly the fields for the chosen kind. */
@Composable
internal fun BackupTargetCard(
    config: BackupConfig,
    fieldsEnabled: Boolean,
    testing: Boolean,
    testEnabled: Boolean,
    testHint: String,
    onChange: (BackupConfig) -> Unit,
    onTest: () -> Unit,
    onCancelTest: () -> Unit = {},
) {
    SettingsCard {
        SettingsDropdown(
            label = "目标类型",
            value = config.kind.name,
            options = BackupKind.entries.map { kind ->
                SettingsOption(
                    value = kind.name,
                    label = backupKindLabel(kind),
                    description = kind.description(),
                )
            },
            onSelect = { value ->
                BackupKind.entries.firstOrNull { it.name == value }?.let { kind ->
                    if (kind != config.kind) onChange(config.copy(kind = kind))
                }
            },
            enabled = fieldsEnabled,
        )
        when (config.kind) {
            BackupKind.LOCAL -> SettingsNote(
                "本地目标不使用云服务：用下方「导出到文件」保存 ZIP，用「从文件恢复」导入。",
            )

            BackupKind.WEBDAV -> {
                SettingsInput(
                    label = "文件地址",
                    value = config.webdav.url,
                    onValueChange = { value ->
                        onChange(config.copy(webdav = config.webdav.copy(url = value.trim())))
                    },
                    placeholder = "https://dav.example.com/…/claudroid-backup.zip",
                    helper = "填完整的 zip 地址，不是网盘根目录。",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "用户名",
                    value = config.webdav.username,
                    onValueChange = { value ->
                        onChange(config.copy(webdav = config.webdav.copy(username = value)))
                    },
                    placeholder = "留空则不发送 Basic 认证",
                    enabled = fieldsEnabled,
                )
                SecretInput(
                    label = "密码",
                    value = config.webdav.password,
                    onValueChange = { value ->
                        onChange(config.copy(webdav = config.webdav.copy(password = value)))
                    },
                    placeholder = "只保存在本机",
                    helper = "默认掩码显示；密码不进入日志、备份或错误文案。",
                    enabled = fieldsEnabled,
                )
            }

            BackupKind.S3 -> {
                SettingsInput(
                    label = "Endpoint",
                    value = config.s3.endpoint,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(endpoint = value.trim())))
                    },
                    placeholder = "留空使用 Amazon S3",
                    helper = "MinIO 等兼容服务填完整服务地址。",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "区域（region）",
                    value = config.s3.region,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(region = value.trim())))
                    },
                    placeholder = "us-east-1",
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "存储桶（bucket）",
                    value = config.s3.bucket,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(bucket = value.trim())))
                    },
                    placeholder = "bucket-name",
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "Access Key",
                    value = config.s3.accessKey,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(accessKey = value.take(4096))))
                    },
                    placeholder = "只保存在本机",
                    enabled = fieldsEnabled,
                )
                SecretInput(
                    label = "Secret Key",
                    value = config.s3.secretKey,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(secretKey = value.take(4096))))
                    },
                    placeholder = "只保存在本机",
                    helper = "默认掩码显示；密钥不进入日志、备份或错误文案。",
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "前缀（prefix）",
                    value = config.s3.prefix,
                    onValueChange = { value ->
                        onChange(config.copy(s3 = config.s3.copy(prefix = value.trim())))
                    },
                    placeholder = "claudroid",
                    helper = "留空表示桶根目录。",
                    enabled = fieldsEnabled,
                )
                SettingsItem(
                    title = "路径风格（path-style）",
                    subtitle = "MinIO 等兼容服务通常开启；Amazon S3 通常关闭",
                    trailing = {
                        WarmSwitch(config.s3.pathStyle) { value ->
                            if (fieldsEnabled) {
                                onChange(config.copy(s3 = config.s3.copy(pathStyle = value)))
                            }
                        }
                    },
                )
            }

            BackupKind.GITHUB -> {
                SettingsInput(
                    label = "仓库",
                    value = config.github.repo,
                    onValueChange = { value ->
                        onChange(config.copy(github = config.github.copy(repo = value.trim())))
                    },
                    placeholder = "owner/name",
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "分支",
                    value = config.github.branch,
                    onValueChange = { value ->
                        onChange(config.copy(github = config.github.copy(branch = value.trim())))
                    },
                    placeholder = "main",
                    enabled = fieldsEnabled,
                )
                SettingsInput(
                    label = "文件路径",
                    value = config.github.path,
                    onValueChange = { value ->
                        onChange(config.copy(github = config.github.copy(path = value.trim())))
                    },
                    placeholder = "claudroid-backup.zip",
                    enabled = fieldsEnabled,
                )
                SecretInput(
                    label = "Token",
                    value = config.github.token,
                    onValueChange = { value ->
                        onChange(config.copy(github = config.github.copy(token = value.take(4096))))
                    },
                    placeholder = "需要 contents 读写权限",
                    helper = "默认掩码显示；Token 不进入日志、备份或错误文案。",
                    enabled = fieldsEnabled,
                )
            }
        }
        SettingsItem(
            title = if (testing) "正在测试连接…（点按取消）" else "测试连接",
            subtitle = testHint,
            icon = AppIcons.Plug,
            enabled = if (testing) true else testEnabled,
            onClick = if (testing) onCancelTest else onTest,
            subtitleMaxLines = 3,
        )
    }
}

/** The four operations; cloud rows explain why they are disabled while incomplete. */
@Composable
internal fun BackupActionsCard(
    config: BackupConfig,
    active: Boolean,
    cloudReady: Boolean,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    SettingsCard {
        SettingsItem(
            title = "立即备份",
            subtitle = if (cloudReady) {
                "上传到 ${backupTargetSummary(config)}；自动备份关闭时也可手动执行"
            } else {
                "需要先填好云目标并保存"
            },
            icon = AppIcons.ArrowUp,
            enabled = cloudReady && !active,
            onClick = onBackup,
        )
        SettingsItem(
            title = "从云端恢复",
            subtitle = "安全合并，不删除本机数据；可选择同时恢复设置",
            icon = AppIcons.Refresh,
            enabled = cloudReady && !active,
            onClick = onRestore,
        )
        SettingsItem(
            title = "导出到文件",
            subtitle = "生成 ZIP，用系统文件选择器保存到任意位置",
            icon = AppIcons.Share,
            enabled = !active,
            onClick = onExport,
        )
        SettingsItem(
            title = "从文件恢复",
            subtitle = "选择 Claudroid 备份 ZIP，开始前会再次确认",
            icon = AppIcons.File,
            enabled = !active,
            onClick = onImport,
        )
    }
}

/** Stage, percentage and the one cancel affordance while a transfer is running. */
@Composable
internal fun BackupProgressCard(status: BackupStatus, onCancel: () -> Unit) {
    val colors = ClaudroidTheme.colors
    val sizes = ClaudroidTheme.sizes
    val shapes = ClaudroidTheme.shapes
    val spacing = ClaudroidTheme.spacing
    val fraction = status.fraction.coerceIn(0f, 1f)
    SettingsCard {
        Column(Modifier.fillMaxWidth().padding(vertical = spacing.xs)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        backupStageTitle(status),
                        style = SettingsType.rowTitle,
                        color = colors.textPrimary,
                    )
                    if (status.detail.isNotBlank()) {
                        Text(
                            status.detail,
                            style = SettingsType.rowSubtitle,
                            color = colors.textTertiary,
                            modifier = Modifier.padding(top = spacing.xxs),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(spacing.sm))
                Text(
                    backupPercentLabel(fraction),
                    style = SettingsType.value,
                    color = colors.textTertiary,
                )
            }
            Spacer(Modifier.height(spacing.xs))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(sizes.settingsProgressTrack)
                    .clip(shapes.fullShape)
                    .background(colors.surfaceRaised),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(fraction)
                        .clip(shapes.fullShape)
                        .background(colors.accent),
                )
            }
        }
        SettingsItem(
            title = "取消当前操作",
            subtitle = "只停止这一轮；已经写入的部分会保留",
            icon = AppIcons.Close,
            onClick = onCancel,
        )
    }
}

/** Last durable result plus the current target; the page adds the section title. */
@Composable
internal fun BackupStatusCard(config: BackupConfig, status: BackupStatus) {
    val target = backupTargetSummary(config)
    val kindLabel = backupKindLabel(config.kind)
    SettingsCard {
        SettingsItem(
            title = "目标",
            subtitle = kindLabel.takeIf { it != target },
            value = target,
        )
        SettingsItem(title = "自动备份", value = backupAutoSummary(config))
        SettingsItem(
            title = "上次操作",
            value = if (status.lastAt > 0L) backupActionLabel(status.lastAction) else "还没有备份",
        )
        SettingsItem(
            title = "上次结果",
            value = when {
                status.lastAt <= 0L && status.lastMessage.isBlank() -> "未运行"
                status.lastOk -> "成功"
                else -> "失败"
            },
        )
        if (status.lastAt > 0L) {
            SettingsItem(title = "上次时间", value = backupRelativeTime(status.lastAt))
        }
        if (status.lastBytes > 0L) {
            SettingsItem(title = "上次大小", value = backupByteLabel(status.lastBytes))
        }
    }
    val message = when {
        status.lastAt > 0L -> backupStatusMessage(status, config)
        status.phase == BackupPhase.Error -> backupStatusMessage(status, config)
        else -> ""
    }
    if (message.isNotEmpty()) SettingsNote(message, tone = backupStatusTone(status))
}

private fun backupStatusTone(status: BackupStatus): SettingsNoteTone = when {
    status.lastMessage == BackupManager.CANCELLED_MESSAGE -> SettingsNoteTone.Neutral
    status.phase == BackupPhase.Error || !status.lastOk -> SettingsNoteTone.Danger
    else -> SettingsNoteTone.Success
}

/**
 * Masked-by-default secret input with a 显示/隐藏 toggle. The toggle resets on every
 * recomposition of a new field, so a revealed secret never survives a page restart.
 */
@Composable
private fun SecretInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    helper: String,
    enabled: Boolean,
) {
    var revealed by remember { mutableStateOf(false) }
    SettingsInput(
        label = label,
        value = value,
        onValueChange = onValueChange,
        placeholder = placeholder,
        helper = helper,
        enabled = enabled,
        visualTransformation = if (revealed) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        trailingIcon = {
            BackupTextAction(
                text = if (revealed) "隐藏" else "显示",
                enabled = enabled,
                onClick = { revealed = !revealed },
            )
        },
    )
}

/** Compact accent text button; the settings language has no icon for show/hide. */
@Composable
private fun BackupTextAction(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = ClaudroidTheme.colors
    val shapes = ClaudroidTheme.shapes
    val spacing = ClaudroidTheme.spacing
    Box(
        Modifier
            .heightIn(min = spacing.xl)
            .pressFeedback(enabled = enabled, shape = shapes.fullShape)
            .clip(shapes.fullShape)
            .quietClickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = spacing.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = SettingsType.value,
            color = if (enabled) colors.accent else colors.textTertiary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun BackupKind.description(): String = when (this) {
    BackupKind.LOCAL -> "只用本地导出/导入"
    BackupKind.WEBDAV -> "完整 zip 地址"
    BackupKind.S3 -> "S3 与兼容服务"
    BackupKind.GITHUB -> "仓库 Contents API"
}

// ---------------------------------------------------------------- previews

private fun previewConfig(kind: BackupKind): BackupConfig = BackupConfig(
    kind = kind,
    auto = app.claudroid.backup.AutoBackupConfig(enabled = true, intervalHours = 72),
    webdav = WebDavConfig(
        url = "https://dav.example.com/backups/claudroid-backup.zip",
        username = "me",
        password = "demo-password",
    ),
    s3 = S3Config(
        endpoint = "https://minio.example.com",
        region = "us-east-1",
        bucket = "claudroid",
        accessKey = "demo-access-key",
        secretKey = "demo-secret-key",
        prefix = "claudroid",
        pathStyle = true,
    ),
    github = GithubConfig(
        repo = "owner/claudroid-backup",
        branch = "main",
        path = "claudroid-backup.zip",
        token = "demo-token",
    ),
)

@Composable
private fun BackupPreviewFrame(content: @Composable ColumnScope.() -> Unit) {
    GlassPreviewHost {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ClaudroidTheme.sizes.settingsPageHorizontal),
            content = content,
        )
    }
}

@Preview(
    name = "备份配置 · 仅本地 · 浅色",
    widthDp = 360,
    heightDp = 480,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份配置 · 仅本地 · 深色",
    widthDp = 360,
    heightDp = 480,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupLocalConfigPreview() {
    val sample = previewConfig(BackupKind.LOCAL)
    BackupPreviewFrame {
        SettingsSection("同步目标") {
            BackupTargetCard(
                config = sample,
                fieldsEnabled = true,
                testing = false,
                testEnabled = false,
                testHint = backupConfigRequirement(sample),
                onChange = {},
                onTest = {},
            )
        }
    }
}

@Preview(
    name = "备份配置 · WebDAV · 浅色",
    widthDp = 360,
    heightDp = 620,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份配置 · WebDAV · 深色",
    widthDp = 360,
    heightDp = 620,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupWebDavConfigPreview() {
    val sample = previewConfig(BackupKind.WEBDAV)
    BackupPreviewFrame {
        SettingsSection("同步目标") {
            BackupTargetCard(
                config = sample,
                fieldsEnabled = true,
                testing = false,
                testEnabled = true,
                testHint = "用当前表单值访问目标，不会上传数据",
                onChange = {},
                onTest = {},
            )
        }
    }
}

@Preview(
    name = "备份配置 · S3 · 浅色",
    widthDp = 360,
    heightDp = 960,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份配置 · S3 · 深色",
    widthDp = 360,
    heightDp = 960,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupS3ConfigPreview() {
    val sample = previewConfig(BackupKind.S3)
    BackupPreviewFrame {
        SettingsSection("同步目标") {
            BackupTargetCard(
                config = sample,
                fieldsEnabled = true,
                testing = false,
                testEnabled = true,
                testHint = "用当前表单值访问目标，不会上传数据",
                onChange = {},
                onTest = {},
            )
        }
    }
}

@Preview(
    name = "备份配置 · GitHub · 浅色",
    widthDp = 360,
    heightDp = 760,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份配置 · GitHub · 深色",
    widthDp = 360,
    heightDp = 760,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupGitHubConfigPreview() {
    val sample = previewConfig(BackupKind.GITHUB)
    BackupPreviewFrame {
        SettingsSection("同步目标") {
            BackupTargetCard(
                config = sample,
                fieldsEnabled = true,
                testing = false,
                testEnabled = true,
                testHint = "用当前表单值访问目标，不会上传数据",
                onChange = {},
                onTest = {},
            )
        }
    }
}

@Preview(
    name = "备份操作 · 浅色",
    widthDp = 360,
    heightDp = 560,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份操作 · 深色",
    widthDp = 360,
    heightDp = 560,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupActionsPreview() {
    BackupPreviewFrame {
        SettingsSection("备份与恢复") {
            BackupActionsCard(
                config = previewConfig(BackupKind.WEBDAV),
                active = false,
                cloudReady = true,
                onBackup = {},
                onRestore = {},
                onExport = {},
                onImport = {},
            )
        }
    }
}

@Preview(
    name = "备份进行中 · 浅色",
    widthDp = 360,
    heightDp = 480,
    uiMode = Configuration.UI_MODE_NIGHT_NO,
)
@Preview(
    name = "备份进行中 · 深色",
    widthDp = 360,
    heightDp = 480,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun BackupProgressPreview() {
    BackupPreviewFrame {
        SettingsSection("进行中") {
            BackupProgressCard(
                status = BackupStatus(
                    phase = BackupPhase.Working,
                    stage = "上传中",
                    detail = "已上传 3.2 MB / 8.1 MB",
                    fraction = 0.42f,
                    action = "backup",
                ),
                onCancel = {},
            )
        }
    }
}

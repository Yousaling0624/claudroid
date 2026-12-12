package app.claudroid.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.claudroid.AppContainer
import app.claudroid.BuildConfig
import app.claudroid.core.Paths
import app.claudroid.data.AppRelease
import app.claudroid.data.AppSettings
import app.claudroid.data.EffortLevel
import app.claudroid.data.PermissionMode
import app.claudroid.data.ReleaseCheck
import app.claudroid.data.ReleaseStatus
import app.claudroid.engine.EngineManager
import app.claudroid.ui.components.ClaudeDivider
import app.claudroid.ui.components.ClaudeField
import app.claudroid.ui.components.CodeCard
import app.claudroid.ui.components.GlassOption
import app.claudroid.ui.components.GlassSelectRow
import app.claudroid.ui.components.GlassState
import app.claudroid.ui.components.SettingsOptionRow
import app.claudroid.ui.components.SettingsPageHeader
import app.claudroid.ui.components.SettingsRow
import app.claudroid.ui.components.SettingsSection
import app.claudroid.ui.components.SettingsTopBar
import app.claudroid.ui.components.WarmSwitch
import app.claudroid.ui.components.glassSource
import app.claudroid.ui.theme.ClaudroidTheme
import app.claudroid.ui.theme.Radii
import app.claudroid.ui.theme.appColors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Pages that still use the pre-token paper controls.
 *
 * They are kept in one holder so the migrated SettingsScreen and the new components
 * stay free of legacy literals; P3B will move these bodies onto SettingsScaffold and
 * the shared components. Until then they must keep working exactly as before.
 */
@Composable
internal fun LegacySettingsPage(
    scrollState: ScrollState,
    frostedState: GlassState,
    backLabel: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sizes = ClaudroidTheme.sizes
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .glassSource(frostedState)
                .background(MaterialTheme.appColors.canvas),
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(scrollState)
                    .navigationBarsPadding()
                    .padding(horizontal = sizes.settingsPageHorizontal),
            ) {
                Spacer(Modifier.height(sizes.settingsContentTopInset))
                content()
                Spacer(Modifier.height(sizes.settingsContentBottomInset))
            }
        }
        SettingsTopBar(
            backLabel = backLabel,
            onBack = onBack,
            frostedState = frostedState,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }
}

// ---------------------------------------------------------------- labs / experiments
@Composable
internal fun LabsPage(
    settings: AppSettings,
    scope: CoroutineScope,
    container: AppContainer,
) {
    SettingsPageHeader(
        title = "功能与实验",
        intro = "对应 Claude Code 的实验特性；部分在 headless 模式下受限。",
    )
    SettingsSection("实验开关", "写入对应的 CLAUDE_CODE_* 环境变量。") {
        LabSwitch(
            title = "Agent teams（实验）",
            subtitle = "多代理协作；headless 下队友无法真正启动，仅写入环境变量。",
            checked = settings.agentTeams,
            onChange = { on -> scope.launch { container.settings.edit { it.copy(agentTeams = on) } } },
        )
        ClaudeDivider()
        LabSwitch(
            title = "Workflows",
            subtitle = "允许模型编排多步工作流。",
            checked = settings.workflows,
            onChange = { on -> scope.launch { container.settings.edit { it.copy(workflows = on) } } },
        )
        ClaudeDivider()
        LabSwitch(
            title = "Auto memory",
            subtitle = "让模型维护跨会话记忆文件。",
            checked = settings.autoMemory,
            onChange = { on -> scope.launch { container.settings.edit { it.copy(autoMemory = on) } } },
        )
        ClaudeDivider()
        LabSwitch(
            title = "Background tasks",
            subtitle = "允许后台任务继续运行。",
            checked = settings.backgroundTasks,
            onChange = { on -> scope.launch { container.settings.edit { it.copy(backgroundTasks = on) } } },
        )
        ClaudeDivider()
        LabSwitch(
            title = "Extended thinking",
            subtitle = "在支持的模型上启用扩展思考。",
            checked = settings.extendedThinking,
            onChange = { on -> scope.launch { container.settings.edit { it.copy(extendedThinking = on) } } },
        )
    }

    SettingsSection("推理强度", "AUTO 时不传该参数，沿用官方默认。") {
        GlassSelectRow(
            title = "Effort",
            value = settings.effort.label,
            options = EffortLevel.entries.map { level ->
                GlassOption(
                    label = level.label,
                    selected = settings.effort == level,
                    onSelect = {
                        scope.launch { container.settings.edit { it.copy(effort = level) } }
                    },
                )
            },
        )
        Hint(settings.effort.hint)
    }

    SettingsSection("子代理与分类器模型", "留空 = 继承主模型 / 官方默认。") {
        ClaudeField(
            label = "子代理模型（subagentModel）",
            value = settings.subagentModel,
            placeholder = "留空 = 继承主模型，例如 claude-haiku-4-5",
            onChange = { v -> scope.launch { container.settings.edit { it.copy(subagentModel = v) } } },
        )
        ClaudeField(
            label = "Auto 权限分类器模型（autoModeModel）",
            value = settings.autoModeModel,
            placeholder = "留空 = 使用官方默认分类器",
            onChange = { v -> scope.launch { container.settings.edit { it.copy(autoModeModel = v) } } },
        )
        Hint("仅供 auto 权限分类器使用，不是对话主模型；网关需支持该模型。")
    }
}

@Composable
private fun LabSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        trailing = { WarmSwitch(checked, onChange) },
    )
}

// ---------------------------------------------------------------- workspace
@Composable
internal fun WorkspacePage(
    appContext: Context,
    usage: EngineManager.StorageUsage?,
    onOpenWorkspace: () -> Unit,
    onUninstall: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    SettingsPageHeader(
        title = "工作区",
        intro = "Claude 在容器内把这里映射为 /work。",
    )
    SettingsSection("存储与清理", "工作区里的文件可以直接预览、分享或交给其他应用打开。") {
        SettingsRow(
            title = "打开工作区",
            subtitle = Paths.workspace(appContext).absolutePath,
            onClick = onOpenWorkspace,
        )
        ClaudeDivider()
        SettingsRow(
            title = "存储占用",
            subtitle = usage?.let {
                "工作区 ${formatBytes(it.workspaceBytes)} · 会话 ${formatBytes(it.sessionBytes)}"
            } ?: "安装引擎后可查看",
            trailing = usage?.let {
                {
                    Text(
                        formatBytes(it.totalBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.stone,
                    )
                }
            },
        )
        ClaudeDivider()
        SettingsRow(
            title = "清理 / 卸载",
            subtitle = "可仅卸载引擎，或连同工作区与会话一起删除",
            onClick = onUninstall,
        )
    }
}

// ---------------------------------------------------------------- advanced
@Composable
internal fun AdvancedPage(
    settings: AppSettings,
    scope: CoroutineScope,
    container: AppContainer,
    onOpenEnv: () -> Unit,
) {
    SettingsPageHeader(
        title = "高级",
        intro = "一般不需要改动；排障时可用。",
    )
    SettingsSection("更新", "每次打开 App 查询 npm registry。") {
        SettingsRow(
            title = "启动时自动检查更新",
            subtitle = "关闭后仍可在「引擎与权限」手动检查",
            trailing = {
                WarmSwitch(settings.autoUpdate) { on ->
                    scope.launch { container.settings.edit { it.copy(autoUpdate = on) } }
                }
            },
        )
    }
    SettingsSection("系统提示词", "追加到官方系统提示词末尾，下一轮对话生效。") {
        ClaudeField(
            label = "追加系统提示词",
            value = settings.extraSystemPrompt,
            placeholder = "例如：这台机器已 root，优先用 /data/adb 下的路径",
            singleLine = false,
            onChange = { v -> scope.launch { container.settings.edit { it.copy(extraSystemPrompt = v) } } },
        )
    }
    SettingsSection("环境变量", null) {
        val lines = settings.extraEnv.lines().count { it.isNotBlank() }
        SettingsRow(
            title = "额外环境变量",
            subtitle = if (lines == 0) "未设置" else "已设置 $lines 条 · 点击编辑",
            onClick = onOpenEnv,
        )
    }
    SettingsSection("运行限制", "0 = 使用 Claude Code 默认值。") {
        ClaudeField(
            label = "最大轮数（0 = 默认）",
            value = if (settings.maxTurns == 0) "" else settings.maxTurns.toString(),
            placeholder = "0",
            keyboardType = KeyboardType.Number,
            onChange = { v ->
                val n = v.filter { it.isDigit() }.toIntOrNull() ?: 0
                scope.launch { container.settings.edit { it.copy(maxTurns = n) } }
            },
        )
    }
}

// ---------------------------------------------------------------- about
@Composable
internal fun AboutPage(
    appContext: Context,
    logs: List<String>,
    release: AppRelease?,
    releaseError: String?,
    checkingRelease: Boolean,
    testingEngine: Boolean,
    scope: CoroutineScope,
    container: AppContainer,
    onCheckRelease: () -> Unit,
    onTestingChange: (Boolean) -> Unit,
    onOpenLogs: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    // The last self-test output stays page-local: leaving 关于 discards it rather
    // than leaking a stale report into the next visit.
    var aboutSelfTest by remember { mutableStateOf<String?>(null) }
    SettingsPageHeader(
        title = "关于",
        intro = "版本、发布与诊断信息。",
    )
    SettingsSection("版本与发布", null) {
        InfoRow("应用版本", "Claudroid ${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
        InfoRow("后端", "Claude Code CLI（官方 npm 发布物）")
        ClaudeDivider()
        val latest = release
        val status = latest?.let { ReleaseCheck.status(BuildConfig.VERSION_NAME, it.tag) }
        when {
            latest != null -> SettingsRow(
                title = "最新发布",
                subtitle = "v${latest.tag} · " + when (status) {
                    ReleaseStatus.UP_TO_DATE -> "已是最新"
                    ReleaseStatus.UPDATE_AVAILABLE -> "有新版本可下载"
                    ReleaseStatus.DEV_BUILD -> "当前是本地构建"
                    null -> ""
                },
                onClick = { openUrl(appContext, latest.url) },
                trailing = {
                    Text(
                        if (status == ReleaseStatus.UPDATE_AVAILABLE) "下载" else "发布页",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.accentInk,
                    )
                },
            )
            checkingRelease -> SettingsRow(
                title = "最新发布",
                subtitle = "正在检查…",
                trailing = {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 1.6.dp,
                        color = colors.orange,
                    )
                },
            )
            else -> SettingsRow(
                title = "检查发布版本",
                subtitle = "网络不可用时可以重试，或直接打开项目 Release 页",
                onClick = onCheckRelease,
            )
        }
        releaseError?.let {
            Note(
                "无法连接 GitHub：$it。可以重试，或手动打开项目的 Release 页。",
                colors.stone,
                colors.surface1,
            )
        }
    }

    SettingsSection("诊断", "安装、启动与工具调用的原始输出。") {
        SettingsRow(
            title = "引擎日志（${logs.size}）",
            subtitle = "完整日志、复制与排查",
            onClick = onOpenLogs,
        )
        ClaudeDivider()
        SettingsRow(
            title = "运行自检",
            subtitle = if (testingEngine) "正在检查 CLI、架构与路径…" else "检查 CLI、PRoot/chroot 与工作区",
            onClick = {
                if (!testingEngine) {
                    onTestingChange(true)
                    scope.launch {
                        val result = container.engine.selfTest()
                        aboutSelfTest = result
                        onTestingChange(false)
                    }
                }
            },
            trailing = if (testingEngine) {
                {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 1.6.dp,
                        color = colors.orange,
                    )
                }
            } else null,
        )
        aboutSelfTest?.let { CodeCard(it, label = "SELFTEST", maxHeight = 220.dp) }
    }
}

// ---------------------------------------------------------------- third level
@Composable
internal fun PermissionsPage(
    settings: AppSettings,
    scope: CoroutineScope,
    container: AppContainer,
) {
    val colors = MaterialTheme.appColors
    SettingsPageHeader(
        title = "权限模式",
        intro = "--permission-mode 决定 Claude 能直接执行哪些工具；修改后下一轮对话生效。",
    )
    SettingsSection("模式", "没有交互式宿主时，需要批准的工具调用会被直接拒绝。") {
        PermissionMode.entries.forEachIndexed { index, mode ->
            SettingsOptionRow(
                title = mode.label,
                description = mode.hint,
                selected = settings.permissionMode == mode,
                onClick = {
                    scope.launch { container.settings.edit { it.copy(permissionMode = mode) } }
                },
            )
            if (index != PermissionMode.entries.lastIndex) {
                ClaudeDivider(Modifier.padding(horizontal = 8.dp))
            }
        }
    }
    SettingsSection("关于「自动」", null) {
        Note(
            "OpenAI 兼容代理与多数第三方网关没有分类器；可在「功能与实验 → Auto 权限分类器模型」指定，" +
                "或改用「自动改文件」「完全放行」。",
            colors.graphite,
            colors.surface1,
        )
    }
}

@Composable
internal fun EngineLogsPage(logs: List<String>) {
    val text = remember(logs) {
        logs.joinToString("\n").ifBlank { "暂无日志" }
    }
    SettingsPageHeader(
        title = "引擎日志",
        intro = "安装、启动与工具调用的原始输出，保留最近 600 行。",
    )
    SettingsSection("输出", "点右上角图标复制全部日志。") {
        CodeCard(text, label = "ENGINE LOG", maxHeight = 460.dp)
    }
}

@Composable
internal fun EnvPage(
    settings: AppSettings,
    scope: CoroutineScope,
    container: AppContainer,
) {
    val colors = MaterialTheme.appColors
    SettingsPageHeader(
        title = "环境变量",
        intro = "每行 KEY=VALUE，写入 CLI 进程环境；修改即时保存，下一轮对话生效。",
    )
    SettingsSection("额外环境变量", null) {
        ClaudeField(
            label = "KEY=VALUE（每行一条）",
            value = settings.extraEnv,
            placeholder = "ANTHROPIC_CUSTOM_HEADERS=X-Foo: bar",
            singleLine = false,
            onChange = { v -> scope.launch { container.settings.edit { it.copy(extraEnv = v) } } },
        )
        Hint("不要在这里重复填写 API Key；Key 由「接口与模型」单独管理。")
    }
    SettingsSection("优先级", null) {
        Note(
            "这里写的同名 KEY 会覆盖「功能与实验」自动写入的 CLAUDE_CODE_* 变量。",
            colors.stone,
            colors.surface1,
        )
    }
}

// ---------------------------------------------------------------- shared chrome
@Composable
private fun Hint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
        color = MaterialTheme.appColors.stone,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** Quiet key/value line; deliberately not a [SettingsRow] so values stay secondary. */
@Composable
private fun InfoRow(key: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            key,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.appColors.graphite,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.appColors.stone,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 210.dp),
        )
    }
}

/** Small warm note; tone is used for border/text, with a matching 7% fill. */
@Composable
private fun Note(text: String, tone: Color, accent: Color) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clip(Radii.smShape)
            .background(accent.copy(alpha = 0.07f))
            .border(1.dp, tone.copy(alpha = 0.28f), Radii.smShape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = tone,
        )
    }
}

private fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}

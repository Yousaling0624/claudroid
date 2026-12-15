package app.claudroid.ui.settings.backup

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.claudroid.AppContainer
import app.claudroid.backup.AutoBackupPolicy
import app.claudroid.backup.BackupConfig
import app.claudroid.backup.BackupKind
import app.claudroid.backup.BackupManager
import app.claudroid.backup.BackupPhase
import app.claudroid.ui.components.GhostButton
import app.claudroid.ui.components.PrimaryButton
import app.claudroid.ui.components.SettingsGlassDialog
import app.claudroid.ui.glass.LiquidToggle
import app.claudroid.ui.glass.rememberPageGlass
import app.claudroid.ui.settings.components.SettingsCard
import app.claudroid.ui.settings.components.SettingsDropdown
import app.claudroid.ui.settings.components.SettingsItem
import app.claudroid.ui.settings.components.SettingsNote
import app.claudroid.ui.settings.components.SettingsNoteTone
import app.claudroid.ui.settings.components.SettingsOption
import app.claudroid.ui.settings.components.SettingsScaffold
import app.claudroid.ui.settings.components.SettingsSection
import app.claudroid.ui.theme.ClaudroidTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * "备份与恢复": saved-target summary, target editor, auto-backup schedule and the four
 * local/cloud operations, backed directly by [app.claudroid.backup.BackupManager].
 *
 * Saving a target is what re-arms the background job (`docs/BACKUP.md` §5.5), so both
 * the dropdown/switch edits and the explicit "保存配置" button go through
 * [persistBackupConfig]: save, reload, then `backupScheduler.sync(savedConfig())` — the
 * same sequence MainActivity uses on launch. Text fields stay local until saved so a
 * keystroke never rewrites `target.json`.
 *
 * The manager itself owns the one-task slot and all durable status; this page only adds
 * transport-shaped UI state (SAF pickers, notices) on top of `backup.status`.
 */
@Composable
fun BackupPage(
    container: AppContainer,
    onBack: () -> Unit,
    scrollState: ScrollState = rememberScrollState(),
    backLabel: String = "返回设置",
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by container.backup.status.collectAsState()
    val pageGlass = rememberPageGlass()

    // `config` is the persisted target (what run/restore/scheduler actually use);
    // `draft` is the form. Dropdown and switch commits persist immediately; free-text
    // edits wait for "保存配置".
    var config by remember { mutableStateOf(BackupConfig()) }
    var draft by remember { mutableStateOf(BackupConfig()) }
    var loaded by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var configNotice by remember { mutableStateOf<BackupNotice?>(null) }
    var actionNotice by remember { mutableStateOf<BackupNotice?>(null) }
    var confirm by remember { mutableStateOf<RestoreConfirm?>(null) }
    var pendingImportSettings by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val saved = withContext(Dispatchers.IO) { container.backup.savedConfig() }
        config = saved
        draft = saved
        loaded = true
    }

    val active = status.phase == BackupPhase.Working || saving
    val draftCloudReady = draft.kind != BackupKind.LOCAL && backupConfigIssues(draft).isEmpty()
    val savedCloudReady = config.kind != BackupKind.LOCAL && backupConfigIssues(config).isEmpty()
    val testing = status.phase == BackupPhase.Working && status.action == "test"

    fun commit(next: BackupConfig) {
        // Guard the switch too: before the async load finishes `draft` is only the
        // default, and saving it would overwrite the real target on disk.
        if (!loaded || active) return
        draft = next
        configNotice = null
        saving = true
        scope.launch {
            try {
                val persisted = persistBackupConfig(container, next)
                config = persisted
                // A fast second edit wins over the reloaded copy; config still tracks
                // what is on disk.
                if (draft == next) draft = persisted
                configNotice = BackupNotice("配置已保存。", SettingsNoteTone.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                configNotice = BackupNotice(
                    "配置没有保存成功（${errorMessage(e)}）。检查存储空间后重试。",
                    SettingsNoteTone.Danger,
                )
            } finally {
                saving = false
            }
        }
    }

    fun saveDraft() {
        if (active || !loaded || draft == config) return
        val next = draft
        saving = true
        configNotice = null
        scope.launch {
            try {
                val persisted = persistBackupConfig(container, next)
                config = persisted
                if (draft == next) draft = persisted
                configNotice = BackupNotice(
                    "配置已保存，自动备份调度已同步。",
                    SettingsNoteTone.Success,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                configNotice = BackupNotice(
                    "配置没有保存成功（${errorMessage(e)}）。检查存储空间后重试。",
                    SettingsNoteTone.Danger,
                )
            } finally {
                saving = false
            }
        }
    }

    fun testConnection() {
        if (active || !draftCloudReady) return
        configNotice = null
        scope.launch {
            try {
                val message = container.backup.test(draft)
                configNotice = BackupNotice(
                    message.ifBlank { "连接成功，目标可达。" },
                    SettingsNoteTone.Success,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                configNotice = if (isBackupCancelled(e)) {
                    BackupNotice("连接测试已取消。", SettingsNoteTone.Neutral)
                } else {
                    BackupNotice(
                        "连接失败：${errorMessage(e)}。${backupRetryHint(draft)}",
                        SettingsNoteTone.Danger,
                    )
                }
            }
        }
    }

    fun backupNow() {
        if (active || !savedCloudReady) return
        actionNotice = null
        scope.launch {
            try {
                val result = container.backup.run()
                actionNotice = BackupNotice(
                    "已备份 ${backupByteLabel(result.bytes)} 到 " +
                        result.target.ifBlank { backupTargetSummary(config) },
                    SettingsNoteTone.Success,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                actionNotice = actionFailure("备份失败", e, backupRetryHint(config))
            }
        }
    }

    fun restoreNow(restoreSettings: Boolean) {
        if (active) return
        actionNotice = null
        scope.launch {
            try {
                val result = container.backup.restore(restoreSettings)
                actionNotice = BackupNotice(restoreResultSummary(result), SettingsNoteTone.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                actionNotice = actionFailure("恢复失败", e, backupRetryHint(config))
            }
        }
    }

    fun exportTo(uri: Uri) {
        actionNotice = null
        scope.launch {
            try {
                val outcome = container.backup.export { file ->
                    withContext(Dispatchers.IO) { writeArchiveToUri(context, file, uri) }
                }
                actionNotice = if (outcome.cancelled) {
                    BackupNotice("已取消导出。", SettingsNoteTone.Neutral)
                } else {
                    BackupNotice(
                        "已导出备份文件（${backupByteLabel(outcome.bytes)}）",
                        SettingsNoteTone.Success,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                actionNotice = actionFailure(
                    "导出失败",
                    e,
                    "确认存储空间与所选位置后重试。",
                )
            }
        }
    }

    fun importFrom(uri: Uri, restoreSettings: Boolean) {
        actionNotice = null
        scope.launch {
            try {
                val result = container.backup.import(
                    read = { file ->
                        withContext(Dispatchers.IO) { copyUriToArchive(context, uri, file) }
                    },
                    restoreSettings = restoreSettings,
                )
                actionNotice = BackupNotice(restoreResultSummary(result), SettingsNoteTone.Success)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                actionNotice = actionFailure(
                    "导入失败",
                    e,
                    "确认选择的是 Claudroid 备份 ZIP 后重试。",
                )
            }
        }
    }

    // CreateDocument's contract receives the suggested file name; a null Uri means the
    // user backed out, which is not an error and must not start a backup.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) exportTo(uri)
    }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) importFrom(uri, pendingImportSettings)
    }

    Box(Modifier.fillMaxSize()) {
        SettingsScaffold(
            title = "备份与恢复",
            subtitle = "备份会话、工作区与设置；不包含 API Key、额外环境变量与远程主机令牌。",
            backLabel = backLabel,
            scrollState = scrollState,
            onBack = onBack,
        ) {
            SettingsSection("当前配置", description = "上次结果保存在本机，重启后仍可查看。") {
                BackupStatusCard(config = config, status = status)
                if (!loaded) SettingsNote("正在读取已保存的备份配置…")
            }

            if (status.phase == BackupPhase.Working && status.action != "test") {
                SettingsSection("进行中") {
                    BackupProgressCard(
                        status = status,
                        onCancel = {
                            container.backup.cancel()
                            actionNotice = BackupNotice("已请求取消当前操作。", SettingsNoteTone.Neutral)
                        },
                    )
                }
            }

            SettingsSection(
                title = "同步目标",
                description = "备份包含所有会话、工作区文件与设置；不含 API Key、额外环境变量与远程主机令牌。",
            ) {
                BackupTargetCard(
                    config = draft,
                    fieldsEnabled = loaded && !active,
                    testing = testing,
                    testEnabled = loaded && !active && draftCloudReady,
                    testHint = if (draftCloudReady) {
                        "用当前表单值访问目标，不会上传数据"
                    } else {
                        backupConfigRequirement(draft)
                    },
                    onChange = { next ->
                        if (!active) {
                            draft = next
                            configNotice = null
                        }
                    },
                    onTest = { testConnection() },
                    onCancelTest = { container.backup.cancel() },
                )
                Spacer(Modifier.height(ClaudroidTheme.spacing.sm))
                PrimaryButton(
                    text = when {
                        !loaded -> "正在读取…"
                        saving -> "正在保存…"
                        draft == config -> "配置已保存"
                        else -> "保存配置"
                    },
                    onClick = { saveDraft() },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = loaded && !active && draft != config,
                )
                if (loaded && draft != config && !saving) {
                    SettingsNote("有未保存的修改：保存后才会用于测试、备份与自动调度。")
                }
                configNotice?.let { SettingsNote(it.text, tone = it.tone) }
            }

            SettingsSection(
                title = "自动备份",
                description = "保存后由系统 JobScheduler 调度；任务或终端运行时会跳过当轮，失败下个周期重试。" +
                    "系统省电策略可能延后执行，应用被强行停止后需重新打开应用才会恢复。",
            ) {
                SettingsCard {
                    SettingsItem(
                        title = "后台自动备份",
                        subtitle = if (draft.auto.enabled) {
                            "已开启 · 只在有云目标时执行"
                        } else {
                            "关闭时仍可手动「立即备份」"
                        },
                        trailing = {
                            LiquidToggle(draft.auto.enabled) { value ->
                                if (!active) {
                                    commit(draft.copy(auto = draft.auto.copy(enabled = value)))
                                }
                            }
                        },
                    )
                    if (draft.auto.enabled) {
                        SettingsDropdown(
                            label = "备份间隔",
                            value = AutoBackupPolicy.normalizeInterval(draft.auto.intervalHours).toString(),
                            options = AutoBackupPolicy.INTERVAL_HOURS.map { hours ->
                                SettingsOption(
                                    value = hours.toString(),
                                    label = backupIntervalLabel(hours),
                                )
                            },
                            onSelect = { value ->
                                value.toIntOrNull()?.let { hours ->
                                    if (hours != draft.auto.intervalHours) {
                                        commit(draft.copy(auto = draft.auto.copy(intervalHours = hours)))
                                    }
                                }
                            },
                            enabled = !active,
                        )
                    }
                }
                val warning = autoBackupWarning(draft)
                if (warning.isNotEmpty()) SettingsNote(warning)
            }

            SettingsSection(
                title = "操作",
                description = "恢复是安全合并：不删除本机数据，工作区文件已存在则跳过。",
            ) {
                BackupActionsCard(
                    config = config,
                    active = active,
                    cloudReady = savedCloudReady,
                    onBackup = { backupNow() },
                    onRestore = {
                        if (!active && savedCloudReady) {
                            confirm = RestoreConfirm(fromCloud = true, restoreSettings = false)
                        }
                    },
                    onExport = {
                        if (!active) {
                            exportLauncher.launch(backupExportFileName(System.currentTimeMillis()))
                        }
                    },
                    onImport = {
                        if (!active) {
                            confirm = RestoreConfirm(fromCloud = false, restoreSettings = false)
                        }
                    },
                )
                if (config.kind != BackupKind.LOCAL && !savedCloudReady) {
                    val requirement = backupConfigRequirement(config)
                    if (requirement.isNotEmpty()) SettingsNote(requirement)
                }
                actionNotice?.let { SettingsNote(it.text, tone = it.tone) }
            }

            SettingsSection("说明") {
                SettingsNote("恢复只补充本机缺失的内容：备份里没有的本机会话与文件保持不动。")
                SettingsNote("任务或终端正在运行时会拒绝备份与恢复，请等这一轮结束后再试。")
                SettingsNote("GitHub 仓库走 Contents API，单文件上限 100 MB；更大的归档请改用 WebDAV 或 S3。")
            }
        }

        // A dialog is a separate window, but SettingsGlassDialog stays in this window
        // and samples the page layer, so it must be a sibling of the scaffold.
        confirm?.let { request ->
            SettingsGlassDialog(
                title = if (request.fromCloud) "从云端恢复？" else "从文件恢复？",
                message = "只补充本机缺失的内容：不删除本机数据；已有工作区文件会跳过，" +
                    "会话仅在备份较新时更新。",
                onDismiss = { confirm = null },
                frostedState = pageGlass,
            ) {
                SettingsCard {
                    SettingsItem(
                        title = "同时恢复设置",
                        subtitle = "用备份里的设置覆盖本机；API Key、环境变量与代理设置保持不变",
                        trailing = {
                            LiquidToggle(request.restoreSettings) { value ->
                                confirm = request.copy(restoreSettings = value)
                            }
                        },
                    )
                }
                Spacer(Modifier.height(ClaudroidTheme.spacing.md))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GhostButton("取消", { confirm = null })
                    Spacer(Modifier.width(ClaudroidTheme.spacing.xs))
                    PrimaryButton(
                        text = if (request.fromCloud) "恢复" else "选择文件并恢复",
                        onClick = {
                            confirm = null
                            if (request.fromCloud) {
                                restoreNow(request.restoreSettings)
                            } else {
                                pendingImportSettings = request.restoreSettings
                                importLauncher.launch(arrayOf("application/zip", "*/*"))
                            }
                        },
                    )
                }
            }
        }
    }
}

/** One inline result/error line under the card that produced it. */
private data class BackupNotice(val text: String, val tone: SettingsNoteTone)

/** Which confirmation is open and whether it also restores settings. */
private data class RestoreConfirm(val fromCloud: Boolean, val restoreSettings: Boolean)

/**
 * Saves the config, reloads what actually landed on disk, then syncs the JobScheduler.
 * The reload keeps the UI honest when the store had to fall back to defaults.
 */
private suspend fun persistBackupConfig(
    container: AppContainer,
    next: BackupConfig,
): BackupConfig = withContext(Dispatchers.IO) {
    container.backup.saveConfig(next)
    val saved = container.backup.savedConfig()
    container.backupScheduler.sync(saved)
    saved
}

private fun writeArchiveToUri(context: Context, file: File, uri: Uri) {
    val output = context.contentResolver.openOutputStream(uri)
        ?: throw IOException("无法打开所选位置")
    output.use { target ->
        file.inputStream().use { source -> source.copyTo(target) }
    }
}

private fun copyUriToArchive(context: Context, uri: Uri, file: File) {
    val input = context.contentResolver.openInputStream(uri)
        ?: throw IOException("无法读取所选文件")
    input.use { source ->
        file.outputStream().use { target -> source.copyTo(target) }
    }
}

private fun errorMessage(error: Throwable): String =
    error.message?.trim()?.takeIf { it.isNotBlank() } ?: "未知错误"

private fun isBackupCancelled(error: Throwable): Boolean =
    error.message?.trim() == BackupManager.CANCELLED_MESSAGE

private fun actionFailure(prefix: String, error: Throwable, hint: String): BackupNotice =
    when {
        isBackupCancelled(error) ->
            BackupNotice("已取消当前操作。", SettingsNoteTone.Neutral)
        error.message?.trim() == BackupManager.BUSY_MESSAGE ->
            BackupNotice("已有备份任务在进行，请等这一轮结束后再试。", SettingsNoteTone.Neutral)
        else ->
            BackupNotice("$prefix：${errorMessage(error)}。$hint", SettingsNoteTone.Danger)
    }

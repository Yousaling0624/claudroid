package app.claudroid.ui.settings.backup

import app.claudroid.backup.AutoBackupPolicy
import app.claudroid.backup.BackupConfig
import app.claudroid.backup.BackupKind
import app.claudroid.backup.BackupManager
import app.claudroid.backup.BackupRestoreResult
import app.claudroid.backup.BackupStatus
import app.claudroid.core.WorkspaceFiles
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

/**
 * Pure copy and formatting for the backup settings page.
 *
 * These live outside the composables so the exact wording can be pinned by JVM tests:
 * this page explains a destructive-looking operation ("恢复") and the next step after
 * every failure, and a dropped hint is a real regression. Nothing here reads or renders
 * a secret: passwords, secret keys and tokens never enter labels or error copy.
 */

/** Short name for the target picker and the summary row. */
internal fun backupKindLabel(kind: BackupKind): String = when (kind) {
    BackupKind.LOCAL -> "仅本地"
    BackupKind.WEBDAV -> "WebDAV"
    BackupKind.S3 -> "S3"
    BackupKind.GITHUB -> "GitHub 仓库"
}

/**
 * `WebDAV · dav.example.com`, `S3 · bucket`, `GitHub · owner/name`.
 *
 * Mirrors `BackupManager.label` but keeps an empty target readable: a half-filled
 * config must show just the kind instead of a dangling `S3 ·`.
 */
internal fun backupTargetSummary(config: BackupConfig): String = when (config.kind) {
    BackupKind.LOCAL -> "仅本地"
    BackupKind.WEBDAV -> {
        val raw = config.webdav.url.trim()
        val host = runCatching { URI(raw).host }.getOrNull().orEmpty()
        if (host.isBlank()) "WebDAV" else "WebDAV · $host"
    }
    BackupKind.S3 -> {
        val bucket = config.s3.bucket.trim()
        if (bucket.isEmpty()) "S3" else "S3 · $bucket"
    }
    BackupKind.GITHUB -> {
        val repo = config.github.repo.trim()
        if (repo.isEmpty()) "GitHub 仓库" else "GitHub · $repo"
    }
}

/** The three accepted intervals; out-of-contract values read as daily, like the host. */
internal fun backupIntervalLabel(hours: Int): String = when (AutoBackupPolicy.normalizeInterval(hours)) {
    72 -> "每 3 天"
    168 -> "每周"
    else -> "每天"
}

/** The summary row's value: "已关闭" or "已开启 · 每 3 天". */
internal fun backupAutoSummary(config: BackupConfig): String =
    if (config.auto.enabled) {
        "已开启 · ${backupIntervalLabel(config.auto.intervalHours)}"
    } else {
        "已关闭"
    }

/**
 * What a cloud action is still missing, in the order the fields appear. Empty for
 * [BackupKind.LOCAL], which has no target and is served by export/import instead.
 * Field names only — never values.
 */
internal fun backupConfigIssues(config: BackupConfig): List<String> = when (config.kind) {
    BackupKind.LOCAL -> emptyList()
    BackupKind.WEBDAV -> {
        val url = config.webdav.url.trim()
        when {
            url.isEmpty() -> listOf("文件地址")
            !url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true) ->
                listOf("文件地址（需以 http:// 或 https:// 开头）")
            else -> emptyList()
        }
    }
    BackupKind.S3 -> buildList {
        if (config.s3.bucket.trim().isEmpty()) add("存储桶")
        if (config.s3.region.trim().isEmpty()) add("区域")
        if (config.s3.accessKey.trim().isEmpty()) add("Access Key")
        if (config.s3.secretKey.isEmpty()) add("Secret Key")
    }
    BackupKind.GITHUB -> buildList {
        val repo = config.github.repo.trim()
        when {
            repo.isEmpty() -> add("仓库（owner/name）")
            !isGithubRepo(repo) -> add("仓库格式（owner/name）")
        }
        if (config.github.token.isBlank()) add("Token")
    }
}

/** Why cloud actions are disabled, or an empty string once the saved target is usable. */
internal fun backupConfigRequirement(config: BackupConfig): String {
    if (config.kind == BackupKind.LOCAL) {
        return "当前目标是「仅本地」。选择 WebDAV、S3 或 GitHub 仓库后可云端备份；也可以直接用下方的本地导出。"
    }
    val issues = backupConfigIssues(config)
    if (issues.isEmpty()) return ""
    return "还缺：${issues.joinToString("、")}。填好后云端操作才会启用。"
}

/**
 * Why an enabled auto backup will not run yet. The switch intentionally stays usable
 * while the target is incomplete: users may enable first and fill the target afterwards.
 */
internal fun autoBackupWarning(config: BackupConfig): String {
    if (!config.auto.enabled) return ""
    if (config.kind == BackupKind.LOCAL) {
        return "自动备份需要云目标：把「目标类型」改为 WebDAV、S3 或 GitHub 仓库后才会执行；现在可以先用下方「导出到文件」。"
    }
    val issues = backupConfigIssues(config)
    if (issues.isEmpty()) return ""
    return "自动备份还缺：${issues.joinToString("、")}。补齐并保存后会在下个周期开始上传。"
}

/** Host action ids are the frozen wire vocabulary; render them in Chinese. */
internal fun backupActionLabel(action: String): String = when (action) {
    "backup" -> "备份"
    "restore" -> "恢复"
    "export" -> "导出"
    "import" -> "导入"
    "test" -> "连接测试"
    "" -> "备份"
    else -> action
}

/**
 * `刚刚 / N 分钟前 / N 小时前 / 昨天 / N 天前 / M月D日 / yyyy年M月D日`.
 * Empty for a missing timestamp so callers can skip the row. [now] is injectable.
 */
internal fun backupRelativeTime(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return ""
    val diff = now - millis
    if (diff < 0) return "刚刚"
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        diff < 172_800_000L -> "昨天"
        diff < 7L * 86_400_000L -> "${diff / 86_400_000L} 天前"
        else -> {
            val time = Calendar.getInstance().apply { timeInMillis = millis }
            val current = Calendar.getInstance().apply { timeInMillis = now }
            val month = time.get(Calendar.MONTH) + 1
            val day = time.get(Calendar.DAY_OF_MONTH)
            if (time.get(Calendar.YEAR) == current.get(Calendar.YEAR)) {
                "${month}月${day}日"
            } else {
                "${time.get(Calendar.YEAR)}年${month}月${day}日"
            }
        }
    }
}

/**
 * The status note under the summary. A failed message is followed by the next step so
 * the user is not left with a raw HTTP status; a user-requested cancellation is not a
 * failure and keeps its neutral wording.
 */
internal fun backupStatusMessage(status: BackupStatus, config: BackupConfig): String {
    val message = status.lastMessage.trim().ifBlank { status.error?.trim().orEmpty() }
    if (message.isEmpty()) return ""
    if (message == BackupManager.CANCELLED_MESSAGE) return message
    if (status.lastOk) return message
    return "$message ${backupRetryHint(config)}"
}

/** The next step offered after a failed cloud action. */
internal fun backupRetryHint(config: BackupConfig): String = when (config.kind) {
    BackupKind.LOCAL -> "可以改用下方的本地导出。"
    BackupKind.WEBDAV -> "检查文件地址、用户名和密码后重试。"
    BackupKind.S3 -> "检查存储桶、区域与密钥后重试。"
    BackupKind.GITHUB -> "检查仓库、分支与 Token 后重试。"
}

/** The toast-style summary after a restore/import, naming what was added and skipped. */
internal fun restoreResultSummary(result: BackupRestoreResult): String {
    val added = buildList {
        add("${result.sessionsAdded} 个会话")
        add("${result.filesAdded} 个文件")
        if (result.workspacesAdded > 0) add("${result.workspacesAdded} 个工作区")
    }
    val skipped = result.sessionsSkipped + result.filesSkipped
    val text = buildString {
        append("恢复完成：新增 ${added.joinToString("、")}")
        if (skipped > 0) append("；跳过 $skipped 项本机已有内容")
        if (result.settingsApplied) append("；设置已应用")
    }
    return text
}

/** One byte vocabulary app-wide; the workspace helper already owns the rounding. */
internal fun backupByteLabel(bytes: Long): String = WorkspaceFiles.humanSize(bytes)

/** Suggested SAF file name; injectable clock/time zone so the format is testable. */
internal fun backupExportFileName(
    millis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    val format = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).apply {
        this.timeZone = timeZone
    }
    return "claudroid-backup-${format.format(Date(millis))}.zip"
}

/** Whole-percent label clamped to 0–100; the progress bar uses the raw fraction. */
internal fun backupPercentLabel(fraction: Float): String =
    "${(fraction.coerceIn(0f, 1f) * 100f).roundToInt()}%"

/** Stage line while working; falls back to the action name when the host sends none. */
internal fun backupStageTitle(status: BackupStatus): String =
    status.stage.trim().ifBlank { "正在${backupActionLabel(status.action)}…" }

private fun isGithubRepo(repo: String): Boolean {
    val parts = repo.split('/')
    return parts.size == 2 && parts.all { it.isNotBlank() }
}

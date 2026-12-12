package app.claudroid.ui.settings.backup

import app.claudroid.backup.AutoBackupConfig
import app.claudroid.backup.BackupConfig
import app.claudroid.backup.BackupKind
import app.claudroid.backup.BackupPhase
import app.claudroid.backup.BackupRestoreResult
import app.claudroid.backup.BackupStatus
import app.claudroid.backup.GithubConfig
import app.claudroid.backup.S3Config
import app.claudroid.backup.WebDavConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class BackupFormatTest {

    @Test
    fun `kind labels cover the four targets`() {
        assertEquals("仅本地", backupKindLabel(BackupKind.LOCAL))
        assertEquals("WebDAV", backupKindLabel(BackupKind.WEBDAV))
        assertEquals("S3", backupKindLabel(BackupKind.S3))
        assertEquals("GitHub 仓库", backupKindLabel(BackupKind.GITHUB))
    }

    @Test
    fun `target summary names a filled target and tolerates an empty one`() {
        assertEquals("仅本地", backupTargetSummary(BackupConfig(kind = BackupKind.LOCAL)))
        assertEquals("WebDAV", backupTargetSummary(BackupConfig(kind = BackupKind.WEBDAV)))
        assertEquals(
            "WebDAV · dav.example.com",
            backupTargetSummary(
                BackupConfig(
                    kind = BackupKind.WEBDAV,
                    webdav = WebDavConfig(url = "https://dav.example.com/x/claudroid-backup.zip"),
                ),
            ),
        )
        assertEquals("S3", backupTargetSummary(BackupConfig(kind = BackupKind.S3)))
        assertEquals(
            "S3 · backups",
            backupTargetSummary(
                BackupConfig(kind = BackupKind.S3, s3 = S3Config(bucket = "backups")),
            ),
        )
        assertEquals("GitHub 仓库", backupTargetSummary(BackupConfig(kind = BackupKind.GITHUB)))
        assertEquals(
            "GitHub · owner/name",
            backupTargetSummary(
                BackupConfig(kind = BackupKind.GITHUB, github = GithubConfig(repo = "owner/name")),
            ),
        )
    }

    @Test
    fun `interval labels fall back to daily outside the contract`() {
        assertEquals("每天", backupIntervalLabel(24))
        assertEquals("每 3 天", backupIntervalLabel(72))
        assertEquals("每周", backupIntervalLabel(168))
        assertEquals("每天", backupIntervalLabel(25))
        assertEquals("每天", backupIntervalLabel(0))
    }

    @Test
    fun `auto summary reflects the switch and interval`() {
        assertEquals("已关闭", backupAutoSummary(BackupConfig()))
        assertEquals(
            "已开启 · 每 3 天",
            backupAutoSummary(
                BackupConfig(auto = AutoBackupConfig(enabled = true, intervalHours = 72)),
            ),
        )
    }

    @Test
    fun `config issues list field names only and never echo secrets`() {
        val webdav = BackupConfig(kind = BackupKind.WEBDAV)
        assertEquals(listOf("文件地址"), backupConfigIssues(webdav))
        assertEquals(
            listOf("文件地址（需以 http:// 或 https:// 开头）"),
            backupConfigIssues(
                BackupConfig(kind = BackupKind.WEBDAV, webdav = WebDavConfig(url = "ftp://dav.example.com")),
            ),
        )
        assertEquals(
            emptyList<String>(),
            backupConfigIssues(
                BackupConfig(
                    kind = BackupKind.WEBDAV,
                    webdav = WebDavConfig(url = "https://dav.example.com/x.zip"),
                ),
            ),
        )

        val secret = "top-secret-value"
        val s3 = BackupConfig(
            kind = BackupKind.S3,
            s3 = S3Config(bucket = "", region = "", accessKey = "", secretKey = ""),
        )
        assertEquals(listOf("存储桶", "区域", "Access Key", "Secret Key"), backupConfigIssues(s3))

        // A filled secret must never turn into issue text, even while other fields
        // are still missing.
        val secretOnly = s3.copy(s3 = S3Config(region = "", secretKey = secret))
        assertEquals(listOf("存储桶", "区域", "Access Key"), backupConfigIssues(secretOnly))
        assertFalse(backupConfigIssues(secretOnly).joinToString("、").contains(secret))

        val filledS3 = s3.copy(
            s3 = S3Config(bucket = "bucket", region = "us-east-1", accessKey = "key", secretKey = secret),
        )
        assertEquals(emptyList<String>(), backupConfigIssues(filledS3))

        val github = BackupConfig(
            kind = BackupKind.GITHUB,
            github = GithubConfig(repo = "owner", token = ""),
        )
        assertEquals(listOf("仓库格式（owner/name）", "Token"), backupConfigIssues(github))
    }

    @Test
    fun `requirement and auto warning point at the next step`() {
        val local = BackupConfig()
        assertTrue(backupConfigRequirement(local).contains("仅本地"))
        assertTrue(backupConfigRequirement(local).contains("导出"))
        assertTrue(autoBackupWarning(local.copy(auto = AutoBackupConfig(enabled = true))).contains("云目标"))

        val incomplete = BackupConfig(kind = BackupKind.WEBDAV)
        assertTrue(backupConfigRequirement(incomplete).startsWith("还缺："))
        assertTrue(
            autoBackupWarning(incomplete.copy(auto = AutoBackupConfig(enabled = true)))
                .startsWith("自动备份还缺："),
        )
        assertEquals("", autoBackupWarning(incomplete.copy(auto = AutoBackupConfig(enabled = false))))
    }

    @Test
    fun `relative time follows the documented buckets`() {
        val zone = TimeZone.getDefault()
        val now = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 12, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("", backupRelativeTime(0, now))
        assertEquals("刚刚", backupRelativeTime(now - 59_999, now))
        assertEquals("1 分钟前", backupRelativeTime(now - 60_000, now))
        assertEquals("59 分钟前", backupRelativeTime(now - 3_599_999, now))
        assertEquals("1 小时前", backupRelativeTime(now - 3_600_000, now))
        assertEquals("23 小时前", backupRelativeTime(now - 86_399_999, now))
        assertEquals("昨天", backupRelativeTime(now - 24L * 3_600_000, now))
        assertEquals("3 天前", backupRelativeTime(now - 3L * 86_400_000, now))

        val old = Calendar.getInstance(zone).apply {
            set(2026, Calendar.JANUARY, 3, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("1月3日", backupRelativeTime(old, now))

        val previousYear = Calendar.getInstance(zone).apply {
            set(2025, Calendar.MARCH, 8, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("2025年3月8日", backupRelativeTime(previousYear, now))
    }

    @Test
    fun `action labels use the host vocabulary`() {
        assertEquals("备份", backupActionLabel("backup"))
        assertEquals("恢复", backupActionLabel("restore"))
        assertEquals("导出", backupActionLabel("export"))
        assertEquals("导入", backupActionLabel("import"))
        assertEquals("连接测试", backupActionLabel("test"))
        assertEquals("备份", backupActionLabel(""))
        assertEquals("custom", backupActionLabel("custom"))
    }

    @Test
    fun `status message appends a retry hint only for failures`() {
        val webdav = BackupConfig(kind = BackupKind.WEBDAV)
        val ok = BackupStatus(lastAt = 1L, lastMessage = "已备份到 WebDAV · dav.example.com", lastOk = true)
        assertEquals("已备份到 WebDAV · dav.example.com", backupStatusMessage(ok, webdav))

        val failed = ok.copy(lastMessage = "HTTP 403", lastOk = false)
        assertTrue(backupStatusMessage(failed, webdav).startsWith("HTTP 403"))
        assertTrue(backupStatusMessage(failed, webdav).contains("检查文件地址"))

        val cancelled = ok.copy(lastMessage = "已取消", lastOk = false)
        assertEquals("已取消", backupStatusMessage(cancelled, webdav))
    }

    @Test
    fun `restore summary reports additions skips and applied settings`() {
        val result = BackupRestoreResult(
            sessionsAdded = 2,
            sessionsSkipped = 1,
            filesAdded = 10,
            filesSkipped = 3,
            workspacesAdded = 1,
            settingsApplied = true,
            createdAt = 0L,
        )
        val summary = restoreResultSummary(result)
        assertTrue(summary.contains("新增 2 个会话、10 个文件、1 个工作区"))
        assertTrue(summary.contains("跳过 4 项本机已有内容"))
        assertTrue(summary.contains("设置已应用"))

        val plain = restoreResultSummary(
            BackupRestoreResult(
                sessionsAdded = 0,
                sessionsSkipped = 0,
                filesAdded = 0,
                filesSkipped = 0,
                workspacesAdded = 0,
                settingsApplied = false,
                createdAt = 0L,
            ),
        )
        assertEquals("恢复完成：新增 0 个会话、0 个文件", plain)
    }

    @Test
    fun `export file name is stable in a fixed time zone`() {
        val zone = TimeZone.getTimeZone("UTC")
        val millis = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 12, 22, 10, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("claudroid-backup-20261212-2210.zip", backupExportFileName(millis, zone))
    }

    @Test
    fun `percent and stage labels clamp and fall back`() {
        assertEquals("0%", backupPercentLabel(0f))
        assertEquals("43%", backupPercentLabel(0.426f))
        assertEquals("0%", backupPercentLabel(-1f))
        assertEquals("100%", backupPercentLabel(1.5f))

        assertEquals(
            "正在备份…",
            backupStageTitle(BackupStatus(phase = BackupPhase.Working, action = "backup")),
        )
        assertEquals(
            "上传中",
            backupStageTitle(BackupStatus(phase = BackupPhase.Working, stage = "上传中", action = "backup")),
        )
    }

    @Test
    fun `byte labels reuse the workspace vocabulary`() {
        assertEquals("0 B", backupByteLabel(0))
        assertEquals("512 B", backupByteLabel(512))
        assertEquals("1.5 KB", backupByteLabel(1_536))
        assertEquals("2.0 MB", backupByteLabel(2L * 1024 * 1024))
    }
}

package app.claudroid.ui.settings.remote

import app.claudroid.core.WorkspaceFiles
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure formatting helpers for the remote-host pages.
 *
 * These stay out of Composables so the exact copy can be pinned by JVM tests: the
 * settings pages are read at a glance, and a missing "刚刚" or a locale-dependent
 * decimal separator is worth catching before a device build.
 */

/** Relative time used on host rows; an unknown timestamp is never rendered as 1970. */
internal fun remoteTimeLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return "未知"
    val diff = now - millis
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        else -> {
            val calendar = Calendar.getInstance().apply { timeInMillis = millis }
            "${calendar.get(Calendar.MONTH) + 1} 月 ${calendar.get(Calendar.DAY_OF_MONTH)} 日"
        }
    }
}

/**
 * Compact age for a CLI transcript row. Older transcripts switch to days/months
 * because an absolute date is more useful than "120 天前".
 */
internal fun remoteSessionTimeLabel(millis: Long, now: Long = System.currentTimeMillis()): String {
    if (millis <= 0) return ""
    val diff = (now - millis).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> "刚刚"
        diff < 3_600_000L -> "${diff / 60_000L} 分钟前"
        diff < 86_400_000L -> "${diff / 3_600_000L} 小时前"
        diff < 30L * 86_400_000L -> "${diff / 86_400_000L} 天前"
        else -> "${diff / (30L * 86_400_000L)} 个月前"
    }
}

/** Absolute timestamp for a file row; zero means the host did not report one. */
internal fun remoteFileTime(
    millis: Long,
    timeZone: TimeZone = TimeZone.getDefault(),
): String {
    if (millis <= 0) return "未知"
    val format = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).apply {
        this.timeZone = timeZone
    }
    return format.format(Date(millis))
}

/** Same units and rounding as the workspace browser; one byte vocabulary app-wide. */
internal fun remoteByteLabel(bytes: Long): String = WorkspaceFiles.humanSize(bytes)

/** Last path segment for a host path using either POSIX or Windows separators. */
internal fun remoteBasename(path: String): String {
    val clean = path.trim()
    if (clean.isEmpty()) return ""
    val trimmed = clean.trimEnd('/', '\\')
    if (trimmed.isEmpty()) return clean.firstOrNull()?.toString().orEmpty()
    val cut = trimmed.indexOfLast { it == '/' || it == '\\' }
    return if (cut < 0) trimmed else trimmed.substring(cut + 1).ifEmpty { trimmed }
}

/**
 * Builds a synthetic claudroid pairing URI from the manual form, then feeds it to
 * [app.claudroid.remote.PairingPayload.tryParse]. The manual and QR paths therefore
 * share one validator: URL scheme/host/query rules, code normalization and the
 * 40-character name cap cannot drift apart.
 */
internal fun buildPairingText(baseUrl: String, code: String, name: String): String =
    "claudroid://pair?v=1" +
        "&url=${encodePairingPart(baseUrl)}" +
        "&code=${encodePairingPart(code)}" +
        "&name=${encodePairingPart(name)}"

private fun encodePairingPart(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name())

package app.claudroid.ui.settings.remote

import app.claudroid.remote.PairingPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RemoteFormatTest {

    @Test
    fun `byte labels use the workspace vocabulary`() {
        assertEquals("0 B", remoteByteLabel(0))
        assertEquals("512 B", remoteByteLabel(512))
        assertEquals("1.0 KB", remoteByteLabel(1L shl 10))
        assertEquals("1.5 KB", remoteByteLabel(1_536))
        assertEquals("10 KB", remoteByteLabel(10L shl 10))
        assertEquals("1.0 MB", remoteByteLabel(1L shl 20))
        assertEquals("1.5 GB", remoteByteLabel((3L shl 30) / 2))
    }

    @Test
    fun `relative host time keeps unknown zeroes out of the UI`() {
        val now = 1_800_000_000_000L
        assertEquals("未知", remoteTimeLabel(0, now))
        assertEquals("未知", remoteTimeLabel(-1, now))
        assertEquals("刚刚", remoteTimeLabel(now - 59_999, now))
        assertEquals("1 分钟前", remoteTimeLabel(now - 60_000, now))
        assertEquals("59 分钟前", remoteTimeLabel(now - 3_599_999, now))
        assertEquals("1 小时前", remoteTimeLabel(now - 3_600_000, now))
        assertEquals("23 小时前", remoteTimeLabel(now - 86_399_999, now))
    }

    @Test
    fun `an old host timestamp falls back to month and day`() {
        val zone = TimeZone.getDefault()
        val now = Calendar.getInstance(zone).apply {
            set(2026, Calendar.DECEMBER, 12, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val old = Calendar.getInstance(zone).apply {
            set(2026, Calendar.JANUARY, 3, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("1 月 3 日", remoteTimeLabel(old, now))
    }

    @Test
    fun `session age switches from days to months`() {
        val now = 1_800_000_000_000L
        fun ago(millis: Long) = remoteSessionTimeLabel(now - millis, now)

        assertEquals("", remoteSessionTimeLabel(0, now))
        assertEquals("刚刚", ago(59_999))
        assertEquals("2 分钟前", ago(2 * 60_000L))
        assertEquals("3 小时前", ago(3 * 3_600_000L))
        assertEquals("4 天前", ago(4 * 86_400_000L))
        assertEquals("2 个月前", ago(60 * 86_400_000L))
    }

    @Test
    fun `file time is an absolute clock stamped in the requested zone`() {
        // Zero is the protocol's "unknown" marker; use one second later to exercise
        // the formatter itself instead of the special case.
        assertEquals("未知", remoteFileTime(0, TimeZone.getTimeZone("UTC")))
        assertEquals("1970-01-01 00:00", remoteFileTime(1_000, TimeZone.getTimeZone("UTC")))
        assertEquals("1970-01-01 08:00", remoteFileTime(1_000, TimeZone.getTimeZone("Asia/Shanghai")))
    }

    @Test
    fun `basename understands both separator families and trailing slashes`() {
        assertEquals("", remoteBasename(""))
        assertEquals("", remoteBasename("   "))
        assertEquals("/", remoteBasename("/"))
        assertEquals("home", remoteBasename("/home/"))
        assertEquals("project", remoteBasename("/home/me/project"))
        assertEquals("project", remoteBasename("/home/me/project///"))
        assertEquals("a.txt", remoteBasename("C:\\Users\\me\\a.txt"))
        assertEquals("me", remoteBasename("C:\\Users\\me\\"))
        assertEquals("C:", remoteBasename("C:\\"))
    }

    @Test
    fun `manual form text is accepted by the shared pairing parser`() {
        val parsed = requireNotNull(
            PairingPayload.tryParse(
                buildPairingText(
                    baseUrl = "https://claude.example.com/claude",
                    code = " abcd2345 ",
                    name = "开发 机 & dev",
                ),
            ),
        )
        assertEquals("https://claude.example.com/claude", parsed.baseUrl)
        assertEquals("ABCD2345", parsed.code)
        assertEquals("开发 机 & dev", parsed.name)

        // The same helper rejects values the manual form should not accept.
        assertNull(PairingPayload.tryParse(buildPairingText("ftp://example.com", "ABCD2345", "")))
        assertNull(PairingPayload.tryParse(buildPairingText("https://example.com", "SHORT", "")))
    }
}

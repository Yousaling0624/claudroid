package app.claudroid.ui.components

import app.claudroid.data.ChatSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SessionGroupingTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val today = LocalDate.of(2026, 12, 13)

    private fun at(daysAgo: Long, hour: Int = 12): Long =
        today.minusDays(daysAgo).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun session(id: String, daysAgo: Long, hour: Int = 12): ChatSession =
        ChatSession(id = id, title = id, updatedAt = at(daysAgo, hour))

    @Test
    fun `sessions split into the four drawer buckets`() {
        val sessions = listOf(
            session("today", 0),
            session("yesterday", 1),
            session("three-days", 3),
            session("six-days", 6),
            session("seven-days", 7),
            session("old", 10),
        )

        val groups = groupSessions(sessions, now = at(0), zone = zone)

        assertEquals(
            listOf(
                SessionBucket.TODAY,
                SessionBucket.YESTERDAY,
                SessionBucket.PAST_WEEK,
                SessionBucket.EARLIER,
            ),
            groups.map { it.bucket },
        )
        assertEquals(listOf("today"), groups[0].sessions.map { it.id })
        assertEquals(listOf("yesterday"), groups[1].sessions.map { it.id })
        assertEquals(listOf("three-days", "six-days"), groups[2].sessions.map { it.id })
        assertEquals(listOf("seven-days", "old"), groups[3].sessions.map { it.id })
    }

    @Test
    fun `drawer titles keep past week separate from earlier`() {
        val groups = drawerGroups(
            listOf(
                session("today", 0),
                session("yesterday", 1),
                session("three-days", 3),
                session("old", 10),
            ),
            now = at(0),
            zone = zone,
        )

        assertEquals(listOf("今天", "昨天", "过去 7 天", "更早"), groups.map { it.title })
    }

    @Test
    fun `empty history has no groups`() {
        assertTrue(drawerGroups(emptyList()).isEmpty())
    }

    @Test
    fun `future timestamps count as today instead of being dropped`() {
        val future = ChatSession(id = "future", title = "future", updatedAt = at(-1))
        val groups = groupSessions(listOf(future), now = at(0), zone = zone)

        assertEquals(SessionBucket.TODAY, groups.single().bucket)
    }
}

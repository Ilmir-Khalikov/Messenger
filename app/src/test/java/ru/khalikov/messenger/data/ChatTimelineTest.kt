package ru.khalikov.messenger.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ChatTimelineTest {
    @Test
    fun groupsNearbyMessagesIntoOneSession() {
        val start = time(2026, Calendar.NOVEMBER, 27, 18, 0)
        val messages = listOf(
            message("1", start),
            message("2", start + 2 * 60 * 1000),
            message("3", start + 30 * 60 * 1000)
        )

        val timeline = buildMessageTimeline(messages, nowMillis = start + 30 * 60 * 1000)
        val sessions = timeline.filterIsInstance<ChatTimelineEntry.Session>()

        assertEquals(2, sessions.size)
        assertEquals(5, timeline.size)
        assertTrue(sessions[0].label.startsWith("Сегодня, 18:00"))
        assertTrue(sessions[1].label.startsWith("Сегодня, 18:30"))
    }

    @Test
    fun newDayStartsAnotherSession() {
        val start = time(2026, Calendar.NOVEMBER, 27, 23, 55)
        val nextDay = start + 10 * 60 * 1000
        val timeline = buildMessageTimeline(
            messages = listOf(message("1", start), message("2", nextDay)),
            nowMillis = nextDay,
            sessionGapMillis = 15 * 60 * 1000
        )
        val sessions = timeline.filterIsInstance<ChatTimelineEntry.Session>()

        assertEquals(2, sessions.size)
        assertTrue(sessions[0].label.startsWith("Вчера, 23:55"))
        assertTrue(sessions[1].label.startsWith("Сегодня, 0:05"))
    }

    @Test
    fun chatIdIsStableForBothParticipants() {
        assertEquals(chatIdOf("bbb", "aaa"), chatIdOf("aaa", "bbb"))
        assertTrue(chatIdOf("aaa", "bbb").startsWith("aaa_"))
    }

    @Test
    fun publicIdQueryDropsAtSignAndCase() {
        assertEquals("idexample2", normalizePublicIdQuery("  @IDExample2 "))
        assertEquals("", normalizePublicIdQuery("@"))
    }

    private fun message(id: String, createdAt: Long) =
        ChatMessage(id = id, senderId = "user", text = id, createdAt = createdAt)

    private fun time(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}

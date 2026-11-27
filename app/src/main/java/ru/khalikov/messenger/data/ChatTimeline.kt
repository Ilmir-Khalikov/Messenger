package ru.khalikov.messenger.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val SESSION_GAP_MILLIS = 15 * 60 * 1000L

fun chatIdOf(firstUid: String, secondUid: String): String {
    require(firstUid.isNotBlank() && secondUid.isNotBlank() && firstUid != secondUid)
    return if (firstUid < secondUid) "${firstUid}_$secondUid" else "${secondUid}_$firstUid"
}

fun normalizePublicIdQuery(raw: String): String =
    raw.trim().trimStart('@').trim().lowercase(Locale.ROOT)

fun buildMessageTimeline(
    messages: List<ChatMessage>,
    nowMillis: Long = System.currentTimeMillis(),
    sessionGapMillis: Long = SESSION_GAP_MILLIS,
    todayTemplate: String = "Сегодня, %1\$s",
    yesterdayTemplate: String = "Вчера, %1\$s"
): List<ChatTimelineEntry> {
    if (messages.isEmpty()) return emptyList()
    val sorted = messages.sortedBy { it.createdAt }
    val timeline = mutableListOf<ChatTimelineEntry>()
    sorted.forEachIndexed { index, message ->
        val previous = sorted.getOrNull(index - 1)
        val startsSession = previous == null ||
            message.createdAt - previous.createdAt >= sessionGapMillis ||
            !isSameDay(previous.createdAt, message.createdAt)
        if (startsSession) {
            timeline += ChatTimelineEntry.Session(
                label = formatSessionLabel(
                    startedAt = message.createdAt,
                    nowMillis = nowMillis,
                    todayTemplate = todayTemplate,
                    yesterdayTemplate = yesterdayTemplate
                ),
                startedAt = message.createdAt
            )
        }
        timeline += ChatTimelineEntry.Bubble(message)
    }
    return timeline
}

fun formatSessionLabel(
    startedAt: Long,
    nowMillis: Long = System.currentTimeMillis(),
    todayTemplate: String = "Сегодня, %1\$s",
    yesterdayTemplate: String = "Вчера, %1\$s"
): String {
    val clock = SimpleDateFormat("H:mm", Locale("ru")).format(Date(startedAt))
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return when {
        isSameDay(startedAt, nowMillis) -> String.format(Locale("ru"), todayTemplate, clock)
        isSameDay(startedAt, yesterday.timeInMillis) -> String.format(Locale("ru"), yesterdayTemplate, clock)
        else -> SimpleDateFormat("d MMMM, H:mm", Locale("ru")).format(Date(startedAt))
    }
}

fun formatChatListTime(
    millis: Long,
    nowMillis: Long = System.currentTimeMillis(),
    yesterdayLabel: String = "Вчера"
): String {
    if (millis <= 0L) return ""
    if (isSameDay(millis, nowMillis)) {
        return SimpleDateFormat("H:mm", Locale("ru")).format(Date(millis))
    }
    val yesterday = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    if (isSameDay(millis, yesterday.timeInMillis)) return yesterdayLabel
    return SimpleDateFormat("d MMM", Locale("ru")).format(Date(millis))
}

private fun isSameDay(firstMillis: Long, secondMillis: Long): Boolean {
    val first = Calendar.getInstance().apply { timeInMillis = firstMillis }
    val second = Calendar.getInstance().apply { timeInMillis = secondMillis }
    return first.get(Calendar.YEAR) == second.get(Calendar.YEAR) &&
        first.get(Calendar.DAY_OF_YEAR) == second.get(Calendar.DAY_OF_YEAR)
}

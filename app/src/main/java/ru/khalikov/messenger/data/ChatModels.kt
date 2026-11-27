package ru.khalikov.messenger.data

data class ChatSummary(
    val peerUid: String = "",
    val peerNickname: String = "",
    val peerPublicId: String = "",
    val peerPhotoUrl: String = "",
    val lastMessage: String = "",
    val lastMessageAt: Long = 0L,
    val lastSenderId: String = "",
    val unreadCount: Int = 0
)

data class ChatMessage(
    val id: String = "",
    val senderId: String = "",
    val text: String = "",
    val createdAt: Long = 0L
)

data class MessagesState(
    val messages: List<ChatMessage> = emptyList(),
    val loaded: Boolean = false
)

sealed interface ChatTimelineEntry {
    val key: String

    data class Session(val label: String, val startedAt: Long) : ChatTimelineEntry {
        override val key: String = "session-$startedAt"
    }

    data class Bubble(val message: ChatMessage) : ChatTimelineEntry {
        override val key: String = message.id
    }
}

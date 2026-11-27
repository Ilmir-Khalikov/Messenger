package ru.khalikov.messenger.data

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class ChatRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun observeInbox(uid: String): Flow<List<ChatSummary>> = callbackFlow {
        val registration = inboxCollection(uid)
            .orderBy("lastMessageAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val chats = snapshot?.documents?.map { it.toSummary() }.orEmpty()
                trySend(chats)
            }
        awaitClose { registration.remove() }
    }

    fun observeMessages(myUid: String, peerUid: String): Flow<List<ChatMessage>> = callbackFlow {
        val registration = firestore.collection(DIALOGS)
            .document(chatIdOf(myUid, peerUid))
            .collection(MESSAGES)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(MESSAGE_PAGE)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                val messages = snapshot?.documents
                    ?.map { it.toMessage() }
                    ?.sortedBy { it.createdAt }
                    .orEmpty()
                trySend(messages)
            }
        awaitClose { registration.remove() }
    }

    suspend fun sendMessage(me: UserProfile, peer: UserProfile, text: String) {
        val body = text.trim()
        require(body.isNotEmpty() && body.length <= MAX_MESSAGE_LENGTH)
        require(me.uid != peer.uid)
        val now = System.currentTimeMillis()
        val chatId = chatIdOf(me.uid, peer.uid)
        val batch = firestore.batch()
        val messageRef = firestore.collection(DIALOGS)
            .document(chatId)
            .collection(MESSAGES)
            .document()
        batch.set(
            messageRef,
            mapOf(
                "senderId" to me.uid,
                "text" to body,
                "createdAt" to now
            )
        )
        batch.set(inboxDocument(me.uid, peer.uid), inboxFields(peer, body, now, me.uid, unreadCount = 0))
        batch.set(
            inboxDocument(peer.uid, me.uid),
            inboxFields(me, body, now, me.uid, unreadCount = null),
            SetOptions.merge()
        )
        batch.commit().await()
    }

    suspend fun markRead(myUid: String, peerUid: String) {
        val ref = inboxDocument(myUid, peerUid)
        val snapshot = ref.get().await()
        if (!snapshot.exists()) return
        val unread = snapshot.getLong("unreadCount") ?: 0L
        if (unread != 0L) {
            ref.update("unreadCount", 0).await()
        }
    }

    private fun inboxFields(
        peer: UserProfile,
        lastMessage: String,
        lastMessageAt: Long,
        lastSenderId: String,
        unreadCount: Int?
    ): Map<String, Any> = mapOf(
        "peerUid" to peer.uid,
        "peerNickname" to peer.displayName(),
        "peerPublicId" to peer.publicId,
        "peerPhotoUrl" to peer.photoUrl,
        "lastMessage" to lastMessage,
        "lastMessageAt" to lastMessageAt,
        "lastSenderId" to lastSenderId,
        "unreadCount" to (unreadCount ?: FieldValue.increment(1))
    )

    private fun inboxCollection(uid: String) =
        firestore.collection(USER_CHATS).document(uid).collection(ITEMS)

    private fun inboxDocument(uid: String, peerUid: String) =
        inboxCollection(uid).document(peerUid)

    private fun DocumentSnapshot.toSummary(): ChatSummary = ChatSummary(
        peerUid = getString("peerUid").orEmpty().ifBlank { id },
        peerNickname = getString("peerNickname").orEmpty(),
        peerPublicId = getString("peerPublicId").orEmpty(),
        peerPhotoUrl = getString("peerPhotoUrl").orEmpty(),
        lastMessage = getString("lastMessage").orEmpty(),
        lastMessageAt = getLong("lastMessageAt") ?: 0L,
        lastSenderId = getString("lastSenderId").orEmpty(),
        unreadCount = (getLong("unreadCount") ?: 0L).toInt()
    )

    private fun DocumentSnapshot.toMessage(): ChatMessage = ChatMessage(
        id = id,
        senderId = getString("senderId").orEmpty(),
        text = getString("text").orEmpty(),
        createdAt = getLong("createdAt") ?: 0L
    )

    companion object {
        const val MAX_MESSAGE_LENGTH = 2000
        private const val MESSAGE_PAGE = 200L
        private const val USER_CHATS = "userChats"
        private const val ITEMS = "items"
        private const val DIALOGS = "dialogs"
        private const val MESSAGES = "messages"
    }
}

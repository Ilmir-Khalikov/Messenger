package ru.khalikov.messenger.data

import android.content.ContentResolver
import android.net.Uri
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class UserRepository(
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val users = firestore.collection(USERS_COLLECTION)
    private val publicIds = firestore.collection(PUBLIC_IDS_COLLECTION)

    suspend fun getProfile(uid: String): UserProfile? {
        val snapshot = users.document(uid).get().await()
        return snapshot.toProfile()
    }

    fun observeProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val registration = users.document(uid).addSnapshotListener { snapshot, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            trySend(snapshot?.toProfile())
        }
        awaitClose { registration.remove() }
    }

    suspend fun searchByPublicId(rawQuery: String, limit: Long = 20): List<UserProfile> {
        val query = normalizePublicIdQuery(rawQuery)
        if (query.isEmpty()) return emptyList()
        val snapshot = users
            .orderBy("publicId")
            .startAt(query)
            .endAt(query + "\uf8ff")
            .limit(limit)
            .get()
            .await()
        return snapshot.documents.mapNotNull { it.toProfile() }
    }

    suspend fun touchPresence(uid: String) {
        users.document(uid).update("lastSeen", System.currentTimeMillis()).await()
    }

    suspend fun getOrCreateProfile(uid: String, email: String?): UserProfile {
        val existing = getProfile(uid)
        if (existing != null && existing.publicId.isNotBlank()) {
            return existing
        }

        val publicId = allocatePublicId(uid, publicIdFromEmail(email))
        val profile = (existing ?: UserProfile(uid = uid)).copy(publicId = publicId)
        users.document(uid).set(profile.toMap(), SetOptions.merge()).await()
        return profile
    }

    suspend fun saveProfile(
        uid: String,
        nickname: String,
        about: String,
        photoUri: Uri?,
        contentResolver: ContentResolver
    ): UserProfile {
        val current = getProfile(uid) ?: getOrCreateProfile(uid, null)
        val photoUrl = if (photoUri != null) {
            withContext(Dispatchers.IO) {
                AvatarEncoder.encode(contentResolver, photoUri)
            }
        } else {
            current.photoUrl
        }
        val updated = current.copy(
            nickname = nickname.trim(),
            about = about.trim(),
            photoUrl = photoUrl
        )
        users.document(uid).set(updated.toMap(), SetOptions.merge()).await()
        return updated
    }

    private fun UserProfile.toMap(): Map<String, String> = mapOf(
        "uid" to uid,
        "publicId" to publicId,
        "nickname" to nickname,
        "about" to about,
        "photoUrl" to photoUrl
    )

    private fun DocumentSnapshot.toProfile(): UserProfile? {
        if (!exists()) return null
        return UserProfile(
            uid = getString("uid").orEmpty().ifBlank { id },
            publicId = getString("publicId").orEmpty(),
            nickname = getString("nickname").orEmpty(),
            about = getString("about").orEmpty(),
            photoUrl = getString("photoUrl").orEmpty(),
            lastSeen = getLong("lastSeen") ?: 0L
        )
    }

    private suspend fun allocatePublicId(uid: String, preferred: String): String {
        val base = preferred.ifBlank { "id${uid.take(8).lowercase()}" }
        repeat(40) { index ->
            val candidate = if (index == 0) base else "$base$index"
            if (tryReservePublicId(uid, candidate)) return candidate
        }
        val fallback = "id${uid.take(10).lowercase()}"
        tryReservePublicId(uid, fallback)
        return fallback
    }

    private suspend fun tryReservePublicId(uid: String, publicId: String): Boolean {
        val ref = publicIds.document(publicId)
        val snapshot = ref.get().await()
        val owner = snapshot.getString("uid")
        if (snapshot.exists() && owner != uid) {
            return false
        }
        ref.set(mapOf("uid" to uid)).await()
        return true
    }

    private fun publicIdFromEmail(email: String?): String {
        val localPart = email.orEmpty().substringBefore("@")
            .lowercase()
            .replace(Regex("[^a-z0-9]"), "")
            .take(20)
        return localPart.ifBlank { "" }
    }

    private companion object {
        const val USERS_COLLECTION = "users"
        const val PUBLIC_IDS_COLLECTION = "publicIds"
    }
}

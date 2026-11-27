package ru.khalikov.messenger.data

data class UserProfile @JvmOverloads constructor(
    val uid: String = "",
    val publicId: String = "",
    val nickname: String = "",
    val about: String = "",
    val photoUrl: String = "",
    val lastSeen: Long = 0L
)

val UserProfile.isComplete: Boolean
    get() = nickname.isNotBlank()

fun UserProfile.displayName(): String = nickname.ifBlank { publicId }

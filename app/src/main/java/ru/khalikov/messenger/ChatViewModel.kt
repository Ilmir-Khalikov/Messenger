package ru.khalikov.messenger

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ru.khalikov.messenger.data.ChatRepository
import ru.khalikov.messenger.data.ChatSummary
import ru.khalikov.messenger.data.FirestoreErrors
import ru.khalikov.messenger.data.MessagesState
import ru.khalikov.messenger.data.Presence
import ru.khalikov.messenger.data.UserProfile
import ru.khalikov.messenger.data.UserRepository
import ru.khalikov.messenger.data.normalizePublicIdQuery

class ChatViewModel : ViewModel() {
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
    private val userRepository = UserRepository()
    private val chatRepository = ChatRepository()

    private val _chats = MutableStateFlow<List<ChatSummary>>(emptyList())
    val chats: StateFlow<List<ChatSummary>> = _chats.asStateFlow()

    private val _chatsLoaded = MutableStateFlow(false)
    val chatsLoaded: StateFlow<Boolean> = _chatsLoaded.asStateFlow()

    private val _searchResults = MutableStateFlow<List<UserProfile>>(emptyList())
    val searchResults: StateFlow<List<UserProfile>> = _searchResults.asStateFlow()

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    private var inboxJob: Job? = null
    private var inboxUid: String? = null
    private var searchJob: Job? = null
    private var searchGeneration = 0

    fun startInbox() {
        val uid = auth.currentUser?.uid ?: return
        if (inboxUid == uid && inboxJob?.isActive == true) return
        inboxJob?.cancel()
        inboxUid = uid
        _chats.value = emptyList()
        _chatsLoaded.value = false
        inboxJob = viewModelScope.launch {
            chatRepository.observeInbox(uid)
                .catch { error ->
                    _notices.emit(FirestoreErrors.messageOf(error))
                    _chatsLoaded.value = true
                    emit(emptyList())
                }
                .collect { chats ->
                    _chats.value = chats
                    _chatsLoaded.value = true
                }
        }
    }

    fun stop() {
        inboxJob?.cancel()
        inboxJob = null
        inboxUid = null
        searchJob?.cancel()
        searchJob = null
        _chats.value = emptyList()
        _chatsLoaded.value = false
        _searchResults.value = emptyList()
        _searching.value = false
    }

    suspend fun keepPresence() {
        while (currentCoroutineContext().isActive) {
            val uid = auth.currentUser?.uid ?: return
            runCatching { userRepository.touchPresence(uid) }
            delay(Presence.PING_INTERVAL_MILLIS)
        }
    }

    fun search(rawQuery: String) {
        val generation = ++searchGeneration
        searchJob?.cancel()
        val query = normalizePublicIdQuery(rawQuery)
        if (query.isEmpty()) {
            _searchResults.value = emptyList()
            _searching.value = false
            return
        }
        _searching.value = true
        _searchResults.value = emptyList()
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MILLIS)
            try {
                val myUid = auth.currentUser?.uid
                val found = userRepository.searchByPublicId(query).filter { it.uid != myUid }
                if (generation == searchGeneration) {
                    _searchResults.value = found
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (generation == searchGeneration) {
                    _searchResults.value = emptyList()
                    _notices.emit(FirestoreErrors.messageOf(error))
                }
            } finally {
                if (generation == searchGeneration) {
                    _searching.value = false
                }
            }
        }
    }

    fun messages(peerUid: String): Flow<MessagesState> {
        val myUid = auth.currentUser?.uid ?: return kotlinx.coroutines.flow.flowOf(MessagesState(loaded = true))
        return chatRepository.observeMessages(myUid, peerUid)
            .map { MessagesState(messages = it, loaded = true) }
            .onStart { emit(MessagesState()) }
            .catch { error ->
                _notices.emit(FirestoreErrors.messageOf(error))
                emit(MessagesState(loaded = true))
            }
    }

    fun peer(peerUid: String): Flow<UserProfile?> =
        userRepository.observeProfile(peerUid).catch { error ->
            _notices.emit(FirestoreErrors.messageOf(error))
            emit(null)
        }

    fun markRead(peerUid: String) {
        val myUid = auth.currentUser?.uid ?: return
        viewModelScope.launch {
            runCatching { chatRepository.markRead(myUid, peerUid) }
        }
    }

    fun send(peerUid: String, text: String, onFailure: (String) -> Unit) {
        val myUid = auth.currentUser?.uid
        val body = text.trim()
        if (myUid == null || body.isEmpty() || myUid == peerUid) {
            if (body.isNotEmpty()) onFailure(text)
            return
        }
        if (body.length > ChatRepository.MAX_MESSAGE_LENGTH) {
            _notices.tryEmit("Сообщение слишком длинное")
            onFailure(text)
            return
        }
        viewModelScope.launch {
            try {
                val me = userRepository.getProfile(myUid)
                val peer = userRepository.getProfile(peerUid)
                if (me == null || peer == null) {
                    _notices.emit("Не удалось отправить сообщение")
                    onFailure(text)
                    return@launch
                }
                chatRepository.sendMessage(me, peer, body)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _notices.emit(FirestoreErrors.messageOf(error))
                onFailure(text)
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MILLIS = 300L
    }
}

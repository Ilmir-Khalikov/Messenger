package ru.khalikov.messenger.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.google.firebase.auth.FirebaseAuth
import ru.khalikov.messenger.ChatViewModel
import ru.khalikov.messenger.R
import ru.khalikov.messenger.data.ChatRepository
import ru.khalikov.messenger.data.ChatTimelineEntry
import ru.khalikov.messenger.data.MessagesState
import ru.khalikov.messenger.data.buildMessageTimeline
import ru.khalikov.messenger.data.displayName
import ru.khalikov.messenger.ui.UserAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    peerUid: String,
    navController: NavController,
    chatViewModel: ChatViewModel
) {
    val myUid = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val chats by chatViewModel.chats.collectAsState()
    val summary = chats.firstOrNull { it.peerUid == peerUid }
    val peerFlow = remember(peerUid) { chatViewModel.peer(peerUid) }
    val peer by peerFlow.collectAsState(initial = null)
    val messagesFlow = remember(peerUid) { chatViewModel.messages(peerUid) }
    val messagesState by messagesFlow.collectAsState(initial = MessagesState())
    val todayTemplate = stringResource(R.string.session_today)
    val yesterdayTemplate = stringResource(R.string.session_yesterday)
    val timeline = remember(messagesState.messages, todayTemplate, yesterdayTemplate) {
        buildMessageTimeline(
            messages = messagesState.messages,
            todayTemplate = todayTemplate,
            yesterdayTemplate = yesterdayTemplate
        )
    }
    val listState = rememberLazyListState()
    val darkTheme = isSystemInDarkTheme()
    val canvas = if (darkTheme) MaterialTheme.colorScheme.background else Color(0xFFF3F4F6)
    val incomingColor = if (darkTheme) MaterialTheme.colorScheme.surfaceVariant else Color.White

    LaunchedEffect(peerUid) {
        chatViewModel.startInbox()
        chatViewModel.keepPresence()
    }
    val unread = summary?.unreadCount ?: 0
    LaunchedEffect(peerUid, unread) {
        if (unread > 0) chatViewModel.markRead(peerUid)
    }
    LaunchedEffect(timeline.size) {
        if (timeline.isNotEmpty() && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
    }

    val currentPeer = peer
    val title = currentPeer?.displayName()?.takeIf { it.isNotBlank() }
        ?: summary?.peerNickname?.takeIf { it.isNotBlank() }
        ?: summary?.peerPublicId.orEmpty()
    val photo = currentPeer?.photoUrl?.takeIf { it.isNotBlank() } ?: summary?.peerPhotoUrl.orEmpty()
    val publicId = currentPeer?.publicId?.takeIf { it.isNotBlank() } ?: summary?.peerPublicId.orEmpty()
    val subtitle = if (publicId.isNotBlank()) {
        stringResource(R.string.public_id_format, publicId)
    } else {
        ""
    }

    Scaffold(
        containerColor = canvas,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { navController.navigate("user/$peerUid") }
                        ) {
                            UserAvatar(
                                photoUrl = photo,
                                size = 40.dp,
                                contentDescription = stringResource(R.string.profile_title)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (subtitle.isNotEmpty()) {
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = canvas)
            )
        },
        bottomBar = {
            MessageField(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .imePadding(),
                onSend = { text, restore ->
                    chatViewModel.send(peerUid, text, restore)
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                !messagesState.loaded -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                timeline.isEmpty() -> Text(
                    text = stringResource(R.string.empty_chat),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    reverseLayout = true,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(timeline.asReversed(), key = { it.key }) { entry ->
                        when (entry) {
                            is ChatTimelineEntry.Session -> SessionLabel(entry.label)
                            is ChatTimelineEntry.Bubble -> MessageBubble(
                                text = entry.message.text,
                                outgoing = entry.message.senderId == myUid,
                                incomingColor = incomingColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionLabel(label: String) {
    Text(
        text = label,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun MessageBubble(
    text: String,
    outgoing: Boolean,
    incomingColor: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = if (outgoing) MaterialTheme.colorScheme.primary else incomingColor,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Text(
                text = text,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                color = if (outgoing) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun MessageField(
    onSend: (text: String, onFailure: (String) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember { mutableStateOf("") }
    val canSend = draft.isNotBlank()
    fun submit() {
        val text = draft
        if (text.isBlank()) return
        draft = ""
        onSend(text) { failed ->
            if (draft.isBlank()) draft = failed
        }
    }
    val fieldColor = if (isSystemInDarkTheme()) {
        MaterialTheme.colorScheme.surfaceVariant
    } else {
        Color.White
    }
    TextField(
        value = draft,
        onValueChange = { draft = it.take(ChatRepository.MAX_MESSAGE_LENGTH) },
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(
                text = stringResource(R.string.message_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            IconButton(
                onClick = { submit() },
                enabled = canSend
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_send),
                    contentDescription = stringResource(R.string.send),
                    tint = if (canSend) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { submit() }),
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = fieldColor,
            unfocusedContainerColor = fieldColor,
            disabledContainerColor = fieldColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.primary
        )
    )
}

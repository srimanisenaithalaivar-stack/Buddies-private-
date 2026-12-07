package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendCircle
import com.example.data.model.MessageType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.BuddiesEmptyState
import com.example.ui.components.rememberAsyncDecodedBitmap
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.util.BuddiesMediaUtils
import com.example.util.VoiceNotePlayer
import com.example.util.VoiceNoteRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val quickEmojis = listOf("❤️", "😂", "👍", "🔥", "🎉", "🙏")
private val composerEmojis = listOf("😊", "😂", "❤️", "🙌", "🔥", "🎉", "👍", "🙏", "😎", "🥳", "🤝", "💚")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatDetailScreen(
    conversation: Conversation,
    currentUser: UserProfile,
    appConfig: AppConfig?,
    circles: List<FriendCircle>,
    authorizedPeers: List<UserProfile>,
    allUsersForOwner: List<UserProfile>,
    allConversations: List<Conversation>,
    messagesState: UiState<List<ChatMessage>>,
    onBack: () -> Unit,
    onSendMessage: (MessageType, String, String?, String?, String?, Long?, ChatMessage?, Boolean) -> Unit,
    onEditMessage: (String, String) -> Unit,
    onDeleteMessage: (String) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onToggleStar: (ChatMessage) -> Unit,
    onMarkRead: (List<ChatMessage>) -> Unit,
    onTypingChange: (Boolean) -> Unit,
    onStartCall: (UserProfile, CallType) -> Unit,
    onForwardMessage: (Conversation, ChatMessage) -> Unit,
    onReportUser: (String, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isOwner = currentUser.parsedRole == UserRole.OWNER
    val peerMap = remember(authorizedPeers, allUsersForOwner, isOwner) {
        (if (isOwner) allUsersForOwner else authorizedPeers).associateBy { it.uid }
    }
    val circleMap = remember(circles) { circles.associateBy { it.id } }

    val title = remember(conversation, currentUser, appConfig, peerMap, circleMap) {
        resolveConversationTitle(conversation, currentUser, appConfig, peerMap, circleMap)
    }
    val peerUser = remember(conversation, currentUser.uid, peerMap, appConfig) {
        resolvePeer(conversation, currentUser.uid, peerMap) ?: run {
            val cfg = appConfig
            if (conversation.parsedType == ConversationType.OWNER_DIRECT && !isOwner && cfg != null && cfg.ownerUid.isNotBlank()) {
                UserProfile(
                    uid = cfg.ownerUid,
                    displayName = cfg.ownerDisplayName,
                    fullName = cfg.ownerDisplayName,
                    role = UserRole.OWNER.name
                )
            } else null
        }
    }
    val circle = conversation.circleId?.let { circleMap[it] }

    var inputText by remember { mutableStateOf("") }
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var editingMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showEmojiBar by remember { mutableStateOf(false) }
    var forwardSourceMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var fullScreenBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var reportTargetUid by remember { mutableStateOf<String?>(null) }
    var reportReason by remember { mutableStateOf("") }

    var isRecordingVoice by remember { mutableStateOf(false) }
    val voiceRecorder = remember { VoiceNoteRecorder(context) }
    val voicePlayer = remember { VoiceNotePlayer(context) }
    var playingMessageId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            onTypingChange(false)
            voiceRecorder.cancel()
            voicePlayer.stop()
        }
    }

    val listState = rememberLazyListState()
    val messagesList = (messagesState as? UiState.Success)?.data ?: emptyList()

    val canSendMedia = isOwner || (appConfig?.allowMediaSharing != false)
    val canSendVoice = isOwner || (appConfig?.allowVoiceNotes != false)

    LaunchedEffect(conversation.id, messagesList.size, messagesList.lastOrNull()?.id) {
        if (messagesList.isNotEmpty()) {
            listState.animateScrollToItem(messagesList.lastIndex)
        }
        onMarkRead(messagesList)
    }

    // Media Pickers
    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val b64 = BuddiesMediaUtils.compressImageUriToBase64(context, uri)
            if (b64 != null) {
                onSendMessage(MessageType.IMAGE, "", b64, "photo.jpg", "image/jpeg", null, replyingTo, false)
                replyingTo = null
            } else {
                onShowMessage("Image is too large to send.")
            }
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            scope.launch {
                val b64 = BuddiesMediaUtils.compressImageUriToBase64(context, uri)
                if (b64 != null) {
                    onSendMessage(MessageType.IMAGE, "", b64, "camera.jpg", "image/jpeg", null, replyingTo, false)
                    replyingTo = null
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            } catch (_: Exception) {
                onShowMessage("Camera unavailable on this device.")
            }
        } else {
            onShowMessage("Camera permission is needed to take photos.")
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val (name, mime, b64) = BuddiesMediaUtils.readDocumentInfo(context, uri)
            if (b64 != null) {
                onSendMessage(MessageType.DOCUMENT, name, b64, name, mime, null, replyingTo, false)
                replyingTo = null
            } else {
                onShowMessage("Document exceeds the 450 KB inline transfer limit.")
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                if (voiceRecorder.start()) {
                    isRecordingVoice = true
                } else {
                    onShowMessage("Microphone unavailable.")
                }
            }
        } else {
            onShowMessage("Microphone permission is needed for voice notes.")
        }
    }

    val someoneTyping = conversation.typingUids.any { (uid, typing) -> uid != currentUser.uid && typing }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                    BuddiesAvatar(
                        name = title,
                        photoBase64 = if (conversation.parsedType == ConversationType.CIRCLE_GROUP) circle?.photoBase64 else peerUser?.photoBase64,
                        size = 40.dp,
                        isGroup = conversation.parsedType == ConversationType.CIRCLE_GROUP,
                        isOwnerBadge = conversation.parsedType == ConversationType.OWNER_DIRECT && !isOwner,
                        isOnline = peerUser?.online == true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                someoneTyping -> "typing..."
                                conversation.parsedType == ConversationType.CIRCLE_GROUP -> "${circle?.memberUids?.size ?: conversation.participantUids.size} members"
                                peerUser?.online == true -> "online"
                                conversation.parsedType == ConversationType.OWNER_DIRECT && !isOwner -> "Owner private channel"
                                else -> "Private circle chat"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (someoneTyping) MintAccent else LocalBuddiesColors.current.secondaryText
                        )
                    }

                    if (conversation.parsedType != ConversationType.CIRCLE_GROUP && peerUser != null) {
                        IconButton(
                            onClick = { onStartCall(peerUser, CallType.VOICE) },
                            modifier = Modifier.testTag("voice_call_button")
                        ) {
                            Icon(Icons.Rounded.Call, contentDescription = stringResource(R.string.cd_voice_call))
                        }
                        IconButton(
                            onClick = { onStartCall(peerUser, CallType.VIDEO) },
                            modifier = Modifier.testTag("video_call_button")
                        ) {
                            Icon(Icons.Rounded.Videocam, contentDescription = stringResource(R.string.cd_video_call))
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .navigationBarsPadding()
            ) {
                // Reply or Edit Banner
                AnimatedVisibility(visible = replyingTo != null || editingMessage != null) {
                    Surface(
                        color = LocalBuddiesColors.current.cardElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(32.dp)
                                    .background(EmeraldPrimary, RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (editingMessage != null) "Editing message" else "Replying to ${replyingTo?.senderName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MintAccent
                                )
                                Text(
                                    text = (editingMessage?.text ?: replyingTo?.text ?: "").ifBlank { "Attachment" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                replyingTo = null
                                editingMessage = null
                                inputText = ""
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                            }
                        }
                    }
                }

                // Quick Emoji Tray
                AnimatedVisibility(visible = showEmojiBar) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(composerEmojis) { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .clickable { inputText += emoji }
                                    .padding(4.dp)
                            )
                        }
                    }
                }

                if (isRecordingVoice) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Recording voice note...", style = MaterialTheme.typography.bodyMedium)
                        }
                        Row {
                            TextButton(onClick = {
                                voiceRecorder.cancel()
                                isRecordingVoice = false
                            }) {
                                Text("Cancel")
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = EmeraldPrimary,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable {
                                        isRecordingVoice = false
                                        scope.launch {
                                            val encoded = voiceRecorder.stopAndEncode()
                                            if (encoded != null) {
                                                onSendMessage(
                                                    MessageType.VOICE,
                                                    "Voice note",
                                                    encoded.first,
                                                    "voice.m4a",
                                                    "audio/mp4",
                                                    encoded.second,
                                                    replyingTo,
                                                    false
                                                )
                                                replyingTo = null
                                            } else {
                                                onShowMessage("Voice note too short or failed to encode.")
                                            }
                                        }
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Send voice note", tint = Color.White)
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                            Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Emoji")
                        }
                        if (canSendMedia) {
                            IconButton(onClick = { showAttachSheet = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_attach))
                            }
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { next ->
                                inputText = next
                                onTypingChange(next.isNotBlank())
                            },
                            placeholder = { Text("Message...") },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("message_input")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        if (inputText.isNotBlank() || !canSendVoice) {
                            Surface(
                                shape = CircleShape,
                                color = if (inputText.isNotBlank()) EmeraldPrimary else LocalBuddiesColors.current.cardElevated,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(enabled = inputText.isNotBlank()) {
                                        val editTarget = editingMessage
                                        if (editTarget != null) {
                                            onEditMessage(editTarget.id, inputText)
                                            editingMessage = null
                                        } else {
                                            onSendMessage(
                                                MessageType.TEXT,
                                                inputText,
                                                null,
                                                null,
                                                null,
                                                null,
                                                replyingTo,
                                                false
                                            )
                                            replyingTo = null
                                        }
                                        inputText = ""
                                        onTypingChange(false)
                                    }
                                    .testTag("send_message_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = stringResource(R.string.cd_send_message),
                                        tint = if (inputText.isNotBlank()) Color.White else LocalBuddiesColors.current.secondaryText
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = LocalBuddiesColors.current.cardElevated,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            scope.launch {
                                                if (voiceRecorder.start()) isRecordingVoice = true
                                                else onShowMessage("Microphone unavailable.")
                                            }
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("voice_note_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = stringResource(R.string.cd_voice_note),
                                        tint = MintAccent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    CircularProgressIndicator(
                        color = EmeraldPrimary,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                is UiState.Error -> {
                    BuddiesEmptyState(
                        icon = Icons.Rounded.Flag,
                        title = "Access Restricted",
                        subtitle = messagesState.message
                    )
                }
                is UiState.Success -> {
                    if (messagesState.data.isEmpty()) {
                        BuddiesEmptyState(
                            icon = Icons.Rounded.EmojiEmotions,
                            title = "Say hello to $title",
                            subtitle = "Messages here are strictly limited to authorized participants."
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(messagesState.data, key = { it.id }) { msg ->
                                val isMine = msg.senderId == currentUser.uid
                                val isReadByOthers = msg.readByUids.any { it != currentUser.uid }
                                val isPlaying = playingMessageId == msg.id

                                MessageBubble(
                                    message = msg,
                                    isMine = isMine,
                                    isGroup = conversation.parsedType == ConversationType.CIRCLE_GROUP,
                                    isStarred = currentUser.uid in msg.starredByUids,
                                    isReadByOthers = isReadByOthers,
                                    isPlayingVoice = isPlaying,
                                    onLongPress = { selectedMessage = msg },
                                    onImageClick = { bmp -> fullScreenBitmap = bmp },
                                    onDocumentClick = {
                                        val data = msg.mediaData ?: return@MessageBubble
                                        val fileName = msg.mediaName ?: "document"
                                        val mime = msg.mediaMime ?: "application/octet-stream"
                                        scope.launch {
                                            val file = withContext(Dispatchers.IO) {
                                                BuddiesMediaUtils.writeBase64ToTempFile(context, fileName, data)
                                            }
                                            if (file != null) {
                                                try {
                                                    val uri = FileProvider.getUriForFile(
                                                        context,
                                                        "${context.packageName}.fileprovider",
                                                        file
                                                    )
                                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(uri, mime)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(Intent.createChooser(intent, "Open $fileName"))
                                                } catch (_: Exception) {
                                                    onShowMessage("No app available to open $fileName.")
                                                }
                                            } else {
                                                onShowMessage("Could not open document.")
                                            }
                                        }
                                    },
                                    onToggleVoicePlay = {
                                        val b64 = msg.mediaData ?: return@MessageBubble
                                        scope.launch {
                                            val nowPlaying = voicePlayer.togglePlay(msg.id, b64) {
                                                playingMessageId = null
                                            }
                                            playingMessageId = if (nowPlaying) msg.id else null
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Message Actions Bottom Sheet
    selectedMessage?.let { msg ->
        ModalBottomSheet(onDismissRequest = { selectedMessage = null }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    quickEmojis.forEach { emoji ->
                        Surface(
                            shape = CircleShape,
                            color = LocalBuddiesColors.current.cardElevated,
                            modifier = Modifier.clickable {
                                onToggleReaction(msg, emoji)
                                selectedMessage = null
                            }
                        ) {
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                ListItem(
                    headlineContent = { Text("Reply") },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Reply, contentDescription = null) },
                    modifier = Modifier.clickable {
                        replyingTo = msg
                        selectedMessage = null
                    }
                )
                ListItem(
                    headlineContent = { Text("Forward to authorized chat") },
                    leadingContent = { Icon(Icons.AutoMirrored.Rounded.Forward, contentDescription = null) },
                    modifier = Modifier.clickable {
                        forwardSourceMessage = msg
                        selectedMessage = null
                    }
                )
                if (msg.text.isNotBlank()) {
                    ListItem(
                        headlineContent = { Text("Copy text") },
                        leadingContent = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        modifier = Modifier.clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Buddies message", msg.text))
                            onShowMessage("Copied to clipboard")
                            selectedMessage = null
                        }
                    )
                }
                ListItem(
                    headlineContent = { Text(if (currentUser.uid in msg.starredByUids) "Unstar" else "Star message") },
                    leadingContent = { Icon(Icons.Rounded.Star, contentDescription = null) },
                    modifier = Modifier.clickable {
                        onToggleStar(msg)
                        selectedMessage = null
                    }
                )
                if (msg.senderId == currentUser.uid && !msg.deleted && msg.parsedType == MessageType.TEXT) {
                    ListItem(
                        headlineContent = { Text("Edit message") },
                        leadingContent = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        modifier = Modifier.clickable {
                            editingMessage = msg
                            inputText = msg.text
                            selectedMessage = null
                        }
                    )
                }
                if (msg.senderId == currentUser.uid && !msg.deleted) {
                    ListItem(
                        headlineContent = { Text("Delete message", color = MaterialTheme.colorScheme.error) },
                        leadingContent = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        modifier = Modifier.clickable {
                            onDeleteMessage(msg.id)
                            selectedMessage = null
                        }
                    )
                }
                if (msg.senderId != currentUser.uid) {
                    ListItem(
                        headlineContent = { Text("Report to Owner") },
                        leadingContent = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                        modifier = Modifier.clickable {
                            reportTargetUid = msg.senderId
                            selectedMessage = null
                        }
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Attachments Sheet
    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Share in Chat", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                ListItem(
                    headlineContent = { Text("Photo from Gallery") },
                    supportingContent = { Text("Android Photo Picker (no broad storage permission)") },
                    leadingContent = { Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = EmeraldPrimary) },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                )
                ListItem(
                    headlineContent = { Text("Take Photo") },
                    supportingContent = { Text("Capture with camera") },
                    leadingContent = { Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = EmeraldPrimary) },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasCam) {
                            try {
                                val file = File(context.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                pendingCameraUri = uri
                                cameraLauncher.launch(uri)
                            } catch (_: Exception) {
                                onShowMessage("Camera unavailable on this device.")
                            }
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                )
                ListItem(
                    headlineContent = { Text("Document") },
                    supportingContent = { Text("Share PDF or file up to 450 KB") },
                    leadingContent = { Icon(Icons.Rounded.Description, contentDescription = null, tint = EmeraldPrimary) },
                    modifier = Modifier.clickable {
                        showAttachSheet = false
                        documentPicker.launch(arrayOf("*/*"))
                    }
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Forward Message Sheet (Permission-Checked Authorized Chats ONLY)
    forwardSourceMessage?.let { msgToForward ->
        val allowedTargets = remember(allConversations, currentUser, conversation.id) {
            val waiting = !isOwner && currentUser.circleIds.isEmpty()
            allConversations.filter { c ->
                c.id != conversation.id && (!waiting || c.parsedType == ConversationType.OWNER_DIRECT)
            }
        }
        ModalBottomSheet(onDismissRequest = { forwardSourceMessage = null }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Forward to Authorized Chat", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                if (allowedTargets.isEmpty()) {
                    Text(
                        "No other authorized conversations available.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBuddiesColors.current.secondaryText,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(300.dp)) {
                        items(allowedTargets, key = { it.id }) { target ->
                            val targetName = resolveConversationTitle(target, currentUser, appConfig, peerMap, circleMap)
                            ListItem(
                                headlineContent = { Text(targetName) },
                                leadingContent = { BuddiesAvatar(name = targetName, size = 40.dp, isGroup = target.parsedType == ConversationType.CIRCLE_GROUP) },
                                modifier = Modifier.clickable {
                                    onForwardMessage(target, msgToForward)
                                    forwardSourceMessage = null
                                }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Full-screen Image Dialog
    fullScreenBitmap?.let { bmp ->
        Dialog(onDismissRequest = { fullScreenBitmap = null }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black)
                    .clickable { fullScreenBitmap = null }
            ) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Shared photo preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                )
            }
        }
    }

    // Report User Dialog
    reportTargetUid?.let { targetUid ->
        AlertDialog(
            onDismissRequest = { reportTargetUid = null },
            title = { Text("Report to Network Owner") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(500) },
                    label = { Text("Describe the issue") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (reportReason.trim().length >= 3) {
                            onReportUser(targetUid, reportReason)
                            reportTargetUid = null
                            reportReason = ""
                        }
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportTargetUid = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: ChatMessage,
    isMine: Boolean,
    isGroup: Boolean,
    isStarred: Boolean,
    isReadByOthers: Boolean,
    isPlayingVoice: Boolean,
    onLongPress: () -> Unit,
    onImageClick: (Bitmap) -> Unit,
    onDocumentClick: () -> Unit,
    onToggleVoicePlay: () -> Unit
) {
    val extColors = LocalBuddiesColors.current
    val bubbleColor = if (isMine) extColors.outgoingBubble else extColors.incomingBubble
    val alignment = if (isMine) Alignment.End else Alignment.Start
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 4.dp,
        bottomEnd = if (isMine) 4.dp else 18.dp
    )

    val bitmap = rememberAsyncDecodedBitmap(
        if (!message.deleted && message.parsedType == MessageType.IMAGE) message.mediaData else null
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Surface(
            color = bubbleColor,
            shape = bubbleShape,
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                if (isGroup && !isMine) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MintAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                if (message.forwarded) {
                    Text(
                        text = "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = extColors.secondaryText
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                }

                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp)
                    ) {
                        Text(
                            text = message.replyToPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = extColors.secondaryText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                if (message.deleted) {
                    Text(
                        text = message.text.ifBlank { "This message was deleted" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontStyle = FontStyle.Italic,
                        color = extColors.secondaryText
                    )
                } else {
                    when (message.parsedType) {
                        MessageType.IMAGE -> {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onImageClick(bitmap) }
                                )
                                if (message.text.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                            }
                        }
                        MessageType.DOCUMENT -> {
                            Surface(
                                color = Color.Black.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onDocumentClick)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, tint = MintAccent)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = message.mediaName ?: "Document",
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = message.mediaMime ?: "File",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = extColors.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                        MessageType.VOICE -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = onToggleVoicePlay)
                                    .padding(vertical = 4.dp)
                            ) {
                                Surface(shape = CircleShape, color = EmeraldPrimary, modifier = Modifier.size(34.dp)) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isPlayingVoice) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                            contentDescription = "Play voice note",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MintAccent, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = BuddiesMediaUtils.formatDuration((message.mediaDurationMs ?: 0L) / 1000L),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        else -> {}
                    }

                    if (message.text.isNotBlank() && message.parsedType != MessageType.DOCUMENT && message.parsedType != MessageType.VOICE) {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (isStarred) {
                        Icon(Icons.Rounded.Star, contentDescription = "Starred", tint = MintAccent, modifier = Modifier.size(12.dp))
                    }
                    if (message.edited && !message.deleted) {
                        Text("edited", style = MaterialTheme.typography.labelSmall, color = extColors.secondaryText)
                    }
                    Text(
                        text = BuddiesMediaUtils.formatTimestamp(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = extColors.secondaryText
                    )
                    if (isMine) {
                        Icon(
                            imageVector = if (isReadByOthers || message.deliveredToUids.size > 1) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = "Delivery status",
                            tint = if (isReadByOthers) MintAccent else extColors.secondaryText,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            val grouped = message.reactions.values.groupingBy { it }.eachCount()
            Row(
                modifier = Modifier.padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                grouped.forEach { (emoji, count) ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = extColors.cardElevated
                    ) {
                        Text(
                            text = if (count > 1) "$emoji $count" else emoji,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

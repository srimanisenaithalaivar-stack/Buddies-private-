package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppConfig
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendCircle
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.BuddiesEmptyState
import com.example.ui.components.BuddiesLogoBadge
import com.example.ui.components.CircleBadgePill
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.util.BuddiesMediaUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsListScreen(
    currentUser: UserProfile,
    appConfig: AppConfig?,
    circles: List<FriendCircle>,
    authorizedPeers: List<UserProfile>,
    allUsersForOwner: List<UserProfile>,
    conversationsState: UiState<List<Conversation>>,
    onConversationClick: (Conversation) -> Unit,
    onTogglePin: (Conversation) -> Unit,
    onStartDirectChat: (UserProfile) -> Unit,
    onProfileClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOwner = currentUser.parsedRole == UserRole.OWNER
    val waitingForCircle = !isOwner && currentUser.circleIds.isEmpty()

    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var showNewChatSheet by remember { mutableStateOf(false) }

    val peerDirectory = remember(authorizedPeers, allUsersForOwner, isOwner) {
        (if (isOwner) allUsersForOwner else authorizedPeers).associateBy { it.uid }
    }
    val circleDirectory = remember(circles) { circles.associateBy { it.id } }

    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BuddiesLogoBadge(size = 36.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.brand_wordmark),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isOwner) "Owner Network" else if (waitingForCircle) "Owner-only mode" else "${circles.size} circle(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MintAccent
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                showSearch = !showSearch
                                if (!showSearch) searchQuery = ""
                            },
                            modifier = Modifier.testTag("chats_search_button")
                        ) {
                            Icon(
                                imageVector = if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search chats"
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        BuddiesAvatar(
                            name = currentUser.displayName.ifBlank { currentUser.fullName },
                            photoBase64 = currentUser.photoBase64,
                            size = 38.dp,
                            isOwnerBadge = isOwner,
                            modifier = Modifier
                                .clickable(onClick = onProfileClick)
                                .testTag("chats_profile_avatar")
                        )
                    }
                }

                AnimatedVisibility(visible = showSearch) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search authorized chats...") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("chats_search_input")
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatSheet = true },
                containerColor = EmeraldPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Rounded.Edit, contentDescription = "New authorized chat")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (waitingForCircle) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("waiting_circle_banner"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HourglassTop,
                            contentDescription = null,
                            tint = MintAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.waiting_circle_banner),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (!waitingForCircle) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf("All", "Circles", "Direct", "Pinned")) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter) }
                        )
                    }
                }
            }

            when (conversationsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EmeraldPrimary)
                    }
                }

                is UiState.Error -> {
                    BuddiesEmptyState(
                        icon = Icons.Rounded.ChatBubbleOutline,
                        title = "Unable to load chats",
                        subtitle = conversationsState.message
                    )
                }

                is UiState.Success -> {
                    val filtered = remember(
                        conversationsState.data,
                        searchQuery,
                        selectedFilter,
                        waitingForCircle,
                        peerDirectory,
                        circleDirectory
                    ) {
                        conversationsState.data
                            .filter { conv ->
                                // Newly registered unassigned members see ONLY Owner direct chat
                                if (waitingForCircle) conv.parsedType == ConversationType.OWNER_DIRECT
                                else true
                            }
                            .filter { conv ->
                                when (selectedFilter) {
                                    "Circles" -> conv.parsedType == ConversationType.CIRCLE_GROUP
                                    "Direct" -> conv.parsedType != ConversationType.CIRCLE_GROUP
                                    "Pinned" -> currentUser.uid in conv.pinnedByUids
                                    else -> true
                                }
                            }
                            .filter { conv ->
                                if (searchQuery.isBlank()) true
                                else {
                                    val resolvedName = resolveConversationTitle(
                                        conv, currentUser, appConfig, peerDirectory, circleDirectory
                                    )
                                    resolvedName.contains(searchQuery, ignoreCase = true) ||
                                        conv.lastMessageText.contains(searchQuery, ignoreCase = true)
                                }
                            }
                    }

                    if (filtered.isEmpty()) {
                        BuddiesEmptyState(
                            icon = Icons.Rounded.ChatBubbleOutline,
                            title = if (waitingForCircle) "Owner chat ready" else "No conversations yet",
                            subtitle = if (waitingForCircle) {
                                "Tap the button below to message the Buddies Owner while waiting for your circle assignment."
                            } else {
                                "Start a conversation with an authorized friend or open one of your assigned circles."
                            }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filtered, key = { it.id }) { conv ->
                                val title = resolveConversationTitle(
                                    conv, currentUser, appConfig, peerDirectory, circleDirectory
                                )
                                val peer = resolvePeer(conv, currentUser.uid, peerDirectory)
                                val circle = conv.circleId?.let { circleDirectory[it] }
                                val isPinned = currentUser.uid in conv.pinnedByUids
                                val unread = conv.unreadCounts[currentUser.uid] ?: 0L
                                val someoneTyping = conv.typingUids.any { (uid, typing) -> uid != currentUser.uid && typing }

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onConversationClick(conv) },
                                            onLongClick = { onTogglePin(conv) }
                                        )
                                        .testTag("conversation_row_${conv.id}"),
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        BuddiesAvatar(
                                            name = title,
                                            photoBase64 = when (conv.parsedType) {
                                                ConversationType.CIRCLE_GROUP -> circle?.photoBase64
                                                ConversationType.OWNER_DIRECT -> if (isOwner) peer?.photoBase64 else appConfig?.ownerPhotoBase64 ?: peer?.photoBase64
                                                ConversationType.DIRECT -> peer?.photoBase64
                                            },
                                            size = 52.dp,
                                            isGroup = conv.parsedType == ConversationType.CIRCLE_GROUP,
                                            isOwnerBadge = conv.parsedType == ConversationType.OWNER_DIRECT && !isOwner,
                                            isOnline = peer?.online == true
                                        )

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                when (conv.parsedType) {
                                                    ConversationType.OWNER_DIRECT -> CircleBadgePill(
                                                        label = if (isOwner) "Member" else "Owner",
                                                        highlighted = true
                                                    )
                                                    ConversationType.CIRCLE_GROUP -> CircleBadgePill(
                                                        label = "Circle",
                                                        highlighted = false
                                                    )
                                                    ConversationType.DIRECT -> {}
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(4.dp))

                                            Text(
                                                text = if (someoneTyping) "typing..." else conv.lastMessageText.ifBlank { "Tap to start chatting" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (someoneTyping) MintAccent else LocalBuddiesColors.current.secondaryText,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = BuddiesMediaUtils.formatRelativeDay(conv.lastMessageAt ?: conv.updatedAt),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (unread > 0) MintAccent else LocalBuddiesColors.current.secondaryText
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (isPinned) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PushPin,
                                                        contentDescription = "Pinned",
                                                        tint = LocalBuddiesColors.current.secondaryText,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                                if (unread > 0) {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = EmeraldPrimary
                                                    ) {
                                                        Text(
                                                            text = if (unread > 99) "99+" else unread.toString(),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewChatSheet) {
        ModalBottomSheet(onDismissRequest = { showNewChatSheet = false }) {
            val candidates = remember(isOwner, waitingForCircle, allUsersForOwner, authorizedPeers, currentUser.uid) {
                val base = if (isOwner) allUsersForOwner else authorizedPeers
                base.filter { it.uid != currentUser.uid }.let { list ->
                    if (waitingForCircle) list.filter { it.parsedRole == UserRole.OWNER }
                    else list
                }
            }
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    text = if (waitingForCircle) "Message Owner" else "New Authorized Chat",
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isOwner) "All registered Buddies members" else "Only people in your active friend circles and the Owner appear here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalBuddiesColors.current.secondaryText
                )
                Spacer(modifier = Modifier.height(12.dp))
                if (candidates.isEmpty()) {
                    Text(
                        text = if (waitingForCircle) "The Owner hasn't logged in yet, or use your existing Owner chat card." else "No circle contacts available yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBuddiesColors.current.secondaryText,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(candidates, key = { it.uid }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showNewChatSheet = false
                                        onStartDirectChat(user)
                                    }
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BuddiesAvatar(
                                    name = user.displayName.ifBlank { user.fullName },
                                    photoBase64 = user.photoBase64,
                                    size = 44.dp,
                                    isOwnerBadge = user.parsedRole == UserRole.OWNER,
                                    isOnline = user.online
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = user.displayName.ifBlank { user.fullName },
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = user.about?.ifBlank { null } ?: if (user.parsedRole == UserRole.OWNER) "Network Owner" else "Circle Member",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalBuddiesColors.current.secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (user.parsedRole == UserRole.OWNER) {
                                    CircleBadgePill(label = "Owner", highlighted = true)
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

fun resolvePeer(
    conversation: Conversation,
    currentUid: String,
    peers: Map<String, UserProfile>
): UserProfile? {
    val otherUid = conversation.participantUids.firstOrNull { it != currentUid } ?: return null
    return peers[otherUid]
}

fun resolveConversationTitle(
    conversation: Conversation,
    currentUser: UserProfile,
    appConfig: AppConfig?,
    peers: Map<String, UserProfile>,
    circles: Map<String, FriendCircle>
): String {
    return when (conversation.parsedType) {
        ConversationType.CIRCLE_GROUP -> {
            conversation.circleId?.let { circles[it]?.name }
                ?: conversation.title?.takeIf { it.isNotBlank() }
                ?: "Friend Circle"
        }
        ConversationType.OWNER_DIRECT -> {
            if (currentUser.parsedRole == UserRole.OWNER) {
                resolvePeer(conversation, currentUser.uid, peers)?.displayName?.ifBlank { null }
                    ?: "Registered Member"
            } else {
                appConfig?.ownerDisplayName?.takeIf { it.isNotBlank() } ?: "Buddies Owner"
            }
        }
        ConversationType.DIRECT -> {
            resolvePeer(conversation, currentUser.uid, peers)?.displayName?.ifBlank { null }
                ?: "Buddy"
        }
    }
}

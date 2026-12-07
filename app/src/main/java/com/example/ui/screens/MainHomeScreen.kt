package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.model.AccountStatus
import com.example.data.model.CallSession
import com.example.data.model.CallType
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.BuddiesLogoBadge
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.viewmodel.MainViewModel

private enum class HomeTab(val label: String, val icon: ImageVector) {
    CHATS("Chats", Icons.Rounded.ChatBubble),
    CALLS("Calls", Icons.Rounded.Call),
    OWNER("Owner", Icons.Rounded.AdminPanelSettings),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

@Composable
fun MainHomeScreen(
    currentUser: UserProfile,
    viewModel: MainViewModel,
    onSignOut: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val triggerSignOut: () -> Unit = {
        scope.launch {
            viewModel.prepareForSignOut()
            onSignOut()
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    if (currentUser.parsedStatus == AccountStatus.SUSPENDED) {
        SuspendedAccountScreen(onSignOut = triggerSignOut)
        return
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setPresence(true)
                Lifecycle.Event.ON_STOP -> viewModel.setPresence(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            viewModel.setPresence(true)
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isOwner by viewModel.isOwnerFlow.collectAsStateWithLifecycle()
    val appConfig by viewModel.appConfigState.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettingsState.collectAsStateWithLifecycle()
    val circlesState by viewModel.circlesState.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val authorizedPeers by viewModel.authorizedPeersState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val activeMessagesState by viewModel.activeMessagesState.collectAsStateWithLifecycle()
    val calls by viewModel.callsState.collectAsStateWithLifecycle()
    val incomingCall by viewModel.incomingCallState.collectAsStateWithLifecycle()
    val activeCallUiState by viewModel.activeCallUiState.collectAsStateWithLifecycle()
    val ownPrivateInfo by viewModel.ownPrivateInfo.collectAsStateWithLifecycle()

    val adminUsers by viewModel.adminUsersState.collectAsStateWithLifecycle()
    val adminPrivateMap by viewModel.adminPrivateInfoMap.collectAsStateWithLifecycle()
    val adminMemberships by viewModel.adminMembershipsState.collectAsStateWithLifecycle()
    val adminInvitations by viewModel.adminInvitationsState.collectAsStateWithLifecycle()
    val adminReports by viewModel.adminReportsState.collectAsStateWithLifecycle()

    val circles = (circlesState as? UiState.Success)?.data ?: emptyList()
    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()

    var selectedTab by remember(isOwner) { mutableStateOf(HomeTab.CHATS) }
    val tabs = remember(isOwner) {
        if (isOwner) listOf(HomeTab.CHATS, HomeTab.CALLS, HomeTab.OWNER, HomeTab.SETTINGS)
        else listOf(HomeTab.CHATS, HomeTab.CALLS, HomeTab.SETTINGS)
    }

    val startCallWithPermission = rememberCallPermissionLauncher(
        onReady = { target, callType -> viewModel.startCall(target, callType) },
        onDenied = { viewModel.showMessage("Microphone permission is required for Buddies calls.") }
    )

    val acceptCallWithPermission = rememberAcceptIncomingCallLauncher(
        onReady = { session -> viewModel.acceptIncomingCall(session) },
        onDenied = { session ->
            viewModel.declineIncomingCall(session)
            viewModel.showMessage("Microphone permission is required to answer calls.")
        }
    )

    val activeConversation = remember(conversations, activeConversationId) {
        activeConversationId?.let { id -> conversations.firstOrNull { it.id == id } }
    }

    if (activeConversationId == null && selectedTab != HomeTab.CHATS) {
        BackHandler { selectedTab = HomeTab.CHATS }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (activeConversation != null) {
            ChatDetailScreen(
                conversation = activeConversation,
                currentUser = currentUser,
                appConfig = appConfig,
                circles = circles,
                authorizedPeers = authorizedPeers,
                allUsersForOwner = adminUsers,
                allConversations = conversations,
                messagesState = activeMessagesState,
                onBack = { viewModel.openConversation(null) },
                onSendMessage = { type, text, mediaData, mediaName, mediaMime, durationMs, replyTo, forwarded ->
                    viewModel.sendMessage(
                        conversation = activeConversation,
                        type = type,
                        text = text,
                        mediaData = mediaData,
                        mediaName = mediaName,
                        mediaMime = mediaMime,
                        mediaDurationMs = durationMs,
                        replyTo = replyTo,
                        forwarded = forwarded
                    )
                },
                onEditMessage = { msgId, newText ->
                    viewModel.editMessage(activeConversation.id, msgId, newText)
                },
                onDeleteMessage = { msgId ->
                    viewModel.deleteMessage(activeConversation.id, msgId)
                },
                onToggleReaction = { msg, emoji ->
                    viewModel.toggleReaction(activeConversation.id, msg, emoji)
                },
                onToggleStar = { msg ->
                    viewModel.toggleStar(activeConversation.id, msg)
                },
                onMarkRead = { msgs ->
                    viewModel.markConversationRead(activeConversation, msgs)
                },
                onTypingChange = { typing ->
                    viewModel.setTyping(activeConversation, typing)
                },
                onStartCall = startCallWithPermission,
                onForwardMessage = { targetConv, msg ->
                    viewModel.sendMessage(
                        conversation = targetConv,
                        type = msg.parsedType,
                        text = msg.text,
                        mediaData = msg.mediaData,
                        mediaName = msg.mediaName,
                        mediaMime = msg.mediaMime,
                        mediaDurationMs = msg.mediaDurationMs,
                        replyTo = null,
                        forwarded = true
                    )
                    viewModel.showMessage("Message forwarded")
                },
                onReportUser = { targetUid, reason ->
                    viewModel.reportUser(targetUid, reason)
                },
                onShowMessage = { msg -> viewModel.showMessage(msg) }
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useRail = maxWidth >= 600.dp

                val tabContent: @Composable (Modifier) -> Unit = { contentModifier ->
                    when (selectedTab) {
                        HomeTab.CHATS -> ChatsListScreen(
                            currentUser = currentUser,
                            appConfig = appConfig,
                            circles = circles,
                            authorizedPeers = authorizedPeers,
                            allUsersForOwner = adminUsers,
                            conversationsState = conversationsState,
                            onConversationClick = { conv -> viewModel.openConversation(conv.id) },
                            onTogglePin = { conv -> viewModel.togglePin(conv) },
                            onStartDirectChat = { peer ->
                                viewModel.openOrCreateDirectChat(peer) { convId ->
                                    viewModel.openConversation(convId)
                                }
                            },
                            onProfileClick = { selectedTab = HomeTab.SETTINGS },
                            modifier = contentModifier
                        )

                        HomeTab.CALLS -> CallsTabScreen(
                            currentUser = currentUser,
                            calls = calls,
                            authorizedPeers = authorizedPeers,
                            allUsersForOwner = adminUsers,
                            onStartCall = startCallWithPermission,
                            modifier = contentModifier
                        )

                        HomeTab.OWNER -> {
                            if (isOwner || currentUser.parsedRole == UserRole.OWNER) {
                                OwnerDashboardScreen(
                                    currentUser = currentUser,
                                    appConfig = appConfig,
                                    allUsers = adminUsers,
                                    privateInfoMap = adminPrivateMap,
                                    circles = circles,
                                    memberships = adminMemberships,
                                    invitations = adminInvitations,
                                    reports = adminReports,
                                    onCreateCircle = { name, desc -> viewModel.createCircle(name, desc) },
                                    onRenameCircle = { circle, name, desc -> viewModel.renameCircle(circle, name, desc) },
                                    onDeleteCircle = { circle -> viewModel.deleteCircle(circle) },
                                    onAssignUserCircles = { user, circleIds -> viewModel.assignUserCircles(user, circleIds) },
                                    onToggleSuspendUser = { user -> viewModel.toggleSuspendUser(user) },
                                    onOpenUserChat = { user ->
                                        viewModel.openOrCreateDirectChat(user) { convId ->
                                            viewModel.openConversation(convId)
                                        }
                                    },
                                    onOpenCircleChat = { convId -> viewModel.openConversation(convId) },
                                    onCreateInvitation = { label, circleIds -> viewModel.createInvitation(label, circleIds) },
                                    onRevokeInvitation = { code -> viewModel.revokeInvitation(code) },
                                    onUpdateNetworkSettings = { reqCall, media, voice ->
                                        viewModel.updateNetworkSettings(reqCall, media, voice)
                                    },
                                    onResolveReport = { reportId -> viewModel.resolveReport(reportId) },
                                    modifier = contentModifier
                                )
                            }
                        }

                        HomeTab.SETTINGS -> SettingsScreen(
                            currentUser = currentUser,
                            privateInfo = ownPrivateInfo,
                            circles = circles,
                            userSettings = userSettings,
                            onUpdateProfile = { display, full, about, photo ->
                                viewModel.updateProfile(display, full, about, photo)
                            },
                            onUpdateSettings = { mode, receipts, typing, alerts ->
                                viewModel.updateSettings(mode, receipts, typing, alerts)
                            },
                            onSignOut = triggerSignOut,
                            modifier = contentModifier
                        )
                    }
                }

                if (useRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            BuddiesLogoBadge(size = 38.dp)
                            Spacer(modifier = Modifier.height(20.dp))
                            tabs.forEach { tab ->
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            modifier = Modifier.weight(1f)
                        ) { innerPadding ->
                            tabContent(
                                Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            )
                        }
                    }
                } else {
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        bottomBar = {
                            NavigationBar {
                                tabs.forEach { tab ->
                                    NavigationBarItem(
                                        selected = selectedTab == tab,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                                        label = { Text(tab.label) },
                                        modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        tabContent(
                            Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        )
                    }
                }
            }
        }

        if (activeConversation != null) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 76.dp, start = 16.dp, end = 16.dp)
            )
        }

        val ringingSession = incomingCall
        if (ringingSession != null && activeCallUiState == null) {
            IncomingCallDialog(
                callSession = ringingSession,
                onAccept = { acceptCallWithPermission(ringingSession) },
                onDecline = { viewModel.declineIncomingCall(ringingSession) }
            )
        }

        activeCallUiState?.let { callState ->
            ActiveCallScreen(
                callState = callState,
                callManager = viewModel.callManager
            )
        }
    }
}

@Composable
private fun rememberAcceptIncomingCallLauncher(
    onReady: (CallSession) -> Unit,
    onDenied: (CallSession) -> Unit
): (CallSession) -> Unit {
    val context = LocalContext.current
    var pendingSession by remember { mutableStateOf<CallSession?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val session = pendingSession
        pendingSession = null
        if (session != null) {
            if (micGranted) onReady(session) else onDenied(session)
        }
    }

    return { session ->
        val needMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val needCam = session.parsedCallType == CallType.VIDEO &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        if (!needMic && !needCam) {
            onReady(session)
        } else {
            pendingSession = session
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (session.parsedCallType == CallType.VIDEO) add(Manifest.permission.CAMERA)
            }.toTypedArray()
            launcher.launch(perms)
        }
    }
}

@Composable
private fun SuspendedAccountScreen(onSignOut: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier.padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BuddiesLogoBadge(size = 54.dp)
                Icon(
                    imageVector = Icons.Rounded.Block,
                    contentDescription = null,
                    tint = DangerRed,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = "Account Suspended",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Your access to the Buddies network has been temporarily suspended by the Owner.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalBuddiesColors.current.secondaryText,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("suspended_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            }
        }
    }
}

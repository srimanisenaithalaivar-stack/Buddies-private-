package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.BuddiesEmptyState
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkBg
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.util.BuddiesMediaUtils
import com.example.webrtc.ActiveCallUiState
import com.example.webrtc.WebRtcCallManager
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallsTabScreen(
    currentUser: UserProfile,
    calls: List<CallSession>,
    authorizedPeers: List<UserProfile>,
    allUsersForOwner: List<UserProfile>,
    onStartCall: (UserProfile, CallType) -> Unit,
    modifier: Modifier = Modifier
) {
    val isOwner = currentUser.parsedRole == UserRole.OWNER
    val waitingForCircle = !isOwner && currentUser.circleIds.isEmpty()
    var showNewCallSheet by remember { mutableStateOf(false) }

    val candidates = remember(isOwner, waitingForCircle, authorizedPeers, allUsersForOwner, currentUser.uid) {
        val base = if (isOwner) allUsersForOwner else authorizedPeers
        base.filter { it.uid != currentUser.uid }.let { list ->
            if (waitingForCircle) list.filter { it.parsedRole == UserRole.OWNER }
            else list
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Calls", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "WebRTC private voice & video",
                        style = MaterialTheme.typography.labelSmall,
                        color = MintAccent
                    )
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewCallSheet = true },
                containerColor = EmeraldPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("new_call_fab")
            ) {
                Icon(Icons.Rounded.Call, contentDescription = "Start call")
            }
        }
    ) { innerPadding ->
        if (calls.isEmpty()) {
            BuddiesEmptyState(
                icon = Icons.Rounded.Call,
                title = "No calls yet",
                subtitle = "Place encrypted peer-to-peer WebRTC voice or video calls with the Owner or members of your circles.",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(calls, key = { it.id }) { call ->
                    val outgoing = call.callerId == currentUser.uid
                    val peerName = if (outgoing) call.calleeName else call.callerName
                    val peerId = if (outgoing) call.calleeId else call.callerId
                    val peerObj = candidates.firstOrNull { it.uid == peerId }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            BuddiesAvatar(name = peerName, photoBase64 = peerObj?.photoBase64, size = 46.dp)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peerName, style = MaterialTheme.typography.titleMedium)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (outgoing) Icons.AutoMirrored.Rounded.CallMade else Icons.AutoMirrored.Rounded.CallReceived,
                                        contentDescription = null,
                                        tint = if (call.parsedStatus == CallStatus.MISSED || call.parsedStatus == CallStatus.DECLINED) DangerRed else MintAccent,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "${call.status}  •  ${BuddiesMediaUtils.formatDuration(call.durationSeconds)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalBuddiesColors.current.secondaryText
                                    )
                                }
                            }
                            if (peerObj != null) {
                                IconButton(onClick = { onStartCall(peerObj, call.parsedCallType) }) {
                                    Icon(
                                        imageVector = if (call.parsedCallType == CallType.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                        contentDescription = "Call again",
                                        tint = EmeraldPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewCallSheet) {
        ModalBottomSheet(onDismissRequest = { showNewCallSheet = false }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text("Call Authorized Buddy", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(8.dp))
                if (candidates.isEmpty()) {
                    Text(
                        "No authorized contacts available to call yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalBuddiesColors.current.secondaryText,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(320.dp)) {
                        items(candidates, key = { it.uid }) { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                BuddiesAvatar(
                                    name = peer.displayName,
                                    photoBase64 = peer.photoBase64,
                                    size = 42.dp,
                                    isOwnerBadge = peer.parsedRole == UserRole.OWNER
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(peer.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                IconButton(onClick = {
                                    showNewCallSheet = false
                                    onStartCall(peer, CallType.VOICE)
                                }) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Voice call", tint = EmeraldPrimary)
                                }
                                IconButton(onClick = {
                                    showNewCallSheet = false
                                    onStartCall(peer, CallType.VIDEO)
                                }) {
                                    Icon(Icons.Rounded.Videocam, contentDescription = "Video call", tint = MintAccent)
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

@Composable
fun IncomingCallDialog(
    callSession: CallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {},
        title = {
            Text("Incoming ${if (callSession.parsedCallType == CallType.VIDEO) "Video" else "Voice"} Call")
        },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BuddiesAvatar(name = callSession.callerName, size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(callSession.callerName, style = MaterialTheme.typography.titleMedium)
                    Text("Private Buddies call", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldPrimary)
            ) { Text("Accept") }
        },
        dismissButton = {
            TextButton(onClick = onDecline) {
                Text("Decline", color = DangerRed)
            }
        }
    )
}

@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    callManager: WebRtcCallManager
) {
    val session = callState.session ?: return
    val isVideo = session.parsedCallType == CallType.VIDEO
    val peerName = if (callState.isCaller) session.calleeName else session.callerName
    var showEndConfirm by remember { mutableStateOf(false) }

    androidx.activity.compose.BackHandler {
        showEndConfirm = true
    }

    if (showEndConfirm) {
        AlertDialog(
            onDismissRequest = { showEndConfirm = false },
            title = { Text("End active call?") },
            text = { Text("You are currently in a call with $peerName.") },
            confirmButton = {
                Button(
                    onClick = {
                        showEndConfirm = false
                        callManager.endCall()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) { Text("End Call") }
            },
            dismissButton = {
                TextButton(onClick = { showEndConfirm = false }) { Text("Stay") }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(DarkBg, Color(0xFF0E291D), DarkBg)
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        if (isVideo) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(callManager.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        callManager.attachRemoteRenderer(this)
                    }
                },
                onRelease = { renderer ->
                    callManager.attachRemoteRenderer(null)
                    try { renderer.release() } catch (_: Exception) {}
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 24.dp)) {
                if (!isVideo) {
                    BuddiesAvatar(name = peerName, size = 104.dp)
                    Spacer(modifier = Modifier.height(18.dp))
                }
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (callState.durationSeconds > 0) {
                        BuddiesMediaUtils.formatDuration(callState.durationSeconds)
                    } else {
                        callState.connectionLabel
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MintAccent
                )
            }

            if (isVideo && callState.isCameraEnabled) {
                Box(
                    modifier = Modifier
                        .align(Alignment.End)
                        .size(width = 112.dp, height = 156.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(callManager.eglBase.eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                callManager.attachLocalRenderer(this)
                            }
                        },
                        onRelease = { renderer ->
                            callManager.attachLocalRenderer(null)
                            try { renderer.release() } catch (_: Exception) {}
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(28.dp),
                color = Color(0xCC141916),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlBtn(
                        icon = if (callState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (callState.isMuted) "Unmute" else "Mute",
                        active = callState.isMuted,
                        onClick = { callManager.toggleMute() }
                    )
                    CallControlBtn(
                        icon = Icons.AutoMirrored.Rounded.VolumeUp,
                        label = "Speaker",
                        active = callState.isSpeakerOn,
                        onClick = { callManager.toggleSpeaker() }
                    )
                    if (isVideo) {
                        CallControlBtn(
                            icon = if (callState.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = "Camera",
                            active = !callState.isCameraEnabled,
                            onClick = { callManager.toggleCamera() }
                        )
                        CallControlBtn(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = { callManager.switchCamera() }
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = DangerRed,
                        modifier = Modifier
                            .size(56.dp)
                            .clickable { callManager.endCall() }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.CallEnd, contentDescription = "End call", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = CircleShape,
            color = if (active) EmeraldPrimary else Color(0xFF232E28),
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onClick)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = Color.White)
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

@Composable
fun rememberCallPermissionLauncher(
    onReady: (UserProfile, CallType) -> Unit,
    onDenied: () -> Unit
): (UserProfile, CallType) -> Unit {
    val context = LocalContext.current
    var pendingCall by remember { mutableStateOf<Pair<UserProfile, CallType>?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val pending = pendingCall
        pendingCall = null
        if (micGranted && pending != null) {
            onReady(pending.first, pending.second)
        } else {
            onDenied()
        }
    }

    return { target, type ->
        val needMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
        val needCam = type == CallType.VIDEO &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
        if (!needMic && !needCam) {
            onReady(target, type)
        } else {
            pendingCall = target to type
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (type == CallType.VIDEO) add(Manifest.permission.CAMERA)
            }.toTypedArray()
            launcher.launch(perms)
        }
    }
}

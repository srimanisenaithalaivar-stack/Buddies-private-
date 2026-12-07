package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreError
import com.example.data.model.AppConfig
import com.example.data.model.CallSession
import com.example.data.model.CallStatus
import com.example.data.model.CallType
import com.example.data.model.ChatMessage
import com.example.data.model.CircleMembership
import com.example.data.model.Conversation
import com.example.data.model.FriendCircle
import com.example.data.model.Invitation
import com.example.data.model.MessageType
import com.example.data.model.ThemeMode
import com.example.data.model.UiState
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.UserReport
import com.example.data.model.UserRole
import com.example.data.model.UserSettings
import com.example.data.repository.AuthRepository
import com.example.data.repository.BuddiesRepository
import com.example.data.repository.CallRepository
import com.example.webrtc.ActiveCallUiState
import com.example.webrtc.WebRtcCallManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"
private const val STOP_TIMEOUT_MS = 5000L

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val currentUserId: String,
    private val authRepository: AuthRepository,
    private val buddiesRepository: BuddiesRepository,
    private val callRepository: CallRepository,
    val callManager: WebRtcCallManager
) : ViewModel() {

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _ownPrivateInfo = MutableStateFlow<UserPrivateInfo?>(null)
    val ownPrivateInfo: StateFlow<UserPrivateInfo?> = _ownPrivateInfo.asStateFlow()

    private val _adminPrivateInfoMap = MutableStateFlow<Map<String, UserPrivateInfo>>(emptyMap())
    val adminPrivateInfoMap: StateFlow<Map<String, UserPrivateInfo>> = _adminPrivateInfoMap.asStateFlow()

    val userProfileState: StateFlow<UiState<UserProfile?>> = buddiesRepository
        .observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error ->
            val root = unwrapFirestoreError(error)
            Log.w(TAG, "Error observing user profile", root)
            emit(UiState.Error(root.localizedMessage ?: "Failed to load user profile"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val isOwnerFlow: StateFlow<Boolean> = userProfileState
        .map { state ->
            (state as? UiState.Success)?.data?.parsedRole == UserRole.OWNER ||
                authRepository.isBootstrappedOwnerUser(Firebase.auth.currentUser)
        }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val appConfigState: StateFlow<AppConfig?> = buddiesRepository
        .observeAppConfig()
        .catch { error ->
            unwrapFirestoreError(error)
            emit(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val userSettingsState: StateFlow<UserSettings> = buddiesRepository
        .observeUserSettings(currentUserId)
        .catch { error ->
            unwrapFirestoreError(error)
            emit(UserSettings(id = currentUserId, userId = currentUserId))
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            UserSettings(id = currentUserId, userId = currentUserId)
        )

    val circlesState: StateFlow<UiState<List<FriendCircle>>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            buddiesRepository.observeMyCircles(currentUserId, isOwner)
                .map<List<FriendCircle>, UiState<List<FriendCircle>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing circles", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load circles"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val conversationsState: StateFlow<UiState<List<Conversation>>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            buddiesRepository.observeConversations(currentUserId, isOwner)
                .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
                .catch { error ->
                    val root = unwrapFirestoreError(error)
                    Log.w(TAG, "Error observing conversations", root)
                    emit(UiState.Error(root.localizedMessage ?: "Failed to load conversations"))
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val authorizedPeersState: StateFlow<List<UserProfile>> = combine(
        circlesState,
        appConfigState
    ) { circlesUi, config ->
        val circles = (circlesUi as? UiState.Success)?.data ?: emptyList()
        circles to config?.ownerUid
    }.flatMapLatest { (circles, ownerUid) ->
        kotlinx.coroutines.flow.flow {
            val res = buddiesRepository.fetchAuthorizedPeers(currentUserId, circles, ownerUid)
            emit(res.getOrDefault(emptyList()))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = combine(
        _activeConversationId,
        isOwnerFlow
    ) { convId, isOwner -> convId to isOwner }
        .flatMapLatest { (convId, isOwner) ->
            if (convId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                buddiesRepository.observeMessages(convId, currentUserId, isOwner)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { error ->
                        val root = unwrapFirestoreError(error)
                        Log.w(TAG, "Error observing messages", root)
                        emit(UiState.Error(root.localizedMessage ?: "Access denied or failed to load messages"))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val callsState: StateFlow<List<CallSession>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            buddiesRepository.observeCalls(currentUserId, isOwner)
                .catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val incomingCallState: StateFlow<CallSession?> = callsState
        .map { list ->
            val cutoffMs = System.currentTimeMillis() - 90_000L
            list.firstOrNull { session ->
                if (session.calleeId != currentUserId || session.parsedStatus != CallStatus.RINGING) {
                    false
                } else {
                    val createdMs = session.createdAt?.toDate()?.time
                    createdMs == null || createdMs >= cutoffMs
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val activeCallUiState: StateFlow<ActiveCallUiState?> = callManager.callState

    // Owner-only streams (gated by isOwnerFlow)
    val adminUsersState: StateFlow<List<UserProfile>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            if (!isOwner) flowOf(emptyList())
            else buddiesRepository.observeAllUsersForOwner()
                .catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminMembershipsState: StateFlow<List<CircleMembership>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            if (!isOwner) flowOf(emptyList())
            else buddiesRepository.observeAllMembershipsForOwner()
                .catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminInvitationsState: StateFlow<List<Invitation>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            if (!isOwner) flowOf(emptyList())
            else buddiesRepository.observeInvitationsForOwner()
                .catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val adminReportsState: StateFlow<List<UserReport>> = isOwnerFlow
        .flatMapLatest { isOwner ->
            if (!isOwner) flowOf(emptyList())
            else buddiesRepository.observeReportsForOwner()
                .catch { error ->
                    unwrapFirestoreError(error)
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    init {
        viewModelScope.launch {
            Firebase.auth.currentUser?.let { user ->
                authRepository.ensureOwnerBootstrap(user)
            }
            authRepository.loadPrivateInfo(currentUserId).onSuccess {
                _ownPrivateInfo.value = it
            }
        }
        viewModelScope.launch {
            adminUsersState.collect { users ->
                if (users.isNotEmpty() && isOwnerFlow.value) {
                    _adminPrivateInfoMap.value = buddiesRepository.fetchAllPrivateInfoForOwner(users.map { it.uid })
                }
            }
        }
        viewModelScope.launch {
            combine(conversationsState, _activeConversationId) { convState, activeId ->
                convState to activeId
            }.collect { (convState, activeId) ->
                if (activeId != null && convState is UiState.Success) {
                    if (convState.data.none { it.id == activeId }) {
                        _activeConversationId.value = null
                    }
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun openConversation(conversationId: String?) {
        _activeConversationId.value = conversationId
    }

    fun refreshPrivateInfo() {
        viewModelScope.launch {
            authRepository.loadPrivateInfo(currentUserId).onSuccess {
                _ownPrivateInfo.value = it
            }
        }
    }

    fun openOrCreateDirectChat(target: UserProfile, onOpened: (String) -> Unit) {
        val current = (userProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            buddiesRepository.openOrCreateDirectConversation(
                currentUser = current,
                targetUser = target,
                ownerUid = appConfigState.value?.ownerUid
            ).onSuccess { convId ->
                onOpened(convId)
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Not permitted to message this user"
            }
        }
    }

    fun sendMessage(
        conversation: Conversation,
        type: MessageType,
        text: String,
        mediaData: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaDurationMs: Long? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ) {
        val sender = (userProfileState.value as? UiState.Success)?.data ?: return
        val cfg = appConfigState.value
        val isOwner = sender.parsedRole == UserRole.OWNER
        if (!isOwner && cfg != null) {
            if (!cfg.allowMediaSharing && (type == MessageType.IMAGE || type == MessageType.DOCUMENT || type == MessageType.VIDEO)) {
                _snackbarMessage.value = "Media sharing is disabled by the Owner."
                return
            }
            if (!cfg.allowVoiceNotes && type == MessageType.VOICE) {
                _snackbarMessage.value = "Voice notes are disabled by the Owner."
                return
            }
        }
        viewModelScope.launch {
            buddiesRepository.sendMessage(
                conversation = conversation,
                sender = sender,
                type = type,
                text = text,
                mediaData = mediaData,
                mediaName = mediaName,
                mediaMime = mediaMime,
                mediaDurationMs = mediaDurationMs,
                replyTo = replyTo,
                forwarded = forwarded
            ).onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Failed to send message"
            }
        }
    }

    fun markConversationRead(conversation: Conversation, messages: List<ChatMessage>) {
        if (!userSettingsState.value.readReceiptsEnabled) return
        viewModelScope.launch {
            buddiesRepository.markConversationRead(conversation, messages)
        }
    }

    fun setTyping(conversation: Conversation, typing: Boolean) {
        if (!userSettingsState.value.typingIndicatorsEnabled) return
        viewModelScope.launch {
            buddiesRepository.setTyping(conversation, typing)
        }
    }

    fun togglePin(conversation: Conversation) {
        viewModelScope.launch {
            buddiesRepository.togglePinConversation(conversation)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun editMessage(conversationId: String, messageId: String, newText: String) {
        viewModelScope.launch {
            buddiesRepository.editMessage(conversationId, messageId, newText)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteMessage(conversationId: String, messageId: String) {
        viewModelScope.launch {
            buddiesRepository.deleteMessage(conversationId, messageId)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun toggleReaction(conversationId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            buddiesRepository.toggleReaction(conversationId, message, emoji)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun toggleStar(conversationId: String, message: ChatMessage) {
        viewModelScope.launch {
            buddiesRepository.toggleStar(conversationId, message)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun startCall(target: UserProfile, callType: CallType) {
        val current = (userProfileState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            callRepository.createCall(
                callerId = current.uid,
                callerName = current.displayName.ifBlank { current.fullName },
                calleeId = target.uid,
                calleeName = target.displayName.ifBlank { target.fullName },
                callType = callType
            ).onSuccess { session ->
                callManager.startOutgoingCall(session, current.uid)
            }.onFailure { e ->
                _snackbarMessage.value = e.localizedMessage ?: "Call not permitted"
            }
        }
    }

    fun acceptIncomingCall(session: CallSession) {
        callManager.acceptIncomingCall(session, currentUserId)
    }

    fun declineIncomingCall(session: CallSession) {
        viewModelScope.launch {
            callRepository.updateCallStatus(session.id, CallStatus.DECLINED, 0L)
        }
    }

    fun updateProfile(displayName: String, fullName: String, about: String, photoBase64: String?) {
        viewModelScope.launch {
            buddiesRepository.updateOwnProfile(
                displayName = displayName,
                fullName = fullName,
                about = about,
                photoBase64 = photoBase64,
                isOwner = isOwnerFlow.value
            )
                .onSuccess { _snackbarMessage.value = "Profile updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Update failed" }
        }
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch {
            buddiesRepository.updatePresence(online)
        }
    }

    suspend fun prepareForSignOut() {
        _activeConversationId.value = null
        if (callManager.callState.value != null) {
            callManager.endCall()
        }
        buddiesRepository.updatePresence(false)
    }

    fun updateSettings(
        themeMode: ThemeMode,
        readReceipts: Boolean,
        typingIndicators: Boolean,
        notifications: Boolean
    ) {
        viewModelScope.launch {
            buddiesRepository.updateUserSettings(themeMode, readReceipts, typingIndicators, notifications)
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    // --- OWNER ADMIN ACTIONS ---

    fun createCircle(name: String, description: String) {
        viewModelScope.launch {
            buddiesRepository.createCircle(name, description)
                .onSuccess { _snackbarMessage.value = "Circle \"$name\" created" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to create circle" }
        }
    }

    fun renameCircle(circle: FriendCircle, name: String, description: String) {
        viewModelScope.launch {
            buddiesRepository.renameCircle(circle, name, description)
                .onSuccess { _snackbarMessage.value = "Circle updated" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun deleteCircle(circle: FriendCircle) {
        viewModelScope.launch {
            buddiesRepository.deleteCircle(circle, adminUsersState.value)
                .onSuccess { _snackbarMessage.value = "Circle deleted" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun assignUserCircles(targetUser: UserProfile, desiredCircleIds: Set<String>) {
        val circles = (circlesState.value as? UiState.Success)?.data ?: emptyList()
        viewModelScope.launch {
            buddiesRepository.setUserCircleMemberships(targetUser, desiredCircleIds, circles, adminUsersState.value)
                .onSuccess { _snackbarMessage.value = "Memberships updated for ${targetUser.displayName}" }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update memberships" }
        }
    }

    fun toggleSuspendUser(targetUser: UserProfile) {
        val suspend = targetUser.parsedStatus != com.example.data.model.AccountStatus.SUSPENDED
        viewModelScope.launch {
            buddiesRepository.setAccountSuspended(targetUser, suspend)
                .onSuccess {
                    _snackbarMessage.value = if (suspend) "${targetUser.displayName} suspended" else "${targetUser.displayName} restored"
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun createInvitation(label: String, circleIds: List<String>) {
        viewModelScope.launch {
            buddiesRepository.createInvitation(label, circleIds)
                .onSuccess { code -> _snackbarMessage.value = "Invitation created: $code" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun revokeInvitation(code: String) {
        viewModelScope.launch {
            buddiesRepository.revokeInvitation(code)
                .onSuccess { _snackbarMessage.value = "Invitation revoked" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun updateNetworkSettings(requireCircleForCalls: Boolean, allowMedia: Boolean, allowVoice: Boolean) {
        viewModelScope.launch {
            buddiesRepository.updateNetworkSettings(requireCircleForCalls, allowMedia, allowVoice)
                .onSuccess { _snackbarMessage.value = "Network settings saved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun reportUser(targetUserId: String, reason: String) {
        viewModelScope.launch {
            buddiesRepository.submitReport(targetUserId, reason)
                .onSuccess { _snackbarMessage.value = "Report submitted to the Owner" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }

    fun resolveReport(reportId: String) {
        viewModelScope.launch {
            buddiesRepository.resolveReport(reportId)
                .onSuccess { _snackbarMessage.value = "Report resolved" }
                .onFailure { _snackbarMessage.value = it.localizedMessage }
        }
    }
}

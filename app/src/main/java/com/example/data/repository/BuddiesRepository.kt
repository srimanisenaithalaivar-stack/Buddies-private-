package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountStatus
import com.example.data.model.AppConfig
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.CircleMembership
import com.example.data.model.Conversation
import com.example.data.model.ConversationType
import com.example.data.model.FriendCircle
import com.example.data.model.Invitation
import com.example.data.model.InvitationStatus
import com.example.data.model.MembershipStatus
import com.example.data.model.MessageType
import com.example.data.model.ThemeMode
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.UserReport
import com.example.data.model.UserRole
import com.example.data.model.UserSettings
import com.example.util.BuddiesMediaUtils
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class BuddiesRepository(
    private val db: FirebaseFirestore
) {
    private val auth get() = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) { "User must be signed in before accessing Buddies data." }
        return uid
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.GET, path)
                    throw e
                }
        )
    }

    fun observeAppConfig(): Flow<AppConfig?> = flow {
        val path = "appConfig/owner"
        emitAll(
            db.collection("appConfig").document("owner")
                .snapshots()
                .map { it.toObject(AppConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.GET, path)
                    throw e
                }
        )
    }

    fun observeUserSettings(uid: String): Flow<UserSettings> = flow {
        val path = "userSettings/$uid"
        emitAll(
            db.collection("userSettings").document(uid)
                .snapshots()
                .map {
                    it.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: UserSettings(id = uid, userId = uid)
                }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.GET, path)
                    throw e
                }
        )
    }

    fun observeMyCircles(uid: String, isOwner: Boolean): Flow<List<FriendCircle>> = flow {
        val path = "circles"
        val query = if (isOwner) {
            db.collection("circles")
        } else {
            db.collection("circles").whereArrayContains("memberUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(FriendCircle::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.LIST, path)
                    throw e
                }
        )
    }

    fun observeConversations(uid: String, isOwner: Boolean): Flow<List<Conversation>> = flow {
        val path = "conversations"
        val query = if (isOwner) {
            db.collection("conversations")
        } else {
            db.collection("conversations").whereArrayContains("participantUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Conversation> { uid in it.pinnedByUids }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.LIST, path)
                    throw e
                }
        )
    }

    fun observeMessages(conversationId: String, uid: String, isOwner: Boolean): Flow<List<ChatMessage>> = flow {
        val path = "conversations/$conversationId/messages"
        val query = if (isOwner) {
            db.collection("conversations").document(conversationId).collection("messages")
        } else {
            db.collection("conversations").document(conversationId).collection("messages")
                .whereArrayContains("participantUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.LIST, path)
                    throw e
                }
        )
    }

    fun observeCalls(uid: String, isOwner: Boolean): Flow<List<CallSession>> = flow {
        val path = "calls"
        val query = if (isOwner) {
            db.collection("calls")
        } else {
            db.collection("calls").whereArrayContains("participantUids", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { e ->
                    if (auth.currentUser?.uid == uid) handleFirestoreError(e, OperationType.LIST, path)
                    throw e
                }
        )
    }

    suspend fun fetchAuthorizedPeers(
        currentUid: String,
        circles: List<FriendCircle>,
        ownerUid: String?
    ): Result<List<UserProfile>> {
        return try {
            val uids = buildSet {
                circles.forEach { circle -> addAll(circle.memberUids) }
                if (!ownerUid.isNullOrBlank()) add(ownerUid)
                remove(currentUid)
            }
            val peers = coroutineScope {
                uids.map { peerId ->
                    async {
                        try {
                            val doc = db.collection("users").document(peerId).get().await()
                            if (doc.exists()) {
                                doc.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            } else null
                        } catch (_: Exception) {
                            null
                        }
                    }
                }.awaitAll()
            }.filterNotNull().sortedBy { it.displayName.lowercase() }
            Result.success(peers)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users")
            Result.failure(e)
        }
    }

    suspend fun openOrCreateDirectConversation(
        currentUser: UserProfile,
        targetUser: UserProfile,
        ownerUid: String?
    ): Result<String> {
        return try {
            val uid = requireUserId()
            check(uid == currentUser.uid)
            val isOwnerConversation = currentUser.parsedRole == UserRole.OWNER ||
                targetUser.parsedRole == UserRole.OWNER ||
                targetUser.uid == ownerUid

            val convId = when {
                targetUser.parsedRole == UserRole.OWNER || targetUser.uid == ownerUid -> "owner_${currentUser.uid}"
                currentUser.parsedRole == UserRole.OWNER -> "owner_${targetUser.uid}"
                else -> {
                    val sorted = listOf(currentUser.uid, targetUser.uid).sorted()
                    "dm_${sorted[0]}_${sorted[1]}"
                }
            }
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (!snap.exists()) {
                val type = if (isOwnerConversation) ConversationType.OWNER_DIRECT.name else ConversationType.DIRECT.name
                convRef.set(
                    mapOf(
                        "type" to type,
                        "participantUids" to listOf(currentUser.uid, targetUser.uid).distinct(),
                        "pinnedByUids" to emptyList<String>(),
                        "lastMessageText" to "",
                        "lastMessageType" to MessageType.TEXT.name,
                        "lastMessageSenderId" to currentUser.uid,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "unreadCounts" to emptyMap<String, Long>(),
                        "typingUids" to emptyMap<String, Boolean>(),
                        "createdBy" to currentUser.uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                // Ensure owner UID is attached if owner just joined after member
                val existingParticipants = (snap.get("participantUids") as? List<*>)
                    ?.filterIsInstance<String>()
                    ?: emptyList()
                if (isOwnerConversation && currentUser.uid !in existingParticipants && currentUser.parsedRole == UserRole.OWNER) {
                    convRef.update(
                        mapOf(
                            "participantUids" to (existingParticipants + currentUser.uid).distinct(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "conversations")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conversation: Conversation,
        sender: UserProfile,
        type: MessageType,
        text: String,
        mediaData: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaDurationMs: Long? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<Unit> {
        val path = "conversations/${conversation.id}/messages"
        return try {
            val uid = requireUserId()
            check(uid == sender.uid)
            val cleanText = text.trim().take(4000)
            require(cleanText.isNotEmpty() || !mediaData.isNullOrBlank()) { "Message cannot be empty." }

            val msgRef = db.collection("conversations").document(conversation.id)
                .collection("messages").document()
            val participants = (conversation.participantUids + uid).distinct()

            val msgMap = mutableMapOf<String, Any>(
                "conversationId" to conversation.id,
                "senderId" to uid,
                "senderName" to sender.displayName.ifBlank { sender.fullName }.take(60),
                "type" to type.name,
                "text" to cleanText,
                "forwarded" to forwarded,
                "reactions" to emptyMap<String, String>(),
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "deliveredToUids" to listOf(uid),
                "edited" to false,
                "deleted" to false,
                "participantUids" to participants,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!mediaData.isNullOrBlank()) msgMap["mediaData"] = mediaData
            if (!mediaName.isNullOrBlank()) msgMap["mediaName"] = mediaName.take(160)
            if (!mediaMime.isNullOrBlank()) msgMap["mediaMime"] = mediaMime.take(80)
            if (mediaDurationMs != null && mediaDurationMs >= 0) msgMap["mediaDurationMs"] = mediaDurationMs
            if (replyTo != null) {
                msgMap["replyToMessageId"] = replyTo.id
                val preview = when {
                    replyTo.text.isNotBlank() -> replyTo.text
                    else -> "[${replyTo.type}]"
                }
                msgMap["replyToPreview"] = "${replyTo.senderName}: $preview".take(200)
            }

            val previewText = when (type) {
                MessageType.IMAGE -> cleanText.ifBlank { "Photo" }
                MessageType.VIDEO -> cleanText.ifBlank { "Video" }
                MessageType.DOCUMENT -> mediaName ?: "Document"
                MessageType.VOICE -> "Voice note (${BuddiesMediaUtils.formatDuration((mediaDurationMs ?: 0L) / 1000)})"
                else -> cleanText
            }.take(500)

            val updatedUnread = conversation.unreadCounts.toMutableMap()
            participants.forEach { pUid ->
                if (pUid == uid) updatedUnread[pUid] = 0L
                else updatedUnread[pUid] = (updatedUnread[pUid] ?: 0L) + 1L
            }

            val updatedTyping = conversation.typingUids.toMutableMap()
            updatedTyping[uid] = false

            val convUpdate = mutableMapOf<String, Any>(
                "lastMessageText" to previewText,
                "lastMessageType" to type.name,
                "lastMessageSenderId" to uid,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "unreadCounts" to updatedUnread,
                "typingUids" to updatedTyping,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sender.parsedRole == UserRole.OWNER && uid !in conversation.participantUids) {
                convUpdate["participantUids"] = participants
            }

            val batch = db.batch()
            batch.set(msgRef, msgMap)
            batch.update(
                db.collection("conversations").document(conversation.id),
                convUpdate
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markConversationRead(conversation: Conversation, messages: List<ChatMessage>): Result<Unit> {
        return try {
            val uid = requireUserId()
            val unreadCount = conversation.unreadCounts[uid] ?: 0L
            val unreadMsgs = messages.filter { it.senderId != uid && uid !in it.readByUids }.takeLast(30)
            if (unreadCount == 0L && unreadMsgs.isEmpty()) return Result.success(Unit)

            val batch = db.batch()
            if (unreadCount > 0L) {
                val updatedUnread = conversation.unreadCounts.toMutableMap()
                updatedUnread[uid] = 0L
                batch.update(
                    db.collection("conversations").document(conversation.id),
                    mapOf(
                        "unreadCounts" to updatedUnread,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            unreadMsgs.forEach { msg ->
                val ref = db.collection("conversations").document(conversation.id)
                    .collection("messages").document(msg.id)
                batch.update(
                    ref,
                    mapOf(
                        "readByUids" to (msg.readByUids + uid).distinct(),
                        "deliveredToUids" to (msg.deliveredToUids + uid).distinct(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
            Result.failure(e)
        }
    }

    suspend fun setTyping(conversation: Conversation, isTyping: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            if (conversation.typingUids[uid] == isTyping) return Result.success(Unit)
            val updated = conversation.typingUids.toMutableMap()
            updated[uid] = isTyping
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "typingUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun togglePinConversation(conversation: Conversation): Result<Unit> {
        return try {
            val uid = requireUserId()
            val nextPinned = if (uid in conversation.pinnedByUids) {
                conversation.pinnedByUids - uid
            } else {
                conversation.pinnedByUids + uid
            }
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "pinnedByUids" to nextPinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
            Result.failure(e)
        }
    }

    suspend fun editMessage(conversationId: String, messageId: String, newText: String): Result<Unit> {
        return try {
            requireUserId()
            val clean = newText.trim().take(4000)
            require(clean.isNotEmpty()) { "Message text cannot be empty." }
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to clean,
                        "edited" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("conversations").document(conversationId)
                .collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to "This message was deleted",
                        "deleted" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/$messageId")
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(conversationId: String, message: ChatMessage, emoji: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            val next = message.reactions.toMutableMap()
            if (next[uid] == emoji) next.remove(uid) else next[uid] = emoji
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to next,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun toggleStar(conversationId: String, message: ChatMessage): Result<Unit> {
        return try {
            val uid = requireUserId()
            val next = if (uid in message.starredByUids) {
                message.starredByUids - uid
            } else {
                message.starredByUids + uid
            }
            db.collection("conversations").document(conversationId)
                .collection("messages").document(message.id)
                .update(
                    mapOf(
                        "starredByUids" to next,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages/${message.id}")
            Result.failure(e)
        }
    }

    suspend fun updateOwnProfile(
        displayName: String,
        fullName: String,
        about: String,
        photoBase64: String?,
        isOwner: Boolean = false
    ): Result<Unit> {
        val uid = requireUserId()
        return try {
            val cleanDisplay = displayName.trim().take(60)
            val cleanFull = fullName.trim().take(100)
            val cleanAbout = about.trim().take(200)
            val updates = mutableMapOf<String, Any>(
                "displayName" to cleanDisplay,
                "fullName" to cleanFull,
                "about" to cleanAbout,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!photoBase64.isNullOrBlank()) updates["photoBase64"] = photoBase64
            db.collection("users").document(uid).update(updates).await()

            if (isOwner) {
                val cfgUpdates = mutableMapOf<String, Any>(
                    "ownerUid" to uid,
                    "ownerDisplayName" to cleanDisplay.ifBlank { "Buddies Owner" },
                    "ownerAbout" to cleanAbout.ifBlank { "Buddies Network Owner" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!photoBase64.isNullOrBlank()) cfgUpdates["ownerPhotoBase64"] = photoBase64
                db.collection("appConfig").document("owner").update(cfgUpdates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            db.collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun updateUserSettings(
        themeMode: ThemeMode,
        readReceipts: Boolean,
        typingIndicators: Boolean,
        notifications: Boolean
    ): Result<Unit> {
        val uid = requireUserId()
        return try {
            db.collection("userSettings").document(uid).set(
                mapOf(
                    "userId" to uid,
                    "themeMode" to themeMode.name,
                    "readReceiptsEnabled" to readReceipts,
                    "typingIndicatorsEnabled" to typingIndicators,
                    "notificationsEnabled" to notifications,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "userSettings/$uid")
            Result.failure(e)
        }
    }

    // --- OWNER ADMINISTRATIVE OPERATIONS ---

    fun observeAllUsersForOwner(): Flow<List<UserProfile>> = flow {
        emitAll(
            db.collection("users").snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "users")
                    throw e
                }
        )
    }

    fun observeAllMembershipsForOwner(): Flow<List<CircleMembership>> = flow {
        emitAll(
            db.collection("circleMemberships").snapshots()
                .map { snap ->
                    snap.toObjects(CircleMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "circleMemberships")
                    throw e
                }
        )
    }

    fun observeInvitationsForOwner(): Flow<List<Invitation>> = flow {
        emitAll(
            db.collection("invitations").snapshots()
                .map { snap ->
                    snap.toObjects(Invitation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "invitations")
                    throw e
                }
        )
    }

    fun observeReportsForOwner(): Flow<List<UserReport>> = flow {
        emitAll(
            db.collection("reports").snapshots()
                .map { snap ->
                    snap.toObjects(UserReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { e ->
                    if (auth.currentUser != null) handleFirestoreError(e, OperationType.LIST, "reports")
                    throw e
                }
        )
    }

    suspend fun fetchAllPrivateInfoForOwner(userIds: List<String>): Map<String, UserPrivateInfo> {
        return coroutineScope {
            userIds.map { uid ->
                async {
                    try {
                        val doc = db.collection("users").document(uid).collection("private").document("info").get().await()
                        val info = doc.toObject(UserPrivateInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        if (info != null) uid to info else null
                    } catch (_: Exception) {
                        null
                    }
                }
            }.awaitAll().filterNotNull().toMap()
        }
    }

    suspend fun createCircle(name: String, description: String): Result<String> {
        return try {
            val ownerUid = requireUserId()
            val cleanName = name.trim().take(60)
            val cleanDesc = description.trim().take(300)
            require(cleanName.isNotEmpty()) { "Circle name is required." }

            val circleId = "circle_" + UUID.randomUUID().toString().replace("-", "").take(12)
            val convId = "circle_$circleId"
            val batch = db.batch()

            val circleMap = mutableMapOf<String, Any>(
                "name" to cleanName,
                "ownerId" to ownerUid,
                "memberUids" to listOf(ownerUid),
                "conversationId" to convId,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanDesc.isNotEmpty()) circleMap["description"] = cleanDesc

            batch.set(db.collection("circles").document(circleId), circleMap)
            batch.set(
                db.collection("conversations").document(convId),
                mapOf(
                    "type" to ConversationType.CIRCLE_GROUP.name,
                    "circleId" to circleId,
                    "title" to cleanName,
                    "participantUids" to listOf(ownerUid),
                    "pinnedByUids" to emptyList<String>(),
                    "lastMessageText" to "Circle group created by Owner",
                    "lastMessageType" to MessageType.SYSTEM.name,
                    "lastMessageSenderId" to ownerUid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "unreadCounts" to emptyMap<String, Long>(),
                    "typingUids" to emptyMap<String, Boolean>(),
                    "createdBy" to ownerUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(circleId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "circles")
            Result.failure(e)
        }
    }

    suspend fun renameCircle(circle: FriendCircle, newName: String, newDesc: String): Result<Unit> {
        return try {
            requireUserId()
            val cleanName = newName.trim().take(60)
            val cleanDesc = newDesc.trim().take(300)
            require(cleanName.isNotEmpty()) { "Circle name cannot be empty." }

            val batch = db.batch()
            batch.update(
                db.collection("circles").document(circle.id),
                mapOf(
                    "name" to cleanName,
                    "description" to cleanDesc,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("conversations").document(circle.conversationId),
                mapOf(
                    "lastMessageText" to "Circle renamed to $cleanName",
                    "lastMessageType" to MessageType.SYSTEM.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "circles/${circle.id}")
            Result.failure(e)
        }
    }

    private suspend fun commitOpsInChunks(ops: List<(WriteBatch) -> Unit>) {
        ops.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { applyOp -> applyOp(batch) }
            batch.commit().await()
        }
    }

    suspend fun deleteCircle(circle: FriendCircle, allUsers: List<UserProfile>): Result<Unit> {
        return try {
            requireUserId()
            val ops = mutableListOf<(WriteBatch) -> Unit>()
            allUsers.filter { circle.id in it.circleIds }.forEach { member ->
                val remaining = member.circleIds - circle.id
                val nextStatus = if (member.parsedRole == UserRole.OWNER || remaining.isNotEmpty()) {
                    if (member.parsedStatus == AccountStatus.SUSPENDED) AccountStatus.SUSPENDED.name else AccountStatus.ACTIVE.name
                } else {
                    AccountStatus.PENDING.name
                }
                ops.add { batch ->
                    batch.update(
                        db.collection("users").document(member.uid),
                        mapOf(
                            "circleIds" to remaining,
                            "accountStatus" to nextStatus,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                val membershipId = "${circle.id}_${member.uid}"
                ops.add { batch ->
                    batch.delete(db.collection("circleMemberships").document(membershipId))
                }
            }
            ops.add { batch -> batch.delete(db.collection("conversations").document(circle.conversationId)) }
            ops.add { batch -> batch.delete(db.collection("circles").document(circle.id)) }
            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "circles/${circle.id}")
            Result.failure(e)
        }
    }

    suspend fun setUserCircleMemberships(
        targetUser: UserProfile,
        desiredCircleIds: Set<String>,
        allCircles: List<FriendCircle>,
        allUsers: List<UserProfile>
    ): Result<Unit> {
        return try {
            val ownerUid = requireUserId()
            val currentIds = targetUser.circleIds.toSet()
            val toAdd = desiredCircleIds - currentIds
            val toRemove = currentIds - desiredCircleIds

            val ops = mutableListOf<(WriteBatch) -> Unit>()
            val finalCircleIds = desiredCircleIds.toList()
            val nextStatus = when {
                targetUser.parsedStatus == AccountStatus.SUSPENDED -> AccountStatus.SUSPENDED.name
                targetUser.parsedRole == UserRole.OWNER || finalCircleIds.isNotEmpty() -> AccountStatus.ACTIVE.name
                else -> AccountStatus.PENDING.name
            }

            ops.add { batch ->
                batch.update(
                    db.collection("users").document(targetUser.uid),
                    mapOf(
                        "circleIds" to finalCircleIds,
                        "accountStatus" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            allCircles.forEach { circle ->
                if (circle.id in toAdd) {
                    val nextMembers = (circle.memberUids + targetUser.uid).distinct()
                    ops.add { batch ->
                        batch.update(
                            db.collection("circles").document(circle.id),
                            mapOf(
                                "memberUids" to nextMembers,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    ops.add { batch ->
                        batch.update(
                            db.collection("conversations").document(circle.conversationId),
                            mapOf(
                                "participantUids" to (nextMembers + ownerUid).distinct(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    val memRef = db.collection("circleMemberships").document("${circle.id}_${targetUser.uid}")
                    ops.add { batch ->
                        batch.set(
                            memRef,
                            mapOf(
                                "userId" to targetUser.uid,
                                "circleId" to circle.id,
                                "circleName" to circle.name,
                                "assignedByOwnerId" to ownerUid,
                                "status" to MembershipStatus.ACTIVE.name,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                } else if (circle.id in toRemove) {
                    val nextMembers = circle.memberUids - targetUser.uid
                    ops.add { batch ->
                        batch.update(
                            db.collection("circles").document(circle.id),
                            mapOf(
                                "memberUids" to nextMembers,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    ops.add { batch ->
                        batch.update(
                            db.collection("conversations").document(circle.conversationId),
                            mapOf(
                                "participantUids" to (nextMembers + ownerUid).distinct(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    val memRef = db.collection("circleMemberships").document("${circle.id}_${targetUser.uid}")
                    ops.add { batch ->
                        batch.set(
                            memRef,
                            mapOf(
                                "userId" to targetUser.uid,
                                "circleId" to circle.id,
                                "circleName" to circle.name,
                                "assignedByOwnerId" to ownerUid,
                                "status" to MembershipStatus.REVOKED.name,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
            }

            // Revoke direct peer conversations where targetUser no longer shares any circle
            if (toRemove.isNotEmpty()) {
                val convsSnap = db.collection("conversations")
                    .whereEqualTo("type", ConversationType.DIRECT.name)
                    .get().await()
                val userMap = allUsers.associateBy { it.uid }
                convsSnap.documents.forEach { doc ->
                    val participants = (doc.get("participantUids") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
                    if (targetUser.uid in participants) {
                        val otherUid = participants.firstOrNull { it != targetUser.uid }
                        val otherCircles = otherUid?.let { userMap[it]?.circleIds?.toSet() } ?: emptySet()
                        if (desiredCircleIds.intersect(otherCircles).isEmpty()) {
                            ops.add { batch ->
                                batch.update(
                                    doc.reference,
                                    mapOf(
                                        "participantUids" to participants.filter { it != targetUser.uid },
                                        "updatedAt" to FieldValue.serverTimestamp()
                                    )
                                )
                            }
                        }
                    }
                }
            }

            commitOpsInChunks(ops)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${targetUser.uid}")
            Result.failure(e)
        }
    }

    suspend fun setAccountSuspended(targetUser: UserProfile, suspended: Boolean): Result<Unit> {
        return try {
            requireUserId()
            val nextStatus = when {
                suspended -> AccountStatus.SUSPENDED.name
                targetUser.circleIds.isNotEmpty() || targetUser.parsedRole == UserRole.OWNER -> AccountStatus.ACTIVE.name
                else -> AccountStatus.PENDING.name
            }
            db.collection("users").document(targetUser.uid).update(
                mapOf(
                    "accountStatus" to nextStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${targetUser.uid}")
            Result.failure(e)
        }
    }

    suspend fun createInvitation(label: String, targetCircleIds: List<String>): Result<String> {
        return try {
            val ownerUid = requireUserId()
            val code = "BUD-${UUID.randomUUID().toString().uppercase().take(6)}"
            db.collection("invitations").document(code).set(
                mapOf(
                    "code" to code,
                    "label" to label.trim().ifBlank { "Friend Invite" }.take(100),
                    "targetCircleIds" to targetCircleIds.take(20),
                    "status" to InvitationStatus.ACTIVE.name,
                    "createdBy" to ownerUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "invitations")
            Result.failure(e)
        }
    }

    suspend fun revokeInvitation(code: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("invitations").document(code).update(
                mapOf(
                    "status" to InvitationStatus.REVOKED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "invitations/$code")
            Result.failure(e)
        }
    }

    suspend fun updateNetworkSettings(
        requireCircleForCalls: Boolean,
        allowMediaSharing: Boolean,
        allowVoiceNotes: Boolean
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("appConfig").document("owner").update(
                mapOf(
                    "requireCircleForCalls" to requireCircleForCalls,
                    "allowMediaSharing" to allowMediaSharing,
                    "allowVoiceNotes" to allowVoiceNotes,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "appConfig/owner")
            Result.failure(e)
        }
    }

    suspend fun submitReport(targetUserId: String, reason: String): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("reports").document().set(
                mapOf(
                    "reporterId" to uid,
                    "targetUserId" to targetUserId,
                    "reason" to reason.trim().take(500),
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports")
            Result.failure(e)
        }
    }

    suspend fun resolveReport(reportId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("reports").document(reportId).update(
                mapOf(
                    "status" to "RESOLVED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }
    }
}

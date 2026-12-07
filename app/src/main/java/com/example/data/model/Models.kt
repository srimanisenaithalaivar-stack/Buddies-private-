package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole { OWNER, MEMBER }
enum class AccountStatus { PENDING, ACTIVE, SUSPENDED }
enum class MembershipStatus { ACTIVE, REVOKED }
enum class ConversationType { OWNER_DIRECT, DIRECT, CIRCLE_GROUP }
enum class MessageType { TEXT, IMAGE, VIDEO, DOCUMENT, VOICE, SYSTEM }
enum class CallType { VOICE, VIDEO }
enum class CallStatus { RINGING, ACTIVE, ENDED, DECLINED, MISSED }
enum class ThemeMode { SYSTEM, LIGHT, DARK, AMOLED }
enum class InvitationStatus { ACTIVE, USED, REVOKED }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

@Keep
@IgnoreExtraProperties
data class AppConfig(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerDisplayName: String = "Buddies Owner",
    val ownerAbout: String = "Private network administrator",
    val ownerPhotoBase64: String? = null,
    val requireCircleForCalls: Boolean = true,
    val allowMediaSharing: Boolean = true,
    val allowVoiceNotes: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val fullName: String = "",
    val about: String? = null,
    val photoBase64: String? = null,
    val role: String = UserRole.MEMBER.name,
    val accountStatus: String = AccountStatus.PENDING.name,
    val circleIds: List<String> = emptyList(),
    val online: Boolean = false,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = safeEnum(role, UserRole.MEMBER)
    val parsedStatus: AccountStatus get() = safeEnum(accountStatus, AccountStatus.PENDING)
}

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    @DocumentId val id: String = "",
    val uid: String = "",
    val countryCode: String = "+91",
    val phoneNumber: String = "",
    val email: String = "",
    val emailHash: String = "",
    val phoneVerified: Boolean = false,
    val emailVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendCircle(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String? = null,
    val photoBase64: String? = null,
    val ownerId: String = "",
    val memberUids: List<String> = emptyList(),
    val conversationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CircleMembership(
    @DocumentId val id: String = "",
    val userId: String = "",
    val circleId: String = "",
    val circleName: String = "",
    val assignedByOwnerId: String = "",
    val status: String = MembershipStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: MembershipStatus get() = safeEnum(status, MembershipStatus.ACTIVE)
}

@Keep
@IgnoreExtraProperties
data class Invitation(
    @DocumentId val id: String = "",
    val code: String = "",
    val label: String = "",
    val targetCircleIds: List<String> = emptyList(),
    val status: String = InvitationStatus.ACTIVE.name,
    val createdBy: String = "",
    val claimedBy: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: InvitationStatus get() = safeEnum(status, InvitationStatus.ACTIVE)
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = ConversationType.OWNER_DIRECT.name,
    val circleId: String? = null,
    val title: String? = null,
    val participantUids: List<String> = emptyList(),
    val pinnedByUids: List<String> = emptyList(),
    val lastMessageText: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val typingUids: Map<String, Boolean> = emptyMap(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: ConversationType get() = safeEnum(type, ConversationType.OWNER_DIRECT)
    val parsedLastMessageType: MessageType get() = safeEnum(lastMessageType, MessageType.TEXT)
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val type: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaData: String? = null,
    val mediaName: String? = null,
    val mediaMime: String? = null,
    val mediaDurationMs: Long? = null,
    val replyToMessageId: String? = null,
    val replyToPreview: String? = null,
    val forwarded: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedType: MessageType get() = safeEnum(type, MessageType.TEXT)
}

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val callType: String = CallType.VOICE.name,
    val status: String = CallStatus.RINGING.name,
    val participantUids: List<String> = emptyList(),
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCallType: CallType get() = safeEnum(callType, CallType.VOICE)
    val parsedStatus: CallStatus get() = safeEnum(status, CallStatus.RINGING)
}

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = ThemeMode.DARK.name,
    val readReceiptsEnabled: Boolean = true,
    val typingIndicatorsEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedThemeMode: ThemeMode get() = safeEnum(themeMode, ThemeMode.DARK)
}

@Keep
@IgnoreExtraProperties
data class UserReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetUserId: String = "",
    val reason: String = "",
    val status: String = "OPEN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class CountryDialCode(
    val name: String,
    val iso: String,
    val dialCode: String,
    val flag: String
)

object CountryDialCodes {
    val all = listOf(
        CountryDialCode("India", "IN", "+91", "\uD83C\uDDEE\uD83C\uDDF3"),
        CountryDialCode("United States", "US", "+1", "\uD83C\uDDFA\uD83C\uDDF8"),
        CountryDialCode("United Kingdom", "GB", "+44", "\uD83C\uDDEC\uD83C\uDDE7"),
        CountryDialCode("United Arab Emirates", "AE", "+971", "\uD83C\uDDE6\uD83C\uDDEA"),
        CountryDialCode("Singapore", "SG", "+65", "\uD83C\uDDF8\uD83C\uDDEC"),
        CountryDialCode("Australia", "AU", "+61", "\uD83C\uDDE6\uD83C\uDDFA"),
        CountryDialCode("Canada", "CA", "+1", "\uD83C\uDDE8\uD83C\uDDE6"),
        CountryDialCode("Germany", "DE", "+49", "\uD83C\uDDE9\uD83C\uDDEA"),
        CountryDialCode("France", "FR", "+33", "\uD83C\uDDEB\uD83C\uDDF7"),
        CountryDialCode("Japan", "JP", "+81", "\uD83C\uDDEF\uD83C\uDDF5"),
        CountryDialCode("Malaysia", "MY", "+60", "\uD83C\uDDF2\uD83C\uDDFE"),
        CountryDialCode("Saudi Arabia", "SA", "+966", "\uD83C\uDDF8\uD83C\uDDE6"),
        CountryDialCode("Netherlands", "NL", "+31", "\uD83C\uDDF3\uD83C\uDDF1"),
        CountryDialCode("Sweden", "SE", "+46", "\uD83C\uDDF8\uD83C\uDDEA"),
        CountryDialCode("Brazil", "BR", "+55", "\uD83C\uDDE7\uD83C\uDDF7"),
        CountryDialCode("South Africa", "ZA", "+27", "\uD83C\uDDFF\uD83C\uDDE6")
    )
}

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

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val usernameLower: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarBase64: String? = null,
    val avatarColorHex: String = "#0B57D0",
    val online: Boolean = false,
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val lastSeenVisible: Boolean = true,
    val photoVisible: Boolean = true,
    val discoverable: Boolean = true,
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateUser(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val themeMode: String = "system",
    val notificationsEnabled: Boolean = true,
    val blockedUids: List<String> = emptyList(),
    val lastSeenVisible: Boolean = true,
    val photoVisible: Boolean = true,
    val accountStatus: String = "active",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val fromUsername: String = "",
    val fromDisplayName: String = "",
    val fromAvatarColor: String = "#0B57D0",
    val toUid: String = "",
    val toUsername: String = "",
    val toDisplayName: String = "",
    val status: String = "pending",
    val participantUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendRecord(
    @DocumentId val id: String = "",
    val requestId: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val chatType: String = "direct",
    val title: String = "",
    val participantUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val participantMeta: Map<String, Map<String, Any>> = emptyMap(),
    val lastMessageText: String = "",
    val lastMessageType: String = "text",
    val lastMessageSenderUid: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUids: List<String> = emptyList(),
    val unreadCounts: Map<String, Long> = emptyMap(),
    val groupId: String? = null,
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val participantUids: List<String> = emptyList(),
    val messageType: String = "text",
    val text: String = "",
    val mediaBase64: String? = null,
    val mediaMimeType: String? = null,
    val fileName: String? = null,
    val fileSizeBytes: Long? = null,
    val voiceDurationMs: Long? = null,
    val waveform: List<Long>? = null,
    val replyToMessageId: String? = null,
    val replyToSenderName: String? = null,
    val replyToPreview: String? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val deliveredTo: List<String> = emptyList(),
    val readBy: List<String> = emptyList(),
    val reactions: Map<String, List<String>> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupInfo(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val name: String = "",
    val description: String = "",
    val avatarBase64: String? = null,
    val ownerUid: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val onlyAdminsCanSend: Boolean = false,
    val onlyAdminsCanAddMembers: Boolean = false,
    val mutedByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: String = "message",
    val title: String = "",
    val body: String = "",
    val targetChatId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ModerationReport(
    @DocumentId val id: String = "",
    val reporterUid: String = "",
    val targetUid: String = "",
    val targetUsername: String = "",
    val chatId: String? = null,
    val messageId: String? = null,
    val reportedContentPreview: String? = null,
    val reason: String = "",
    val status: String = "open",
    val resolutionNote: String? = null,
    val reviewedByUid: String? = null,
    val assignedModeratorUid: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminUserRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "moderator",
    val addedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminLogRecord(
    @DocumentId val id: String = "",
    val actorUid: String = "",
    val actorEmail: String = "",
    val action: String = "",
    val targetType: String = "user",
    val targetId: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class AdminSessionInfo(
    val isAdmin: Boolean = false,
    val isSuperAdmin: Boolean = false,
    val role: String = "user",
    val email: String = ""
)

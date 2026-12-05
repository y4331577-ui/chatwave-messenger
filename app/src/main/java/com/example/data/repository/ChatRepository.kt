package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.PublicProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    fun observeChats(uid: String): Flow<List<ChatThread>> = flow {
        val currentUid = requireUserId()
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<ChatThread?> = flow {
        val currentUid = requireUserId()
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        val currentUid = requireUserId()
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId).collection("messages")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy {
                            val ts = it.createdAt
                            if (ts != null) ts.seconds * 1_000_000_000L + ts.nanoseconds else Long.MAX_VALUE
                        }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectChat(me: PublicProfile, other: PublicProfile): Result<String> {
        val sorted = listOf(me.uid, other.uid).sorted()
        val chatId = "direct_${sorted[0]}_${sorted[1]}"
        val path = "chats/$chatId"
        return try {
            val uid = requireUserId()
            require(uid == me.uid) { "Caller mismatch" }
            val docRef = db.collection("chats").document(chatId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val meta = mapOf(
                    me.uid to mapOf(
                        "displayName" to me.displayName,
                        "username" to me.username,
                        "avatarColorHex" to me.avatarColorHex
                    ),
                    other.uid to mapOf(
                        "displayName" to other.displayName,
                        "username" to other.username,
                        "avatarColorHex" to other.avatarColorHex
                    )
                )
                docRef.set(
                    mapOf(
                        "chatType" to "direct",
                        "title" to "",
                        "participantUids" to sorted,
                        "adminUids" to emptyList<String>(),
                        "participantMeta" to meta,
                        "lastMessageText" to "Say hello on ChatWave!",
                        "lastMessageType" to "system",
                        "lastMessageSenderUid" to uid,
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "typingUids" to emptyList<String>(),
                        "unreadCounts" to mapOf(me.uid to 0L, other.uid to 0L),
                        "createdBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        chat: ChatThread,
        senderName: String,
        messageType: String,
        text: String,
        mediaBase64: String? = null,
        mediaMimeType: String? = null,
        fileName: String? = null,
        fileSizeBytes: Long? = null,
        voiceDurationMs: Long? = null,
        waveform: List<Long>? = null,
        replyTo: ChatMessage? = null,
        forwarded: Boolean = false
    ): Result<Unit> {
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "chats/${chat.id}/messages/$msgId"
        return try {
            val uid = requireUserId()
            val cleanText = text.trim().take(2000)
            require(chat.participantUids.contains(uid)) { "You are not a participant of this chat." }

            val msgMap = mutableMapOf<String, Any>(
                "chatId" to chat.id,
                "senderUid" to uid,
                "senderName" to senderName.take(60),
                "participantUids" to chat.participantUids,
                "messageType" to messageType,
                "text" to cleanText,
                "forwarded" to forwarded,
                "edited" to false,
                "deletedForEveryone" to false,
                "deliveredTo" to listOf(uid),
                "readBy" to listOf(uid),
                "reactions" to emptyMap<String, List<String>>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!mediaBase64.isNullOrBlank()) msgMap["mediaBase64"] = mediaBase64
            if (!mediaMimeType.isNullOrBlank()) msgMap["mediaMimeType"] = mediaMimeType.take(80)
            if (!fileName.isNullOrBlank()) msgMap["fileName"] = fileName.take(160)
            if (fileSizeBytes != null && fileSizeBytes >= 0) msgMap["fileSizeBytes"] = fileSizeBytes
            if (voiceDurationMs != null && voiceDurationMs >= 0) msgMap["voiceDurationMs"] = voiceDurationMs.coerceAtMost(600000L)
            if (!waveform.isNullOrEmpty()) msgMap["waveform"] = waveform.take(64)
            if (replyTo != null) {
                msgMap["replyToMessageId"] = replyTo.id.take(128)
                msgMap["replyToSenderName"] = replyTo.senderName.take(60)
                val preview = when {
                    replyTo.deletedForEveryone -> "Deleted message"
                    replyTo.messageType == "voice" -> "Voice message"
                    replyTo.messageType == "image" -> "Photo"
                    replyTo.text.isNotBlank() -> replyTo.text
                    else -> replyTo.fileName ?: "Attachment"
                }
                msgMap["replyToPreview"] = preview.take(160)
            }

            val previewText = when (messageType) {
                "voice" -> "Voice message (${((voiceDurationMs ?: 0L) / 1000L)}s)"
                "image" -> if (cleanText.isNotBlank()) "Photo: $cleanText" else "Photo"
                "video" -> "Video: ${fileName ?: "Clip"}"
                "file" -> "File: ${fileName ?: "Attachment"}"
                else -> cleanText
            }.take(500)

            val updatedUnread = chat.unreadCounts.toMutableMap()
            chat.participantUids.forEach { participant ->
                if (participant == uid) {
                    updatedUnread[participant] = 0L
                } else {
                    updatedUnread[participant] = (updatedUnread[participant] ?: 0L) + 1L
                }
            }

            val batch = db.batch()
            batch.set(
                db.collection("chats").document(chat.id).collection("messages").document(msgId),
                msgMap
            )
            batch.update(
                db.collection("chats").document(chat.id),
                mapOf(
                    "lastMessageText" to previewText,
                    "lastMessageType" to messageType,
                    "lastMessageSenderUid" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to chat.typingUids.filterNot { it == uid },
                    "unreadCounts" to updatedUnread,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Send lightweight notification records for direct & small groups
            chat.participantUids.filter { it != uid }.take(10).forEach { recipient ->
                val notifId = "msg_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                batch.set(
                    db.collection("notifications").document(notifId),
                    mapOf(
                        "recipientUid" to recipient,
                        "senderUid" to uid,
                        "senderName" to senderName.take(60),
                        "type" to if (chat.chatType == "group") "group" else "message",
                        "title" to if (chat.chatType == "group") "${chat.title}: $senderName" else senderName,
                        "body" to previewText.take(240),
                        "targetChatId" to chat.id,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()

            // Best-effort global stats increment (never fails message delivery)
            try {
                val statsRef = db.collection("stats").document("global")
                val statsSnap = statsRef.get().await()
                if (!statsSnap.exists()) {
                    statsRef.set(
                        mapOf(
                            "totalMessages" to 1L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    statsRef.update(
                        mapOf(
                            "totalMessages" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } catch (_: Exception) {
                // Non-critical stats counter race ignored safely
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun editMessage(chatId: String, messageId: String, newText: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            val clean = newText.trim().take(2000)
            require(clean.isNotEmpty()) { "Message text cannot be empty." }
            db.collection("chats").document(chatId).collection("messages").document(messageId)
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
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(chatId: String, messageId: String): Result<Unit> {
        val path = "chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            db.collection("chats").document(chatId).collection("messages").document(messageId)
                .update(
                    mapOf(
                        "text" to "This message was deleted",
                        "deletedForEveryone" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> {
        val path = "chats/$chatId/messages/${message.id}"
        return try {
            val uid = requireUserId()
            val updated = message.reactions.mapValues { it.value.toMutableList() }.toMutableMap()
            val currentList = updated.getOrPut(emoji) { mutableListOf() }
            if (currentList.contains(uid)) {
                currentList.remove(uid)
                if (currentList.isEmpty()) updated.remove(emoji)
            } else {
                currentList.add(uid)
            }
            db.collection("chats").document(chatId).collection("messages").document(message.id)
                .update(
                    mapOf(
                        "reactions" to updated,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markChatRead(chat: ChatThread, messages: List<ChatMessage>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "chats/${chat.id}"
        return try {
            val batch = db.batch()
            var hasWrites = false

            if ((chat.unreadCounts[uid] ?: 0L) > 0L) {
                val updatedUnread = chat.unreadCounts.toMutableMap()
                updatedUnread[uid] = 0L
                batch.update(
                    db.collection("chats").document(chat.id),
                    mapOf(
                        "unreadCounts" to updatedUnread,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                hasWrites = true
            }

            messages.filter { !it.readBy.contains(uid) || !it.deliveredTo.contains(uid) }
                .take(25)
                .forEach { msg ->
                    val delivered = (msg.deliveredTo + uid).distinct().take(50)
                    val read = (msg.readBy + uid).distinct().take(50)
                    batch.update(
                        db.collection("chats").document(chat.id).collection("messages").document(msg.id),
                        mapOf(
                            "deliveredTo" to delivered,
                            "readBy" to read,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    hasWrites = true
                }

            if (hasWrites) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setTyping(chat: ChatThread, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "chats/${chat.id}"
        return try {
            val currentlyTyping = chat.typingUids.contains(uid)
            if (currentlyTyping == isTyping) return Result.success(Unit)
            val updated = if (isTyping) {
                (chat.typingUids + uid).distinct().take(20)
            } else {
                chat.typingUids.filterNot { it == uid }
            }
            db.collection("chats").document(chat.id).update(
                mapOf(
                    "typingUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

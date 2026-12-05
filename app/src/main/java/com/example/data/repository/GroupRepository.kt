package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ChatThread
import com.example.data.model.GroupInfo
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

class GroupRepository(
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

    fun observeGroups(uid: String): Flow<List<GroupInfo>> = flow {
        val currentUid = requireUserId()
        val path = "groups"
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GroupInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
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

    fun observeGroup(groupId: String): Flow<GroupInfo?> = flow {
        val currentUid = requireUserId()
        val path = "groups/$groupId"
        emitAll(
            db.collection("groups").document(groupId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(GroupInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    suspend fun createGroup(
        name: String,
        description: String,
        creator: PublicProfile,
        members: List<PublicProfile>,
        avatarBase64: String? = null
    ): Result<String> {
        val groupId = "grp_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val path = "groups/$groupId"
        return try {
            val uid = requireUserId()
            require(uid == creator.uid)
            val cleanName = name.trim().take(60)
            require(cleanName.isNotEmpty()) { "Group name is required." }

            val allProfiles = (listOf(creator) + members).distinctBy { it.uid }.take(50)
            val memberUids = allProfiles.map { it.uid }
            val meta = allProfiles.associate { profile ->
                profile.uid to mapOf(
                    "displayName" to profile.displayName,
                    "username" to profile.username,
                    "avatarColorHex" to profile.avatarColorHex
                )
            }
            val unread = memberUids.associateWith { 0L }

            val batch = db.batch()
            val groupMap = mutableMapOf<String, Any>(
                "chatId" to groupId,
                "name" to cleanName,
                "description" to description.trim().take(200),
                "ownerUid" to uid,
                "adminUids" to listOf(uid),
                "memberUids" to memberUids,
                "onlyAdminsCanSend" to false,
                "onlyAdminsCanAddMembers" to true,
                "mutedByUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!avatarBase64.isNullOrBlank()) {
                groupMap["avatarBase64"] = avatarBase64
            }
            batch.set(db.collection("groups").document(groupId), groupMap)

            batch.set(
                db.collection("chats").document(groupId),
                mapOf(
                    "chatType" to "group",
                    "title" to cleanName,
                    "participantUids" to memberUids,
                    "adminUids" to listOf(uid),
                    "participantMeta" to meta,
                    "lastMessageText" to "${creator.displayName} created group $cleanName",
                    "lastMessageType" to "system",
                    "lastMessageSenderUid" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "typingUids" to emptyList<String>(),
                    "unreadCounts" to unread,
                    "groupId" to groupId,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            allProfiles.filter { it.uid != uid }.take(15).forEach { member ->
                val notifId = "grp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
                batch.set(
                    db.collection("notifications").document(notifId),
                    mapOf(
                        "recipientUid" to member.uid,
                        "senderUid" to uid,
                        "senderName" to creator.displayName,
                        "type" to "group",
                        "title" to "Added to $cleanName",
                        "body" to "${creator.displayName} added you to the group $cleanName.",
                        "targetChatId" to groupId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(groupId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMember(group: GroupInfo, chat: ChatThread?, newMember: PublicProfile): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            val updatedMembers = (group.memberUids + newMember.uid).distinct().take(50)
            val updatedMeta = (chat?.participantMeta ?: emptyMap()).toMutableMap()
            updatedMeta[newMember.uid] = mapOf(
                "displayName" to newMember.displayName,
                "username" to newMember.username,
                "avatarColorHex" to newMember.avatarColorHex
            )

            val batch = db.batch()
            batch.update(
                db.collection("groups").document(group.id),
                mapOf(
                    "memberUids" to updatedMembers,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("chats").document(group.chatId),
                mapOf(
                    "participantUids" to updatedMembers,
                    "participantMeta" to updatedMeta,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun removeMember(group: GroupInfo, chat: ChatThread?, targetUid: String): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            val updatedMembers = group.memberUids.filterNot { it == targetUid }
            val updatedAdmins = group.adminUids.filterNot { it == targetUid }
            require(updatedMembers.isNotEmpty()) { "Group must have at least one member." }
            val updatedMeta = (chat?.participantMeta ?: emptyMap()).toMutableMap().apply { remove(targetUid) }

            val batch = db.batch()
            batch.update(
                db.collection("groups").document(group.id),
                mapOf(
                    "memberUids" to updatedMembers,
                    "adminUids" to updatedAdmins.ifEmpty { listOf(group.ownerUid) },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("chats").document(group.chatId),
                mapOf(
                    "participantUids" to updatedMembers,
                    "adminUids" to updatedAdmins.ifEmpty { listOf(group.ownerUid) },
                    "participantMeta" to updatedMeta,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleGroupAdmin(group: GroupInfo, targetUid: String, makeAdmin: Boolean): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            requireUserId()
            val updatedAdmins = if (makeAdmin) {
                (group.adminUids + targetUid).distinct().take(20)
            } else {
                group.adminUids.filterNot { it == targetUid || it == group.ownerUid }.ifEmpty { listOf(group.ownerUid) }
            }
            val batch = db.batch()
            batch.update(
                db.collection("groups").document(group.id),
                mapOf(
                    "adminUids" to updatedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("chats").document(group.chatId),
                mapOf(
                    "adminUids" to updatedAdmins,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateGroupPermissions(
        groupId: String,
        onlyAdminsCanSend: Boolean,
        onlyAdminsCanAddMembers: Boolean
    ): Result<Unit> {
        val path = "groups/$groupId"
        return try {
            requireUserId()
            db.collection("groups").document(groupId).update(
                mapOf(
                    "onlyAdminsCanSend" to onlyAdminsCanSend,
                    "onlyAdminsCanAddMembers" to onlyAdminsCanAddMembers,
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

    suspend fun toggleMuteGroup(group: GroupInfo): Result<Unit> {
        val path = "groups/${group.id}"
        return try {
            val uid = requireUserId()
            val updated = if (group.mutedByUids.contains(uid)) {
                group.mutedByUids.filterNot { it == uid }
            } else {
                (group.mutedByUids + uid).distinct().take(50)
            }
            db.collection("groups").document(group.id).update(
                mapOf(
                    "mutedByUids" to updated,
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

    suspend fun leaveGroup(group: GroupInfo, chat: ChatThread?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return removeMember(group, chat, uid)
    }
}

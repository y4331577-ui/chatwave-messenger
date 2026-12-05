package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.FriendRecord
import com.example.data.model.FriendRequest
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

class FriendsRepository(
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

    fun observeFriendRequests(uid: String): Flow<List<FriendRequest>> = flow {
        val currentUid = requireUserId()
        val path = "friendRequests"
        emitAll(
            db.collection("friendRequests")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeFriends(uid: String): Flow<List<FriendRecord>> = flow {
        val currentUid = requireUserId()
        val path = "friends"
        emitAll(
            db.collection("friends")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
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

    suspend fun sendFriendRequest(me: PublicProfile, target: PublicProfile): Result<Unit> {
        val reqId = "${me.uid}_${target.uid}"
        val path = "friendRequests/$reqId"
        return try {
            val uid = requireUserId()
            require(uid == me.uid && target.uid != uid) { "Invalid friend request target." }
            val existing = db.collection("friendRequests").document(reqId).get().await()
            if (existing.exists() && existing.getString("status") == "pending") {
                return Result.failure(IllegalStateException("Friend request already pending."))
            }
            val batch = db.batch()
            batch.set(
                db.collection("friendRequests").document(reqId),
                mapOf(
                    "fromUid" to me.uid,
                    "fromUsername" to me.username,
                    "fromDisplayName" to me.displayName,
                    "fromAvatarColor" to me.avatarColorHex,
                    "toUid" to target.uid,
                    "toUsername" to target.username,
                    "toDisplayName" to target.displayName,
                    "status" to "pending",
                    "participantUids" to listOf(me.uid, target.uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val notifId = "freq_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "recipientUid" to target.uid,
                    "senderUid" to me.uid,
                    "senderName" to me.displayName,
                    "type" to "friend_request",
                    "title" to "New Friend Request",
                    "body" to "${me.displayName} (@${me.username}) wants to connect on ChatWave.",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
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

    suspend fun acceptFriendRequest(request: FriendRequest): Result<Unit> {
        val path = "friendRequests/${request.id}"
        return try {
            val uid = requireUserId()
            require(request.toUid == uid) { "Only recipient can accept request." }
            val sorted = listOf(request.fromUid, request.toUid).sorted()
            val friendshipId = "${sorted[0]}_${sorted[1]}"

            val batch = db.batch()
            batch.update(
                db.collection("friendRequests").document(request.id),
                mapOf(
                    "status" to "accepted",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("friends").document(friendshipId),
                mapOf(
                    "requestId" to request.id,
                    "participantUids" to sorted,
                    "participantNames" to mapOf(
                        request.fromUid to request.fromDisplayName,
                        request.toUid to request.toDisplayName
                    ),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val notifId = "facc_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("notifications").document(notifId),
                mapOf(
                    "recipientUid" to request.fromUid,
                    "senderUid" to uid,
                    "senderName" to request.toDisplayName,
                    "type" to "friend_request",
                    "title" to "Friend Request Accepted",
                    "body" to "${request.toDisplayName} accepted your friend request.",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun respondFriendRequest(requestId: String, newStatus: String): Result<Unit> {
        val path = "friendRequests/$requestId"
        return try {
            requireUserId()
            require(newStatus in listOf("rejected", "cancelled")) { "Invalid response status" }
            db.collection("friendRequests").document(requestId).update(
                mapOf(
                    "status" to newStatus,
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

    suspend fun removeFriend(friendshipId: String): Result<Unit> {
        val path = "friends/$friendshipId"
        return try {
            requireUserId()
            db.collection("friends").document(friendshipId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

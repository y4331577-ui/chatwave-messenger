package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AdminLogRecord
import com.example.data.model.AdminSessionInfo
import com.example.data.model.AdminUserRecord
import com.example.data.model.ModerationReport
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

class AdminModerationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val SUPER_ADMIN_EMAIL = "y4331577@gmail.com"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google.")
    }

    suspend fun getAdminSession(): AdminSessionInfo {
        val user = auth.currentUser ?: return AdminSessionInfo()
        val email = user.email.orEmpty()
        if (user.isEmailVerified && email == SUPER_ADMIN_EMAIL) {
            return AdminSessionInfo(
                isAdmin = true,
                isSuperAdmin = true,
                role = "super_admin",
                email = email
            )
        }
        return try {
            val snap = db.collection("adminUsers").document(user.uid).get().await()
            if (snap.exists()) {
                val role = snap.getString("role") ?: "moderator"
                AdminSessionInfo(
                    isAdmin = true,
                    isSuperAdmin = role == "super_admin",
                    role = role,
                    email = email
                )
            } else {
                AdminSessionInfo(email = email)
            }
        } catch (_: Exception) {
            AdminSessionInfo(email = email)
        }
    }

    fun observeAllUsersForAdmin(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("publicProfiles")
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "publicProfiles")
                    }
                    throw error
                }
        )
    }

    fun observeAllReportsForAdmin(): Flow<List<ModerationReport>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("reports")
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ModerationReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "reports")
                    }
                    throw error
                }
        )
    }

    fun observeAdminUsers(): Flow<List<AdminUserRecord>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("adminUsers")
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminUserRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "adminUsers")
                    }
                    throw error
                }
        )
    }

    fun observeAdminLogs(): Flow<List<AdminLogRecord>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("adminLogs")
                .limit(200)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminLogRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "adminLogs")
                    }
                    throw error
                }
        )
    }

    fun observeGlobalMessageCount(): Flow<Long> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("stats").document("global")
                .snapshots()
                .map { snap -> snap.getLong("totalMessages") ?: 0L }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.GET, "stats/global")
                    }
                    emit(0L)
                }
        )
    }

    fun observeAllGroupsCount(): Flow<Int> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("groups")
                .limit(200)
                .snapshots()
                .map { snap -> snap.size() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, "groups")
                    }
                    emit(0)
                }
        )
    }

    suspend fun submitReport(
        targetUid: String,
        targetUsername: String,
        reason: String,
        chatId: String? = null,
        messageId: String? = null,
        reportedContentPreview: String? = null
    ): Result<Unit> {
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "reports/$reportId"
        return try {
            val uid = requireUserId()
            val cleanReason = reason.trim().take(300)
            require(cleanReason.length >= 3) { "Please provide a reason (at least 3 characters)." }

            val payload = mutableMapOf<String, Any>(
                "reporterUid" to uid,
                "targetUid" to targetUid,
                "targetUsername" to targetUsername.take(30),
                "reason" to cleanReason,
                "status" to "open",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!chatId.isNullOrBlank()) payload["chatId"] = chatId.take(128)
            if (!messageId.isNullOrBlank()) payload["messageId"] = messageId.take(128)
            if (!reportedContentPreview.isNullOrBlank()) {
                payload["reportedContentPreview"] = reportedContentPreview.take(500)
            }

            db.collection("reports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserAccountStatus(targetUid: String, newStatus: String, reason: String): Result<Unit> {
        val path = "publicProfiles/$targetUid"
        return try {
            val actor = auth.currentUser ?: error("Not authenticated")
            require(newStatus in listOf("active", "suspended", "banned")) { "Invalid status" }

            val batch = db.batch()
            batch.update(
                db.collection("publicProfiles").document(targetUid),
                mapOf(
                    "accountStatus" to newStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Also update private user doc if it exists
            val userSnap = db.collection("users").document(targetUid).get().await()
            if (userSnap.exists()) {
                batch.update(
                    db.collection("users").document(targetUid),
                    mapOf(
                        "accountStatus" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("adminLogs").document(logId),
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: ""),
                    "action" to "SET_USER_STATUS_${newStatus.uppercase()}",
                    "targetType" to "user",
                    "targetId" to targetUid,
                    "details" to reason.trim().take(300),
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

    suspend fun resolveReport(reportId: String, newStatus: String, resolutionNote: String): Result<Unit> {
        val path = "reports/$reportId"
        return try {
            val actor = auth.currentUser ?: error("Not authenticated")
            require(newStatus in listOf("reviewing", "resolved", "dismissed")) { "Invalid report status" }
            val batch = db.batch()
            batch.update(
                db.collection("reports").document(reportId),
                mapOf(
                    "status" to newStatus,
                    "resolutionNote" to resolutionNote.trim().take(300),
                    "reviewedByUid" to actor.uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("adminLogs").document(logId),
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: ""),
                    "action" to "REPORT_${newStatus.uppercase()}",
                    "targetType" to "report",
                    "targetId" to reportId,
                    "details" to resolutionNote.trim().take(300),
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

    suspend fun addModerator(targetUid: String, email: String, displayName: String, role: String): Result<Unit> {
        val path = "adminUsers/$targetUid"
        return try {
            val actor = auth.currentUser ?: error("Not authenticated")
            require(role in listOf("moderator", "super_admin"))
            val batch = db.batch()
            batch.set(
                db.collection("adminUsers").document(targetUid),
                mapOf(
                    "uid" to targetUid.trim(),
                    "email" to email.trim().take(120),
                    "displayName" to displayName.trim().take(60),
                    "role" to role,
                    "addedByUid" to actor.uid,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("adminLogs").document(logId),
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: ""),
                    "action" to "ADD_MODERATOR",
                    "targetType" to "moderator",
                    "targetId" to targetUid.trim(),
                    "details" to "Granted $role to ${email.trim()}",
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

    suspend fun removeModerator(targetUid: String): Result<Unit> {
        val path = "adminUsers/$targetUid"
        return try {
            val actor = auth.currentUser ?: error("Not authenticated")
            val batch = db.batch()
            batch.delete(db.collection("adminUsers").document(targetUid))
            val logId = "log_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            batch.set(
                db.collection("adminLogs").document(logId),
                mapOf(
                    "actorUid" to actor.uid,
                    "actorEmail" to (actor.email ?: ""),
                    "action" to "REMOVE_MODERATOR",
                    "targetType" to "moderator",
                    "targetId" to targetUid,
                    "details" to "Revoked moderator permissions",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}

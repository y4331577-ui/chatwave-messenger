package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.PrivateUser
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

class UserRepository(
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

    fun observePublicProfile(uid: String): Flow<PublicProfile?> = flow {
        val currentUid = requireUserId()
        val path = "publicProfiles/$uid"
        emitAll(
            db.collection("publicProfiles").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observePrivateUser(uid: String): Flow<PrivateUser?> = flow {
        val currentUid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(PrivateUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    fun observeDiscoverableProfiles(): Flow<List<PublicProfile>> = flow {
        val currentUid = requireUserId()
        val path = "publicProfiles"
        emitAll(
            db.collection("publicProfiles")
                .whereEqualTo("discoverable", true)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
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

    suspend fun createInitialProfile(
        username: String,
        displayName: String,
        bio: String,
        phoneNumber: String,
        avatarBase64: String? = null
    ): Result<Unit> {
        val cleanUsername = username.trim()
        val cleanLower = cleanUsername.lowercase()
        val cleanDisplay = displayName.trim()
        val cleanBio = bio.trim().take(160)
        val cleanPhone = phoneNumber.trim().take(24)
        var path = "publicProfiles"
        return try {
            val user = auth.currentUser ?: error("User not authenticated")
            val uid = user.uid
            require(cleanUsername.length in 3..24 && cleanUsername.matches(Regex("^[a-zA-Z0-9_]+$"))) {
                "Username must be 3-24 letters, numbers, or underscores."
            }
            require(cleanDisplay.isNotEmpty() && cleanDisplay.length <= 50) {
                "Display name must be 1-50 characters."
            }

            val palette = listOf("#0B57D0", "#0284C7", "#0891B2", "#2563EB", "#4F46E5", "#0D9488")
            val avatarColor = palette[kotlin.math.abs(uid.hashCode()) % palette.size]
            path = "usernames/$cleanLower"

            db.runTransaction { tx ->
                val usernameRef = db.collection("usernames").document(cleanLower)
                val existingUsername = tx.get(usernameRef)
                if (existingUsername.exists() && existingUsername.getString("uid") != uid) {
                    throw IllegalStateException("Username @$cleanUsername is already taken.")
                }

                val publicRef = db.collection("publicProfiles").document(uid)
                val privateRef = db.collection("users").document(uid)

                tx.set(
                    usernameRef,
                    mapOf(
                        "uid" to uid,
                        "username" to cleanUsername,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val publicMap = mutableMapOf<String, Any>(
                    "uid" to uid,
                    "username" to cleanUsername,
                    "usernameLower" to cleanLower,
                    "displayName" to cleanDisplay,
                    "bio" to cleanBio,
                    "avatarColorHex" to avatarColor,
                    "online" to true,
                    "lastSeen" to FieldValue.serverTimestamp(),
                    "lastSeenVisible" to true,
                    "photoVisible" to true,
                    "discoverable" to true,
                    "accountStatus" to "active",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!avatarBase64.isNullOrBlank()) {
                    publicMap["avatarBase64"] = avatarBase64
                }
                tx.set(publicRef, publicMap)

                tx.set(
                    privateRef,
                    mapOf(
                        "uid" to uid,
                        "email" to (user.email ?: "").take(120),
                        "phoneNumber" to cleanPhone,
                        "themeMode" to "system",
                        "notificationsEnabled" to true,
                        "blockedUids" to emptyList<String>(),
                        "lastSeenVisible" to true,
                        "photoVisible" to true,
                        "accountStatus" to "active",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        currentUsernameLower: String,
        newUsername: String,
        displayName: String,
        bio: String,
        phoneNumber: String,
        avatarBase64: String?
    ): Result<Unit> {
        val cleanUsername = newUsername.trim()
        val newLower = cleanUsername.lowercase()
        val cleanDisplay = displayName.trim()
        val cleanBio = bio.trim().take(160)
        val cleanPhone = phoneNumber.trim().take(24)
        var path = "publicProfiles"
        return try {
            val uid = requireUserId()
            require(cleanUsername.length in 3..24 && cleanUsername.matches(Regex("^[a-zA-Z0-9_]+$"))) {
                "Username must be 3-24 letters, numbers, or underscores."
            }
            require(cleanDisplay.isNotEmpty() && cleanDisplay.length <= 50) {
                "Display name must be 1-50 characters."
            }
            path = "publicProfiles/$uid"

            db.runTransaction { tx ->
                if (newLower != currentUsernameLower) {
                    val newRef = db.collection("usernames").document(newLower)
                    val snap = tx.get(newRef)
                    if (snap.exists() && snap.getString("uid") != uid) {
                        throw IllegalStateException("Username @$cleanUsername is already taken.")
                    }
                    if (currentUsernameLower.isNotBlank()) {
                        tx.delete(db.collection("usernames").document(currentUsernameLower))
                    }
                    tx.set(
                        newRef,
                        mapOf(
                            "uid" to uid,
                            "username" to cleanUsername,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val publicUpdates = mutableMapOf<String, Any>(
                    "username" to cleanUsername,
                    "usernameLower" to newLower,
                    "displayName" to cleanDisplay,
                    "bio" to cleanBio,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!avatarBase64.isNullOrBlank()) {
                    publicUpdates["avatarBase64"] = avatarBase64
                }
                tx.update(db.collection("publicProfiles").document(uid), publicUpdates)
                tx.update(
                    db.collection("users").document(uid),
                    mapOf(
                        "phoneNumber" to cleanPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresence(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "publicProfiles/$uid"
        return try {
            val docRef = db.collection("publicProfiles").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) return Result.success(Unit)
            docRef.update(
                mapOf(
                    "online" to online,
                    "lastSeen" to FieldValue.serverTimestamp(),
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

    suspend fun updateSettings(
        themeMode: String? = null,
        notificationsEnabled: Boolean? = null,
        lastSeenVisible: Boolean? = null,
        photoVisible: Boolean? = null,
        discoverable: Boolean? = null
    ): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val batch = db.batch()
            val privateUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            val publicUpdates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())

            if (themeMode != null) privateUpdates["themeMode"] = themeMode
            if (notificationsEnabled != null) privateUpdates["notificationsEnabled"] = notificationsEnabled
            if (lastSeenVisible != null) {
                privateUpdates["lastSeenVisible"] = lastSeenVisible
                publicUpdates["lastSeenVisible"] = lastSeenVisible
            }
            if (photoVisible != null) {
                privateUpdates["photoVisible"] = photoVisible
                publicUpdates["photoVisible"] = photoVisible
            }
            if (discoverable != null) {
                publicUpdates["discoverable"] = discoverable
            }

            if (privateUpdates.size > 1) {
                batch.update(db.collection("users").document(uid), privateUpdates)
            }
            if (publicUpdates.size > 1) {
                batch.update(db.collection("publicProfiles").document(uid), publicUpdates)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleBlockUser(targetUid: String, block: Boolean, currentBlocked: List<String>): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val updated = if (block) {
                (currentBlocked + targetUid).distinct().take(200)
            } else {
                currentBlocked.filterNot { it == targetUid }
            }
            db.collection("users").document(uid).update(
                mapOf(
                    "blockedUids" to updated,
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

    suspend fun getPublicProfileOnce(uid: String): PublicProfile? {
        return try {
            val snap = db.collection("publicProfiles").document(uid).get().await()
            if (snap.exists()) {
                snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "publicProfiles/$uid")
            null
        }
    }

    suspend fun deleteAccountData(usernameLower: String): Result<Unit> {
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val batch = db.batch()
            if (usernameLower.isNotBlank()) {
                batch.delete(db.collection("usernames").document(usernameLower))
            }
            batch.delete(db.collection("publicProfiles").document(uid))
            batch.delete(db.collection("users").document(uid))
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

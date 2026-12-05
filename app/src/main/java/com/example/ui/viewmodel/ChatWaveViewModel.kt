package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.model.AppNotification
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.FriendRecord
import com.example.data.model.FriendRequest
import com.example.data.model.GroupInfo
import com.example.data.model.PrivateUser
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.AdminModerationRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.FriendsRepository
import com.example.data.repository.GroupRepository
import com.example.data.repository.NotificationRepository
import com.example.data.repository.UserRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class ChatWaveViewModel(
    val currentUserId: String,
    private val userRepo: UserRepository,
    private val friendsRepo: FriendsRepository,
    private val chatRepo: ChatRepository,
    private val groupRepo: GroupRepository,
    private val notificationRepo: NotificationRepository,
    private val moderationRepo: AdminModerationRepository
) : ViewModel() {

    val publicProfileState: StateFlow<UiState<PublicProfile?>> = userRepo.observePublicProfile(currentUserId)
        .map<PublicProfile?, UiState<PublicProfile?>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load profile")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val privateUserState: StateFlow<UiState<PrivateUser?>> = userRepo.observePrivateUser(currentUserId)
        .map<PrivateUser?, UiState<PrivateUser?>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load account settings")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val discoverableProfilesState: StateFlow<UiState<List<PublicProfile>>> = userRepo.observeDiscoverableProfiles()
        .map<List<PublicProfile>, UiState<List<PublicProfile>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load directory")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendRequestsState: StateFlow<UiState<List<FriendRequest>>> = friendsRepo.observeFriendRequests(currentUserId)
        .map<List<FriendRequest>, UiState<List<FriendRequest>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load friend requests")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendsState: StateFlow<UiState<List<FriendRecord>>> = friendsRepo.observeFriends(currentUserId)
        .map<List<FriendRecord>, UiState<List<FriendRecord>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load friends")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val chatsState: StateFlow<UiState<List<ChatThread>>> = chatRepo.observeChats(currentUserId)
        .map<List<ChatThread>, UiState<List<ChatThread>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load chats")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val groupsState: StateFlow<UiState<List<GroupInfo>>> = groupRepo.observeGroups(currentUserId)
        .map<List<GroupInfo>, UiState<List<GroupInfo>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load groups")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val notificationsState: StateFlow<UiState<List<AppNotification>>> = notificationRepo.observeNotifications(currentUserId)
        .map<List<AppNotification>, UiState<List<AppNotification>>> { UiState.Success(it) }
        .catch { err ->
            rethrowIfPureCancellation(err)
            emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load notifications")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _messagePageSize = MutableStateFlow(40)
    val messagePageSize: StateFlow<Int> = _messagePageSize.asStateFlow()

    val activeChatState: StateFlow<ChatThread?> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) flowOf(null)
            else chatRepo.observeChat(chatId).catch { emit(null) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> = _activeChatId
        .flatMapLatest { chatId ->
            if (chatId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                chatRepo.observeMessages(chatId, currentUserId)
                    .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                    .catch { err ->
                        rethrowIfPureCancellation(err)
                        emit(UiState.Error(unwrapFirestoreMessage(err, "Failed to load messages")))
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    init {
        setPresence(true)
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun selectChat(chatId: String?) {
        _activeChatId.value = chatId
        _messagePageSize.value = 40
    }

    fun loadMoreMessages() {
        _messagePageSize.value = (_messagePageSize.value + 30).coerceAtMost(300)
    }

    fun setPresence(online: Boolean) {
        viewModelScope.launch {
            userRepo.updatePresence(online)
        }
    }

    fun createProfile(
        username: String,
        displayName: String,
        bio: String,
        phoneNumber: String,
        avatarBase64: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userRepo.createInitialProfile(username, displayName, bio, phoneNumber, avatarBase64)
            _isBusy.value = false
            res.onFailure { _feedback.value = it.message ?: "Could not create profile" }
                .onSuccess { _feedback.value = "Welcome to ChatWave Messenger!" }
        }
    }

    fun updateProfile(
        currentUsernameLower: String,
        newUsername: String,
        displayName: String,
        bio: String,
        phoneNumber: String,
        avatarBase64: String?
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userRepo.updateProfile(currentUsernameLower, newUsername, displayName, bio, phoneNumber, avatarBase64)
            _isBusy.value = false
            res.onFailure { _feedback.value = it.message ?: "Failed to update profile" }
                .onSuccess { _feedback.value = "Profile updated" }
        }
    }

    fun updateSettings(
        themeMode: String? = null,
        notificationsEnabled: Boolean? = null,
        lastSeenVisible: Boolean? = null,
        photoVisible: Boolean? = null,
        discoverable: Boolean? = null
    ) {
        viewModelScope.launch {
            val res = userRepo.updateSettings(themeMode, notificationsEnabled, lastSeenVisible, photoVisible, discoverable)
            res.onFailure { _feedback.value = it.message ?: "Failed to update settings" }
        }
    }

    fun toggleBlockUser(targetUid: String, block: Boolean, currentBlocked: List<String>) {
        viewModelScope.launch {
            val res = userRepo.toggleBlockUser(targetUid, block, currentBlocked)
            res.onSuccess { _feedback.value = if (block) "User blocked" else "User unblocked" }
                .onFailure { _feedback.value = it.message ?: "Failed to update block list" }
        }
    }

    fun sendFriendRequest(me: PublicProfile, target: PublicProfile) {
        viewModelScope.launch {
            val res = friendsRepo.sendFriendRequest(me, target)
            res.onSuccess { _feedback.value = "Friend request sent to @${target.username}" }
                .onFailure { _feedback.value = it.message ?: "Could not send request" }
        }
    }

    fun acceptFriendRequest(request: FriendRequest) {
        viewModelScope.launch {
            val res = friendsRepo.acceptFriendRequest(request)
            res.onSuccess { _feedback.value = "Connected with ${request.fromDisplayName}" }
                .onFailure { _feedback.value = it.message ?: "Could not accept request" }
        }
    }

    fun respondFriendRequest(requestId: String, status: String) {
        viewModelScope.launch {
            val res = friendsRepo.respondFriendRequest(requestId, status)
            res.onFailure { _feedback.value = it.message ?: "Action failed" }
        }
    }

    fun removeFriend(friendshipId: String) {
        viewModelScope.launch {
            val res = friendsRepo.removeFriend(friendshipId)
            res.onSuccess { _feedback.value = "Friend removed" }
                .onFailure { _feedback.value = it.message ?: "Failed to remove friend" }
        }
    }

    fun openDirectChat(me: PublicProfile, other: PublicProfile, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = chatRepo.getOrCreateDirectChat(me, other)
            _isBusy.value = false
            res.onSuccess { chatId ->
                selectChat(chatId)
                onOpened(chatId)
            }.onFailure {
                _feedback.value = it.message ?: "Could not open chat"
            }
        }
    }

    fun sendMessage(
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
    ) {
        viewModelScope.launch {
            val res = chatRepo.sendMessage(
                chat, senderName, messageType, text, mediaBase64, mediaMimeType,
                fileName, fileSizeBytes, voiceDurationMs, waveform, replyTo, forwarded
            )
            res.onFailure { _feedback.value = it.message ?: "Failed to send message" }
        }
    }

    fun editMessage(chatId: String, messageId: String, newText: String) {
        viewModelScope.launch {
            val res = chatRepo.editMessage(chatId, messageId, newText)
            res.onSuccess { _feedback.value = "Message updated" }
                .onFailure { _feedback.value = it.message ?: "Failed to edit message" }
        }
    }

    fun deleteMessage(chatId: String, messageId: String) {
        viewModelScope.launch {
            val res = chatRepo.deleteMessageForEveryone(chatId, messageId)
            res.onSuccess { _feedback.value = "Message deleted" }
                .onFailure { _feedback.value = it.message ?: "Failed to delete message" }
        }
    }

    fun toggleReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            chatRepo.toggleReaction(chatId, message, emoji)
        }
    }

    fun markChatRead(chat: ChatThread, messages: List<ChatMessage>) {
        viewModelScope.launch {
            chatRepo.markChatRead(chat, messages)
        }
    }

    fun setTyping(chat: ChatThread, isTyping: Boolean) {
        viewModelScope.launch {
            chatRepo.setTyping(chat, isTyping)
        }
    }

    fun createGroup(
        name: String,
        description: String,
        creator: PublicProfile,
        members: List<PublicProfile>,
        avatarBase64: String? = null,
        onCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = groupRepo.createGroup(name, description, creator, members, avatarBase64)
            _isBusy.value = false
            res.onSuccess { groupId ->
                _feedback.value = "Group \"$name\" created"
                onCreated(groupId)
            }.onFailure {
                _feedback.value = it.message ?: "Failed to create group"
            }
        }
    }

    fun addGroupMember(group: GroupInfo, chat: ChatThread?, member: PublicProfile) {
        viewModelScope.launch {
            val res = groupRepo.addMember(group, chat, member)
            res.onSuccess { _feedback.value = "Added ${member.displayName}" }
                .onFailure { _feedback.value = it.message ?: "Failed to add member" }
        }
    }

    fun removeGroupMember(group: GroupInfo, chat: ChatThread?, targetUid: String) {
        viewModelScope.launch {
            val res = groupRepo.removeMember(group, chat, targetUid)
            res.onSuccess { _feedback.value = "Member removed" }
                .onFailure { _feedback.value = it.message ?: "Failed to remove member" }
        }
    }

    fun toggleGroupAdmin(group: GroupInfo, targetUid: String, makeAdmin: Boolean) {
        viewModelScope.launch {
            val res = groupRepo.toggleGroupAdmin(group, targetUid, makeAdmin)
            res.onSuccess { _feedback.value = if (makeAdmin) "Promoted to admin" else "Admin role removed" }
                .onFailure { _feedback.value = it.message ?: "Failed to update role" }
        }
    }

    fun updateGroupPermissions(groupId: String, onlyAdminsCanSend: Boolean, onlyAdminsCanAddMembers: Boolean) {
        viewModelScope.launch {
            val res = groupRepo.updateGroupPermissions(groupId, onlyAdminsCanSend, onlyAdminsCanAddMembers)
            res.onSuccess { _feedback.value = "Group permissions updated" }
                .onFailure { _feedback.value = it.message ?: "Failed to update permissions" }
        }
    }

    fun toggleMuteGroup(group: GroupInfo) {
        viewModelScope.launch {
            groupRepo.toggleMuteGroup(group)
        }
    }

    fun leaveGroup(group: GroupInfo, chat: ChatThread?, onLeft: () -> Unit) {
        viewModelScope.launch {
            val res = groupRepo.leaveGroup(group, chat)
            res.onSuccess {
                _feedback.value = "Left ${group.name}"
                onLeft()
            }.onFailure {
                _feedback.value = it.message ?: "Failed to leave group"
            }
        }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch {
            notificationRepo.markAsRead(id)
        }
    }

    fun submitReport(
        targetUid: String,
        targetUsername: String,
        reason: String,
        chatId: String? = null,
        messageId: String? = null,
        preview: String? = null
    ) {
        viewModelScope.launch {
            val res = moderationRepo.submitReport(targetUid, targetUsername, reason, chatId, messageId, preview)
            res.onSuccess { _feedback.value = "Report submitted for moderator review" }
                .onFailure { _feedback.value = it.message ?: "Failed to submit report" }
        }
    }

    fun deleteAccount(usernameLower: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = userRepo.deleteAccountData(usernameLower)
            _isBusy.value = false
            res.onSuccess { onDeleted() }
                .onFailure { _feedback.value = it.message ?: "Failed to delete account data" }
        }
    }

    private fun rethrowIfPureCancellation(error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
    }
}

package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.attemptAutoSignIn
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.signOut
import com.example.data.model.AdminSessionInfo
import com.example.data.model.ChatMessage
import com.example.data.model.UiState
import com.example.data.repository.AdminModerationRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.FriendsRepository
import com.example.data.repository.GroupRepository
import com.example.data.repository.NotificationRepository
import com.example.data.repository.UserRepository
import com.example.notifications.ChatNotificationHelper
import com.example.ui.components.EmptyStatePanel
import com.example.ui.screens.AccountRestrictedScreen
import com.example.ui.screens.AdminDashboardScreen
import com.example.ui.screens.AuthWelcomeScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.ChatWaveSplashScreen
import com.example.ui.screens.ChatsListScreen
import com.example.ui.screens.FriendsAndGroupsScreen
import com.example.ui.screens.ProfileOnboardingScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ChatWaveTheme
import com.example.ui.viewmodel.AdminViewModel
import com.example.ui.viewmodel.ChatWaveViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val _deepLinkChatId = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ChatNotificationHelper.ensureChannel(this)
        _deepLinkChatId.value = intent?.getStringExtra(ChatNotificationHelper.EXTRA_CHAT_ID)

        setContent {
            val deepLinkChatId by _deepLinkChatId.asStateFlow().collectAsStateWithLifecycle()
            ChatWaveRootApp(
                deepLinkChatId = deepLinkChatId,
                onDeepLinkConsumed = { _deepLinkChatId.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val chatId = intent.getStringExtra(ChatNotificationHelper.EXTRA_CHAT_ID)
        if (!chatId.isNullOrBlank()) {
            _deepLinkChatId.value = chatId
        }
    }
}

@Composable
private fun ChatWaveRootApp(
    deepLinkChatId: String?,
    onDeepLinkConsumed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true },
                scope = scope
            )
        } else {
            autoSignInChecked = true
        }
    }

    if (!autoSignInChecked) {
        ChatWaveTheme(themeMode = "system") {
            ChatWaveSplashScreen()
        }
        return
    }

    val signedInUser = currentUser
    if (signedInUser == null) {
        ChatWaveTheme(themeMode = "system") {
            AuthWelcomeScreen(onAuthSuccess = {})
        }
        return
    }

    key(signedInUser.uid) {
        val uid = signedInUser.uid
        val chatViewModel: ChatWaveViewModel = viewModel(
            key = "chat_$uid",
            factory = viewModelFactory {
                initializer {
                    ChatWaveViewModel(
                        currentUserId = uid,
                        userRepo = UserRepository(context),
                        friendsRepo = FriendsRepository(context),
                        chatRepo = ChatRepository(context),
                        groupRepo = GroupRepository(context),
                        notificationRepo = NotificationRepository(context),
                        moderationRepo = AdminModerationRepository(context)
                    )
                }
            }
        )
        val adminViewModel: AdminViewModel = viewModel(
            key = "admin_$uid",
            factory = viewModelFactory {
                initializer {
                    AdminViewModel(
                        currentUserId = uid,
                        adminRepo = AdminModerationRepository(context)
                    )
                }
            }
        )

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner, uid) {
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> chatViewModel.setPresence(true)
                    Lifecycle.Event.ON_STOP -> chatViewModel.setPresence(false)
                    else -> Unit
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose {
                lifecycleOwner.lifecycle.removeObserver(observer)
            }
        }

        val publicProfileState by chatViewModel.publicProfileState.collectAsStateWithLifecycle()
        val privateUserState by chatViewModel.privateUserState.collectAsStateWithLifecycle()
        val discoverableState by chatViewModel.discoverableProfilesState.collectAsStateWithLifecycle()
        val friendsState by chatViewModel.friendsState.collectAsStateWithLifecycle()
        val friendRequestsState by chatViewModel.friendRequestsState.collectAsStateWithLifecycle()
        val chatsState by chatViewModel.chatsState.collectAsStateWithLifecycle()
        val groupsState by chatViewModel.groupsState.collectAsStateWithLifecycle()
        val notificationsState by chatViewModel.notificationsState.collectAsStateWithLifecycle()
        val activeChatId by chatViewModel.activeChatId.collectAsStateWithLifecycle()
        val activeChat by chatViewModel.activeChatState.collectAsStateWithLifecycle()
        val activeMessagesState by chatViewModel.activeMessagesState.collectAsStateWithLifecycle()
        val messagePageSize by chatViewModel.messagePageSize.collectAsStateWithLifecycle()
        val feedback by chatViewModel.feedback.collectAsStateWithLifecycle()
        val isBusy by chatViewModel.isBusy.collectAsStateWithLifecycle()

        val adminSessionState by adminViewModel.sessionState.collectAsStateWithLifecycle()
        val adminUsersState by adminViewModel.allUsersState.collectAsStateWithLifecycle()
        val adminReportsState by adminViewModel.allReportsState.collectAsStateWithLifecycle()
        val adminModeratorsState by adminViewModel.moderatorsState.collectAsStateWithLifecycle()
        val adminLogsState by adminViewModel.adminLogsState.collectAsStateWithLifecycle()
        val adminGlobalMessages by adminViewModel.globalMessageCount.collectAsStateWithLifecycle()
        val adminGlobalGroups by adminViewModel.globalGroupsCount.collectAsStateWithLifecycle()
        val adminFeedback by adminViewModel.feedback.collectAsStateWithLifecycle()

        val privateUser = (privateUserState as? UiState.Success)?.data
        val themeMode = privateUser?.themeMode ?: "system"
        val snackbarHostState = remember { SnackbarHostState() }

        LaunchedEffect(feedback) {
            feedback?.let {
                snackbarHostState.showSnackbar(it)
                chatViewModel.clearFeedback()
            }
        }

        LaunchedEffect(adminFeedback) {
            adminFeedback?.let {
                snackbarHostState.showSnackbar(it)
                adminViewModel.clearFeedback()
            }
        }

        val performSignOut: () -> Unit = {
            signOut(
                credentialManager = credentialManager,
                scope = scope,
                beforeSignOut = { chatViewModel.setPresence(false) }
            )
        }

        ChatWaveTheme(themeMode = themeMode) {
            when (val profState = publicProfileState) {
                is UiState.Loading -> {
                    ChatWaveSplashScreen()
                }
                is UiState.Error -> {
                    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
                        EmptyStatePanel(
                            icon = Icons.Rounded.ChatBubble,
                            title = "Could not load ChatWave profile",
                            subtitle = profState.message,
                            modifier = Modifier.padding(padding)
                        ) {
                            Button(onClick = performSignOut) {
                                Text("Sign Out")
                            }
                        }
                    }
                }
                is UiState.Success -> {
                    val myProfile = profState.data
                    if (myProfile == null) {
                        ProfileOnboardingScreen(
                            initialDisplayName = signedInUser.displayName ?: "ChatWave User",
                            isBusy = isBusy,
                            errorText = feedback,
                            onCreateProfile = { username, displayName, bio, phone, avatar ->
                                chatViewModel.createProfile(username, displayName, bio, phone, avatar)
                            },
                            onSignOut = performSignOut
                        )
                    } else if (myProfile.accountStatus != "active") {
                        AccountRestrictedScreen(
                            status = myProfile.accountStatus,
                            onSignOut = performSignOut
                        )
                    } else {
                        var selectedTab by remember { mutableIntStateOf(0) }
                        var showAdminConsole by remember { mutableStateOf(false) }

                        LaunchedEffect(deepLinkChatId) {
                            if (!deepLinkChatId.isNullOrBlank()) {
                                showAdminConsole = false
                                selectedTab = 0
                                chatViewModel.selectChat(deepLinkChatId)
                                onDeepLinkConsumed()
                            }
                        }

                        val notificationsList = (notificationsState as? UiState.Success)?.data ?: emptyList()
                        val shownNotificationIds = remember { mutableSetOf<String>() }
                        LaunchedEffect(notificationsList, privateUser?.notificationsEnabled, activeChatId) {
                            val enabled = privateUser?.notificationsEnabled ?: true
                            if (!enabled) return@LaunchedEffect
                            notificationsList
                                .filter { !it.read && !shownNotificationIds.contains(it.id) }
                                .forEach { notif ->
                                    shownNotificationIds.add(notif.id)
                                    val insideSameChat = !notif.targetChatId.isNullOrBlank() && notif.targetChatId == activeChatId
                                    if (!insideSameChat) {
                                        ChatNotificationHelper.showNotification(
                                            context = context,
                                            id = notif.id.hashCode(),
                                            title = notif.title,
                                            body = notif.body,
                                            targetChatId = notif.targetChatId
                                        )
                                    }
                                }
                        }

                        val discoverableUsers = (discoverableState as? UiState.Success)?.data ?: emptyList()
                        val profilesById = remember(discoverableUsers, myProfile) {
                            buildMap {
                                discoverableUsers.forEach { put(it.uid, it) }
                                put(myProfile.uid, myProfile)
                            }
                        }
                        val friends = (friendsState as? UiState.Success)?.data ?: emptyList()
                        val friendRequests = (friendRequestsState as? UiState.Success)?.data ?: emptyList()
                        val allChats = (chatsState as? UiState.Success)?.data ?: emptyList()
                        val groups = (groupsState as? UiState.Success)?.data ?: emptyList()
                        val blockedUids = privateUser?.blockedUids ?: emptyList()
                        val adminSession = (adminSessionState as? UiState.Success)?.data ?: AdminSessionInfo()

                        val unreadChatsCount = remember(allChats, uid) {
                            allChats.count { (it.unreadCounts[uid] ?: 0L) > 0L }
                        }
                        val incomingRequestsCount = remember(friendRequests, uid) {
                            friendRequests.count { it.toUid == uid && it.status == "pending" }
                        }

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) }
                        ) { rootPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(rootPadding)
                            ) {
                                when {
                                    showAdminConsole -> {
                                        AdminDashboardScreen(
                                            sessionState = adminSessionState,
                                            usersState = adminUsersState,
                                            reportsState = adminReportsState,
                                            moderatorsState = adminModeratorsState,
                                            logsState = adminLogsState,
                                            totalMessagesCount = adminGlobalMessages,
                                            totalGroupsCount = adminGlobalGroups,
                                            onSetUserStatus = { targetUid, status, reason ->
                                                adminViewModel.setUserAccountStatus(targetUid, status, reason)
                                            },
                                            onResolveReport = { reportId, status, note ->
                                                adminViewModel.resolveReport(reportId, status, note)
                                            },
                                            onAddModerator = { modUid, email, name, role ->
                                                adminViewModel.addModerator(modUid, email, name, role)
                                            },
                                            onRemoveModerator = { modUid ->
                                                adminViewModel.removeModerator(modUid)
                                            },
                                            onBack = { showAdminConsole = false }
                                        )
                                    }
                                    activeChatId != null -> {
                                        val activeGroup = activeChat?.groupId?.let { gid ->
                                            groups.firstOrNull { it.id == gid }
                                        }
                                        ChatRoomScreen(
                                            currentUserId = uid,
                                            myProfile = myProfile,
                                            chat = activeChat,
                                            allChats = allChats,
                                            groupInfo = activeGroup,
                                            messagesState = activeMessagesState,
                                            pageSize = messagePageSize,
                                            profilesById = profilesById,
                                            onBack = { chatViewModel.selectChat(null) },
                                            onLoadMore = { chatViewModel.loadMoreMessages() },
                                            onSendMessage = { msgType, text, mediaB64, mime, fileName, fileSize, duration, waveform, replyTo, forwarded ->
                                                activeChat?.let { chat ->
                                                    chatViewModel.sendMessage(
                                                        chat = chat,
                                                        senderName = myProfile.displayName,
                                                        messageType = msgType,
                                                        text = text,
                                                        mediaBase64 = mediaB64,
                                                        mediaMimeType = mime,
                                                        fileName = fileName,
                                                        fileSizeBytes = fileSize,
                                                        voiceDurationMs = duration,
                                                        waveform = waveform,
                                                        replyTo = replyTo,
                                                        forwarded = forwarded
                                                    )
                                                }
                                            },
                                            onForwardMessage = { targetChat, msg: ChatMessage ->
                                                chatViewModel.sendMessage(
                                                    chat = targetChat,
                                                    senderName = myProfile.displayName,
                                                    messageType = msg.messageType,
                                                    text = msg.text,
                                                    mediaBase64 = msg.mediaBase64,
                                                    mediaMimeType = msg.mediaMimeType,
                                                    fileName = msg.fileName,
                                                    fileSizeBytes = msg.fileSizeBytes,
                                                    voiceDurationMs = msg.voiceDurationMs,
                                                    waveform = msg.waveform,
                                                    replyTo = null,
                                                    forwarded = true
                                                )
                                            },
                                            onEditMessage = { messageId, newText ->
                                                activeChatId?.let { cid ->
                                                    chatViewModel.editMessage(cid, messageId, newText)
                                                }
                                            },
                                            onDeleteMessage = { messageId ->
                                                activeChatId?.let { cid ->
                                                    chatViewModel.deleteMessage(cid, messageId)
                                                }
                                            },
                                            onToggleReaction = { message, emoji ->
                                                activeChatId?.let { cid ->
                                                    chatViewModel.toggleReaction(cid, message, emoji)
                                                }
                                            },
                                            onMarkRead = { chat, messages ->
                                                chatViewModel.markChatRead(chat, messages)
                                            },
                                            onTypingChanged = { chat, isTyping ->
                                                chatViewModel.setTyping(chat, isTyping)
                                            },
                                            onSubmitReport = { targetUid, targetUsername, reason, messageId, preview ->
                                                chatViewModel.submitReport(
                                                    targetUid = targetUid,
                                                    targetUsername = targetUsername,
                                                    reason = reason,
                                                    chatId = activeChatId,
                                                    messageId = messageId,
                                                    preview = preview
                                                )
                                            },
                                            onAddGroupMember = { grp, member ->
                                                chatViewModel.addGroupMember(grp, activeChat, member)
                                            },
                                            onRemoveGroupMember = { grp, targetUid ->
                                                chatViewModel.removeGroupMember(grp, activeChat, targetUid)
                                            },
                                            onToggleGroupAdmin = { grp, targetUid, makeAdmin ->
                                                chatViewModel.toggleGroupAdmin(grp, targetUid, makeAdmin)
                                            },
                                            onUpdateGroupPermissions = { gid, adminsSend, adminsAdd ->
                                                chatViewModel.updateGroupPermissions(gid, adminsSend, adminsAdd)
                                            },
                                            onToggleMuteGroup = { grp ->
                                                chatViewModel.toggleMuteGroup(grp)
                                            },
                                            onLeaveGroup = { grp ->
                                                chatViewModel.leaveGroup(grp, activeChat) {
                                                    chatViewModel.selectChat(null)
                                                }
                                            }
                                        )
                                    }
                                    else -> {
                                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                            val useRail = maxWidth >= 600.dp
                                            val tabContent: @Composable (Modifier) -> Unit = { contentMod ->
                                                Box(modifier = contentMod) {
                                                    when (selectedTab) {
                                                        0 -> ChatsListScreen(
                                                            currentUserId = uid,
                                                            myProfile = myProfile,
                                                            chatsState = chatsState,
                                                            profilesById = profilesById,
                                                            notifications = notificationsList,
                                                            blockedUids = blockedUids,
                                                            onOpenChat = { chatId -> chatViewModel.selectChat(chatId) },
                                                            onStartNewChat = { peer ->
                                                                chatViewModel.openDirectChat(myProfile, peer) {}
                                                            },
                                                            onOpenNotification = { notif ->
                                                                chatViewModel.markNotificationRead(notif.id)
                                                                if (!notif.targetChatId.isNullOrBlank()) {
                                                                    chatViewModel.selectChat(notif.targetChatId)
                                                                } else if (notif.type == "friend_request") {
                                                                    selectedTab = 1
                                                                }
                                                            },
                                                            onNavigateToPeople = { selectedTab = 1 }
                                                        )
                                                        1 -> FriendsAndGroupsScreen(
                                                            currentUserId = uid,
                                                            myProfile = myProfile,
                                                            friends = friends,
                                                            friendRequests = friendRequests,
                                                            discoverableUsers = discoverableUsers,
                                                            groups = groups,
                                                            blockedUids = blockedUids,
                                                            profilesById = profilesById,
                                                            onSendFriendRequest = { target ->
                                                                chatViewModel.sendFriendRequest(myProfile, target)
                                                            },
                                                            onAcceptRequest = { req ->
                                                                chatViewModel.acceptFriendRequest(req)
                                                            },
                                                            onRespondRequest = { reqId, status ->
                                                                chatViewModel.respondFriendRequest(reqId, status)
                                                            },
                                                            onRemoveFriend = { friendshipId ->
                                                                chatViewModel.removeFriend(friendshipId)
                                                            },
                                                            onBlockUser = { targetUid ->
                                                                chatViewModel.toggleBlockUser(targetUid, true, blockedUids)
                                                            },
                                                            onMessageUser = { peer ->
                                                                chatViewModel.openDirectChat(myProfile, peer) {}
                                                            },
                                                            onCreateGroup = { name, desc, members, avatar ->
                                                                chatViewModel.createGroup(name, desc, myProfile, members, avatar) { gid ->
                                                                    chatViewModel.selectChat(gid)
                                                                }
                                                            },
                                                            onOpenGroupChat = { cid -> chatViewModel.selectChat(cid) },
                                                            onSubmitReport = { targetUid, targetUsername, reason ->
                                                                chatViewModel.submitReport(targetUid, targetUsername, reason)
                                                            }
                                                        )
                                                        else -> SettingsScreen(
                                                            myProfile = myProfile,
                                                            privateUser = privateUser,
                                                            adminSession = adminSession,
                                                            profilesById = profilesById,
                                                            onUpdateProfile = { newUser, display, bio, phone, avatar ->
                                                                chatViewModel.updateProfile(
                                                                    currentUsernameLower = myProfile.usernameLower,
                                                                    newUsername = newUser,
                                                                    displayName = display,
                                                                    bio = bio,
                                                                    phoneNumber = phone,
                                                                    avatarBase64 = avatar
                                                                )
                                                            },
                                                            onUpdateSettings = { theme, notifs, lastSeen, photo, discover ->
                                                                chatViewModel.updateSettings(theme, notifs, lastSeen, photo, discover)
                                                            },
                                                            onUnblockUser = { targetUid ->
                                                                chatViewModel.toggleBlockUser(targetUid, false, blockedUids)
                                                            },
                                                            onOpenAdminConsole = {
                                                                adminViewModel.refreshAdminSession()
                                                                showAdminConsole = true
                                                            },
                                                            onSignOut = performSignOut,
                                                            onDeleteAccount = {
                                                                chatViewModel.deleteAccount(myProfile.usernameLower) {
                                                                    performSignOut()
                                                                }
                                                            }
                                                        )
                                                    }
                                                }
                                            }

                                            if (useRail) {
                                                Row(modifier = Modifier.fillMaxSize()) {
                                                    NavigationRail {
                                                        Spacer(Modifier.weight(1f))
                                                        NavigationRailItem(
                                                            selected = selectedTab == 0,
                                                            onClick = { selectedTab = 0 },
                                                            icon = {
                                                                BadgedBox(badge = {
                                                                    if (unreadChatsCount > 0) Badge { Text(unreadChatsCount.toString()) }
                                                                }) {
                                                                    Icon(Icons.Rounded.ChatBubble, contentDescription = "Chats")
                                                                }
                                                            },
                                                            label = { Text("Chats") },
                                                            modifier = Modifier.testTag("nav_chats")
                                                        )
                                                        NavigationRailItem(
                                                            selected = selectedTab == 1,
                                                            onClick = { selectedTab = 1 },
                                                            icon = {
                                                                BadgedBox(badge = {
                                                                    if (incomingRequestsCount > 0) Badge { Text(incomingRequestsCount.toString()) }
                                                                }) {
                                                                    Icon(Icons.Rounded.Group, contentDescription = "People")
                                                                }
                                                            },
                                                            label = { Text("People") },
                                                            modifier = Modifier.testTag("nav_people")
                                                        )
                                                        NavigationRailItem(
                                                            selected = selectedTab == 2,
                                                            onClick = { selectedTab = 2 },
                                                            icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                                            label = { Text("Settings") },
                                                            modifier = Modifier.testTag("nav_settings")
                                                        )
                                                        Spacer(Modifier.weight(1f))
                                                    }
                                                    tabContent(Modifier.weight(1f).fillMaxSize())
                                                }
                                            } else {
                                                Scaffold(
                                                    bottomBar = {
                                                        NavigationBar {
                                                            NavigationBarItem(
                                                                selected = selectedTab == 0,
                                                                onClick = { selectedTab = 0 },
                                                                icon = {
                                                                    BadgedBox(badge = {
                                                                        if (unreadChatsCount > 0) Badge { Text(unreadChatsCount.toString()) }
                                                                    }) {
                                                                        Icon(Icons.Rounded.ChatBubble, contentDescription = "Chats")
                                                                    }
                                                                },
                                                                label = { Text("Chats") },
                                                                modifier = Modifier.testTag("nav_chats")
                                                            )
                                                            NavigationBarItem(
                                                                selected = selectedTab == 1,
                                                                onClick = { selectedTab = 1 },
                                                                icon = {
                                                                    BadgedBox(badge = {
                                                                        if (incomingRequestsCount > 0) Badge { Text(incomingRequestsCount.toString()) }
                                                                    }) {
                                                                        Icon(Icons.Rounded.Group, contentDescription = "People")
                                                                    }
                                                                },
                                                                label = { Text("People") },
                                                                modifier = Modifier.testTag("nav_people")
                                                            )
                                                            NavigationBarItem(
                                                                selected = selectedTab == 2,
                                                                onClick = { selectedTab = 2 },
                                                                icon = { Icon(Icons.Rounded.Settings, contentDescription = "Settings") },
                                                                label = { Text("Settings") },
                                                                modifier = Modifier.testTag("nav_settings")
                                                            )
                                                        }
                                                    }
                                                ) { navPadding ->
                                                    tabContent(
                                                        Modifier
                                                            .fillMaxSize()
                                                            .padding(navPadding)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

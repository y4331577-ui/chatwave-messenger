package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AppNotification
import com.example.data.model.ChatThread
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.WaveAvatar
import com.example.ui.components.formatRelativeDate
import com.example.ui.theme.OnlineEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatsListScreen(
    currentUserId: String,
    myProfile: PublicProfile?,
    chatsState: UiState<List<ChatThread>>,
    profilesById: Map<String, PublicProfile>,
    notifications: List<AppNotification>,
    blockedUids: List<String>,
    onOpenChat: (String) -> Unit,
    onStartNewChat: (PublicProfile) -> Unit,
    onOpenNotification: (AppNotification) -> Unit,
    onNavigateToPeople: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var showNewChatSheet by remember { mutableStateOf(false) }

    val unreadNotificationsCount = notifications.count { !it.read }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (myProfile != null) {
                            WaveAvatar(
                                displayName = myProfile.displayName,
                                avatarBase64 = myProfile.avatarBase64,
                                colorHex = myProfile.avatarColorHex,
                                size = 38.dp,
                                showOnlineDot = true,
                                isOnline = myProfile.online
                            )
                            Spacer(Modifier.width(12.dp))
                        }
                        Column {
                            Text(
                                "ChatWave",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            if (myProfile != null) {
                                Text(
                                    "@${myProfile.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showNotificationsSheet = true },
                        modifier = Modifier.testTag("notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationsCount > 0) {
                                    Badge { Text(unreadNotificationsCount.coerceAtMost(99).toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showNewChatSheet = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_chat_fab")
            ) {
                Icon(Icons.Rounded.AddComment, contentDescription = "Start new chat")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search chats or messages...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("chat_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("All", "Unread", "Direct", "Groups").forEach { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter) }
                    )
                }
            }

            when (chatsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    EmptyStatePanel(
                        icon = Icons.Rounded.AddComment,
                        title = "Unable to sync chats",
                        subtitle = chatsState.message
                    )
                }
                is UiState.Success -> {
                    val q = searchQuery.trim().lowercase()
                    val filteredChats = chatsState.data.filter { chat ->
                        val peerUid = if (chat.chatType == "direct") {
                            chat.participantUids.firstOrNull { it != currentUserId }
                        } else null
                        if (peerUid != null && blockedUids.contains(peerUid)) return@filter false

                        val title = resolveChatTitle(chat, currentUserId, profilesById)
                        val unread = (chat.unreadCounts[currentUserId] ?: 0L) > 0L

                        val matchesFilter = when (selectedFilter) {
                            "Unread" -> unread
                            "Direct" -> chat.chatType == "direct"
                            "Groups" -> chat.chatType == "group"
                            else -> true
                        }
                        val matchesQuery = q.isEmpty() ||
                            title.lowercase().contains(q) ||
                            chat.lastMessageText.lowercase().contains(q)
                        matchesFilter && matchesQuery
                    }

                    if (filteredChats.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Groups,
                            title = if (q.isNotEmpty()) "No matching chats" else "Start a Wave",
                            subtitle = if (q.isNotEmpty()) {
                                "Try a different name or message keyword."
                            } else {
                                "Find friends by @username or tap the button below to begin messaging in real time."
                            },
                            action = {
                                androidx.compose.material3.Button(onClick = onNavigateToPeople) {
                                    Text("Find Friends")
                                }
                            }
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 96.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filteredChats, key = { it.id }) { chat ->
                                ChatThreadRow(
                                    chat = chat,
                                    currentUserId = currentUserId,
                                    profilesById = profilesById,
                                    onClick = { onOpenChat(chat.id) }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 78.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNotificationsSheet) {
        ModalBottomSheet(onDismissRequest = { showNotificationsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Notifications", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(12.dp))
                if (notifications.isEmpty()) {
                    Text(
                        "You're all caught up!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(notifications, key = { it.id }) { notif ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (notif.read) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        showNotificationsSheet = false
                                        onOpenNotification(notif)
                                    }
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            notif.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (notif.read) FontWeight.Medium else FontWeight.Bold
                                        )
                                        Text(
                                            formatRelativeDate(notif.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        notif.body,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }

    if (showNewChatSheet) {
        ModalBottomSheet(onDismissRequest = { showNewChatSheet = false }) {
            val availablePeers = profilesById.values
                .filter { it.uid != currentUserId && !blockedUids.contains(it.uid) && it.accountStatus == "active" }
                .sortedBy { it.displayName.lowercase() }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Text("Start Conversation", style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Select a ChatWave user to open a private 1-to-1 chat",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                if (availablePeers.isEmpty()) {
                    Text(
                        "No other discoverable users yet. Invite a friend to sign in!",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(availablePeers, key = { it.uid }) { user ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        showNewChatSheet = false
                                        onStartNewChat(user)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 10.dp)
                            ) {
                                WaveAvatar(
                                    displayName = user.displayName,
                                    avatarBase64 = user.avatarBase64,
                                    photoVisible = user.photoVisible,
                                    colorHex = user.avatarColorHex,
                                    size = 44.dp,
                                    showOnlineDot = true,
                                    isOnline = user.online
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "@${user.username}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ChatThreadRow(
    chat: ChatThread,
    currentUserId: String,
    profilesById: Map<String, PublicProfile>,
    onClick: () -> Unit
) {
    val peerUid = if (chat.chatType == "direct") {
        chat.participantUids.firstOrNull { it != currentUserId }
    } else null
    val peerProfile = peerUid?.let { profilesById[it] }
    val title = resolveChatTitle(chat, currentUserId, profilesById)
    val avatarColor = peerProfile?.avatarColorHex
        ?: (chat.participantMeta[peerUid]?.get("avatarColorHex") as? String)
        ?: "#0B57D0"
    val unread = (chat.unreadCounts[currentUserId] ?: 0L).toInt()
    val othersTyping = chat.typingUids.any { it != currentUserId }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("chat_item_${chat.id}")
    ) {
        WaveAvatar(
            displayName = title,
            avatarBase64 = peerProfile?.avatarBase64,
            photoVisible = peerProfile?.photoVisible ?: true,
            colorHex = avatarColor,
            size = 52.dp,
            showOnlineDot = chat.chatType == "direct",
            isOnline = peerProfile?.online == true
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatRelativeDate(chat.lastMessageAt ?: chat.updatedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (unread > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (othersTyping) "typing..." else chat.lastMessageText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (othersTyping) OnlineEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (othersTyping || unread > 0) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (unread > 0) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = unread.coerceAtMost(99).toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

fun resolveChatTitle(
    chat: ChatThread,
    currentUserId: String,
    profilesById: Map<String, PublicProfile>
): String {
    if (chat.chatType == "group") {
        return chat.title.ifBlank { "Group Chat" }
    }
    val peerUid = chat.participantUids.firstOrNull { it != currentUserId }
    val profile = peerUid?.let { profilesById[it] }
    if (profile != null) return profile.displayName
    val metaName = chat.participantMeta[peerUid]?.get("displayName") as? String
    return metaName?.takeIf { it.isNotBlank() } ?: "ChatWave User"
}

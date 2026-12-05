package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FriendRecord
import com.example.data.model.FriendRequest
import com.example.data.model.GroupInfo
import com.example.data.model.PublicProfile
import com.example.media.MediaUtils
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.WaveAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsAndGroupsScreen(
    currentUserId: String,
    myProfile: PublicProfile?,
    friends: List<FriendRecord>,
    friendRequests: List<FriendRequest>,
    discoverableUsers: List<PublicProfile>,
    groups: List<GroupInfo>,
    blockedUids: List<String>,
    profilesById: Map<String, PublicProfile>,
    onSendFriendRequest: (PublicProfile) -> Unit,
    onAcceptRequest: (FriendRequest) -> Unit,
    onRespondRequest: (String, String) -> Unit,
    onRemoveFriend: (String) -> Unit,
    onBlockUser: (String) -> Unit,
    onMessageUser: (PublicProfile) -> Unit,
    onCreateGroup: (name: String, desc: String, members: List<PublicProfile>, avatarBase64: String?) -> Unit,
    onOpenGroupChat: (String) -> Unit,
    onSubmitReport: (targetUid: String, targetUsername: String, reason: String) -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var reportUserTarget by remember { mutableStateOf<PublicProfile?>(null) }
    var reportReason by remember { mutableStateOf("") }

    val friendUids = remember(friends, currentUserId) {
        friends.mapNotNull { rec -> rec.participantUids.firstOrNull { it != currentUserId } }.toSet()
    }
    val incomingPending = remember(friendRequests, currentUserId) {
        friendRequests.filter { it.toUid == currentUserId && it.status == "pending" }
    }
    val outgoingPendingUids = remember(friendRequests, currentUserId) {
        friendRequests.filter { it.fromUid == currentUserId && it.status == "pending" }.map { it.toUid }.toSet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("People & Groups", fontWeight = FontWeight.Bold) }
            )
        },
        floatingActionButton = {
            if (selectedTab == 3) {
                FloatingActionButton(
                    onClick = { showCreateGroupDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_group_fab")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = "Create Group")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val tabs = listOf(
                "Friends (${friends.size})",
                "Requests (${incomingPending.size})",
                "Discover",
                "Groups (${groups.size})"
            )
            SecondaryTabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search by @username or name...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .testTag("people_search_input")
            )

            val q = searchQuery.trim().lowercase().removePrefix("@")

            when (selectedTab) {
                0 -> {
                    val filtered = friends.filter { rec ->
                        val peerUid = rec.participantUids.firstOrNull { it != currentUserId } ?: return@filter false
                        if (blockedUids.contains(peerUid)) return@filter false
                        val peer = profilesById[peerUid]
                        val name = peer?.displayName ?: rec.participantNames[peerUid] ?: ""
                        q.isEmpty() || name.lowercase().contains(q) || (peer?.usernameLower?.contains(q) == true)
                    }
                    if (filtered.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.PersonAdd,
                            title = "No friends added yet",
                            subtitle = "Switch to Discover to search by @username and send a friend request."
                        ) {
                            Button(onClick = { selectedTab = 2 }) { Text("Discover People") }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { rec ->
                                val peerUid = rec.participantUids.first { it != currentUserId }
                                val peer = profilesById[peerUid]
                                val displayName = peer?.displayName ?: rec.participantNames[peerUid] ?: "Friend"
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        WaveAvatar(
                                            displayName = displayName,
                                            avatarBase64 = peer?.avatarBase64,
                                            photoVisible = peer?.photoVisible ?: true,
                                            colorHex = peer?.avatarColorHex ?: "#0B57D0",
                                            size = 48.dp,
                                            showOnlineDot = true,
                                            isOnline = peer?.online == true
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(displayName, style = MaterialTheme.typography.titleMedium)
                                            if (peer != null) {
                                                Text("@${peer.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        if (peer != null) {
                                            IconButton(onClick = { onMessageUser(peer) }) {
                                                Icon(Icons.Rounded.Message, contentDescription = "Message", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { reportUserTarget = peer }) {
                                                Icon(Icons.Rounded.Flag, contentDescription = "Report")
                                            }
                                        }
                                        IconButton(onClick = { onBlockUser(peerUid) }) {
                                            Icon(Icons.Rounded.Block, contentDescription = "Block user")
                                        }
                                        IconButton(onClick = { onRemoveFriend(rec.id) }) {
                                            Icon(Icons.Rounded.PersonRemove, contentDescription = "Remove friend", tint = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    val outgoing = friendRequests.filter { it.fromUid == currentUserId && it.status == "pending" }
                    if (incomingPending.isEmpty() && outgoing.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.PersonAdd,
                            title = "No pending friend requests",
                            subtitle = "Incoming and outgoing requests will appear here in real time."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (incomingPending.isNotEmpty()) {
                                item { Text("Incoming Requests", style = MaterialTheme.typography.titleSmall) }
                                items(incomingPending, key = { it.id }) { req ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(14.dp)
                                        ) {
                                            WaveAvatar(displayName = req.fromDisplayName, colorHex = req.fromAvatarColor, size = 44.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(req.fromDisplayName, style = MaterialTheme.typography.titleSmall)
                                                Text("@${req.fromUsername}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(
                                                onClick = { onAcceptRequest(req) },
                                                modifier = Modifier.testTag("accept_request_${req.id}")
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = "Accept", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { onRespondRequest(req.id, "rejected") }) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Reject", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                    }
                                }
                            }
                            if (outgoing.isNotEmpty()) {
                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Sent Requests", style = MaterialTheme.typography.titleSmall)
                                }
                                items(outgoing, key = { it.id }) { req ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(14.dp)
                                        ) {
                                            WaveAvatar(displayName = req.toDisplayName, size = 44.dp)
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(req.toDisplayName, style = MaterialTheme.typography.titleSmall)
                                                Text("@${req.toUsername} · Pending", style = MaterialTheme.typography.bodySmall)
                                            }
                                            TextButton(onClick = { onRespondRequest(req.id, "cancelled") }) {
                                                Text("Cancel")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val candidates = discoverableUsers.filter { user ->
                        user.uid != currentUserId &&
                            user.accountStatus == "active" &&
                            !blockedUids.contains(user.uid) &&
                            (q.isEmpty() || user.usernameLower.contains(q) || user.displayName.lowercase().contains(q))
                    }
                    if (candidates.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Search,
                            title = "No users found",
                            subtitle = "Try another @username or invite someone to create a ChatWave profile."
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(candidates, key = { it.uid }) { user ->
                                val isFriend = friendUids.contains(user.uid)
                                val isPending = outgoingPendingUids.contains(user.uid)
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        WaveAvatar(
                                            displayName = user.displayName,
                                            avatarBase64 = user.avatarBase64,
                                            photoVisible = user.photoVisible,
                                            colorHex = user.avatarColorHex,
                                            size = 46.dp,
                                            showOnlineDot = true,
                                            isOnline = user.online
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                            if (user.bio.isNotBlank()) {
                                                Text(
                                                    user.bio,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onMessageUser(user) },
                                                modifier = Modifier.testTag("discover_message_${user.uid}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Message,
                                                    contentDescription = "Message ${user.displayName}",
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            when {
                                                isFriend -> Unit
                                                isPending -> {
                                                    Text(
                                                        "Pending",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(end = 6.dp)
                                                    )
                                                }
                                                else -> {
                                                    Button(
                                                        onClick = { onSendFriendRequest(user) },
                                                        modifier = Modifier.testTag("add_friend_${user.uid}")
                                                    ) {
                                                        Text("Add")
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
                else -> {
                    val filteredGroups = groups.filter { grp ->
                        q.isEmpty() || grp.name.lowercase().contains(q)
                    }
                    if (filteredGroups.isEmpty()) {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Groups,
                            title = "No groups yet",
                            subtitle = "Create a group chat with custom permissions, admins, and voice messaging."
                        ) {
                            Button(onClick = { showCreateGroupDialog = true }) {
                                Text("Create Group")
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 88.dp, start = 16.dp, end = 16.dp, top = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredGroups, key = { it.id }) { grp ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenGroupChat(grp.chatId) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        WaveAvatar(
                                            displayName = grp.name,
                                            avatarBase64 = grp.avatarBase64,
                                            size = 48.dp
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(grp.name, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${grp.memberUids.size} members · ${if (grp.adminUids.contains(currentUserId)) "Admin" else "Member"}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(Icons.Rounded.Message, contentDescription = "Open group", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroupDialog && myProfile != null) {
        val context = LocalContext.current
        var groupName by remember { mutableStateOf("") }
        var groupDesc by remember { mutableStateOf("") }
        var groupAvatar by remember { mutableStateOf<String?>(null) }
        var selectedUids by remember { mutableStateOf(setOf<String>()) }

        val groupPhotoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri: Uri? ->
            if (uri != null) {
                groupAvatar = MediaUtils.encodeImageUriToBase64(context, uri, maxDimension = 320, maxBase64Length = 150_000)
            }
        }

        val candidates = discoverableUsers.filter { it.uid != currentUserId && !blockedUids.contains(it.uid) }

        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            title = { Text("Create Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            groupPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    ) {
                        WaveAvatar(
                            displayName = groupName.ifBlank { "Group" },
                            avatarBase64 = groupAvatar,
                            size = 52.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Tap to set group photo", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedTextField(
                        value = groupName,
                        onValueChange = { groupName = it.take(60) },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_group_name_input")
                    )
                    OutlinedTextField(
                        value = groupDesc,
                        onValueChange = { groupDesc = it.take(200) },
                        label = { Text("Description (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Select Members (${selectedUids.size})", style = MaterialTheme.typography.labelLarge)
                    LazyColumn(Modifier.height(160.dp)) {
                        items(candidates, key = { it.uid }) { user ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedUids = if (selectedUids.contains(user.uid)) {
                                            selectedUids - user.uid
                                        } else {
                                            selectedUids + user.uid
                                        }
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Checkbox(
                                    checked = selectedUids.contains(user.uid),
                                    onCheckedChange = { checked ->
                                        selectedUids = if (checked) selectedUids + user.uid else selectedUids - user.uid
                                    }
                                )
                                Text("${user.displayName} (@${user.username})", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = groupName.trim().isNotEmpty(),
                    onClick = {
                        val members = candidates.filter { selectedUids.contains(it.uid) }
                        onCreateGroup(groupName, groupDesc, members, groupAvatar)
                        showCreateGroupDialog = false
                    },
                    modifier = Modifier.testTag("confirm_create_group_button")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) { Text("Cancel") }
            }
        )
    }

    reportUserTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reportUserTarget = null },
            title = { Text("Report @${target.username}") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(300) },
                    label = { Text("Reason for report") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = reportReason.trim().length >= 3,
                    onClick = {
                        onSubmitReport(target.uid, target.username, reportReason)
                        reportReason = ""
                        reportUserTarget = null
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportUserTarget = null }) { Text("Cancel") }
            }
        )
    }
}

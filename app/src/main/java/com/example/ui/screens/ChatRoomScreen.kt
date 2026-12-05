package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.GroupInfo
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.media.MediaUtils
import com.example.media.RecordedVoiceNote
import com.example.media.VoicePlayerController
import com.example.media.VoiceRecorderController
import com.example.ui.components.LiveRecordingWaveform
import com.example.ui.components.VoiceWaveformPlayerRow
import com.example.ui.components.WaveAvatar
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatMessageTime
import com.example.ui.components.formatRelativeDate
import com.example.ui.theme.BubbleIncomingDark
import com.example.ui.theme.BubbleIncomingLight
import com.example.ui.theme.BubbleOutgoingLight
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.WaveCyan
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    currentUserId: String,
    myProfile: PublicProfile?,
    chat: ChatThread?,
    allChats: List<ChatThread>,
    groupInfo: GroupInfo?,
    messagesState: UiState<List<ChatMessage>>,
    pageSize: Int,
    profilesById: Map<String, PublicProfile>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onSendMessage: (
        messageType: String,
        text: String,
        mediaBase64: String?,
        mediaMimeType: String?,
        fileName: String?,
        fileSizeBytes: Long?,
        voiceDurationMs: Long?,
        waveform: List<Long>?,
        replyTo: ChatMessage?,
        forwarded: Boolean
    ) -> Unit,
    onForwardMessage: (targetChat: ChatThread, message: ChatMessage) -> Unit,
    onEditMessage: (messageId: String, newText: String) -> Unit,
    onDeleteMessage: (messageId: String) -> Unit,
    onToggleReaction: (message: ChatMessage, emoji: String) -> Unit,
    onMarkRead: (ChatThread, List<ChatMessage>) -> Unit,
    onTypingChanged: (ChatThread, Boolean) -> Unit,
    onSubmitReport: (targetUid: String, targetUsername: String, reason: String, messageId: String?, preview: String?) -> Unit,
    onAddGroupMember: (GroupInfo, PublicProfile) -> Unit,
    onRemoveGroupMember: (GroupInfo, String) -> Unit,
    onToggleGroupAdmin: (GroupInfo, String, Boolean) -> Unit,
    onUpdateGroupPermissions: (String, Boolean, Boolean) -> Unit,
    onToggleMuteGroup: (GroupInfo) -> Unit,
    onLeaveGroup: (GroupInfo) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val recorder = remember { VoiceRecorderController(context) }
    val player = remember { VoicePlayerController(context) }

    DisposableEffect(Unit) {
        onDispose {
            recorder.cancelRecording()
            player.stop()
        }
    }

    var inputText by remember { mutableStateOf("") }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchInChat by remember { mutableStateOf("") }
    var showEmojiBar by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showGroupInfoSheet by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var editingTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMessageTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var fullscreenImageBase64 by remember { mutableStateOf<String?>(null) }
    var reportTarget by remember { mutableStateOf<Triple<String, String?, String?>?>(null) } // targetUid, msgId, preview
    var reportReason by remember { mutableStateOf("") }

    // Voice recording & preview state
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var liveWaveform by remember { mutableStateOf<List<Long>>(emptyList()) }
    var pendingVoicePreview by remember { mutableStateOf<RecordedVoiceNote?>(null) }

    // Audio playback state
    var playingKey by remember { mutableStateOf<String?>(null) }
    var playingProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(playingKey) {
        while (playingKey != null) {
            val (playing, prog) = player.currentProgress(playingKey!!)
            playingProgress = prog
            if (!playing) {
                if (prog >= 0.98f) {
                    playingKey = null
                    playingProgress = 0f
                }
            }
            delay(150)
        }
    }

    LaunchedEffect(isRecording) {
        val startedAt = System.currentTimeMillis()
        while (isRecording) {
            recorder.pollAmplitude()
            liveWaveform = recorder.currentWaveformSnapshot()
            recordingElapsedMs = System.currentTimeMillis() - startedAt
            delay(120)
        }
    }

    LaunchedEffect(chat?.id, inputText) {
        if (chat != null) {
            onTypingChanged(chat, inputText.isNotBlank())
        }
    }

    val messagesList = (messagesState as? UiState.Success)?.data ?: emptyList()
    LaunchedEffect(chat?.id, messagesList.size) {
        if (chat != null && messagesList.isNotEmpty()) {
            onMarkRead(chat, messagesList)
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messagesList.size) {
        if (messagesList.isNotEmpty() && searchInChat.isBlank()) {
            listState.animateScrollToItem(messagesList.lastIndex.coerceAtLeast(0))
        }
    }

    // Launchers
    val photoVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val meta = MediaUtils.extractFileMetadata(context, uri)
            if (meta.mimeType.startsWith("video/")) {
                onSendMessage(
                    "video",
                    "Shared a video clip (${meta.fileName})",
                    null,
                    meta.mimeType,
                    meta.fileName,
                    meta.sizeBytes,
                    null,
                    null,
                    replyTarget,
                    false
                )
                replyTarget = null
            } else {
                val encoded = MediaUtils.encodeImageUriToBase64(context, uri, maxDimension = 640, maxBase64Length = 250_000)
                if (encoded != null) {
                    onSendMessage(
                        "image",
                        "",
                        encoded,
                        "image/jpeg",
                        meta.fileName,
                        meta.sizeBytes,
                        null,
                        null,
                        replyTarget,
                        false
                    )
                    replyTarget = null
                } else {
                    Toast.makeText(context, "Image could not be encoded", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    val cameraCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            val encoded = MediaUtils.encodeImageUriToBase64(context, uri, maxDimension = 640, maxBase64Length = 250_000)
            if (encoded != null) {
                onSendMessage(
                    "image",
                    "",
                    encoded,
                    "image/jpeg",
                    "camera_photo.jpg",
                    null,
                    null,
                    null,
                    replyTarget,
                    false
                )
                replyTarget = null
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = MediaUtils.createTempCameraUri(context)
            pendingCameraUri = uri
            cameraCaptureLauncher.launch(uri)
        } else {
            Toast.makeText(context, "Camera permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val meta = MediaUtils.extractFileMetadata(context, uri)
            onSendMessage(
                "file",
                "Shared file: ${meta.fileName}",
                null,
                meta.mimeType,
                meta.fileName,
                meta.sizeBytes,
                null,
                null,
                replyTarget,
                false
            )
            replyTarget = null
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (recorder.startRecording()) {
                isRecording = true
                pendingVoicePreview = null
            } else {
                Toast.makeText(context, "Microphone unavailable", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, "Microphone permission is required for voice messages", Toast.LENGTH_SHORT).show()
        }
    }

    val peerUid = if (chat?.chatType == "direct") {
        chat.participantUids.firstOrNull { it != currentUserId }
    } else null
    val peerProfile = peerUid?.let { profilesById[it] }
    val chatTitle = if (chat != null) resolveChatTitle(chat, currentUserId, profilesById) else "Chat"
    val othersTyping = chat?.typingUids?.any { it != currentUserId } == true

    val subtitleText = when {
        othersTyping -> "typing..."
        chat?.chatType == "group" -> "${chat.participantUids.size} members"
        peerProfile?.online == true -> "Online"
        peerProfile?.lastSeenVisible == true && peerProfile.lastSeen != null -> "Last seen ${formatRelativeDate(peerProfile.lastSeen)}"
        else -> "ChatWave Private Chat"
    }

    val isGroupSendRestricted = chat?.chatType == "group" &&
        groupInfo?.onlyAdminsCanSend == true &&
        !groupInfo.adminUids.contains(currentUserId)

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(enabled = chat?.chatType == "group") {
                            showGroupInfoSheet = true
                        }
                    ) {
                        WaveAvatar(
                            displayName = chatTitle,
                            avatarBase64 = peerProfile?.avatarBase64,
                            photoVisible = peerProfile?.photoVisible ?: true,
                            colorHex = peerProfile?.avatarColorHex ?: "#0B57D0",
                            size = 40.dp,
                            showOnlineDot = chat?.chatType == "direct",
                            isOnline = peerProfile?.online == true
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = chatTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (othersTyping || peerProfile?.online == true) OnlineEmerald
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { showSearchBar = !showSearchBar }) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search messages")
                    }
                    if (chat?.chatType == "group") {
                        IconButton(onClick = { showGroupInfoSheet = true }) {
                            Icon(Icons.Rounded.Group, contentDescription = "Group settings")
                        }
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false }
                        ) {
                            if (peerUid != null) {
                                DropdownMenuItem(
                                    text = { Text("Report User") },
                                    leadingIcon = { Icon(Icons.Rounded.Flag, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        reportTarget = Triple(peerUid, null, null)
                                    }
                                )
                            }
                            if (chat?.chatType == "group" && groupInfo != null) {
                                DropdownMenuItem(
                                    text = { Text("Group Info & Roles") },
                                    leadingIcon = { Icon(Icons.Rounded.Group, contentDescription = null) },
                                    onClick = {
                                        showMoreMenu = false
                                        showGroupInfoSheet = true
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
        ) {
            AnimatedVisibility(visible = showSearchBar) {
                OutlinedTextField(
                    value = searchInChat,
                    onValueChange = { searchInChat = it },
                    placeholder = { Text("Search in conversation...") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = {
                            searchInChat = ""
                            showSearchBar = false
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close search")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            val visibleMessages = remember(messagesList, pageSize, searchInChat) {
                val q = searchInChat.trim().lowercase()
                val filtered = if (q.isEmpty()) messagesList
                else messagesList.filter {
                    it.text.lowercase().contains(q) || (it.fileName?.lowercase()?.contains(q) == true)
                }
                if (filtered.size > pageSize) filtered.takeLast(pageSize) else filtered
            }

            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (messagesList.size > pageSize) {
                    item {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            OutlinedButton(onClick = onLoadMore) {
                                Text("Load earlier messages")
                            }
                        }
                    }
                }

                items(visibleMessages, key = { it.id }) { msg ->
                    val isMe = msg.senderUid == currentUserId
                    val isThisPlaying = playingKey == msg.id
                    MessageBubbleCard(
                        message = msg,
                        isMe = isMe,
                        isGroup = chat?.chatType == "group",
                        participantCount = chat?.participantUids?.size ?: 2,
                        isPlayingAudio = isThisPlaying,
                        audioProgress = if (isThisPlaying) playingProgress else 0f,
                        onPlayPauseAudio = {
                            player.playOrPause(
                                key = msg.id,
                                base64Audio = msg.mediaBase64,
                                onProgress = { playing, prog, _ ->
                                    playingKey = if (playing) msg.id else null
                                    playingProgress = prog
                                },
                                onComplete = {
                                    playingKey = null
                                    playingProgress = 0f
                                }
                            )
                        },
                        onSaveAudio = {
                            val saved = msg.mediaBase64?.let { player.saveAudioCopy(msg.id, it) }
                            Toast.makeText(
                                context,
                                if (saved != null) "Saved voice note to ${saved.name}" else "Could not save audio",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onImageClick = { b64 -> fullscreenImageBase64 = b64 },
                        onBubbleClick = { selectedMessageForActions = msg },
                        onReactionClick = { emoji -> onToggleReaction(msg, emoji) }
                    )
                }
            }

            // Reply or Edit Banner
            if (replyTarget != null || editingTarget != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (editingTarget != null) "Editing message" else "Replying to ${replyTarget?.senderName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = editingTarget?.text ?: replyTarget?.text?.ifBlank { replyTarget?.messageType ?: "" }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            replyTarget = null
                            editingTarget = null
                            inputText = ""
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                        }
                    }
                }
            }

            // Quick Emoji Picker Row
            AnimatedVisibility(visible = showEmojiBar) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("😀", "❤️", "🔥", "👍", "😂", "🎉", "🙏", "👋").forEach { emoji ->
                            Text(
                                text = emoji,
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { inputText += emoji }
                                    .padding(6.dp)
                            )
                        }
                    }
                }
            }

            // Composer / Voice Recorder Bar
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                when {
                    isGroupSendRestricted -> {
                        Text(
                            text = "Only group administrators can send messages in this group.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                    isRecording -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isRecording = false
                                    recorder.cancelRecording()
                                    liveWaveform = emptyList()
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Cancel recording", tint = MaterialTheme.colorScheme.error)
                            }
                            Text(
                                text = formatDurationMs(recordingElapsedMs),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(10.dp))
                            LiveRecordingWaveform(
                                amplitudes = liveWaveform,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(30.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        isRecording = false
                                        pendingVoicePreview = recorder.stopAndPrepare()
                                    }
                                    .testTag("stop_recording_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Stop, contentDescription = "Stop recording", tint = Color.White)
                                }
                            }
                        }
                    }
                    pendingVoicePreview != null -> {
                        val preview = pendingVoicePreview!!
                        val isPreviewPlaying = playingKey == "preview"
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    player.stop()
                                    playingKey = null
                                    preview.file.delete()
                                    pendingVoicePreview = null
                                }
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Discard voice note", tint = MaterialTheme.colorScheme.error)
                            }
                            Box(Modifier.weight(1f)) {
                                VoiceWaveformPlayerRow(
                                    waveform = preview.waveform,
                                    durationMs = preview.durationMs,
                                    isPlaying = isPreviewPlaying,
                                    progress = if (isPreviewPlaying) playingProgress else 0f,
                                    isOutgoing = false,
                                    onPlayPause = {
                                        player.playOrPause(
                                            key = "preview",
                                            base64Audio = preview.base64,
                                            localFile = preview.file,
                                            onProgress = { playing, prog, _ ->
                                                playingKey = if (playing) "preview" else null
                                                playingProgress = prog
                                            },
                                            onComplete = {
                                                playingKey = null
                                                playingProgress = 0f
                                            }
                                        )
                                    }
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        player.stop()
                                        playingKey = null
                                        onSendMessage(
                                            "voice",
                                            "Voice message",
                                            preview.base64,
                                            "audio/mp4",
                                            preview.file.name,
                                            preview.file.length(),
                                            preview.durationMs,
                                            preview.waveform,
                                            replyTarget,
                                            false
                                        )
                                        replyTarget = null
                                        pendingVoicePreview = null
                                    }
                                    .testTag("send_voice_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send voice message", tint = Color.White)
                                }
                            }
                        }
                    }
                    else -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            IconButton(onClick = { showEmojiBar = !showEmojiBar }) {
                                Icon(Icons.Rounded.EmojiEmotions, contentDescription = "Toggle emojis")
                            }
                            IconButton(
                                onClick = { showAttachmentSheet = true },
                                modifier = Modifier.testTag("attach_button")
                            ) {
                                Icon(Icons.Rounded.AttachFile, contentDescription = "Attach media or file")
                            }
                            OutlinedTextField(
                                value = inputText,
                                onValueChange = { inputText = it },
                                placeholder = { Text("Message...") },
                                maxLines = 4,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("message_input")
                            )
                            Spacer(Modifier.width(6.dp))
                            if (inputText.isNotBlank()) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val text = inputText.trim()
                                            val edit = editingTarget
                                            if (edit != null) {
                                                onEditMessage(edit.id, text)
                                                editingTarget = null
                                            } else {
                                                onSendMessage("text", text, null, null, null, null, null, null, replyTarget, false)
                                                replyTarget = null
                                            }
                                            inputText = ""
                                            showEmojiBar = false
                                        }
                                        .testTag("send_message_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.AutoMirrored.Rounded.Send,
                                            contentDescription = "Send message",
                                            tint = Color.White
                                        )
                                    }
                                }
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                if (recorder.startRecording()) {
                                                    isRecording = true
                                                    pendingVoicePreview = null
                                                }
                                            } else {
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                        .testTag("record_voice_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Mic,
                                            contentDescription = "Record voice message",
                                            tint = MaterialTheme.colorScheme.primary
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

    if (showAttachmentSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachmentSheet = false }) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Share Media & Files", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    AttachmentActionChip(Icons.Rounded.Image, "Photo") {
                        showAttachmentSheet = false
                        photoVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    AttachmentActionChip(Icons.Rounded.Videocam, "Video") {
                        showAttachmentSheet = false
                        photoVideoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    }
                    AttachmentActionChip(Icons.Rounded.CameraAlt, "Camera") {
                        showAttachmentSheet = false
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            val uri = MediaUtils.createTempCameraUri(context)
                            pendingCameraUri = uri
                            cameraCaptureLauncher.launch(uri)
                        } else {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    }
                    AttachmentActionChip(Icons.Rounded.InsertDriveFile, "File") {
                        showAttachmentSheet = false
                        filePickerLauncher.launch(arrayOf("*/*"))
                    }
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }

    selectedMessageForActions?.let { msg ->
        ModalBottomSheet(onDismissRequest = { selectedMessageForActions = null }) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf("❤️", "👍", "😂", "🔥", "😮", "🙏").forEach { emoji ->
                        Text(
                            text = emoji,
                            style = MaterialTheme.typography.headlineSmall,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onToggleReaction(msg, emoji)
                                    selectedMessageForActions = null
                                }
                                .padding(8.dp)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                SheetActionRow(Icons.AutoMirrored.Rounded.Reply, "Reply") {
                    replyTarget = msg
                    selectedMessageForActions = null
                }
                SheetActionRow(Icons.AutoMirrored.Rounded.Forward, "Forward") {
                    forwardMessageTarget = msg
                    selectedMessageForActions = null
                }
                if (msg.senderUid == currentUserId && msg.messageType == "text" && !msg.deletedForEveryone) {
                    SheetActionRow(Icons.Rounded.Edit, "Edit Message") {
                        editingTarget = msg
                        inputText = msg.text
                        selectedMessageForActions = null
                    }
                }
                if (msg.senderUid == currentUserId && !msg.deletedForEveryone) {
                    SheetActionRow(Icons.Rounded.Delete, "Delete for Everyone", tint = MaterialTheme.colorScheme.error) {
                        onDeleteMessage(msg.id)
                        selectedMessageForActions = null
                    }
                }
                if (msg.senderUid != currentUserId) {
                    SheetActionRow(Icons.Rounded.Flag, "Report Message", tint = MaterialTheme.colorScheme.error) {
                        reportTarget = Triple(msg.senderUid, msg.id, msg.text.ifBlank { msg.messageType })
                        selectedMessageForActions = null
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    forwardMessageTarget?.let { msg ->
        AlertDialog(
            onDismissRequest = { forwardMessageTarget = null },
            title = { Text("Forward Message To") },
            text = {
                LazyColumn(Modifier.height(260.dp)) {
                    items(allChats.filter { it.id != chat?.id }, key = { it.id }) { target ->
                        val title = resolveChatTitle(target, currentUserId, profilesById)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onForwardMessage(target, msg)
                                    forwardMessageTarget = null
                                }
                                .padding(vertical = 10.dp)
                        ) {
                            WaveAvatar(displayName = title, size = 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(title, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { forwardMessageTarget = null }) { Text("Cancel") }
            }
        )
    }

    reportTarget?.let { (targetUid, msgId, preview) ->
        val targetUsername = profilesById[targetUid]?.username ?: "user"
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            title = { Text("Submit Report") },
            text = {
                Column {
                    Text(
                        "Report @$targetUsername for moderation review. Only this reported snippet is shared with moderators.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it.take(300) },
                        label = { Text("Reason (min 3 chars)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = reportReason.trim().length >= 3,
                    onClick = {
                        onSubmitReport(targetUid, targetUsername, reportReason, msgId, preview)
                        reportReason = ""
                        reportTarget = null
                    }
                ) { Text("Submit") }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) { Text("Cancel") }
            }
        )
    }

    fullscreenImageBase64?.let { b64 ->
        val bmp = remember(b64) { MediaUtils.decodeBase64Bitmap(b64) }
        Dialog(onDismissRequest = { fullscreenImageBase64 = null }) {
            Surface(shape = RoundedCornerShape(20.dp), color = Color.Black) {
                Box(contentAlignment = Alignment.TopEnd) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Full photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        )
                    }
                    IconButton(onClick = { fullscreenImageBase64 = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                    }
                }
            }
        }
    }

    if (showGroupInfoSheet && groupInfo != null) {
        val isAdmin = groupInfo.adminUids.contains(currentUserId)
        val isMuted = groupInfo.mutedByUids.contains(currentUserId)
        var showAddMemberPicker by remember { mutableStateOf(false) }

        ModalBottomSheet(onDismissRequest = { showGroupInfoSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(groupInfo.name, style = MaterialTheme.typography.headlineSmall)
                if (groupInfo.description.isNotBlank()) {
                    Text(groupInfo.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.NotificationsOff, contentDescription = null)
                        Spacer(Modifier.width(10.dp))
                        Text("Mute Group Notifications")
                    }
                    Switch(checked = isMuted, onCheckedChange = { onToggleMuteGroup(groupInfo) })
                }

                if (isAdmin) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Only admins can send messages", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = groupInfo.onlyAdminsCanSend,
                            onCheckedChange = { onUpdateGroupPermissions(groupInfo.id, it, groupInfo.onlyAdminsCanAddMembers) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Only admins can add members", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = groupInfo.onlyAdminsCanAddMembers,
                            onCheckedChange = { onUpdateGroupPermissions(groupInfo.id, groupInfo.onlyAdminsCanSend, it) }
                        )
                    }
                }

                if (isAdmin || !groupInfo.onlyAdminsCanAddMembers) {
                    OutlinedButton(
                        onClick = { showAddMemberPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Add Member")
                    }
                }

                Text("Members (${groupInfo.memberUids.size})", style = MaterialTheme.typography.titleSmall)
                LazyColumn(Modifier.height(180.dp)) {
                    items(groupInfo.memberUids, key = { it }) { mUid ->
                        val profile = profilesById[mUid]
                        val memberIsAdmin = groupInfo.adminUids.contains(mUid)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                        ) {
                            WaveAvatar(
                                displayName = profile?.displayName ?: "Member",
                                avatarBase64 = profile?.avatarBase64,
                                size = 36.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(profile?.displayName ?: mUid.take(10), style = MaterialTheme.typography.titleSmall)
                                if (memberIsAdmin) {
                                    Text("Admin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            if (isAdmin && mUid != groupInfo.ownerUid && mUid != currentUserId) {
                                TextButton(onClick = { onToggleGroupAdmin(groupInfo, mUid, !memberIsAdmin) }) {
                                    Text(if (memberIsAdmin) "Demote" else "Make Admin")
                                }
                                IconButton(onClick = { onRemoveGroupMember(groupInfo, mUid) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Remove member", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                if (groupInfo.ownerUid != currentUserId) {
                    Button(
                        onClick = {
                            showGroupInfoSheet = false
                            onLeaveGroup(groupInfo)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Leave Group")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }

        if (showAddMemberPicker) {
            val candidates = profilesById.values.filter { !groupInfo.memberUids.contains(it.uid) && it.accountStatus == "active" }
            AlertDialog(
                onDismissRequest = { showAddMemberPicker = false },
                title = { Text("Add Member") },
                text = {
                    LazyColumn(Modifier.height(220.dp)) {
                        items(candidates, key = { it.uid }) { user ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAddGroupMember(groupInfo, user)
                                        showAddMemberPicker = false
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                WaveAvatar(displayName = user.displayName, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Text("${user.displayName} (@${user.username})")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showAddMemberPicker = false }) { Text("Close") }
                }
            )
        }
    }
}

@Composable
private fun MessageBubbleCard(
    message: ChatMessage,
    isMe: Boolean,
    isGroup: Boolean,
    participantCount: Int,
    isPlayingAudio: Boolean,
    audioProgress: Float,
    onPlayPauseAudio: () -> Unit,
    onSaveAudio: () -> Unit,
    onImageClick: (String) -> Unit,
    onBubbleClick: () -> Unit,
    onReactionClick: (String) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val bubbleColor = when {
        isMe -> BubbleOutgoingLight
        isDark -> BubbleIncomingDark
        else -> BubbleIncomingLight
    }
    val textColor = if (isMe) Color.White else MaterialTheme.colorScheme.onSurface
    val imageBitmap = remember(message.mediaBase64, message.messageType) {
        if (message.messageType == "image" && !message.mediaBase64.isNullOrBlank()) {
            MediaUtils.decodeBase64Bitmap(message.mediaBase64)
        } else null
    }

    Column(
        horizontalAlignment = if (isMe) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isMe) 18.dp else 4.dp,
                bottomEnd = if (isMe) 4.dp else 18.dp
            ),
            tonalElevation = if (isMe) 0.dp else 2.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(RoundedCornerShape(18.dp))
                .clickable(onClick = onBubbleClick)
                .testTag("message_bubble_${message.id}")
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                if (isGroup && !isMe) {
                    Text(
                        text = message.senderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = WaveCyan,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                }
                if (message.forwarded) {
                    Text(
                        text = "Forwarded",
                        style = MaterialTheme.typography.labelSmall,
                        fontStyle = FontStyle.Italic,
                        color = textColor.copy(alpha = 0.72f)
                    )
                }
                if (!message.replyToPreview.isNullOrBlank()) {
                    Surface(
                        color = if (isMe) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                            Text(
                                text = message.replyToSenderName ?: "Reply",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMe) Color.White else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = message.replyToPreview,
                                style = MaterialTheme.typography.bodySmall,
                                color = textColor.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                when {
                    message.deletedForEveryone -> {
                        Text(
                            text = "This message was deleted",
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = textColor.copy(alpha = 0.7f)
                        )
                    }
                    message.messageType == "voice" -> {
                        VoiceWaveformPlayerRow(
                            waveform = message.waveform ?: emptyList(),
                            durationMs = message.voiceDurationMs ?: 0L,
                            isPlaying = isPlayingAudio,
                            progress = audioProgress,
                            isOutgoing = isMe,
                            onPlayPause = onPlayPauseAudio,
                            onSaveAudio = onSaveAudio,
                            testTagPrefix = "msg_${message.id}"
                        )
                    }
                    message.messageType == "image" && imageBitmap != null -> {
                        Image(
                            bitmap = imageBitmap.asImageBitmap(),
                            contentDescription = "Photo attachment",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { message.mediaBase64?.let(onImageClick) }
                        )
                        if (message.text.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(message.text, style = MaterialTheme.typography.bodyMedium, color = textColor)
                        }
                    }
                    message.messageType == "video" || message.messageType == "file" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 2.dp)
                        ) {
                            Icon(
                                imageVector = if (message.messageType == "video") Icons.Rounded.Videocam else Icons.Rounded.InsertDriveFile,
                                contentDescription = null,
                                tint = textColor
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.fileName ?: message.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = textColor
                                )
                                if ((message.fileSizeBytes ?: 0L) > 0L) {
                                    Text(
                                        text = "${(message.fileSizeBytes ?: 0L) / 1024L} KB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = textColor.copy(alpha = 0.75f)
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = message.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    if (message.edited) {
                        Text(
                            text = "edited · ",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.72f)
                        )
                    }
                    Text(
                        text = formatMessageTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.76f)
                    )
                    if (isMe) {
                        Spacer(Modifier.width(4.dp))
                        val isReadByOther = message.readBy.size >= participantCount.coerceAtMost(2)
                        val isDelivered = message.deliveredTo.size >= 2 || isReadByOther
                        Icon(
                            imageVector = if (isDelivered || isReadByOther) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = if (isReadByOther) "Read" else "Sent",
                            tint = if (isReadByOther) WaveCyan else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }

        if (message.reactions.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) {
                message.reactions.forEach { (emoji, users) ->
                    if (users.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.clickable { onReactionClick(emoji) }
                        ) {
                            Text(
                                text = "$emoji ${users.size}",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(54.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun SheetActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

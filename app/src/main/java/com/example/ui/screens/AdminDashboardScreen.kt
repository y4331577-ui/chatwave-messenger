package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddModerator
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminLogRecord
import com.example.data.model.AdminSessionInfo
import com.example.data.model.AdminUserRecord
import com.example.data.model.ModerationReport
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.WaveAvatar
import com.example.ui.components.formatRelativeDate
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.OnlineEmerald
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.WaveBluePrimary
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    sessionState: UiState<AdminSessionInfo>,
    usersState: UiState<List<PublicProfile>>,
    reportsState: UiState<List<ModerationReport>>,
    moderatorsState: UiState<List<AdminUserRecord>>,
    logsState: UiState<List<AdminLogRecord>>,
    totalMessagesCount: Long,
    totalGroupsCount: Int,
    onSetUserStatus: (targetUid: String, newStatus: String, reason: String) -> Unit,
    onResolveReport: (reportId: String, newStatus: String, note: String) -> Unit,
    onAddModerator: (uid: String, email: String, displayName: String, role: String) -> Unit,
    onRemoveModerator: (uid: String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var userSearch by remember { mutableStateOf("") }
    var reportFilter by remember { mutableStateOf("open") }
    var showAddModDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text("Admin & Moderation", fontWeight = FontWeight.Bold)
                        val roleLabel = (sessionState as? UiState.Success)?.data?.role ?: "checking"
                        Text(
                            "Role: ${roleLabel.replace('_', ' ').uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        when (sessionState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                EmptyStatePanel(
                    icon = Icons.Rounded.Lock,
                    title = "Access Check Failed",
                    subtitle = sessionState.message,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            is UiState.Success -> {
                val session = sessionState.data
                if (!session.isAdmin) {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Lock,
                        title = "Admin Access Denied",
                        subtitle = "Only verified administrators and moderators authorized in Firestore can view this dashboard.",
                        modifier = Modifier.padding(innerPadding)
                    ) {
                        Button(onClick = onBack) { Text("Return to App") }
                    }
                    return@Scaffold
                }

                val users = (usersState as? UiState.Success)?.data ?: emptyList()
                val reports = (reportsState as? UiState.Success)?.data ?: emptyList()
                val moderators = (moderatorsState as? UiState.Success)?.data ?: emptyList()
                val logs = (logsState as? UiState.Success)?.data ?: emptyList()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    SecondaryTabRow(selectedTabIndex = selectedTab) {
                        listOf("Overview", "Users", "Reports", "Team & Logs").forEachIndexed { idx, label ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            val onlineCount = users.count { it.online }
                            val activeCount = users.count { it.accountStatus == "active" }
                            val openReports = reports.count { it.status == "open" || it.status == "reviewing" }
                            val dayMillis = 24L * 60L * 60L * 1000L
                            val now = System.currentTimeMillis()
                            val newToday = users.count { (it.createdAt?.toDate()?.time ?: 0L) >= now - dayMillis }

                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        MetricTile("Total Users", users.size.toString(), WaveBluePrimary, Modifier.weight(1f))
                                        MetricTile("Online Now", onlineCount.toString(), OnlineEmerald, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        MetricTile("Active Accounts", activeCount.toString(), WaveBluePrimary, Modifier.weight(1f))
                                        MetricTile("New (24h)", newToday.toString(), OnlineEmerald, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        MetricTile("Total Messages", totalMessagesCount.toString(), WaveBluePrimary, Modifier.weight(1f))
                                        MetricTile("Total Groups", totalGroupsCount.toString(), WaveBluePrimary, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                        MetricTile(
                                            "Open Reports",
                                            openReports.toString(),
                                            if (openReports > 0) DangerCrimson else OnlineEmerald,
                                            Modifier.weight(1f)
                                        )
                                        MetricTile("Moderators", moderators.size.toString(), WaveBluePrimary, Modifier.weight(1f))
                                    }
                                }
                                item {
                                    Registrations7DayChart(users = users)
                                }
                            }
                        }
                        1 -> {
                            Column(Modifier.fillMaxSize()) {
                                OutlinedTextField(
                                    value = userSearch,
                                    onValueChange = { userSearch = it },
                                    placeholder = { Text("Search users by name or @username...") },
                                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                )
                                val q = userSearch.trim().lowercase().removePrefix("@")
                                val filteredUsers = users.filter {
                                    q.isEmpty() || it.usernameLower.contains(q) || it.displayName.lowercase().contains(q)
                                }
                                LazyColumn(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(filteredUsers, key = { it.uid }) { user ->
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 1.dp,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(14.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    WaveAvatar(
                                                        displayName = user.displayName,
                                                        colorHex = user.avatarColorHex,
                                                        size = 42.dp,
                                                        showOnlineDot = true,
                                                        isOnline = user.online
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Column(Modifier.weight(1f)) {
                                                        Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                                        Text(
                                                            "@${user.username} · Joined ${formatRelativeDate(user.createdAt)}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    StatusPill(status = user.accountStatus)
                                                }
                                                Spacer(Modifier.height(10.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    if (user.accountStatus != "suspended") {
                                                        OutlinedButton(onClick = {
                                                            onSetUserStatus(user.uid, "suspended", "Suspended by admin review")
                                                        }) { Text("Suspend") }
                                                    }
                                                    if (user.accountStatus != "banned") {
                                                        Button(
                                                            colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                                                            onClick = {
                                                                onSetUserStatus(user.uid, "banned", "Banned by admin review")
                                                            }
                                                        ) { Text("Ban") }
                                                    }
                                                    if (user.accountStatus != "active") {
                                                        Button(onClick = {
                                                            onSetUserStatus(user.uid, "active", "Restored to active by admin")
                                                        }) { Text("Unban / Restore") }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        2 -> {
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("open", "reviewing", "resolved", "dismissed").forEach { st ->
                                        FilterChip(
                                            selected = reportFilter == st,
                                            onClick = { reportFilter = st },
                                            label = { Text(st.replaceFirstChar { it.uppercase() }) }
                                        )
                                    }
                                }
                                val filteredReports = reports.filter { it.status == reportFilter }
                                if (filteredReports.isEmpty()) {
                                    EmptyStatePanel(
                                        icon = Icons.Rounded.CheckCircle,
                                        title = "No $reportFilter reports",
                                        subtitle = "Reports submitted by users appear here for authorized moderation review."
                                    )
                                } else {
                                    LazyColumn(
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(filteredReports, key = { it.id }) { rep ->
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surface,
                                                tonalElevation = 1.dp,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Row(
                                                        Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("Target: @${rep.targetUsername}", style = MaterialTheme.typography.titleSmall)
                                                        Text(formatRelativeDate(rep.createdAt), style = MaterialTheme.typography.labelSmall)
                                                    }
                                                    Text("Reason: ${rep.reason}", style = MaterialTheme.typography.bodyMedium)
                                                    if (!rep.reportedContentPreview.isNullOrBlank()) {
                                                        Surface(
                                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                                            shape = RoundedCornerShape(10.dp),
                                                            modifier = Modifier.fillMaxWidth()
                                                        ) {
                                                            Text(
                                                                text = "Reported snippet: \"${rep.reportedContentPreview}\"",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                modifier = Modifier.padding(10.dp)
                                                            )
                                                        }
                                                    }
                                                    if (rep.status == "open" || rep.status == "reviewing") {
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            Button(onClick = {
                                                                onResolveReport(rep.id, "resolved", "Reviewed and resolved by moderation")
                                                            }) { Text("Resolve") }
                                                            OutlinedButton(onClick = {
                                                                onResolveReport(rep.id, "dismissed", "Dismissed after review")
                                                            }) { Text("Dismiss") }
                                                            Button(
                                                                colors = ButtonDefaults.buttonColors(containerColor = DangerCrimson),
                                                                onClick = {
                                                                    onSetUserStatus(rep.targetUid, "suspended", "Report ${rep.id}: ${rep.reason}")
                                                                    onResolveReport(rep.id, "resolved", "Target suspended")
                                                                }
                                                            ) { Text("Suspend User") }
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
                            LazyColumn(
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (session.isSuperAdmin) {
                                    item {
                                        Button(
                                            onClick = { showAddModDialog = true },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("add_moderator_button")
                                        ) {
                                            Icon(Icons.Rounded.AddModerator, contentDescription = null)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Add Authorized Moderator")
                                        }
                                    }
                                }
                                item { Text("Authorized Moderators (${moderators.size})", style = MaterialTheme.typography.titleMedium) }
                                items(moderators, key = { it.id }) { mod ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(14.dp)
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(mod.displayName, style = MaterialTheme.typography.titleSmall)
                                                Text("${mod.email} · ${mod.role}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            if (session.isSuperAdmin) {
                                                IconButton(onClick = { onRemoveModerator(mod.uid) }) {
                                                    Icon(Icons.Rounded.Delete, contentDescription = "Remove moderator", tint = DangerCrimson)
                                                }
                                            }
                                        }
                                    }
                                }
                                item {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Immutable Activity Logs (${logs.size})", style = MaterialTheme.typography.titleMedium)
                                }
                                items(logs, key = { it.id }) { log ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        tonalElevation = 1.dp,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(log.action, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                                Text(formatRelativeDate(log.createdAt), style = MaterialTheme.typography.labelSmall)
                                            }
                                            Text("${log.actorEmail} -> ${log.targetType}:${log.targetId.take(10)}", style = MaterialTheme.typography.bodySmall)
                                            if (log.details.isNotBlank()) {
                                                Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showAddModDialog) {
                    var modUid by remember { mutableStateOf("") }
                    var modEmail by remember { mutableStateOf("") }
                    var modName by remember { mutableStateOf("") }
                    var modRole by remember { mutableStateOf("moderator") }

                    AlertDialog(
                        onDismissRequest = { showAddModDialog = false },
                        title = { Text("Authorize Moderator") },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = modUid,
                                    onValueChange = { modUid = it.trim() },
                                    label = { Text("User Firebase UID") },
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = modEmail,
                                    onValueChange = { modEmail = it.trim() },
                                    label = { Text("Google Email") },
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = modName,
                                    onValueChange = { modName = it },
                                    label = { Text("Display Name") },
                                    singleLine = true
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = modRole == "moderator",
                                        onClick = { modRole = "moderator" },
                                        label = { Text("Moderator") }
                                    )
                                    FilterChip(
                                        selected = modRole == "super_admin",
                                        onClick = { modRole = "super_admin" },
                                        label = { Text("Super Admin") }
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Button(
                                enabled = modUid.isNotBlank() && modEmail.contains("@") && modName.isNotBlank(),
                                onClick = {
                                    onAddModerator(modUid, modEmail, modName, modRole)
                                    showAddModDialog = false
                                }
                            ) { Text("Grant Access") }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAddModDialog = false }) { Text("Cancel") }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = modifier
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val bg = when (status) {
        "banned" -> DangerCrimson.copy(alpha = 0.16f)
        "suspended" -> WarningAmber.copy(alpha = 0.2f)
        else -> OnlineEmerald.copy(alpha = 0.16f)
    }
    val fg = when (status) {
        "banned" -> DangerCrimson
        "suspended" -> WarningAmber
        else -> OnlineEmerald
    }
    Surface(shape = RoundedCornerShape(10.dp), color = bg) {
        Text(
            text = status.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun Registrations7DayChart(users: List<PublicProfile>) {
    val counts = remember(users) {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val todayStart = cal.timeInMillis
        val dayMs = 24L * 60L * 60L * 1000L
        (6 downTo 0).map { offset ->
            val start = todayStart - offset * dayMs
            val end = start + dayMs
            users.count { u ->
                val t = u.createdAt?.toDate()?.time ?: 0L
                t in start until end
            }
        }
    }
    val maxVal = (counts.maxOrNull() ?: 1).coerceAtLeast(1)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("7-Day New Registrations", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val barCount = counts.size
                val slotWidth = size.width / barCount
                val barWidth = (slotWidth * 0.45f).coerceAtMost(36f)
                counts.forEachIndexed { idx, value ->
                    val ratio = value.toFloat() / maxVal.toFloat()
                    val h = (size.height * ratio).coerceAtLeast(10f)
                    val x = idx * slotWidth + (slotWidth - barWidth) / 2f
                    val y = size.height - h
                    drawRoundRect(
                        color = if (value > 0) WaveBluePrimary else WaveBluePrimary.copy(alpha = 0.2f),
                        topLeft = Offset(x, y),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
            }
        }
    }
}

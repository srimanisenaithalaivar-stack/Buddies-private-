package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AccountStatus
import com.example.data.model.AppConfig
import com.example.data.model.CircleMembership
import com.example.data.model.FriendCircle
import com.example.data.model.Invitation
import com.example.data.model.InvitationStatus
import com.example.data.model.MembershipStatus
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.UserReport
import com.example.data.model.UserRole
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.BuddiesEmptyState
import com.example.ui.components.CircleBadgePill
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.ui.theme.WarningAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerDashboardScreen(
    currentUser: UserProfile,
    appConfig: AppConfig?,
    allUsers: List<UserProfile>,
    privateInfoMap: Map<String, UserPrivateInfo>,
    circles: List<FriendCircle>,
    memberships: List<CircleMembership>,
    invitations: List<Invitation>,
    reports: List<UserReport>,
    onCreateCircle: (String, String) -> Unit,
    onRenameCircle: (FriendCircle, String, String) -> Unit,
    onDeleteCircle: (FriendCircle) -> Unit,
    onAssignUserCircles: (UserProfile, Set<String>) -> Unit,
    onToggleSuspendUser: (UserProfile) -> Unit,
    onOpenUserChat: (UserProfile) -> Unit,
    onOpenCircleChat: (String) -> Unit,
    onCreateInvitation: (String, List<String>) -> Unit,
    onRevokeInvitation: (String) -> Unit,
    onUpdateNetworkSettings: (Boolean, Boolean, Boolean) -> Unit,
    onResolveReport: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentUser.parsedRole != UserRole.OWNER) {
        BuddiesEmptyState(
            icon = Icons.Rounded.AdminPanelSettings,
            title = "Owner Access Only",
            subtitle = "This dashboard is restricted to the Buddies network owner."
        )
        return
    }

    var activeSection by remember { mutableStateOf("Pending") }
    var searchQuery by remember { mutableStateOf("") }

    var showCreateCircleDialog by remember { mutableStateOf(false) }
    var newCircleName by remember { mutableStateOf("") }
    var newCircleDesc by remember { mutableStateOf("") }

    var editingCircle by remember { mutableStateOf<FriendCircle?>(null) }
    var editCircleName by remember { mutableStateOf("") }
    var editCircleDesc by remember { mutableStateOf("") }

    var managingCircleId by remember { mutableStateOf<String?>(null) }
    var selectedUserForCirclesUid by remember { mutableStateOf<String?>(null) }

    var showInviteDialog by remember { mutableStateOf(false) }
    var inviteLabel by remember { mutableStateOf("") }
    var inviteCircleIds by remember { mutableStateOf(setOf<String>()) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val membersOnly = remember(allUsers) { allUsers.filter { it.parsedRole != UserRole.OWNER } }
    val pendingUsers = remember(membersOnly) {
        membersOnly.filter { it.parsedStatus == AccountStatus.PENDING || it.circleIds.isEmpty() }
    }
    val suspendedUsers = remember(membersOnly) {
        membersOnly.filter { it.parsedStatus == AccountStatus.SUSPENDED }
    }
    val activeMembershipsCount = remember(memberships) {
        memberships.count { it.parsedStatus == MembershipStatus.ACTIVE }
    }
    val circleNameMap = remember(circles) { circles.associate { it.id to it.name } }

    Scaffold(
        modifier = modifier,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.AdminPanelSettings,
                        contentDescription = null,
                        tint = EmeraldPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text("Owner Dashboard", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Full network & circle governance",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintAccent
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (activeSection == "Circles") {
                FloatingActionButton(
                    onClick = { showCreateCircleDialog = true },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_circle_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Create circle")
                }
            } else if (activeSection == "Controls") {
                FloatingActionButton(
                    onClick = { showInviteDialog = true },
                    containerColor = EmeraldPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("create_invite_fab")
                ) {
                    Icon(Icons.Rounded.GroupAdd, contentDescription = "Create invite")
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Overview KPI strip
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    item { KpiCard("Users", membersOnly.size.toString(), EmeraldPrimary) }
                    item { KpiCard("Pending", pendingUsers.size.toString(), WarningAmber) }
                    item { KpiCard("Circles", circles.size.toString(), MintAccent) }
                    item { KpiCard("Memberships", activeMembershipsCount.toString(), EmeraldPrimary) }
                    item { KpiCard("Suspended", suspendedUsers.size.toString(), DangerRed) }
                }
            }

            // Section selector
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Pending", "Users", "Circles", "Controls")) { sec ->
                        FilterChip(
                            selected = activeSection == sec,
                            onClick = { activeSection = sec },
                            label = {
                                val badge = if (sec == "Pending" && pendingUsers.isNotEmpty()) " (${pendingUsers.size})" else ""
                                Text("$sec$badge")
                            },
                            modifier = Modifier.testTag("owner_tab_$sec")
                        )
                    }
                }
            }

            if (activeSection == "Users" || activeSection == "Pending") {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search name, phone, or email...") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("owner_user_search_input")
                    )
                }
            }

            when (activeSection) {
                "Pending", "Users" -> {
                    val baseList = if (activeSection == "Pending") pendingUsers else membersOnly
                    val filtered = baseList.filter { user ->
                        if (searchQuery.isBlank()) true
                        else {
                            val priv = privateInfoMap[user.uid]
                            user.displayName.contains(searchQuery, true) ||
                                user.fullName.contains(searchQuery, true) ||
                                (priv?.phoneNumber?.contains(searchQuery, true) == true) ||
                                (priv?.email?.contains(searchQuery, true) == true)
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Text(
                                    text = if (activeSection == "Pending") "No users waiting for circle assignment." else "No matching registered users.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocalBuddiesColors.current.secondaryText,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(filtered, key = { it.uid }) { user ->
                            val priv = privateInfoMap[user.uid]
                            OwnerUserCard(
                                user = user,
                                privateInfo = priv,
                                circleNameMap = circleNameMap,
                                onAssignCircles = { selectedUserForCirclesUid = user.uid },
                                onToggleSuspend = { onToggleSuspendUser(user) },
                                onMessageUser = { onOpenUserChat(user) }
                            )
                        }
                    }
                }

                "Circles" -> {
                    item {
                        Button(
                            onClick = { showCreateCircleDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Create Friend Circle")
                        }
                    }
                    if (circles.isEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Text(
                                    text = "No circles created yet. Create circles like School Friends, College Friends, or Gaming Friends.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = LocalBuddiesColors.current.secondaryText,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(circles, key = { it.id }) { circle ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            BuddiesAvatar(name = circle.name, size = 44.dp, isGroup = true)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column {
                                                Text(circle.name, style = MaterialTheme.typography.titleMedium)
                                                Text(
                                                    "${circle.memberUids.size} member(s)",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MintAccent
                                                )
                                            }
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                editingCircle = circle
                                                editCircleName = circle.name
                                                editCircleDesc = circle.description ?: ""
                                            }) {
                                                Icon(Icons.Rounded.Edit, contentDescription = "Rename circle")
                                            }
                                            IconButton(onClick = { onDeleteCircle(circle) }) {
                                                Icon(Icons.Rounded.Delete, contentDescription = "Delete circle", tint = DangerRed)
                                            }
                                        }
                                    }
                                    if (!circle.description.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            circle.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalBuddiesColors.current.secondaryText
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { managingCircleId = circle.id },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Members")
                                        }
                                        Button(
                                            onClick = { onOpenCircleChat(circle.conversationId) },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Group Chat")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                "Controls" -> {
                    item {
                        val reqCalls = appConfig?.requireCircleForCalls ?: true
                        val allowMedia = appConfig?.allowMediaSharing ?: true
                        val allowVoice = appConfig?.allowVoiceNotes ?: true
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Network Controls", style = MaterialTheme.typography.titleMedium)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Require shared circle for calls", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = reqCalls,
                                        onCheckedChange = { onUpdateNetworkSettings(it, allowMedia, allowVoice) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Allow media & document sharing", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = allowMedia,
                                        onCheckedChange = { onUpdateNetworkSettings(reqCalls, it, allowVoice) }
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Allow voice notes", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = allowVoice,
                                        onCheckedChange = { onUpdateNetworkSettings(reqCalls, allowMedia, it) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Text("Invitations", style = MaterialTheme.typography.titleMedium)
                    }
                    if (invitations.isEmpty()) {
                        item {
                            Text(
                                "Tap + to generate an owner-issued invitation code.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalBuddiesColors.current.secondaryText
                            )
                        }
                    } else {
                        items(invitations, key = { it.id }) { inv ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${inv.code}  •  ${inv.label}", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Status: ${inv.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (inv.parsedStatus == InvitationStatus.ACTIVE) MintAccent else LocalBuddiesColors.current.secondaryText
                                        )
                                    }
                                    if (inv.parsedStatus == InvitationStatus.ACTIVE) {
                                        Row {
                                            TextButton(onClick = {
                                                val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                                cm.setPrimaryClip(android.content.ClipData.newPlainText("Buddies Invite", inv.code))
                                            }) {
                                                Text("Copy")
                                            }
                                            TextButton(onClick = { onRevokeInvitation(inv.code) }) {
                                                Text("Revoke", color = DangerRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (reports.isNotEmpty()) {
                        item {
                            Text("Safety Reports", style = MaterialTheme.typography.titleMedium)
                        }
                        items(reports, key = { it.id }) { rep ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Target: ${rep.targetUserId.take(10)}", style = MaterialTheme.typography.titleSmall)
                                        Text(rep.reason, style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (rep.status == "OPEN") {
                                        TextButton(onClick = { onResolveReport(rep.id) }) { Text("Resolve") }
                                    } else {
                                        CircleBadgePill(label = "Resolved")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Circle Dialog
    if (showCreateCircleDialog) {
        AlertDialog(
            onDismissRequest = { showCreateCircleDialog = false },
            title = { Text("Create Friend Circle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newCircleName,
                        onValueChange = { newCircleName = it.take(60) },
                        label = { Text("Circle name (e.g. School Friends)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newCircleDesc,
                        onValueChange = { newCircleDesc = it.take(300) },
                        label = { Text("Description (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (newCircleName.isNotBlank()) {
                        onCreateCircle(newCircleName, newCircleDesc)
                        newCircleName = ""
                        newCircleDesc = ""
                        showCreateCircleDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCircleDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Rename Circle Dialog
    editingCircle?.let { circle ->
        AlertDialog(
            onDismissRequest = { editingCircle = null },
            title = { Text("Rename Circle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editCircleName,
                        onValueChange = { editCircleName = it.take(60) },
                        label = { Text("Circle name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editCircleDesc,
                        onValueChange = { editCircleDesc = it.take(300) },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editCircleName.isNotBlank()) {
                        onRenameCircle(circle, editCircleName, editCircleDesc)
                        editingCircle = null
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingCircle = null }) { Text("Cancel") }
            }
        )
    }

    // Assign User to Multiple Circles Sheet
    selectedUserForCirclesUid?.let { targetUid ->
        val target = membersOnly.firstOrNull { it.uid == targetUid }
        if (target == null) {
            selectedUserForCirclesUid = null
        } else {
            var chosenIds by remember(target.uid, target.circleIds) { mutableStateOf(target.circleIds.toSet()) }
            ModalBottomSheet(onDismissRequest = { selectedUserForCirclesUid = null }) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text("Assign Circles for ${target.displayName}", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Users can only see and message members within their assigned circles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalBuddiesColors.current.secondaryText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (circles.isEmpty()) {
                        Text("Create a friend circle first in the Circles tab.", style = MaterialTheme.typography.bodyMedium)
                    } else {
                        LazyColumn(modifier = Modifier.height(280.dp)) {
                            items(circles, key = { it.id }) { circle ->
                                val checked = circle.id in chosenIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            chosenIds = if (checked) chosenIds - circle.id else chosenIds + circle.id
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            chosenIds = if (it) chosenIds + circle.id else chosenIds - circle.id
                                        }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(circle.name, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${circle.memberUids.size} members",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LocalBuddiesColors.current.secondaryText
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onAssignUserCircles(target, chosenIds)
                            selectedUserForCirclesUid = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Save Memberships")
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Manage Circle Members Sheet
    managingCircleId?.let { circleId ->
        val circle = circles.firstOrNull { it.id == circleId }
        if (circle == null) {
            managingCircleId = null
        } else {
            val currentMembers = remember(membersOnly, circle.id) {
                membersOnly.filter { circle.id in it.circleIds }
            }
            val nonMembers = remember(membersOnly, circle.id) {
                membersOnly.filter { circle.id !in it.circleIds }
            }
            ModalBottomSheet(onDismissRequest = { managingCircleId = null }) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text("${circle.name} Members", style = MaterialTheme.typography.titleLarge)
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(modifier = Modifier.height(340.dp)) {
                        items(currentMembers, key = { "in_${it.uid}" }) { member ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    BuddiesAvatar(name = member.displayName, photoBase64 = member.photoBase64, size = 38.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(member.displayName, style = MaterialTheme.typography.bodyLarge)
                                }
                                TextButton(onClick = {
                                    onAssignUserCircles(member, member.circleIds.toSet() - circle.id)
                                }) {
                                    Text("Remove", color = DangerRed)
                                }
                            }
                        }
                        if (nonMembers.isNotEmpty()) {
                            item {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                                Text("Add Registered Members", style = MaterialTheme.typography.labelLarge, color = MintAccent)
                            }
                            items(nonMembers, key = { "out_${it.uid}" }) { candidate ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        BuddiesAvatar(name = candidate.displayName, photoBase64 = candidate.photoBase64, size = 38.dp)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(candidate.displayName, style = MaterialTheme.typography.bodyLarge)
                                    }
                                    TextButton(onClick = {
                                        onAssignUserCircles(candidate, candidate.circleIds.toSet() + circle.id)
                                    }) {
                                        Text("Add")
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    // Create Invitation Dialog
    if (showInviteDialog) {
        AlertDialog(
            onDismissRequest = {
                showInviteDialog = false
                inviteCircleIds = emptySet()
            },
            title = { Text("Generate Private Invitation") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inviteLabel,
                        onValueChange = { inviteLabel = it.take(100) },
                        label = { Text("Friend name / note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (circles.isNotEmpty()) {
                        Text("Optional target circles:", style = MaterialTheme.typography.labelMedium)
                        LazyColumn(modifier = Modifier.height(140.dp)) {
                            items(circles, key = { it.id }) { circle ->
                                val checked = circle.id in inviteCircleIds
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            inviteCircleIds = if (checked) inviteCircleIds - circle.id else inviteCircleIds + circle.id
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = {
                                            inviteCircleIds = if (it) inviteCircleIds + circle.id else inviteCircleIds - circle.id
                                        }
                                    )
                                    Text(circle.name, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateInvitation(inviteLabel, inviteCircleIds.toList())
                    inviteLabel = ""
                    inviteCircleIds = emptySet()
                    showInviteDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = {
                    inviteCircleIds = emptySet()
                    showInviteDialog = false
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun KpiCard(label: String, value: String, accent: Color) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.width(114.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = accent, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = LocalBuddiesColors.current.secondaryText)
        }
    }
}

@Composable
private fun OwnerUserCard(
    user: UserProfile,
    privateInfo: UserPrivateInfo?,
    circleNameMap: Map<String, String>,
    onAssignCircles: () -> Unit,
    onToggleSuspend: () -> Unit,
    onMessageUser: () -> Unit
) {
    val isSuspended = user.parsedStatus == AccountStatus.SUSPENDED
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BuddiesAvatar(
                    name = user.displayName.ifBlank { user.fullName },
                    photoBase64 = user.photoBase64,
                    size = 46.dp,
                    isOnline = user.online
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(user.displayName.ifBlank { user.fullName }, style = MaterialTheme.typography.titleMedium)
                        when {
                            isSuspended -> CircleBadgePill(label = "Suspended")
                            user.circleIds.isEmpty() -> CircleBadgePill(label = "Pending")
                            else -> CircleBadgePill(label = "Active", highlighted = true)
                        }
                    }
                    Text(
                        text = user.fullName,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalBuddiesColors.current.secondaryText
                    )
                    if (privateInfo != null) {
                        Text(
                            text = "${privateInfo.phoneNumber}  •  ${privateInfo.email}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MintAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (user.circleIds.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(user.circleIds) { cid ->
                        CircleBadgePill(label = circleNameMap[cid] ?: cid, highlighted = true)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAssignCircles,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Circles")
                }
                OutlinedButton(
                    onClick = onMessageUser,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = "Message user", modifier = Modifier.size(16.dp))
                }
                OutlinedButton(
                    onClick = onToggleSuspend,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (isSuspended) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                        contentDescription = if (isSuspended) "Restore" else "Suspend",
                        tint = if (isSuspended) EmeraldPrimary else DangerRed,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

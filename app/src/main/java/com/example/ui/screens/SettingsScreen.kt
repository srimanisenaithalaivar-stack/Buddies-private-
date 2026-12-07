package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.FriendCircle
import com.example.data.model.ThemeMode
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.UserSettings
import com.example.ui.components.BuddiesAvatar
import com.example.ui.components.CircleBadgePill
import com.example.ui.theme.DangerRed
import com.example.ui.theme.EmeraldPrimary
import com.example.ui.theme.LocalBuddiesColors
import com.example.ui.theme.MintAccent
import com.example.util.BuddiesMediaUtils
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    currentUser: UserProfile,
    privateInfo: UserPrivateInfo?,
    circles: List<FriendCircle>,
    userSettings: UserSettings,
    onUpdateProfile: (String, String, String, String?) -> Unit,
    onUpdateSettings: (ThemeMode, Boolean, Boolean, Boolean) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showEditDialog by remember { mutableStateOf(false) }

    var editDisplayName by remember(currentUser) { mutableStateOf(currentUser.displayName) }
    var editFullName by remember(currentUser) { mutableStateOf(currentUser.fullName) }
    var editAbout by remember(currentUser) { mutableStateOf(currentUser.about ?: "") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val b64 = BuddiesMediaUtils.compressImageUriToBase64(context, uri, maxDimension = 360, maxBytes = 140_000)
            if (b64 != null) {
                onUpdateProfile(currentUser.displayName, currentUser.fullName, currentUser.about ?: "", b64)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Settings", style = MaterialTheme.typography.titleLarge)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Profile Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier.clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                            ) {
                                BuddiesAvatar(
                                    name = currentUser.displayName.ifBlank { currentUser.fullName },
                                    photoBase64 = currentUser.photoBase64,
                                    size = 64.dp,
                                    isOwnerBadge = currentUser.parsedRole == UserRole.OWNER
                                )
                                Surface(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(24.dp),
                                    shape = CircleShape,
                                    color = EmeraldPrimary
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.AddAPhoto, contentDescription = "Update photo", tint = Color.White, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(currentUser.displayName, style = MaterialTheme.typography.titleLarge)
                                Text(currentUser.fullName, style = MaterialTheme.typography.bodySmall, color = LocalBuddiesColors.current.secondaryText)
                                if (!currentUser.about.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(currentUser.about, style = MaterialTheme.typography.bodySmall, color = MintAccent)
                                }
                            }
                            IconButton(onClick = { showEditDialog = true }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit profile")
                            }
                        }

                        if (privateInfo != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Lock, contentDescription = null, tint = MintAccent, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Private Account Info (Owner-visible only)", style = MaterialTheme.typography.labelSmall, color = MintAccent)
                                    }
                                    Text("Phone: ${privateInfo.phoneNumber}", style = MaterialTheme.typography.bodySmall)
                                    Text("Email: ${privateInfo.email}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (currentUser.parsedRole == UserRole.OWNER) "Role: Network Owner"
                            else if (circles.isEmpty()) "Assigned Circles: Pending Owner Assignment"
                            else "Assigned Circles (${circles.size})",
                            style = MaterialTheme.typography.labelMedium
                        )
                        if (circles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(circles, key = { it.id }) { circle ->
                                    CircleBadgePill(label = circle.name, highlighted = true)
                                }
                            }
                        }
                    }
                }
            }

            // Appearance Theme Mode
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = EmeraldPrimary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Appearance", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ThemeMode.entries) { mode ->
                                FilterChip(
                                    selected = userSettings.parsedThemeMode == mode,
                                    onClick = {
                                        onUpdateSettings(
                                            mode,
                                            userSettings.readReceiptsEnabled,
                                            userSettings.typingIndicatorsEnabled,
                                            userSettings.notificationsEnabled
                                        )
                                    },
                                    label = {
                                        Text(
                                            when (mode) {
                                                ThemeMode.SYSTEM -> "System"
                                                ThemeMode.LIGHT -> "Light"
                                                ThemeMode.DARK -> "Dark"
                                                ThemeMode.AMOLED -> "AMOLED"
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Privacy Toggles
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Privacy & Notifications", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Read receipts", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = userSettings.readReceiptsEnabled,
                                onCheckedChange = {
                                    onUpdateSettings(
                                        userSettings.parsedThemeMode,
                                        it,
                                        userSettings.typingIndicatorsEnabled,
                                        userSettings.notificationsEnabled
                                    )
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Typing indicators", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = userSettings.typingIndicatorsEnabled,
                                onCheckedChange = {
                                    onUpdateSettings(
                                        userSettings.parsedThemeMode,
                                        userSettings.readReceiptsEnabled,
                                        it,
                                        userSettings.notificationsEnabled
                                    )
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Call & message alerts", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = userSettings.notificationsEnabled,
                                onCheckedChange = {
                                    onUpdateSettings(
                                        userSettings.parsedThemeMode,
                                        userSettings.readReceiptsEnabled,
                                        userSettings.typingIndicatorsEnabled,
                                        it
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // Sign Out
            item {
                Button(
                    onClick = onSignOut,
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed.copy(alpha = 0.16f), contentColor = DangerRed),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editDisplayName,
                        onValueChange = { editDisplayName = it.take(60) },
                        label = { Text("Display name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editFullName,
                        onValueChange = { editFullName = it.take(100) },
                        label = { Text("Full name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editAbout,
                        onValueChange = { editAbout = it.take(200) },
                        label = { Text("About") },
                        maxLines = 2
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (editDisplayName.isNotBlank() && editFullName.isNotBlank()) {
                        onUpdateProfile(editDisplayName, editFullName, editAbout, null)
                        showEditDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancel") }
            }
        )
    }
}

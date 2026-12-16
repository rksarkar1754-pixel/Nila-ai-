package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.AssistantConfig
import com.example.data.MemoryRule
import com.example.data.NoiseCancellationMode
import com.example.data.PermissionSnapshot
import com.example.data.PermissionType
import com.example.data.RawLogEntry
import com.example.data.VoiceLanguage
import com.example.data.VoiceOption
import com.example.ui.components.PermissionStatusRow
import com.example.ui.components.SegmentedChoiceRow
import com.example.ui.components.SettingsSectionCard
import com.example.ui.components.SettingsSwitchRow
import com.example.ui.theme.CoralStop
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepNavyBg
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.MidnightVoid
import com.example.ui.theme.NavyCardBorder
import com.example.ui.theme.NavyPillBg
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.UUID

@Composable
fun SettingsScreen(
    initialConfig: AssistantConfig,
    permissions: PermissionSnapshot,
    rawLogs: List<RawLogEntry>,
    onSave: (AssistantConfig) -> Unit,
    onCancel: () -> Unit,
    onRequestAllPermissions: () -> Unit,
    onRequestPermission: (PermissionType) -> Unit,
    onClearLogs: () -> Unit
) {
    BackHandler(onBack = onCancel)

    var draft by remember(initialConfig) { mutableStateOf(initialConfig) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    var newMemoryText by rememberSaveable { mutableStateOf("") }
    var showLogViewer by rememberSaveable { mutableStateOf(false) }

    val quickSuggestions = listOf(
        "সবসময় বন্ধুত্বপূর্ণ বাংলায় উত্তর দেবে",
        "যখন বলব Open YouTube, তখন YouTube Music খুলবে",
        "আমাকে বস বলে ডাকবে"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(colors = listOf(MidnightVoid, DeepNavyBg))
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = TextPrimary
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${draft.assistantName.ifBlank { "Nila" }} Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Voice, Gemini stream, memories & permissions",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("settings_top_cancel_button")
                ) {
                    Text("Cancel", color = TextSecondary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Button(
                    onClick = { onSave(draft) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyanGlow,
                        contentColor = MidnightVoid
                    ),
                    modifier = Modifier.testTag("settings_top_save_button")
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Assistant Identity, Voice & Noise Cancellation
                item {
                    SettingsSectionCard(
                        title = "Voice & Assistant Identity",
                        subtitle = "Wake phrase updates automatically to \"Hey ${draft.assistantName.ifBlank { "Nila" }}\"",
                        icon = Icons.Rounded.RecordVoiceOver
                    ) {
                        OutlinedTextField(
                            value = draft.assistantName,
                            onValueChange = { draft = draft.copy(assistantName = it) },
                            label = { Text("Assistant Name") },
                            placeholder = { Text("Nila") },
                            singleLine = true,
                            colors = nilaTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("assistant_name_input")
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Voice Persona",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VoiceOption.entries.forEach { voice ->
                                val selected = draft.voiceOption == voice
                                Column(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) NavyPillBg else NavySurfaceElevated)
                                        .border(
                                            1.dp,
                                            if (selected) CyanGlow else NavyCardBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { draft = draft.copy(voiceOption = voice) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp)
                                        .testTag("voice_option_${voice.id}")
                                ) {
                                    Text(
                                        text = voice.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selected) CyanBright else TextPrimary
                                    )
                                    Text(
                                        text = voice.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Voice Language",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedChoiceRow(
                            options = listOf(
                                VoiceLanguage.BENGALI to "বাংলা",
                                VoiceLanguage.AUTO to "Auto (Mix)",
                                VoiceLanguage.ENGLISH to "English"
                            ),
                            selected = draft.voiceLanguage,
                            onSelect = { draft = draft.copy(voiceLanguage = it) }
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Noise Cancellation",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedChoiceRow(
                            options = listOf(
                                NoiseCancellationMode.OFF to "Off",
                                NoiseCancellationMode.NORMAL to "Normal",
                                NoiseCancellationMode.STRONG to "Strong"
                            ),
                            selected = draft.noiseCancellation,
                            onSelect = { draft = draft.copy(noiseCancellation = it) }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = draft.noiseCancellation.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }

                // 2. Gemini API Key & Engine Mode
                item {
                    SettingsSectionCard(
                        title = "Gemini API & Live Stream",
                        subtitle = if (draft.geminiApiKey.isBlank()) {
                            "Active: Built-in Firebase AI Logic (zero-key)"
                        } else {
                            "Active: Personal Gemini API Key + Live WebSocket"
                        },
                        icon = Icons.Rounded.Key
                    ) {
                        OutlinedTextField(
                            value = draft.geminiApiKey,
                            onValueChange = { draft = draft.copy(geminiApiKey = it) },
                            label = { Text("Gemini API Key (Optional)") },
                            placeholder = { Text("AIza... (leave blank for built-in AI)") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier.testTag("toggle_api_key_visibility")
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showApiKey) "Hide API Key" else "Show API Key",
                                        tint = CyanGlow
                                    )
                                }
                            },
                            colors = nilaTextFieldColors(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("gemini_api_key_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Stored locally on this device only inside private DataStore preferences. Never uploaded or shared.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                // 3. Memories / Rules
                item {
                    SettingsSectionCard(
                        title = "Memories / Rules",
                        subtitle = "Priority instructions & custom app aliases",
                        icon = Icons.Rounded.Psychology
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newMemoryText,
                                onValueChange = { newMemoryText = it },
                                placeholder = { Text("e.g., When I say open YouTube, open Spotify") },
                                singleLine = true,
                                colors = nilaTextFieldColors(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("new_memory_input")
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    val trimmed = newMemoryText.trim()
                                    if (trimmed.isNotBlank()) {
                                        draft = draft.copy(
                                            memories = draft.memories + MemoryRule(
                                                id = UUID.randomUUID().toString(),
                                                text = trimmed
                                            )
                                        )
                                        newMemoryText = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(CyanGlow)
                                    .testTag("add_memory_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add memory rule",
                                    tint = MidnightVoid
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            quickSuggestions.forEach { suggestion ->
                                Surface(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clickable {
                                            if (draft.memories.none { it.text == suggestion }) {
                                                draft = draft.copy(
                                                    memories = draft.memories + MemoryRule(
                                                        id = UUID.randomUUID().toString(),
                                                        text = suggestion
                                                    )
                                                )
                                            }
                                        },
                                    color = NavyPillBg,
                                    shape = RoundedCornerShape(50),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, NavyCardBorder)
                                ) {
                                    Text(
                                        text = "+ $suggestion",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = CyanBright,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        if (draft.memories.isEmpty()) {
                            Text(
                                text = "No custom rules added yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                draft.memories.forEach { rule ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(NavySurfaceElevated)
                                            .border(1.dp, NavyCardBorder, RoundedCornerShape(14.dp))
                                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = CyanGlow,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = rule.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = {
                                                draft = draft.copy(
                                                    memories = draft.memories.filterNot { it.id == rule.id }
                                                )
                                            },
                                            modifier = Modifier.testTag("delete_memory_${rule.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete rule",
                                                tint = CoralStop
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Smart Auto-Reply
                item {
                    SettingsSectionCard(
                        title = "Smart Auto-Reply",
                        subtitle = "Gemini replies for incoming messaging notifications",
                        icon = Icons.Rounded.MarkChatUnread
                    ) {
                        SettingsSwitchRow(
                            title = "Incoming Message Smart Reply",
                            subtitle = "Draft intelligent Bengali/English replies using Gemini",
                            checked = draft.smartAutoReplyEnabled,
                            onCheckedChange = { draft = draft.copy(smartAutoReplyEnabled = it) }
                        )
                        HorizontalDivider(color = NavyCardBorder.copy(alpha = 0.5f))
                        SettingsSwitchRow(
                            title = "Group Chat Reply",
                            subtitle = "Allow smart replies inside group conversations",
                            checked = draft.groupChatReplyEnabled,
                            onCheckedChange = { draft = draft.copy(groupChatReplyEnabled = it) }
                        )
                        HorizontalDivider(color = NavyCardBorder.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Sending Policy (Calls & Replies)",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        SegmentedChoiceRow(
                            options = listOf(
                                false to "Confirm First",
                                true to "Auto-Send"
                            ),
                            selected = draft.autoSendReplies,
                            onSelect = { draft = draft.copy(autoSendReplies = it) }
                        )
                    }
                }

                // 5. Always-On & Overlay
                item {
                    SettingsSectionCard(
                        title = "Always-On & Floating Bubble",
                        subtitle = "Hands-free standby and cross-app quick launcher",
                        icon = Icons.Rounded.Layers
                    ) {
                        SettingsSwitchRow(
                            title = "Wake-Word Activation",
                            subtitle = "Activate on \"Hey ${draft.assistantName.ifBlank { "Nila" }}\" or direct command",
                            checked = draft.wakeWordEnabled,
                            onCheckedChange = { draft = draft.copy(wakeWordEnabled = it) }
                        )
                        HorizontalDivider(color = NavyCardBorder.copy(alpha = 0.5f))
                        SettingsSwitchRow(
                            title = "Auto-Start After Boot",
                            subtitle = "Keep background voice standby ready after phone restart",
                            checked = draft.autoStartOnBoot,
                            onCheckedChange = { draft = draft.copy(autoStartOnBoot = it) }
                        )
                        HorizontalDivider(color = NavyCardBorder.copy(alpha = 0.5f))
                        SettingsSwitchRow(
                            title = "Floating Assistant Bubble",
                            subtitle = "Draggable Nila orb floating over other apps",
                            checked = draft.floatingBubbleEnabled,
                            onCheckedChange = { enabled ->
                                draft = draft.copy(floatingBubbleEnabled = enabled)
                                if (enabled && !permissions.overlayGranted) {
                                    onRequestPermission(PermissionType.OVERLAY)
                                }
                            }
                        )
                    }
                }

                // 6. System Permissions
                item {
                    SettingsSectionCard(
                        title = "System Permissions",
                        subtitle = "Required for voice, UI control, calls, and smart replies",
                        icon = Icons.Rounded.Security
                    ) {
                        Button(
                            onClick = onRequestAllPermissions,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavyPillBg,
                                contentColor = CyanBright
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .border(1.dp, CyanGlow.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                                .testTag("request_all_permissions_button")
                        ) {
                            Text("Request All Runtime Permissions", fontWeight = FontWeight.SemiBold)
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PermissionStatusRow(
                                title = "Microphone & Notifications",
                                description = "Voice capture & Always-On status indicator",
                                granted = permissions.microphoneGranted && permissions.postNotificationsGranted,
                                onClick = { onRequestPermission(PermissionType.MICROPHONE) }
                            )
                            PermissionStatusRow(
                                title = "Accessibility Service",
                                description = "Inspect UI, scroll, tap buttons, type & send in apps",
                                granted = permissions.accessibilityEnabled,
                                onClick = { onRequestPermission(PermissionType.ACCESSIBILITY) }
                            )
                            PermissionStatusRow(
                                title = "Phone & Call Log",
                                description = "Place voice calls & check recent call history",
                                granted = permissions.phoneGranted && permissions.callLogGranted,
                                onClick = { onRequestPermission(PermissionType.PHONE) }
                            )
                            PermissionStatusRow(
                                title = "Notification Access",
                                description = "Read incoming messages & send Gemini smart replies",
                                granted = permissions.notificationListenerEnabled,
                                onClick = { onRequestPermission(PermissionType.NOTIFICATION_ACCESS) }
                            )
                            PermissionStatusRow(
                                title = "Ignore Battery Optimization",
                                description = "Prevents Android from killing Always-On service",
                                granted = permissions.batteryOptimizationIgnored,
                                onClick = { onRequestPermission(PermissionType.BATTERY_OPTIMIZATION) }
                            )
                            PermissionStatusRow(
                                title = "Display Over Other Apps",
                                description = "Floating Nila assistant bubble overlay",
                                granted = permissions.overlayGranted,
                                onClick = { onRequestPermission(PermissionType.OVERLAY) }
                            )
                            PermissionStatusRow(
                                title = "Optional Document Access",
                                description = if (permissions.optionalDocumentUri.isNullOrBlank()) {
                                    "Zero-permission SAF picker for personal reference files"
                                } else {
                                    "Document linked"
                                },
                                granted = !permissions.optionalDocumentUri.isNullOrBlank(),
                                actionLabel = if (permissions.optionalDocumentUri.isNullOrBlank()) "Choose" else "Linked",
                                onClick = { onRequestPermission(PermissionType.OPTIONAL_FILE_PICKER) }
                            )
                        }
                    }
                }

                // 7. Debug & Connection Log Viewer
                item {
                    SettingsSectionCard(
                        title = "Debug & Diagnostics",
                        subtitle = "Inspect Gemini Live, Firebase AI, and Accessibility events",
                        icon = Icons.Rounded.Terminal
                    ) {
                        SettingsSwitchRow(
                            title = "Show raw connection log in chat",
                            subtitle = "Displays AI engine & action tags inline in the transcript",
                            checked = draft.showRawConnectionLog,
                            onCheckedChange = { draft = draft.copy(showRawConnectionLog = it) }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showLogViewer = !showLogViewer },
                                modifier = Modifier.testTag("toggle_connection_log_viewer")
                            ) {
                                Text(
                                    text = if (showLogViewer) "Hide Connection Log" else "View Connection Log (${rawLogs.size})",
                                    color = CyanBright
                                )
                            }
                            if (rawLogs.isNotEmpty()) {
                                TextButton(onClick = onClearLogs) {
                                    Text("Clear", color = TextSecondary)
                                }
                            }
                        }

                        if (showLogViewer) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 90.dp, max = 220.dp)
                                    .border(1.dp, NavyCardBorder, RoundedCornerShape(14.dp)),
                                color = MidnightVoid,
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (rawLogs.isEmpty()) {
                                        Text(
                                            text = "No diagnostic logs recorded yet.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    } else {
                                        rawLogs.takeLast(18).forEach { entry ->
                                            Text(
                                                text = "[${entry.tag}] ${entry.message}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (entry.isError) CoralStop else EmeraldActive
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Cancel / Save Row
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("settings_bottom_cancel_button")
                        ) {
                            Text("Cancel", color = TextSecondary)
                        }
                        Button(
                            onClick = { onSave(draft) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanGlow,
                                contentColor = MidnightVoid
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("settings_bottom_save_button")
                        ) {
                            Text("Save Settings", fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun nilaTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = CyanGlow,
    unfocusedBorderColor = NavyCardBorder,
    focusedLabelColor = CyanGlow,
    unfocusedLabelColor = TextSecondary,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = CyanGlow
)

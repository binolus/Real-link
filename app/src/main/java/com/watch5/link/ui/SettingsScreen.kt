package com.watch5.link.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watch5.link.R
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.UnitSystem

@Composable
fun SettingsScreen(
    state: Watch5UiState,
    appVersion: String,
    onToggleTheme: () -> Unit,
    onSelectUnits: (UnitSystem) -> Unit,
    onToggleSmartHybrid: () -> Unit,
    onOpenUpdateWindow: () -> Unit,
    onOpenChangelogWindow: () -> Unit,
    onUnlockDeveloperDebug: () -> Unit,
    onOpenDebugInspector: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    var showAboutDialog by remember { mutableStateOf(false) }
    var aboutVersionTaps by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Group 1: Display & Units
        SettingsSection(title = "Display & Units") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DarkMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Dark Mode", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = if (state.darkTheme) "On" else "Off",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = state.darkTheme, onCheckedChange = { onToggleTheme() })
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Straighten,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text("Distance Units", style = MaterialTheme.typography.bodyLarge)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.unitSystem == UnitSystem.METRIC,
                        onClick = { onSelectUnits(UnitSystem.METRIC) },
                        label = { Text("Metric (km)") }
                    )
                    FilterChip(
                        selected = state.unitSystem == UnitSystem.IMPERIAL,
                        onClick = { onSelectUnits(UnitSystem.IMPERIAL) },
                        label = { Text("Imperial (mi)") }
                    )
                }
            }
        }

        // Group 2: Smart Hybrid Background Sync
        SettingsSection(title = "Connection & Sync") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Hybrid Background", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = "Keep BLE alive for alerts; sync health every 2 hours",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = state.smartHybridEnabled,
                    onCheckedChange = { onToggleSmartHybrid() }
                )
            }
        }

        // Group 3: Software Update & Changelog (opens dedicated full-window UpdateScreen)
        SettingsSection(title = "Updates") {
            val hasNewer = state.updateInfo?.isNewer == true
            val updateSubtitle = when {
                state.isCheckingUpdate -> "Checking for updates..."
                hasNewer -> "Version ${state.updateInfo?.versionTag} available"
                state.updateMessage != null -> state.updateMessage
                else -> "Version $appVersion"
            }
            SettingsRow(
                icon = Icons.Outlined.SystemUpdate,
                title = "Software Update",
                subtitle = updateSubtitle,
                badgeText = if (hasNewer) "NEW" else null,
                onClick = onOpenUpdateWindow
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            SettingsRow(
                icon = Icons.Outlined.History,
                title = "Changelog",
                subtitle = "Release timeline and version history",
                onClick = onOpenChangelogWindow
            )
        }

        // Group 4: About & Hidden Developer Tools
        SettingsSection(title = "About") {
            SettingsRow(
                icon = Icons.Outlined.Info,
                title = "About Real-link",
                subtitle = "v$appVersion · Created by binolus",
                onClick = { showAboutDialog = true }
            )

            if (state.developerDebugUnlocked) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                SettingsRow(
                    icon = Icons.Outlined.BugReport,
                    title = "BLE Packet Inspector",
                    subtitle = "Inspect raw TX/RX frames on 0x0AF6 / 0x0AF7",
                    onClick = onOpenDebugInspector
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }

    if (showAboutDialog) {
        AboutRealLinkDialog(
            appVersion = appVersion,
            debugUnlocked = state.developerDebugUnlocked,
            tapCount = aboutVersionTaps,
            onVersionTap = {
                if (!state.developerDebugUnlocked) {
                    aboutVersionTaps++
                    if (aboutVersionTaps >= 7) {
                        onUnlockDeveloperDebug()
                    }
                }
            },
            onOpenUrl = onOpenUrl,
            onOpenDebug = {
                showAboutDialog = false
                onOpenDebugInspector()
            },
            onDismiss = { showAboutDialog = false }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (badgeText != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AboutRealLinkDialog(
    appVersion: String,
    debugUnlocked: Boolean,
    tapCount: Int,
    onVersionTap: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenDebug: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_reallink_mark),
                    contentDescription = "Real-link icon",
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Column {
                    Text("Real-link", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Realme Watch 5 Companion",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onVersionTap)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Version $appVersion", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Created by binolus · Pure Kotlin BLE (VeryFit V2/V3) & Google Health Connect",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!debugUnlocked && tapCount in 3..6) {
                            Text(
                                text = "${7 - tapCount} more tap(s) to unlock BLE Inspector",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                AboutLinkRow(
                    label = "GitHub Repository",
                    subtitle = "github.com/binolus/Real-link",
                    onClick = { onOpenUrl("https://github.com/binolus/Real-link") }
                )
                AboutLinkRow(
                    label = "Releases & Downloads",
                    subtitle = "View all signed APK releases",
                    onClick = { onOpenUrl("https://github.com/binolus/Real-link/releases") }
                )
                AboutLinkRow(
                    label = "Report an Issue",
                    subtitle = "Send feedback or bug reports",
                    onClick = { onOpenUrl("https://github.com/binolus/Real-link/issues") }
                )

                if (debugUnlocked) {
                    OutlinedButton(
                        onClick = onOpenDebug,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open BLE Packet Inspector")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun AboutLinkRow(
    label: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
    }
}

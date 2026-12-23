package com.watch5.link.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.UnitSystem

@Composable
fun SettingsScreen(
    state: Watch5UiState,
    appVersion: String,
    onToggleTheme: () -> Unit,
    onSelectUnits: (UnitSystem) -> Unit,
    onUpdateGithubRepo: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onUnlockDeveloperDebug: () -> Unit,
    onOpenDebugInspector: () -> Unit
) {
    var repoInput by remember(state.githubRepo) { mutableStateOf(state.githubRepo) }
    var aboutTapCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Appearance & Units
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Preferences", style = MaterialTheme.typography.titleMedium)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Dark Theme", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = if (state.darkTheme) "Obsidian dark surface" else "Clean light surface",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = state.darkTheme, onCheckedChange = { onToggleTheme() })
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Text("Distance Units", style = MaterialTheme.typography.bodyLarge)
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

        // GitHub Releases Auto-Update
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("GitHub Auto-Update", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Check signed APK releases directly from your GitHub repository.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = repoInput,
                    onValueChange = {
                        repoInput = it
                        onUpdateGithubRepo(it)
                    },
                    label = { Text("GitHub Repo (owner/repo)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                state.updateMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                val availableUpdate = state.updateInfo?.takeIf { it.isNewer && !it.apkDownloadUrl.isNullOrBlank() }
                if (availableUpdate != null) {
                    if (availableUpdate.releaseNotes.isNotBlank()) {
                        Text(
                            text = availableUpdate.releaseNotes.take(240),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = onDownloadUpdate,
                        enabled = !state.isDownloadingUpdate,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        if (state.isDownloadingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Download & Install ${availableUpdate.versionTag}")
                        }
                    }
                }

                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !state.isCheckingUpdate,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (state.isCheckingUpdate) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Check for Updates")
                    }
                }
            }
        }

        // About Real-link (Tap 7x to unlock hidden BLE Debug Inspector)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    if (!state.developerDebugUnlocked) {
                        aboutTapCount++
                        if (aboutTapCount >= 7) {
                            onUnlockDeveloperDebug()
                        }
                    }
                }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("About Real-link", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Version $appVersion",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = "Companion app for Realme Watch 5 (RMW2501) using pure Kotlin VeryFit V2/V3 BLE protocol and Google Health Connect.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!state.developerDebugUnlocked && aboutTapCount in 3..6) {
                    Text(
                        text = "${7 - aboutTapCount} more tap(s) to unlock BLE Packet Inspector.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (state.developerDebugUnlocked) {
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onOpenDebugInspector,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Open BLE Packet Inspector")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

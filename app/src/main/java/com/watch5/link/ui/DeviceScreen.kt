package com.watch5.link.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.ScannedWatch
import com.watch5.link.ui.theme.RealLinkPalette

@Composable
fun DeviceScreen(
    state: Watch5UiState,
    onRequestBlePermissionsAndScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectWatch: (ScannedWatch) -> Unit,
    onReconnectPaired: () -> Unit,
    onDisconnect: () -> Unit,
    onBind: () -> Unit,
    onSyncTime: () -> Unit,
    onFindWatch: () -> Unit,
    onSyncWeather: () -> Unit,
    onUpdateSchedules: (com.watch5.link.protocol.SmartSchedules) -> Unit,
    onAddAlarm: (Int, Int) -> Unit,
    onToggleAlarm: (Int) -> Unit,
    onRemoveAlarm: (Int) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleAppFilter: (String) -> Unit,
    onSendTestAlert: () -> Unit
) {
    val isScanning = state.connectionState == ConnectionState.SCANNING
    val isConnected = state.connectionState == ConnectionState.CONNECTED
    val connectedColor = if (state.darkTheme) RealLinkPalette.ConnectedDark else RealLinkPalette.ConnectedLight
    var alarmHourInput by remember { mutableStateOf("07") }
    var alarmMinuteInput by remember { mutableStateOf("00") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Watch Visual Hero Card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    WatchSilhouette(
                        connected = isConnected,
                        accent = if (isConnected) connectedColor else MaterialTheme.colorScheme.outline
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.pairedName ?: "Realme Watch 5",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isConnected) "Connected" else state.connectionState.name.lowercase().replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isConnected) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.deviceInfo?.let { info ->
                            Text(
                                text = "FW ${info.firmwareVersion} · ID ${info.deviceId}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        state.batteryPercent?.let { batt ->
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { (batt / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(6.dp)
                                )
                                Text(
                                    text = "$batt%",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isConnected) {
                        OutlinedButton(
                            onClick = onDisconnect,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Disconnect")
                        }
                        Button(
                            onClick = onBind,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Send Bind")
                        }
                    } else {
                        Button(
                            onClick = { if (isScanning) onStopScan() else onRequestBlePermissionsAndScan() },
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text(if (isScanning) "Stop Scan" else "Scan Watch")
                        }
                        if (state.pairedAddress != null) {
                            OutlinedButton(
                                onClick = onReconnectPaired,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text("Reconnect")
                            }
                        }
                    }
                }

                if (!isConnected && state.scannedWatches.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    state.scannedWatches.forEach { watch ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = watch.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (watch.rssi != 0) "${watch.address} · ${watch.rssi} dBm" else watch.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { onConnectWatch(watch) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Connect")
                            }
                        }
                    }
                }
            }
        }

        // Quick Controls
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Quick Controls", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onSyncTime,
                        enabled = isConnected,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Sync Time")
                    }
                    OutlinedButton(
                        onClick = onFindWatch,
                        enabled = isConnected,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Find Watch")
                    }
                }
                OutlinedButton(
                    onClick = onSyncWeather,
                    enabled = !state.isSyncingWeather,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    val weatherLabel = state.weather?.let { "Sync Weather (${it.currentTempC}°C ${it.conditionLabel})" }
                        ?: if (state.isSyncingWeather) "Fetching Weather..." else "Sync Weather to Watch"
                    Text(weatherLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Smart Schedules (DND, Raise-to-Wake, Sedentary, Drink Water)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            val s = state.schedules
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Smart Schedules", style = MaterialTheme.typography.titleMedium)
                ScheduleSwitchRow(
                    title = "Do Not Disturb (22:00 - 07:00)",
                    checked = s.dndEnabled,
                    onCheckedChange = { onUpdateSchedules(s.copy(dndEnabled = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                ScheduleSwitchRow(
                    title = "Raise to Wake",
                    checked = s.raiseToWakeEnabled,
                    onCheckedChange = { onUpdateSchedules(s.copy(raiseToWakeEnabled = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                ScheduleSwitchRow(
                    title = "Sedentary Reminder (60 min)",
                    checked = s.sedentaryEnabled,
                    onCheckedChange = { onUpdateSchedules(s.copy(sedentaryEnabled = it)) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                ScheduleSwitchRow(
                    title = "Drink Water Reminder (90 min)",
                    checked = s.drinkWaterEnabled,
                    onCheckedChange = { onUpdateSchedules(s.copy(drinkWaterEnabled = it)) }
                )
            }
        }

        // Notification Bridge
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("App Notifications", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = if (state.notificationAccessEnabled) {
                        "Forwarding selected app notifications to your watch."
                    } else {
                        "Enable Notification Access in Android Settings to forward alerts."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenNotificationSettings,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (state.notificationAccessEnabled) "Settings" else "Enable Access",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Button(
                        onClick = onSendTestAlert,
                        enabled = isConnected && state.notificationAccessEnabled,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Test Alert", maxLines = 1, softWrap = false)
                    }
                }

                state.appFilters.forEachIndexed { idx, filter ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = filter.enabled,
                            onCheckedChange = { onToggleAppFilter(filter.packageName) }
                        )
                    }
                }
            }
        }

        // Watch Alarms
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Watch Alarms", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = alarmHourInput,
                        onValueChange = { alarmHourInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Hour") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = alarmMinuteInput,
                        onValueChange = { alarmMinuteInput = it.filter(Char::isDigit).take(2) },
                        label = { Text("Min") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val h = (alarmHourInput.toIntOrNull() ?: 7).coerceIn(0, 23)
                            val m = (alarmMinuteInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                            onAddAlarm(h, m)
                        },
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Add")
                    }
                }

                if (state.alarms.isEmpty()) {
                    Text(
                        text = "No alarms set yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.alarms.forEach { alarm ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%02d:%02d".format(alarm.hour, alarm.minute),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = alarm.enabled,
                                    onCheckedChange = { onToggleAlarm(alarm.id) }
                                )
                                TextButton(
                                    onClick = { onRemoveAlarm(alarm.id) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Delete")
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun ScheduleSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun WatchSilhouette(connected: Boolean, accent: androidx.compose.ui.graphics.Color) {
    val bodyColor = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Top & bottom strap stubs
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(size.width * 0.28f, 2f),
                size = Size(size.width * 0.44f, size.height - 4f),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            // Square AMOLED watch body (Realme Watch 5 1.97" rectangular case)
            drawRoundRect(
                color = bodyColor,
                topLeft = Offset(size.width * 0.14f, size.height * 0.14f),
                size = Size(size.width * 0.72f, size.height * 0.72f),
                cornerRadius = CornerRadius(12.dp.toPx())
            )
            drawRoundRect(
                color = accent,
                topLeft = Offset(size.width * 0.14f, size.height * 0.14f),
                size = Size(size.width * 0.72f, size.height * 0.72f),
                cornerRadius = CornerRadius(12.dp.toPx()),
                style = Stroke(width = if (connected) 2.5.dp.toPx() else 1.5.dp.toPx())
            )
        }
    }
}

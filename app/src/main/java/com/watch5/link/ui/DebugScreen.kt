package com.watch5.link.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.PacketDirection
import com.watch5.link.ui.theme.RealLinkPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun DebugScreen(
    state: Watch5UiState,
    onSendDeviceInfo: () -> Unit,
    onSyncWatch: () -> Unit,
    onSendCustomHex: (String, Boolean) -> Boolean,
    onClearLog: () -> Unit
) {
    val isConnected = state.connectionState == ConnectionState.CONNECTED
    var hexInput by remember { mutableStateOf("02 01 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00") }
    var useHealthChannel by remember { mutableStateOf(false) }
    var hexError by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("BLE Packet Inspector", style = MaterialTheme.typography.titleMedium)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !useHealthChannel,
                        onClick = { useHealthChannel = false },
                        label = { Text("0x0AF6 Normal") }
                    )
                    FilterChip(
                        selected = useHealthChannel,
                        onClick = { useHealthChannel = true },
                        label = { Text("0x0AF1 Health V3") }
                    )
                }

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = {
                        hexInput = it
                        hexError = null
                    },
                    label = { Text("Raw Hex Payload") },
                    singleLine = true,
                    isError = hexError != null,
                    supportingText = hexError?.let { msg -> { Text(msg) } },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val ok = onSendCustomHex(hexInput, useHealthChannel)
                            if (!ok) hexError = "Enter an even number of valid hex digits."
                        },
                        enabled = isConnected,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Send Hex")
                    }
                    OutlinedButton(
                        onClick = onSendDeviceInfo,
                        enabled = isConnected,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("02 01")
                    }
                    OutlinedButton(
                        onClick = onSyncWatch,
                        enabled = isConnected,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("V3 Sync")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TX / RX Log (${state.packetLog.size})",
                style = MaterialTheme.typography.titleMedium
            )
            TextButton(
                onClick = onClearLog,
                enabled = state.packetLog.isNotEmpty(),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Clear")
            }
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (state.packetLog.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "No BLE packets captured yet.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Connect to your Realme Watch 5 to inspect live 0x0AF6/0x0AF7 and 0x0AF1/0x0AF2 traffic.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                val fmt = remember {
                    DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
                }
                LazyColumn(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    items(state.packetLog) { entry ->
                        val dirColor = if (entry.direction == PacketDirection.TX) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            if (state.darkTheme) RealLinkPalette.ConnectedDark else RealLinkPalette.ConnectedLight
                        }
                        Column(modifier = Modifier.padding(vertical = 8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${entry.direction} ${entry.channel} ${entry.note}".trim(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = dirColor
                                )
                                Text(
                                    text = fmt.format(Instant.ofEpochMilli(entry.timestampMs)),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = entry.hexString,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
    }
}

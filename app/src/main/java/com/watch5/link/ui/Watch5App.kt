package com.watch5.link.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ScannedWatch
import com.watch5.link.protocol.SmartSchedules
import com.watch5.link.protocol.UnitSystem
import com.watch5.link.protocol.UserProfile

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Watch5App(
    state: Watch5UiState,
    appVersion: String,
    onToggleTheme: () -> Unit,
    onSelectUnits: (UnitSystem) -> Unit,
    onToggleSmartHybrid: () -> Unit,
    onRequestBlePermissionsAndScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectWatch: (ScannedWatch) -> Unit,
    onReconnectPaired: () -> Unit,
    onDisconnect: () -> Unit,
    onBind: () -> Unit,
    onSyncWatch: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onRequestHealthPermissions: () -> Unit,
    onSyncTime: () -> Unit,
    onFindWatch: () -> Unit,
    onSyncWeather: () -> Unit,
    onUpdateSchedules: (SmartSchedules) -> Unit,
    onAutoSaveProfile: (UserProfile) -> Unit,
    onSaveProfile: (UserProfile) -> Unit,
    onPickAvatar: (android.net.Uri) -> Unit,
    onAddAlarm: (Int, Int) -> Unit,
    onToggleAlarm: (Int) -> Unit,
    onRemoveAlarm: (Int) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onToggleAppFilter: (String) -> Unit,
    onSendTestAlert: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onUnlockDeveloperDebug: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onSendDeviceInfo: () -> Unit,
    onSendCustomHex: (String, Boolean) -> Boolean,
    onClearLog: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showDebugInspector by remember { mutableStateOf(false) }
    var showUpdateWindow by remember { mutableStateOf(false) }
    val tabTitles = listOf("Real-link", "Device", "Profile", "Settings")

    // Smart Back navigation: sub-screens -> Settings, other tabs -> Health dashboard -> exit
    BackHandler(enabled = showUpdateWindow || showDebugInspector || selectedTab != 0) {
        when {
            showUpdateWindow -> showUpdateWindow = false
            showDebugInspector -> showDebugInspector = false
            selectedTab != 0 -> selectedTab = 0
        }
    }

    // Dedicated full-window Morphe-style Update & Changelog screen
    if (showUpdateWindow) {
        UpdateScreen(
            state = state,
            appVersion = appVersion,
            onRetry = onCheckForUpdates,
            onDownload = onDownloadUpdate,
            onBack = { showUpdateWindow = false }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (showDebugInspector) "BLE Inspector" else tabTitles[selectedTab],
                        style = MaterialTheme.typography.headlineMedium
                    )
                },
                navigationIcon = {
                    if (showDebugInspector) {
                        IconButton(onClick = { showDebugInspector = false }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back to Settings"
                            )
                        }
                    }
                },
                actions = {
                    if (!showDebugInspector && selectedTab == 0) {
                        IconButton(onClick = onToggleTheme) {
                            Icon(
                                imageVector = if (state.darkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (state.darkTheme) "Switch to light mode" else "Switch to dark mode"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            if (!showDebugInspector) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = { Icon(Icons.Outlined.FavoriteBorder, contentDescription = "Health") },
                        label = { Text("Health") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Outlined.Watch, contentDescription = "Device") },
                        label = { Text("Device") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Outlined.PersonOutline, contentDescription = "Profile") },
                        label = { Text("Profile") }
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Outlined.Settings, contentDescription = "Settings") },
                        label = { Text("Settings") }
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            if (showDebugInspector) {
                DebugScreen(
                    state = state,
                    onSendDeviceInfo = onSendDeviceInfo,
                    onSyncWatch = onSyncWatch,
                    onSendCustomHex = onSendCustomHex,
                    onClearLog = onClearLog
                )
            } else {
                when (selectedTab) {
                    0 -> HealthScreen(
                        state = state,
                        onOpenDeviceTab = { selectedTab = 1 },
                        onSyncWatch = onSyncWatch,
                        onSyncHealthConnect = onSyncHealthConnect,
                        onRequestHealthPermissions = onRequestHealthPermissions
                    )
                    1 -> DeviceScreen(
                        state = state,
                        onRequestBlePermissionsAndScan = onRequestBlePermissionsAndScan,
                        onStopScan = onStopScan,
                        onConnectWatch = onConnectWatch,
                        onReconnectPaired = onReconnectPaired,
                        onDisconnect = onDisconnect,
                        onBind = onBind,
                        onSyncTime = onSyncTime,
                        onFindWatch = onFindWatch,
                        onSyncWeather = onSyncWeather,
                        onUpdateSchedules = onUpdateSchedules,
                        onAddAlarm = onAddAlarm,
                        onToggleAlarm = onToggleAlarm,
                        onRemoveAlarm = onRemoveAlarm,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onToggleAppFilter = onToggleAppFilter,
                        onSendTestAlert = onSendTestAlert
                    )
                    2 -> ProfileScreen(
                        state = state,
                        onAutoSaveProfile = onAutoSaveProfile,
                        onSaveProfile = onSaveProfile,
                        onPickAvatar = onPickAvatar
                    )
                    3 -> SettingsScreen(
                        state = state,
                        appVersion = appVersion,
                        onToggleTheme = onToggleTheme,
                        onSelectUnits = onSelectUnits,
                        onToggleSmartHybrid = onToggleSmartHybrid,
                        onOpenUpdateWindow = {
                            showUpdateWindow = true
                            onCheckForUpdates()
                        },
                        onOpenChangelogWindow = {
                            showUpdateWindow = true
                            if (state.releaseHistory.isEmpty()) {
                                onCheckForUpdates()
                            }
                        },
                        onUnlockDeveloperDebug = onUnlockDeveloperDebug,
                        onOpenDebugInspector = { showDebugInspector = true },
                        onOpenUrl = onOpenUrl
                    )
                }
            }
        }
    }
}

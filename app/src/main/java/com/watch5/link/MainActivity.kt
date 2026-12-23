package com.watch5.link

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.lifecycleScope
import com.watch5.link.data.Watch5Repository
import com.watch5.link.ui.Watch5App
import com.watch5.link.ui.theme.Watch5Theme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var repository: Watch5Repository

    private val blePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) {
            repository.startScan()
        }
    }

    private val healthPermissionLauncher = registerForActivityResult(
        PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        repository.refreshSystemStatuses(
            healthConnectGranted = granted.containsAll(repository.healthConnect.requiredPermissions)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        repository = Watch5Repository.getInstance(this)
        val appVersion = runCatching {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "0.1.0"
        }.getOrDefault("0.1.0")

        setContent {
            val uiState by repository.state.collectAsState()
            Watch5Theme(darkTheme = uiState.darkTheme) {
                Watch5App(
                    state = uiState,
                    appVersion = appVersion,
                    onToggleTheme = { repository.toggleDarkTheme() },
                    onSelectUnits = { repository.setUnitSystem(it) },
                    onToggleSmartHybrid = { repository.toggleSmartHybrid() },
                    onRequestBlePermissionsAndScan = { requestBlePermissionsAndScan() },
                    onStopScan = { repository.stopScan() },
                    onConnectWatch = { repository.connectAndRemember(it) },
                    onReconnectPaired = { repository.reconnectPaired() },
                    onDisconnect = { repository.disconnect() },
                    onBind = { repository.sendBind() },
                    onSyncWatch = { repository.syncWatchNow() },
                    onSyncHealthConnect = { lifecycleScope.launch { repository.syncToHealthConnect() } },
                    onRequestHealthPermissions = {
                        healthPermissionLauncher.launch(repository.healthConnect.requiredPermissions)
                    },
                    onSyncTime = { repository.syncTime() },
                    onFindWatch = { repository.findWatch() },
                    onSyncWeather = { lifecycleScope.launch { repository.syncWeatherToWatch() } },
                    onUpdateSchedules = { repository.updateSchedules(it) },
                    onAutoSaveProfile = { repository.saveProfileLocal(it) },
                    onSaveProfile = { repository.updateProfile(it) },
                    onPickAvatar = { repository.saveAvatarFromUri(it) },
                    onAddAlarm = { h, m -> repository.addAlarm(h, m) },
                    onToggleAlarm = { repository.toggleAlarm(it) },
                    onRemoveAlarm = { repository.removeAlarm(it) },
                    onOpenNotificationSettings = {
                        startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    },
                    onToggleAppFilter = { repository.toggleAppFilter(it) },
                    onSendTestAlert = { repository.sendTestNotification() },
                    onCheckForUpdates = { lifecycleScope.launch { repository.checkForUpdates(appVersion) } },
                    onDownloadUpdate = { lifecycleScope.launch { repository.downloadAndInstallLatestUpdate() } },
                    onUnlockDeveloperDebug = { repository.unlockDeveloperDebug() },
                    onOpenUrl = { url ->
                        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    onSendDeviceInfo = { repository.sendGetDeviceInfo() },
                    onSendCustomHex = { hex, health -> repository.sendCustomHex(hex, health) },
                    onClearLog = { repository.clearPacketLog() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        repository.loadSystemDevices()
        if (hasBleConnectPermission()) {
            repository.autoReconnectIfPossible()
        }
        lifecycleScope.launch {
            val granted = repository.healthConnect.hasAllPermissions()
            repository.refreshSystemStatuses(healthConnectGranted = granted)
        }
    }

    private fun hasBleConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestBlePermissionsAndScan() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        blePermissionLauncher.launch(perms)
    }
}

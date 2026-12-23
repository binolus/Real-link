package com.watch5.link.data

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.media.RingtoneManager
import android.provider.Settings
import android.view.KeyEvent
import com.watch5.link.ble.Watch5BleClient
import com.watch5.link.health.HealthConnectManager
import com.watch5.link.health.HealthConnectStatus
import com.watch5.link.notifications.WatchNotificationService
import com.watch5.link.protocol.AppNotificationFilter
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.DailyHealthRecord
import com.watch5.link.protocol.LiveHealthSnapshot
import com.watch5.link.protocol.PacketLogEntry
import com.watch5.link.protocol.ReleaseEntry
import com.watch5.link.protocol.ScannedWatch
import com.watch5.link.protocol.SmartSchedules
import com.watch5.link.protocol.UnitSystem
import com.watch5.link.protocol.UpdateInfo
import com.watch5.link.protocol.UserProfile
import com.watch5.link.protocol.VeryFitCodec
import com.watch5.link.protocol.Watch5Uuids
import com.watch5.link.protocol.WatchAlarm
import com.watch5.link.protocol.WatchDeviceInfo
import com.watch5.link.protocol.WorkoutRecord
import com.watch5.link.service.Watch5KeepAliveService
import com.watch5.link.update.GitHubUpdateChecker
import com.watch5.link.weather.WeatherSnapshot
import com.watch5.link.weather.WeatherSyncClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.util.UUID

data class Watch5UiState(
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val pairedAddress: String? = null,
    val pairedName: String? = null,
    val scannedWatches: List<ScannedWatch> = emptyList(),
    val deviceInfo: WatchDeviceInfo? = null,
    val batteryPercent: Int? = null,
    val health: LiveHealthSnapshot = LiveHealthSnapshot(),
    val dailyHistory: List<DailyHealthRecord> = emptyList(),
    val workouts: List<WorkoutRecord> = emptyList(),
    val isSyncingWatch: Boolean = false,
    val isSyncingHealthConnect: Boolean = false,
    val healthConnectStatus: HealthConnectStatus = HealthConnectStatus.UNAVAILABLE,
    val healthConnectGranted: Boolean = false,
    val lastHealthSyncMessage: String? = null,
    val profile: UserProfile = UserProfile(),
    val schedules: SmartSchedules = SmartSchedules(),
    val smartHybridEnabled: Boolean = false,
    val weather: WeatherSnapshot? = null,
    val isSyncingWeather: Boolean = false,
    val unitSystem: UnitSystem = UnitSystem.METRIC,
    val alarms: List<WatchAlarm> = emptyList(),
    val notificationAccessEnabled: Boolean = false,
    val appFilters: List<AppNotificationFilter> = defaultFilters(),
    val packetLog: List<PacketLogEntry> = emptyList(),
    val darkTheme: Boolean = true,
    val developerDebugUnlocked: Boolean = false,
    val githubRepo: String = "binolus/Real-link",
    val isCheckingUpdate: Boolean = false,
    val isDownloadingUpdate: Boolean = false,
    val downloadProgressBytes: Long = 0L,
    val downloadTotalBytes: Long = 0L,
    val updateInstallTriggered: Boolean = false,
    val updateInfo: UpdateInfo? = null,
    val releaseHistory: List<ReleaseEntry> = emptyList(),
    val updateMessage: String? = null,
    val updateError: String? = null
)

private fun defaultFilters(): List<AppNotificationFilter> = listOf(
    AppNotificationFilter("com.whatsapp", "WhatsApp", true),
    AppNotificationFilter("com.google.android.dialer", "Phone Calls", true),
    AppNotificationFilter("com.google.android.apps.messaging", "Messages", true),
    AppNotificationFilter("org.telegram.messenger", "Telegram", true),
    AppNotificationFilter("com.instagram.android", "Instagram", false),
    AppNotificationFilter("com.google.android.gm", "Gmail", false)
)

class Watch5Repository private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences("watch5_link_prefs", Context.MODE_PRIVATE)
    private val historyDb = Watch5HistoryDb(context)
    val healthConnect = HealthConnectManager(context)
    private val updateChecker = GitHubUpdateChecker(context)

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<Watch5UiState> = _state.asStateFlow()

    private var v3Seq = 1
    private val v3Buffer = ByteArrayOutputStream()
    private var v3ExpectedLen: Int? = null
    private var userManuallyDisconnected = false

    private val bleClient = Watch5BleClient(
        context = context,
        onStateChanged = { connState, err ->
            _state.update {
                it.copy(
                    connectionState = connState,
                    errorMessage = err,
                    isSyncingWatch = if (connState != ConnectionState.CONNECTED) false else it.isSyncingWatch
                )
            }
            if (connState == ConnectionState.CONNECTED) {
                sendGetDeviceInfo()
                syncTime()
                syncWatchNow()
            }
        },
        onDeviceFound = { watch ->
            _state.update { current ->
                val updated = current.scannedWatches.filterNot { it.address == watch.address } + watch
                current.copy(scannedWatches = updated.sortedByDescending { it.rssi })
            }
        },
        onPacketReceived = { uuid, bytes ->
            handleIncomingPacket(uuid, bytes)
        },
        onPacketLogged = { entry ->
            _state.update { current ->
                current.copy(packetLog = (listOf(entry) + current.packetLog).take(150))
            }
        },
        onBatteryRead = { level ->
            _state.update { it.copy(batteryPercent = level) }
        }
    )

    private fun loadInitialState(): Watch5UiState {
        val pairedAddress = prefs.getString("paired_address", null)
        val pairedName = prefs.getString("paired_name", null)
            ?.replace(" (OS GATT)", "")
            ?.replace(" (Paired)", "")
        val darkTheme = prefs.getBoolean("dark_theme", true)
        val smartHybrid = prefs.getBoolean("smart_hybrid", false)
        val schedules = SmartSchedules(
            dndEnabled = prefs.getBoolean("sched_dnd", false),
            raiseToWakeEnabled = prefs.getBoolean("sched_rtw", true),
            sedentaryEnabled = prefs.getBoolean("sched_sedentary", false),
            drinkWaterEnabled = prefs.getBoolean("sched_water", false)
        )
        val debugUnlocked = prefs.getBoolean("debug_unlocked", false)
        val githubRepo = prefs.getString("github_repo", "binolus/Real-link") ?: "binolus/Real-link"
        val unitSystem = if (prefs.getString("unit_system", "METRIC") == "IMPERIAL") {
            UnitSystem.IMPERIAL
        } else {
            UnitSystem.METRIC
        }
        val profile = UserProfile(
            displayName = prefs.getString("profile_name", "User") ?: "User",
            genderMale = prefs.getBoolean("profile_male", true),
            heightCm = prefs.getInt("profile_height", 170),
            weightKg = prefs.getInt("profile_weight", 65),
            birthYear = prefs.getInt("profile_birth_year", 1998),
            birthMonth = prefs.getInt("profile_birth_month", 1),
            birthDay = prefs.getInt("profile_birth_day", 1),
            stepGoal = prefs.getInt("step_goal", 8000),
            calorieGoalKcal = prefs.getInt("calorie_goal", 400),
            avatarPath = prefs.getString("profile_avatar_path", null)?.takeIf { java.io.File(it).exists() }
        )
        val savedSteps = prefs.getInt("last_steps", -1).takeIf { it >= 0 }
        val savedHr = prefs.getInt("last_hr", -1).takeIf { it >= 30 }
        val savedDist = prefs.getInt("last_dist", -1).takeIf { it >= 0 }
        val savedActive = prefs.getInt("last_active_min", -1).takeIf { it >= 0 }
        val savedCal = prefs.getInt("last_cal", -1).takeIf { it >= 0 }
        val savedTs = prefs.getLong("last_updated_ms", 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)
        val filters = defaultFilters().map { f ->
            f.copy(enabled = prefs.getBoolean("filter_${f.packageName}", f.enabled))
        }
        val initialHealth = LiveHealthSnapshot(
            steps = savedSteps,
            heartRateBpm = savedHr,
            distanceMeters = savedDist,
            activeMinutes = savedActive,
            caloriesKcal = savedCal,
            updatedAt = savedTs
        )
        if (initialHealth.hasAnyMetric) {
            runCatching { historyDb.upsertTodaySnapshot(initialHealth) }
        }
        val dailyHistory = runCatching { historyDb.getRecentDailyHistory(30) }.getOrDefault(emptyList())
        val workouts = runCatching { historyDb.getRecentWorkouts(20) }.getOrDefault(emptyList())
        return Watch5UiState(
            pairedAddress = pairedAddress,
            pairedName = pairedName,
            profile = profile,
            schedules = schedules,
            smartHybridEnabled = smartHybrid,
            unitSystem = unitSystem,
            darkTheme = darkTheme,
            developerDebugUnlocked = debugUnlocked,
            githubRepo = githubRepo,
            appFilters = filters,
            health = initialHealth,
            dailyHistory = dailyHistory,
            workouts = workouts,
            healthConnectStatus = healthConnect.checkStatus(),
            notificationAccessEnabled = isNotificationListenerEnabled()
        )
    }

    private fun persistHealth(h: LiveHealthSnapshot) {
        prefs.edit().apply {
            h.steps?.let { putInt("last_steps", it) }
            h.heartRateBpm?.let { putInt("last_hr", it) }
            h.distanceMeters?.let { putInt("last_dist", it) }
            h.activeMinutes?.let { putInt("last_active_min", it) }
            h.caloriesKcal?.let { putInt("last_cal", it) }
            h.updatedAt?.let { putLong("last_updated_ms", it.toEpochMilli()) }
        }.apply()
        runCatching {
            historyDb.upsertTodaySnapshot(h)
            val refreshed = historyDb.getRecentDailyHistory(30)
            _state.update { it.copy(dailyHistory = refreshed) }
        }
    }

    fun refreshSystemStatuses(healthConnectGranted: Boolean) {
        _state.update {
            it.copy(
                healthConnectStatus = healthConnect.checkStatus(),
                healthConnectGranted = healthConnectGranted,
                notificationAccessEnabled = isNotificationListenerEnabled()
            )
        }
    }

    fun toggleDarkTheme() {
        val next = !_state.value.darkTheme
        prefs.edit().putBoolean("dark_theme", next).apply()
        _state.update { it.copy(darkTheme = next) }
    }

    fun setUnitSystem(unit: UnitSystem) {
        prefs.edit().putString("unit_system", unit.name).apply()
        _state.update { it.copy(unitSystem = unit) }
    }

    fun toggleSmartHybrid() {
        val next = !_state.value.smartHybridEnabled
        prefs.edit().putBoolean("smart_hybrid", next).apply()
        _state.update { it.copy(smartHybridEnabled = next) }
        if (next) {
            Watch5KeepAliveService.start(context)
        } else {
            Watch5KeepAliveService.stop(context)
        }
    }

    suspend fun syncWeatherToWatch() {
        _state.update { it.copy(isSyncingWeather = true) }
        val res = WeatherSyncClient.fetchCurrentWeather()
        res.fold(
            onSuccess = { snap ->
                _state.update { it.copy(isSyncingWeather = false, weather = snap, statusBanner = "Weather synced: ${snap.currentTempC}°C ${snap.conditionLabel}") }
                if (_state.value.connectionState == ConnectionState.CONNECTED) {
                    val vType = WeatherSyncClient.wmoToVeryFitType(snap.wmoCode)
                    writeNormal(VeryFitCodec.setWeather(snap.currentTempC, snap.maxTempC, snap.minTempC, vType), "V2 Weather")
                }
            },
            onFailure = { err ->
                _state.update { it.copy(isSyncingWeather = false, errorMessage = err.message ?: "Weather sync failed") }
            }
        )
    }

    fun updateSchedules(next: SmartSchedules) {
        prefs.edit()
            .putBoolean("sched_dnd", next.dndEnabled)
            .putBoolean("sched_rtw", next.raiseToWakeEnabled)
            .putBoolean("sched_sedentary", next.sedentaryEnabled)
            .putBoolean("sched_water", next.drinkWaterEnabled)
            .apply()
        _state.update { it.copy(schedules = next) }
        if (_state.value.connectionState == ConnectionState.CONNECTED) {
            writeNormal(VeryFitCodec.setDoNotDisturb(next.dndEnabled, next.dndStartHour, next.dndEndHour), "V2 DND")
            writeNormal(VeryFitCodec.setRaiseToWake(next.raiseToWakeEnabled), "V2 RaiseToWake")
            writeNormal(VeryFitCodec.setSedentaryReminder(next.sedentaryEnabled, next.sedentaryIntervalMin), "V2 Sedentary")
            writeNormal(VeryFitCodec.setDrinkWaterReminder(next.drinkWaterEnabled, next.drinkWaterIntervalMin), "V2 DrinkWater")
        }
    }

    fun unlockDeveloperDebug() {
        prefs.edit().putBoolean("debug_unlocked", true).apply()
        _state.update { it.copy(developerDebugUnlocked = true, statusBanner = "Developer BLE Inspector unlocked") }
    }

    fun updateGithubRepo(slug: String) {
        val clean = slug.trim()
        prefs.edit().putString("github_repo", clean).apply()
        _state.update { it.copy(githubRepo = clean, updateMessage = null) }
    }

    suspend fun checkForUpdates(currentVersion: String) {
        _state.update { it.copy(isCheckingUpdate = true, updateError = null, updateMessage = null, updateInstallTriggered = false) }
        val result = updateChecker.fetchReleases(_state.value.githubRepo, currentVersion)
        _state.update { current ->
            result.fold(
                onSuccess = { (info, history) ->
                    val msg = when {
                        info == null -> "No releases published yet"
                        info.isNewer -> "Update ${info.versionTag} available"
                        else -> "Up to date (v$currentVersion)"
                    }
                    current.copy(
                        isCheckingUpdate = false,
                        updateInfo = info,
                        releaseHistory = history,
                        updateMessage = msg,
                        updateError = null
                    )
                },
                onFailure = { err ->
                    current.copy(
                        isCheckingUpdate = false,
                        updateError = err.message ?: "Could not check for updates",
                        updateMessage = null
                    )
                }
            )
        }
    }

    suspend fun downloadAndInstallLatestUpdate() {
        val info = _state.value.updateInfo
        val url = info?.apkDownloadUrl ?: run {
            _state.update { it.copy(updateError = "No APK asset found in the latest release") }
            return
        }
        _state.update {
            it.copy(
                isDownloadingUpdate = true,
                downloadProgressBytes = 0L,
                downloadTotalBytes = info.apkSizeBytes,
                updateError = null,
                updateInstallTriggered = false
            )
        }
        val res = updateChecker.downloadAndTriggerInstall(
            apkUrl = url,
            expectedBytes = info.apkSizeBytes,
            onProgress = { downloaded, total ->
                _state.update { it.copy(downloadProgressBytes = downloaded, downloadTotalBytes = total) }
            }
        )
        _state.update { current ->
            res.fold(
                onSuccess = {
                    current.copy(
                        isDownloadingUpdate = false,
                        updateInstallTriggered = true,
                        updateMessage = "Installer opened. Confirm update on screen."
                    )
                },
                onFailure = { err ->
                    current.copy(
                        isDownloadingUpdate = false,
                        updateError = err.message ?: "Download failed"
                    )
                }
            )
        }
    }

    fun startScan() {
        val systemDevices = bleClient.getKnownSystemDevices()
        _state.update { it.copy(scannedWatches = systemDevices, errorMessage = null) }
        bleClient.startScan()
    }

    fun loadSystemDevices() {
        val systemDevices = bleClient.getKnownSystemDevices()
        if (systemDevices.isNotEmpty()) {
            _state.update { current ->
                val merged = (systemDevices + current.scannedWatches).distinctBy { it.address }
                current.copy(scannedWatches = merged)
            }
        }
    }

    fun stopScan() = bleClient.stopScan()

    fun connectAndRemember(watch: ScannedWatch) {
        userManuallyDisconnected = false
        val cleanName = watch.name.replace(" (OS GATT)", "").replace(" (Paired)", "")
        prefs.edit()
            .putString("paired_address", watch.address)
            .putString("paired_name", cleanName)
            .apply()
        _state.update {
            it.copy(pairedAddress = watch.address, pairedName = cleanName, errorMessage = null)
        }
        bleClient.connect(watch.address)
    }

    fun reconnectPaired() {
        userManuallyDisconnected = false
        val address = _state.value.pairedAddress ?: return
        bleClient.connect(address)
    }

    fun autoReconnectIfPossible() {
        if (userManuallyDisconnected) return
        val s = _state.value
        val address = s.pairedAddress ?: return
        if (s.connectionState != ConnectionState.DISCONNECTED && s.connectionState != ConnectionState.ERROR) return
        if (!bleClient.isBluetoothEnabled()) return
        bleClient.connect(address)
    }

    fun disconnect() {
        userManuallyDisconnected = true
        bleClient.disconnect()
    }

    private fun writeNormal(plainFrame: ByteArray, note: String) {
        val encoded = VeryFitCodec.applyXorMask(plainFrame)
        bleClient.enqueueWrite(Watch5Uuids.CHAR_NORMAL_WRITE, encoded, "$note (XOR57)")
    }

    private fun writeHealth(plainFrame: ByteArray, note: String) {
        val maxChunk = (bleClient.negotiatedMtu - 3).coerceAtLeast(20)
        val chunks = VeryFitCodec.splitV3ForMtu(plainFrame, maxChunk)
        chunks.forEachIndexed { idx, chunk ->
            val encoded = VeryFitCodec.applyXorMask(chunk)
            val label = if (chunks.size > 1) "$note #${idx + 1}/${chunks.size}" else note
            bleClient.enqueueWrite(Watch5Uuids.CHAR_NORMAL_WRITE, encoded, "$label (V3 XOR57)")
        }
    }

    fun sendBind() = writeNormal(VeryFitCodec.requestBind(), "V2 Bind")

    fun sendGetDeviceInfo() = writeNormal(VeryFitCodec.getDeviceInfo(), "V2 Device Info")

    fun syncTime() {
        writeNormal(VeryFitCodec.setTime(), "V2 Set Time")
        _state.update { it.copy(statusBanner = "Watch time synced") }
    }

    fun findWatch() {
        writeNormal(VeryFitCodec.findWatch(true), "V2 Find Watch")
        _state.update { it.copy(statusBanner = "Find Watch vibration sent") }
    }

    fun saveProfileLocal(profile: UserProfile) {
        val clean = profile.copy(
            displayName = profile.displayName.trim().ifBlank { "User" },
            heightCm = profile.heightCm.coerceIn(100, 230),
            weightKg = profile.weightKg.coerceIn(20, 250),
            birthYear = profile.birthYear.coerceIn(1920, 2025),
            stepGoal = profile.stepGoal.coerceIn(1000, 100000),
            calorieGoalKcal = profile.calorieGoalKcal.coerceIn(100, 5000)
        )
        prefs.edit()
            .putString("profile_name", clean.displayName)
            .putBoolean("profile_male", clean.genderMale)
            .putInt("profile_height", clean.heightCm)
            .putInt("profile_weight", clean.weightKg)
            .putInt("profile_birth_year", clean.birthYear)
            .putInt("profile_birth_month", clean.birthMonth)
            .putInt("profile_birth_day", clean.birthDay)
            .putInt("step_goal", clean.stepGoal)
            .putInt("calorie_goal", clean.calorieGoalKcal)
            .apply()
        _state.update { it.copy(profile = clean) }
    }

    fun updateProfile(profile: UserProfile) {
        saveProfileLocal(profile)
        val saved = _state.value.profile
        if (_state.value.connectionState == ConnectionState.CONNECTED) {
            writeNormal(VeryFitCodec.setUserProfile(saved), "V2 User Profile")
            writeNormal(VeryFitCodec.setStepGoal(saved.stepGoal), "V2 Step Goal")
            _state.update { it.copy(statusBanner = "Profile saved & synced to watch") }
        } else {
            _state.update { it.copy(statusBanner = "Profile saved") }
        }
    }

    fun saveAvatarFromUri(uri: android.net.Uri) {
        runCatching {
            val outFile = java.io.File(context.filesDir, "profile_avatar.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val rawBmp = android.graphics.BitmapFactory.decodeStream(input) ?: return
                val size = minOf(rawBmp.width, rawBmp.height)
                val x = (rawBmp.width - size) / 2
                val y = (rawBmp.height - size) / 2
                val cropped = android.graphics.Bitmap.createBitmap(rawBmp, x, y, size, size)
                val scaled = android.graphics.Bitmap.createScaledBitmap(cropped, 256, 256, true)
                outFile.outputStream().use { out ->
                    scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, out)
                }
                if (cropped != rawBmp) cropped.recycle()
                if (scaled != cropped) scaled.recycle()
                rawBmp.recycle()
            }
            val path = outFile.absolutePath
            prefs.edit().putString("profile_avatar_path", path).apply()
            _state.update { it.copy(profile = it.profile.copy(avatarPath = path), statusBanner = "Profile photo updated") }
        }
    }

    fun addAlarm(hour: Int, minute: Int) {
        val nextId = (_state.value.alarms.maxOfOrNull { it.id } ?: 0) + 1
        val alarm = WatchAlarm(id = nextId, hour = hour, minute = minute, enabled = true)
        _state.update { it.copy(alarms = it.alarms + alarm) }
        if (_state.value.connectionState == ConnectionState.CONNECTED) {
            writeNormal(VeryFitCodec.setAlarm(alarm), "V2 Add Alarm")
        }
    }

    fun toggleAlarm(id: Int) {
        var target: WatchAlarm? = null
        _state.update { current ->
            val updated = current.alarms.map { a ->
                if (a.id == id) {
                    val toggled = a.copy(enabled = !a.enabled)
                    target = toggled
                    toggled
                } else a
            }
            current.copy(alarms = updated)
        }
        target?.let { alarm ->
            if (_state.value.connectionState == ConnectionState.CONNECTED) {
                writeNormal(VeryFitCodec.setAlarm(alarm), "V2 Toggle Alarm")
            }
        }
    }

    fun removeAlarm(id: Int) {
        val existing = _state.value.alarms.find { it.id == id } ?: return
        _state.update { it.copy(alarms = it.alarms.filterNot { a -> a.id == id }) }
        if (_state.value.connectionState == ConnectionState.CONNECTED) {
            writeNormal(VeryFitCodec.setAlarm(existing.copy(enabled = false)), "V2 Disable Alarm")
        }
    }

    fun syncWatchNow() {
        if (_state.value.connectionState != ConnectionState.CONNECTED) {
            _state.update { it.copy(errorMessage = "Connect to Realme Watch 5 before syncing") }
            return
        }
        v3Buffer.reset()
        v3ExpectedLen = null
        _state.update { it.copy(isSyncingWatch = true, errorMessage = null) }
        writeNormal(VeryFitCodec.buildV2Frame(0x02, 0x05), "V2 Battery")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_SPORT, v3Seq++), "V3 Sport")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_HR, v3Seq++), "V3 HR")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_SPO2, v3Seq++), "V3 SpO2")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_SLEEP, v3Seq++), "V3 Sleep")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_ACTIVITY, v3Seq++), "V3 Workout")
        writeHealth(VeryFitCodec.buildV3HealthSyncRequest(VeryFitCodec.V3_HEALTH_GPS, v3Seq++), "V3 GPS")
    }

    suspend fun syncToHealthConnect() {
        _state.update { it.copy(isSyncingHealthConnect = true, lastHealthSyncMessage = null) }
        val pushResult = healthConnect.syncSnapshot(_state.value.health, _state.value.workouts)
        val pullResult = healthConnect.pullExternalData()

        var importedWorkouts = 0
        var importedWeight: Int? = null
        pullResult.onSuccess { ext ->
            ext.latestWeightKg?.let { kg ->
                if (kg != _state.value.profile.weightKg) {
                    saveProfileLocal(_state.value.profile.copy(weightKg = kg))
                    importedWeight = kg
                }
            }
            if (ext.externalWorkouts.isNotEmpty()) {
                ext.externalWorkouts.forEach { runCatching { historyDb.upsertWorkout(it) } }
                importedWorkouts = ext.externalWorkouts.size
                val refreshed = runCatching { historyDb.getRecentWorkouts(20) }.getOrDefault(_state.value.workouts)
                _state.update { it.copy(workouts = refreshed) }
            }
        }

        val message = pushResult.fold(
            onSuccess = { pushed ->
                buildString {
                    append("Upserted $pushed record(s) to Health Connect")
                    if (importedWorkouts > 0) append(" · Imported $importedWorkouts workout(s)")
                    importedWeight?.let { append(" · Weight ${it}kg synced") }
                }
            },
            onFailure = { err -> err.message ?: "Health Connect sync failed" }
        )
        _state.update {
            it.copy(
                isSyncingHealthConnect = false,
                lastHealthSyncMessage = message
            )
        }
    }

    fun toggleAppFilter(packageName: String) {
        _state.update { current ->
            val updated = current.appFilters.map { f ->
                if (f.packageName == packageName) {
                    val next = !f.enabled
                    prefs.edit().putBoolean("filter_$packageName", next).apply()
                    f.copy(enabled = next)
                } else f
            }
            current.copy(appFilters = updated)
        }
    }

    fun forwardNotificationIfEnabled(packageName: String, title: String, body: String) {
        if (_state.value.connectionState != ConnectionState.CONNECTED) return
        val filter = _state.value.appFilters.find { it.packageName == packageName } ?: return
        if (!filter.enabled) return
        val appType: Byte = when (packageName) {
            "com.whatsapp" -> 0x08
            "com.google.android.dialer" -> 0x01
            "com.google.android.apps.messaging" -> 0x01
            "org.telegram.messenger" -> 0x16
            "com.instagram.android" -> 0x0A
            "com.google.android.gm" -> 0x02
            else -> 0x01
        }
        sendNotificationToWatch(appType, title, body)
    }

    fun sendTestNotification() {
        if (_state.value.connectionState != ConnectionState.CONNECTED) {
            _state.update { it.copy(errorMessage = "Connect to Realme Watch 5 to send a test alert") }
            return
        }
        sendNotificationToWatch(0x01, "Real-link", "Notification test OK!")
        _state.update { it.copy(statusBanner = "Test notification sent to watch") }
    }

    private fun sendNotificationToWatch(appType: Byte, title: String, body: String) {
        val v3Notice = VeryFitCodec.buildV3NoticeMessage(
            evtType = appType.toInt() and 0xFF,
            contact = title.ifBlank { "Real-link" },
            body = body.ifBlank { title },
            seq = v3Seq++
        )
        writeHealth(v3Notice, "V3 Notice")
    }

    fun sendCustomHex(hex: String, useHealthChannel: Boolean): Boolean {
        val bytes = VeryFitCodec.parseHexString(hex) ?: return false
        val target = if (useHealthChannel) Watch5Uuids.CHAR_HEALTH_WRITE else Watch5Uuids.CHAR_NORMAL_WRITE
        bleClient.enqueueWrite(target, bytes, "Manual TX")
        return true
    }

    fun clearPacketLog() {
        _state.update { it.copy(packetLog = emptyList()) }
    }

    private fun handleIncomingPacket(charUuid: UUID, rawBytes: ByteArray) {
        val decoded = VeryFitCodec.applyXorMask(rawBytes)
        android.util.Log.d(
            "Watch5BLE",
            "DECODED(XOR57): ${decoded.joinToString(" ") { "%02X".format(it) }}"
        )

        if (charUuid == Watch5Uuids.CHAR_NORMAL_NOTIFY) {
            if (VeryFitCodec.isV3HeaderStart(decoded)) {
                v3Buffer.reset()
                v3Buffer.write(decoded)
                v3ExpectedLen = VeryFitCodec.expectedV3TotalLength(decoded)
                tryProcessCompleteV3Buffer()
                return
            } else if (v3ExpectedLen != null && decoded.isNotEmpty() && decoded[0] == VeryFitCodec.V3_MAGIC) {
                v3Buffer.write(decoded, 1, decoded.size - 1)
                tryProcessCompleteV3Buffer()
                return
            }

            VeryFitCodec.parseBatteryInfo(decoded)?.let { batt ->
                _state.update { it.copy(batteryPercent = batt) }
                return
            }

            val info = VeryFitCodec.parseDeviceInfo(decoded) ?: VeryFitCodec.parseDeviceInfo(rawBytes)
            if (info != null) {
                _state.update { it.copy(deviceInfo = info, batteryPercent = info.batteryPercent) }
                return
            }

            // Watch -> Phone control events (0x07): Music control & Find Phone
            if (decoded.size >= 3 && decoded[0] == 0x07.toByte()) {
                handleWatchControlEvent(decoded[1], decoded[2])
            }
        }
    }

    private fun handleWatchControlEvent(key: Byte, action: Byte) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        when (key.toInt() and 0xFF) {
            0x01 -> { // Music control from watch
                val keyCode = when (action.toInt() and 0xFF) {
                    0x01 -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                    0x02 -> KeyEvent.KEYCODE_MEDIA_NEXT
                    0x03 -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                    else -> null
                }
                if (keyCode != null) {
                    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
                    am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
                }
            }
            0x02 -> { // Find Phone from watch
                runCatching {
                    val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    RingtoneManager.getRingtone(context, uri)?.play()
                }
            }
        }
    }

    private fun tryProcessCompleteV3Buffer() {
        val expected = v3ExpectedLen ?: return
        if (v3Buffer.size() < expected) return
        val fullFrame = v3Buffer.toByteArray()
        v3Buffer.reset()
        v3ExpectedLen = null

        val v3 = VeryFitCodec.parseV3Frame(fullFrame) ?: return
        if (!v3.crcValid || v3.cmd != VeryFitCodec.V3_CMD_HEALTH_SYNC || v3.payload.size < 2) return
        if (v3.payload[0] != 0x00.toByte()) return

        when (v3.payload[1]) {
            VeryFitCodec.V3_HEALTH_SPORT -> {
                VeryFitCodec.parseV3SportPayload(v3.payload)?.let { sport ->
                    _state.update { current ->
                        val nextHealth = current.health.copy(
                            steps = sport.steps,
                            activeMinutes = sport.activeMinutes,
                            distanceMeters = sport.distanceMeters,
                            caloriesKcal = sport.caloriesKcal,
                            updatedAt = Instant.now()
                        )
                        persistHealth(nextHealth)
                        current.copy(isSyncingWatch = false, health = nextHealth)
                    }
                }
            }
            VeryFitCodec.V3_HEALTH_HR -> {
                VeryFitCodec.parseV3HeartRateDetail(v3.payload)?.let { hr ->
                    _state.update { current ->
                        val nextHealth = current.health.copy(
                            heartRateBpm = hr.latestBpm,
                            restingHeartRateBpm = hr.restingBpm,
                            minHeartRateBpm = hr.minBpm,
                            maxHeartRateBpm = hr.maxBpm,
                            heartRateHistory = hr.history,
                            updatedAt = Instant.now()
                        )
                        persistHealth(nextHealth)
                        current.copy(isSyncingWatch = false, health = nextHealth)
                    }
                }
            }
            VeryFitCodec.V3_HEALTH_SPO2 -> {
                val spo2 = v3.payload.drop(22).map { it.toInt() and 0xFF }.lastOrNull { it in 85..100 }
                if (spo2 != null) {
                    _state.update { current ->
                        val nextHealth = current.health.copy(spo2Percent = spo2, updatedAt = Instant.now())
                        persistHealth(nextHealth)
                        current.copy(isSyncingWatch = false, health = nextHealth)
                    }
                }
            }
            VeryFitCodec.V3_HEALTH_SLEEP -> {
                val sleep = VeryFitCodec.parseV3SleepPayload(v3.payload)
                _state.update { current ->
                    val nextHealth = if (sleep != null) {
                        current.health.copy(
                            sleepMinutes = sleep.totalMinutes,
                            deepSleepMinutes = sleep.deepMinutes,
                            lightSleepMinutes = sleep.lightMinutes,
                            remSleepMinutes = sleep.remMinutes,
                            updatedAt = Instant.now()
                        ).also { persistHealth(it) }
                    } else current.health
                    current.copy(isSyncingWatch = false, health = nextHealth)
                }
            }
            VeryFitCodec.V3_HEALTH_ACTIVITY -> {
                VeryFitCodec.parseV3WorkoutPayload(v3.payload)?.let { workout ->
                    runCatching { historyDb.upsertWorkout(workout) }
                    val refreshed = runCatching { historyDb.getRecentWorkouts(20) }.getOrDefault(_state.value.workouts)
                    _state.update { it.copy(isSyncingWatch = false, workouts = refreshed) }
                } ?: _state.update { it.copy(isSyncingWatch = false) }
            }
            VeryFitCodec.V3_HEALTH_GPS -> {
                val points = VeryFitCodec.parseV3GpsPayload(v3.payload)
                if (points.isNotEmpty()) {
                    runCatching { historyDb.attachGpsToLatestWatchWorkout(points) }
                    val refreshed = runCatching { historyDb.getRecentWorkouts(20) }.getOrDefault(_state.value.workouts)
                    _state.update { it.copy(isSyncingWatch = false, workouts = refreshed) }
                } else {
                    _state.update { it.copy(isSyncingWatch = false) }
                }
            }
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        val cn = ComponentName(context, WatchNotificationService::class.java).flattenToString()
        return enabled.contains(cn)
    }

    companion object {
        @Volatile
        private var instance: Watch5Repository? = null

        fun getInstance(context: Context): Watch5Repository {
            return instance ?: synchronized(this) {
                instance ?: Watch5Repository(context.applicationContext).also { instance = it }
            }
        }
    }
}

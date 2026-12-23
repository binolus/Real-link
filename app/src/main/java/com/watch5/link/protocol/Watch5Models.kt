package com.watch5.link.protocol

import java.time.Instant

enum class ConnectionState {
    DISCONNECTED,
    SCANNING,
    CONNECTING,
    DISCOVERING,
    CONNECTED,
    ERROR
}

enum class UnitSystem { METRIC, IMPERIAL }

data class ScannedWatch(
    val name: String,
    val address: String,
    val rssi: Int
)

data class WatchDeviceInfo(
    val deviceId: Int,
    val firmwareVersion: String,
    val batteryPercent: Int,
    val isBound: Boolean
)

data class HeartRatePoint(
    val minuteOffset: Int,
    val bpm: Int
)

data class GpsPoint(
    val latitude: Double,
    val longitude: Double
)

data class DailyHealthRecord(
    val dateIso: String, // YYYY-MM-DD
    val steps: Int? = null,
    val caloriesKcal: Int? = null,
    val distanceMeters: Int? = null,
    val activeMinutes: Int? = null,
    val heartRateBpm: Int? = null,
    val restingHeartRateBpm: Int? = null,
    val minHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val spo2Percent: Int? = null,
    val sleepMinutes: Int? = null,
    val deepSleepMinutes: Int? = null,
    val lightSleepMinutes: Int? = null,
    val remSleepMinutes: Int? = null,
    val updatedAtMs: Long = 0L
)

data class WorkoutRecord(
    val id: String,
    val startEpochMs: Long,
    val durationSeconds: Int,
    val sportType: Int,
    val sportLabel: String,
    val distanceMeters: Int = 0,
    val caloriesKcal: Int = 0,
    val avgHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val gpsTrack: List<GpsPoint> = emptyList(),
    val source: String = "Realme Watch 5"
) {
    val paceMinPerKm: Double?
        get() = if (distanceMeters >= 100 && durationSeconds > 0) {
            (durationSeconds / 60.0) / (distanceMeters / 1000.0)
        } else null
}

data class LiveHealthSnapshot(
    val steps: Int? = null,
    val caloriesKcal: Int? = null,
    val distanceMeters: Int? = null,
    val activeMinutes: Int? = null,
    val heartRateBpm: Int? = null,
    val restingHeartRateBpm: Int? = null,
    val minHeartRateBpm: Int? = null,
    val maxHeartRateBpm: Int? = null,
    val heartRateHistory: List<HeartRatePoint> = emptyList(),
    val spo2Percent: Int? = null,
    val sleepMinutes: Int? = null,
    val deepSleepMinutes: Int? = null,
    val lightSleepMinutes: Int? = null,
    val remSleepMinutes: Int? = null,
    val updatedAt: Instant? = null
) {
    val hasAnyMetric: Boolean
        get() = steps != null || heartRateBpm != null || spo2Percent != null || sleepMinutes != null
}

data class UserProfile(
    val displayName: String = "User",
    val genderMale: Boolean = true,
    val heightCm: Int = 170,
    val weightKg: Int = 65,
    val birthYear: Int = 1998,
    val birthMonth: Int = 1,
    val birthDay: Int = 1,
    val stepGoal: Int = 8000,
    val calorieGoalKcal: Int = 400,
    val avatarPath: String? = null
)

data class SmartSchedules(
    val dndEnabled: Boolean = false,
    val dndStartHour: Int = 22,
    val dndEndHour: Int = 7,
    val raiseToWakeEnabled: Boolean = true,
    val sedentaryEnabled: Boolean = false,
    val sedentaryIntervalMin: Int = 60,
    val drinkWaterEnabled: Boolean = false,
    val drinkWaterIntervalMin: Int = 90
)

data class WatchAlarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    val enabled: Boolean,
    val repeatDaysMask: Int = 0x7F
)

data class AppNotificationFilter(
    val packageName: String,
    val label: String,
    val enabled: Boolean
)

data class ReleaseEntry(
    val versionTag: String,
    val title: String,
    val publishedAt: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long
)

data class UpdateInfo(
    val versionTag: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long = 0L,
    val isNewer: Boolean
)

enum class PacketDirection { TX, RX }

data class PacketLogEntry(
    val timestampMs: Long,
    val direction: PacketDirection,
    val channel: String,
    val bytes: ByteArray,
    val note: String = ""
) {
    val hexString: String
        get() = bytes.joinToString(" ") { "%02X".format(it) }
}

package com.watch5.link.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
import com.watch5.link.protocol.LiveHealthSnapshot
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

class HealthConnectManager(private val context: Context) {

    val requiredPermissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getWritePermission(StepsRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getWritePermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getWritePermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(OxygenSaturationRecord::class),
        HealthPermission.getWritePermission(OxygenSaturationRecord::class),
        HealthPermission.getReadPermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(TotalCaloriesBurnedRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class)
    )

    fun checkStatus(): HealthConnectStatus {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectStatus.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus.UPDATE_REQUIRED
            else -> HealthConnectStatus.UNAVAILABLE
        }
    }

    private fun clientOrNull(): HealthConnectClient? =
        if (checkStatus() == HealthConnectStatus.AVAILABLE) HealthConnectClient.getOrCreate(context) else null

    suspend fun hasAllPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        val granted = client.permissionController.getGrantedPermissions()
        return granted.containsAll(requiredPermissions)
    }

    suspend fun syncSnapshot(snapshot: LiveHealthSnapshot): Result<Int> {
        val client = clientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect is not available on this device"))
        if (!hasAllPermissions()) {
            return Result.failure(IllegalStateException("Grant Health Connect permissions before syncing"))
        }

        val now = snapshot.updatedAt ?: Instant.now()
        val startOfDay = now.truncatedTo(ChronoUnit.DAYS)
        val endTime = if (now.isAfter(startOfDay.plusSeconds(60))) now else startOfDay.plusSeconds(60)
        val offset = ZoneOffset.systemDefault().rules.getOffset(now)

        val records = mutableListOf<androidx.health.connect.client.records.Record>()

        snapshot.steps?.takeIf { it > 0 }?.let { steps ->
            records.add(
                StepsRecord(
                    count = steps.toLong(),
                    startTime = startOfDay,
                    endTime = endTime,
                    startZoneOffset = offset,
                    endZoneOffset = offset
                )
            )
        }

        snapshot.caloriesKcal?.takeIf { it > 0 }?.let { kcal ->
            records.add(
                TotalCaloriesBurnedRecord(
                    energy = Energy.kilocalories(kcal.toDouble()),
                    startTime = startOfDay,
                    endTime = endTime,
                    startZoneOffset = offset,
                    endZoneOffset = offset
                )
            )
        }

        snapshot.distanceMeters?.takeIf { it > 0 }?.let { meters ->
            records.add(
                DistanceRecord(
                    distance = Length.meters(meters.toDouble()),
                    startTime = startOfDay,
                    endTime = endTime,
                    startZoneOffset = offset,
                    endZoneOffset = offset
                )
            )
        }

        if (snapshot.heartRateHistory.isNotEmpty()) {
            val totalSpanMin = snapshot.heartRateHistory.last().minuteOffset.coerceAtLeast(1)
            val samples = snapshot.heartRateHistory.mapNotNull { pt ->
                if (pt.bpm !in 30..220) return@mapNotNull null
                val minsAgo = (totalSpanMin - pt.minuteOffset).coerceAtLeast(0).toLong()
                HeartRateRecord.Sample(
                    time = now.minus(minsAgo, ChronoUnit.MINUTES),
                    beatsPerMinute = pt.bpm.toLong()
                )
            }
            if (samples.isNotEmpty()) {
                val firstTime = samples.minOf { it.time }
                val lastTime = samples.maxOf { it.time }.let { if (it.isAfter(firstTime)) it else firstTime.plusSeconds(10) }
                records.add(
                    HeartRateRecord(
                        startTime = firstTime,
                        endTime = lastTime,
                        startZoneOffset = offset,
                        endZoneOffset = offset,
                        samples = samples
                    )
                )
            }
        } else {
            snapshot.heartRateBpm?.takeIf { it in 30..220 }?.let { bpm ->
                records.add(
                    HeartRateRecord(
                        startTime = now.minusSeconds(10),
                        endTime = now,
                        startZoneOffset = offset,
                        endZoneOffset = offset,
                        samples = listOf(HeartRateRecord.Sample(time = now, beatsPerMinute = bpm.toLong()))
                    )
                )
            }
        }

        snapshot.spo2Percent?.takeIf { it in 70..100 }?.let { spo2 ->
            records.add(
                OxygenSaturationRecord(
                    time = now,
                    zoneOffset = offset,
                    percentage = Percentage(spo2.toDouble())
                )
            )
        }

        snapshot.sleepMinutes?.takeIf { it > 0 }?.let { mins ->
            val sleepStart = now.minus(mins.toLong(), ChronoUnit.MINUTES)
            records.add(
                SleepSessionRecord(
                    startTime = sleepStart,
                    endTime = now,
                    startZoneOffset = offset,
                    endZoneOffset = offset
                )
            )
        }

        if (records.isEmpty()) {
            return Result.failure(IllegalStateException("No watch metrics available to sync yet"))
        }

        return runCatching {
            client.insertRecords(records)
            records.size
        }
    }
}

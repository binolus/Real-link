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
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Length
import androidx.health.connect.client.units.Percentage
import com.watch5.link.protocol.LiveHealthSnapshot
import com.watch5.link.protocol.WorkoutRecord
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit

enum class HealthConnectStatus {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE
}

data class ExternalHealthImport(
    val latestWeightKg: Int?,
    val externalWorkouts: List<WorkoutRecord>
)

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
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class)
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

    /**
     * Watch -> Health Connect upsert using deterministic clientRecordId per day/metric
     * so repeated syncs update in place with zero duplicate records.
     */
    suspend fun syncSnapshot(
        snapshot: LiveHealthSnapshot,
        watchWorkouts: List<WorkoutRecord> = emptyList()
    ): Result<Int> {
        val client = clientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect is not available on this device"))
        if (!hasAllPermissions()) {
            return Result.failure(IllegalStateException("Grant Health Connect permissions before syncing"))
        }

        val now = snapshot.updatedAt ?: Instant.now()
        val zone = ZoneId.systemDefault()
        val dateKey = LocalDate.now(zone).toString()
        val version = now.toEpochMilli()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        val endTime = if (now.isAfter(startOfDay.plusSeconds(60))) now else startOfDay.plusSeconds(60)
        val offset = ZoneOffset.systemDefault().rules.getOffset(now)

        fun meta(idSuffix: String): Metadata = Metadata(
            clientRecordId = "reallink_${idSuffix}_$dateKey",
            clientRecordVersion = version
        )

        val records = mutableListOf<androidx.health.connect.client.records.Record>()

        snapshot.steps?.takeIf { it > 0 }?.let { steps ->
            records.add(
                StepsRecord(
                    count = steps.toLong(),
                    startTime = startOfDay,
                    endTime = endTime,
                    startZoneOffset = offset,
                    endZoneOffset = offset,
                    metadata = meta("steps")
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
                    endZoneOffset = offset,
                    metadata = meta("calories")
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
                    endZoneOffset = offset,
                    metadata = meta("distance")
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
                        samples = samples,
                        metadata = meta("hr_timeline")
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
                        samples = listOf(HeartRateRecord.Sample(time = now, beatsPerMinute = bpm.toLong())),
                        metadata = meta("hr_latest")
                    )
                )
            }
        }

        snapshot.spo2Percent?.takeIf { it in 70..100 }?.let { spo2 ->
            records.add(
                OxygenSaturationRecord(
                    time = now,
                    zoneOffset = offset,
                    percentage = Percentage(spo2.toDouble()),
                    metadata = meta("spo2")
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
                    endZoneOffset = offset,
                    metadata = meta("sleep")
                )
            )
        }

        // Push watch-originated workouts with deterministic clientRecordId
        watchWorkouts.filter { it.source == "Realme Watch 5" && it.durationSeconds >= 60 }.take(5).forEach { w ->
            val start = Instant.ofEpochMilli(w.startEpochMs)
            val end = start.plusSeconds(w.durationSeconds.toLong())
            records.add(
                ExerciseSessionRecord(
                    startTime = start,
                    startZoneOffset = offset,
                    endTime = end,
                    endZoneOffset = offset,
                    exerciseType = mapSportToExerciseType(w.sportType),
                    title = w.sportLabel,
                    metadata = Metadata(
                        clientRecordId = "reallink_workout_${w.id}",
                        clientRecordVersion = version
                    )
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

    /**
     * Health Connect -> Real-link two-way pull:
     * Reads latest body weight (30 days) and external workouts (14 days) written by other apps.
     */
    suspend fun pullExternalData(): Result<ExternalHealthImport> {
        val client = clientOrNull()
            ?: return Result.failure(IllegalStateException("Health Connect unavailable"))
        if (!hasAllPermissions()) {
            return Result.failure(IllegalStateException("Health Connect permissions not granted"))
        }

        return runCatching {
            val now = Instant.now()
            val weightResp = client.readRecords(
                ReadRecordsRequest(
                    recordType = WeightRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minus(30, ChronoUnit.DAYS), now)
                )
            )
            val latestWeight = weightResp.records
                .maxByOrNull { it.time }
                ?.weight?.inKilograms?.toInt()
                ?.takeIf { it in 20..250 }

            val exerciseResp = client.readRecords(
                ReadRecordsRequest(
                    recordType = ExerciseSessionRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(now.minus(14, ChronoUnit.DAYS), now)
                )
            )
            val externalWorkouts = exerciseResp.records
                .filter { it.metadata.dataOrigin.packageName != context.packageName }
                .map { rec ->
                    val durSec = ChronoUnit.SECONDS.between(rec.startTime, rec.endTime).toInt().coerceAtLeast(0)
                    val originPkg = rec.metadata.dataOrigin.packageName
                    val sourceName = originPkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                    WorkoutRecord(
                        id = "hc_${rec.metadata.id}",
                        startEpochMs = rec.startTime.toEpochMilli(),
                        durationSeconds = durSec,
                        sportType = rec.exerciseType,
                        sportLabel = rec.title?.takeIf { it.isNotBlank() } ?: exerciseTypeLabel(rec.exerciseType),
                        source = "Health Connect ($sourceName)"
                    )
                }

            ExternalHealthImport(latestWeightKg = latestWeight, externalWorkouts = externalWorkouts)
        }
    }

    private fun mapSportToExerciseType(sportType: Int): Int = when (sportType) {
        1, 6, 48 -> ExerciseSessionRecord.EXERCISE_TYPE_WALKING
        2, 5, 49 -> ExerciseSessionRecord.EXERCISE_TYPE_RUNNING
        3, 7, 50 -> ExerciseSessionRecord.EXERCISE_TYPE_BIKING
        4 -> ExerciseSessionRecord.EXERCISE_TYPE_HIKING
        8, 9 -> ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL
        10 -> ExerciseSessionRecord.EXERCISE_TYPE_YOGA
        11 -> ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING
        else -> ExerciseSessionRecord.EXERCISE_TYPE_OTHER_WORKOUT
    }

    private fun exerciseTypeLabel(type: Int): String = when (type) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Walking"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING -> "Running"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING -> "Cycling"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Hiking"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL -> "Swimming"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Yoga"
        ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Strength Training"
        else -> "External Workout"
    }
}

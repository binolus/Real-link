package com.watch5.link.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.watch5.link.protocol.DailyHealthRecord
import com.watch5.link.protocol.GpsPoint
import com.watch5.link.protocol.LiveHealthSnapshot
import com.watch5.link.protocol.WorkoutRecord
import org.json.JSONArray
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lightweight 30-day local SQLite store for daily health trends and GPS workouts.
 * Zero extra annotation processors or build overhead.
 */
class Watch5HistoryDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_metrics (
                date_iso TEXT PRIMARY KEY,
                steps INTEGER,
                calories INTEGER,
                distance_m INTEGER,
                active_min INTEGER,
                avg_hr INTEGER,
                resting_hr INTEGER,
                min_hr INTEGER,
                max_hr INTEGER,
                spo2 INTEGER,
                sleep_min INTEGER,
                deep_sleep_min INTEGER,
                light_sleep_min INTEGER,
                rem_sleep_min INTEGER,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS workouts (
                id TEXT PRIMARY KEY,
                start_epoch_ms INTEGER NOT NULL,
                duration_sec INTEGER NOT NULL,
                sport_type INTEGER NOT NULL,
                sport_label TEXT NOT NULL,
                distance_m INTEGER NOT NULL,
                calories INTEGER NOT NULL,
                avg_hr INTEGER,
                max_hr INTEGER,
                gps_json TEXT NOT NULL,
                source TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    fun upsertTodaySnapshot(snapshot: LiveHealthSnapshot, date: LocalDate = LocalDate.now()) {
        if (!snapshot.hasAnyMetric) return
        val dateIso = date.toString()
        val existing = getDailyByDate(dateIso)
        val cv = ContentValues().apply {
            put("date_iso", dateIso)
            putNullableInt("steps", snapshot.steps ?: existing?.steps)
            putNullableInt("calories", snapshot.caloriesKcal ?: existing?.caloriesKcal)
            putNullableInt("distance_m", snapshot.distanceMeters ?: existing?.distanceMeters)
            putNullableInt("active_min", snapshot.activeMinutes ?: existing?.activeMinutes)
            putNullableInt("avg_hr", snapshot.heartRateBpm ?: existing?.heartRateBpm)
            putNullableInt("resting_hr", snapshot.restingHeartRateBpm ?: existing?.restingHeartRateBpm)
            putNullableInt("min_hr", snapshot.minHeartRateBpm ?: existing?.minHeartRateBpm)
            putNullableInt("max_hr", snapshot.maxHeartRateBpm ?: existing?.maxHeartRateBpm)
            putNullableInt("spo2", snapshot.spo2Percent ?: existing?.spo2Percent)
            putNullableInt("sleep_min", snapshot.sleepMinutes ?: existing?.sleepMinutes)
            putNullableInt("deep_sleep_min", snapshot.deepSleepMinutes ?: existing?.deepSleepMinutes)
            putNullableInt("light_sleep_min", snapshot.lightSleepMinutes ?: existing?.lightSleepMinutes)
            putNullableInt("rem_sleep_min", snapshot.remSleepMinutes ?: existing?.remSleepMinutes)
            put("updated_at_ms", snapshot.updatedAt?.toEpochMilli() ?: System.currentTimeMillis())
        }
        writableDatabase.insertWithOnConflict("daily_metrics", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        pruneOlderThanDays(30)
    }

    private fun getDailyByDate(dateIso: String): DailyHealthRecord? {
        readableDatabase.query(
            "daily_metrics",
            null,
            "date_iso = ?",
            arrayOf(dateIso),
            null,
            null,
            null,
            "1"
        ).use { c ->
            return if (c.moveToFirst()) readDaily(c) else null
        }
    }

    fun getRecentDailyHistory(days: Int = 30): List<DailyHealthRecord> {
        val cutoff = LocalDate.now().minusDays(days.toLong() - 1).toString()
        val rows = mutableListOf<DailyHealthRecord>()
        readableDatabase.query(
            "daily_metrics",
            null,
            "date_iso >= ?",
            arrayOf(cutoff),
            null,
            null,
            "date_iso ASC"
        ).use { c ->
            while (c.moveToNext()) {
                rows.add(readDaily(c))
            }
        }
        return rows
    }

    fun upsertWorkout(workout: WorkoutRecord) {
        val gpsArray = JSONArray()
        workout.gpsTrack.forEach { pt ->
            gpsArray.put(JSONArray().put(pt.latitude).put(pt.longitude))
        }
        val cv = ContentValues().apply {
            put("id", workout.id)
            put("start_epoch_ms", workout.startEpochMs)
            put("duration_sec", workout.durationSeconds)
            put("sport_type", workout.sportType)
            put("sport_label", workout.sportLabel)
            put("distance_m", workout.distanceMeters)
            put("calories", workout.caloriesKcal)
            putNullableInt("avg_hr", workout.avgHeartRateBpm)
            putNullableInt("max_hr", workout.maxHeartRateBpm)
            put("gps_json", gpsArray.toString())
            put("source", workout.source)
        }
        writableDatabase.insertWithOnConflict("workouts", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun attachGpsToLatestWatchWorkout(points: List<GpsPoint>) {
        if (points.isEmpty()) return
        val latest = getRecentWorkouts(limit = 5).firstOrNull { it.source == "Realme Watch 5" } ?: return
        upsertWorkout(latest.copy(gpsTrack = points))
    }

    fun getRecentWorkouts(limit: Int = 20): List<WorkoutRecord> {
        val list = mutableListOf<WorkoutRecord>()
        readableDatabase.query(
            "workouts",
            null,
            null,
            null,
            null,
            null,
            "start_epoch_ms DESC",
            limit.toString()
        ).use { c ->
            while (c.moveToNext()) {
                val gpsJson = c.getString(c.getColumnIndexOrThrow("gps_json"))
                val pts = parseGpsJson(gpsJson)
                list.add(
                    WorkoutRecord(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        startEpochMs = c.getLong(c.getColumnIndexOrThrow("start_epoch_ms")),
                        durationSeconds = c.getInt(c.getColumnIndexOrThrow("duration_sec")),
                        sportType = c.getInt(c.getColumnIndexOrThrow("sport_type")),
                        sportLabel = c.getString(c.getColumnIndexOrThrow("sport_label")),
                        distanceMeters = c.getInt(c.getColumnIndexOrThrow("distance_m")),
                        caloriesKcal = c.getInt(c.getColumnIndexOrThrow("calories")),
                        avgHeartRateBpm = c.getNullableInt("avg_hr"),
                        maxHeartRateBpm = c.getNullableInt("max_hr"),
                        gpsTrack = pts,
                        source = c.getString(c.getColumnIndexOrThrow("source"))
                    )
                )
            }
        }
        return list
    }

    private fun pruneOlderThanDays(days: Int) {
        val cutoffDate = LocalDate.now().minusDays(days.toLong()).toString()
        writableDatabase.delete("daily_metrics", "date_iso < ?", arrayOf(cutoffDate))
        val cutoffMs = LocalDate.now().minusDays(days.toLong())
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        writableDatabase.delete("workouts", "start_epoch_ms < ?", arrayOf(cutoffMs.toString()))
    }

    private fun readDaily(c: android.database.Cursor): DailyHealthRecord = DailyHealthRecord(
        dateIso = c.getString(c.getColumnIndexOrThrow("date_iso")),
        steps = c.getNullableInt("steps"),
        caloriesKcal = c.getNullableInt("calories"),
        distanceMeters = c.getNullableInt("distance_m"),
        activeMinutes = c.getNullableInt("active_min"),
        heartRateBpm = c.getNullableInt("avg_hr"),
        restingHeartRateBpm = c.getNullableInt("resting_hr"),
        minHeartRateBpm = c.getNullableInt("min_hr"),
        maxHeartRateBpm = c.getNullableInt("max_hr"),
        spo2Percent = c.getNullableInt("spo2"),
        sleepMinutes = c.getNullableInt("sleep_min"),
        deepSleepMinutes = c.getNullableInt("deep_sleep_min"),
        lightSleepMinutes = c.getNullableInt("light_sleep_min"),
        remSleepMinutes = c.getNullableInt("rem_sleep_min"),
        updatedAtMs = c.getLong(c.getColumnIndexOrThrow("updated_at_ms"))
    )

    private fun parseGpsJson(raw: String): List<GpsPoint> = runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { idx ->
            val pair = arr.getJSONArray(idx)
            GpsPoint(latitude = pair.getDouble(0), longitude = pair.getDouble(1))
        }
    }.getOrDefault(emptyList())

    private fun ContentValues.putNullableInt(key: String, value: Int?) {
        if (value == null) putNull(key) else put(key, value)
    }

    private fun android.database.Cursor.getNullableInt(col: String): Int? {
        val idx = getColumnIndexOrThrow(col)
        return if (isNull(idx)) null else getInt(idx)
    }

    companion object {
        private const val DB_NAME = "reallink_history.db"
        private const val DB_VERSION = 1
    }
}

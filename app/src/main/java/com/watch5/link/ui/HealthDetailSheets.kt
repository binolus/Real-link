package com.watch5.link.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watch5.link.protocol.DailyHealthRecord
import com.watch5.link.protocol.GpsPoint
import com.watch5.link.protocol.UnitSystem
import com.watch5.link.protocol.WorkoutRecord
import com.watch5.link.ui.theme.RealLinkPalette
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class TrendMetric(val title: String, val unit: String) {
    STEPS("Steps · 7-Day Trend", "steps"),
    HEART_RATE("Heart Rate · 7-Day Trend", "bpm"),
    SPO2("SpO2 · 7-Day Trend", "%"),
    SLEEP("Sleep · 7-Day Trend", "min")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthTrendSheet(
    metric: TrendMetric,
    history: List<DailyHealthRecord>,
    darkTheme: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = when (metric) {
        TrendMetric.STEPS -> if (darkTheme) RealLinkPalette.StepsGreenDark else RealLinkPalette.StepsGreen
        TrendMetric.HEART_RATE -> RealLinkPalette.HeartRed
        TrendMetric.SPO2 -> RealLinkPalette.Spo2Blue
        TrendMetric.SLEEP -> RealLinkPalette.SleepIndigo
    }

    val byDate = history.associateBy { it.dateIso }
    val last7Days = (6 downTo 0).map { offset ->
        val d = LocalDate.now().minusDays(offset.toLong())
        val rec = byDate[d.toString()]
        val v = when (metric) {
            TrendMetric.STEPS -> rec?.steps
            TrendMetric.HEART_RATE -> rec?.heartRateBpm
            TrendMetric.SPO2 -> rec?.spo2Percent
            TrendMetric.SLEEP -> rec?.sleepMinutes
        }
        Triple(d, d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), v)
    }

    val nonNullVals = last7Days.mapNotNull { it.third }
    val avg = if (nonNullVals.isNotEmpty()) nonNullVals.average().toInt() else null
    val peak = nonNullVals.maxOrNull()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(metric.title, style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryChip(
                    label = "7-Day Average",
                    value = formatMetricValue(metric, avg),
                    modifier = Modifier.weight(1f)
                )
                SummaryChip(
                    label = "Peak",
                    value = formatMetricValue(metric, peak),
                    modifier = Modifier.weight(1f)
                )
            }

            // 7-day bar chart
            val maxBar = (peak ?: 100).coerceAtLeast(1).toFloat()
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                    ) {
                        val barCount = last7Days.size
                        val slotW = size.width / barCount
                        val barW = (slotW * 0.48f).coerceAtMost(28.dp.toPx())
                        last7Days.forEachIndexed { idx, (_, _, v) ->
                            val x = idx * slotW + (slotW - barW) / 2f
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(x, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                            )
                            if (v != null && v > 0) {
                                val frac = (v / maxBar).coerceIn(0.08f, 1f)
                                val h = size.height * frac
                                drawRoundRect(
                                    color = accent,
                                    topLeft = Offset(x, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        last7Days.forEach { (_, dayLabel, _) ->
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Daily rows (newest first)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                last7Days.reversed().forEachIndexed { idx, (date, _, v) ->
                    val label = if (date == LocalDate.now()) "Today"
                    else date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            text = formatMetricValue(metric, v),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (v != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (idx < last7Days.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutDetailSheet(
    workout: WorkoutRecord,
    unitSystem: UnitSystem,
    darkTheme: Boolean,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val routeColor = if (darkTheme) RealLinkPalette.StepsGreenDark else RealLinkPalette.StepsGreen
    val formattedDate = DateTimeFormatter.ofPattern("EEE, MMM d · HH:mm")
        .withZone(ZoneId.systemDefault())
        .format(Instant.ofEpochMilli(workout.startEpochMs))

    val distText = if (unitSystem == UnitSystem.IMPERIAL) {
        "%.2f mi".format(workout.distanceMeters / 1609.34)
    } else {
        "%.2f km".format(workout.distanceMeters / 1000.0)
    }
    val durationText = formatDuration(workout.durationSeconds)
    val paceText = workout.paceMinPerKm?.let { p ->
        val mins = p.toInt()
        val secs = ((p - mins) * 60).toInt().coerceIn(0, 59)
        if (unitSystem == UnitSystem.IMPERIAL) {
            val imp = p * 1.60934
            val im = imp.toInt()
            val isec = ((imp - im) * 60).toInt().coerceIn(0, 59)
            "%d:%02d /mi".format(im, isec)
        } else {
            "%d:%02d /km".format(mins, secs)
        }
    } ?: "--"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(workout.sportLabel, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "$formattedDate · ${workout.source}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // GPS Route Canvas (if 5-GNSS track is present)
            if (workout.gpsTrack.size >= 2) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "5-GNSS Route (${workout.gpsTrack.size} points)",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        GpsRouteCanvas(
                            points = workout.gpsTrack,
                            routeColor = routeColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        )
                    }
                }
            }

            // Key Metrics Grid
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryChip("Duration", durationText, Modifier.weight(1f))
                SummaryChip("Distance", if (workout.distanceMeters > 0) distText else "--", Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SummaryChip("Avg Pace", paceText, Modifier.weight(1f))
                SummaryChip("Calories", if (workout.caloriesKcal > 0) "${workout.caloriesKcal} kcal" else "--", Modifier.weight(1f))
            }
            if (workout.avgHeartRateBpm != null || workout.maxHeartRateBpm != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SummaryChip("Avg HR", workout.avgHeartRateBpm?.let { "$it bpm" } ?: "--", Modifier.weight(1f))
                    SummaryChip("Max HR", workout.maxHeartRateBpm?.let { "$it bpm" } ?: "--", Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SummaryChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun GpsRouteCanvas(
    points: List<GpsPoint>,
    routeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val minLat = points.minOf { it.latitude }
        val maxLat = points.maxOf { it.latitude }
        val minLon = points.minOf { it.longitude }
        val maxLon = points.maxOf { it.longitude }
        val latSpan = (maxLat - minLat).coerceAtLeast(1e-5)
        val lonSpan = (maxLon - minLon).coerceAtLeast(1e-5)
        val pad = 16.dp.toPx()
        val drawW = (size.width - pad * 2).coerceAtLeast(1f)
        val drawH = (size.height - pad * 2).coerceAtLeast(1f)
        val scale = minOf(drawW / lonSpan.toFloat(), drawH / latSpan.toFloat())
        val offsetX = pad + (drawW - lonSpan.toFloat() * scale) / 2f
        val offsetY = pad + (drawH - latSpan.toFloat() * scale) / 2f

        fun toOffset(pt: GpsPoint): Offset {
            val x = offsetX + (pt.longitude - minLon).toFloat() * scale
            val y = offsetY + (maxLat - pt.latitude).toFloat() * scale
            return Offset(x, y)
        }

        val path = Path()
        points.forEachIndexed { idx, pt ->
            val o = toOffset(pt)
            if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
        }
        drawPath(
            path = path,
            brush = Brush.linearGradient(listOf(routeColor, Color(0xFF0066CC))),
            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Start (green) & finish (red) dots
        val start = toOffset(points.first())
        val end = toOffset(points.last())
        drawCircle(color = routeColor, radius = 6.dp.toPx(), center = start)
        drawCircle(color = Color(0xFFE53935), radius = 6.dp.toPx(), center = end)
    }
}

private fun formatMetricValue(metric: TrendMetric, value: Int?): String {
    if (value == null) return "--"
    return when (metric) {
        TrendMetric.STEPS -> "%,d".format(value)
        TrendMetric.HEART_RATE -> "$value bpm"
        TrendMetric.SPO2 -> "$value%"
        TrendMetric.SLEEP -> "${value / 60}h ${value % 60}m"
    }
}

fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%dh %02dm".format(h, m) else "%dm %02ds".format(m, s)
}

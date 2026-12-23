package com.watch5.link.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.health.HealthConnectStatus
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.HeartRatePoint
import com.watch5.link.protocol.UnitSystem
import com.watch5.link.protocol.WorkoutRecord
import com.watch5.link.ui.theme.RealLinkPalette
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun HealthScreen(
    state: Watch5UiState,
    onOpenDeviceTab: () -> Unit,
    onSyncWatch: () -> Unit,
    onSyncHealthConnect: () -> Unit,
    onRequestHealthPermissions: () -> Unit
) {
    val isConnected = state.connectionState == ConnectionState.CONNECTED
    val connectedColor = if (state.darkTheme) RealLinkPalette.ConnectedDark else RealLinkPalette.ConnectedLight
    val stepsAccent = if (state.darkTheme) RealLinkPalette.StepsGreenDark else RealLinkPalette.StepsGreen
    var activeTrendMetric by remember { mutableStateOf<TrendMetric?>(null) }
    var selectedWorkout by remember { mutableStateOf<WorkoutRecord?>(null) }

    activeTrendMetric?.let { metric ->
        HealthTrendSheet(
            metric = metric,
            history = state.dailyHistory,
            darkTheme = state.darkTheme,
            onDismiss = { activeTrendMetric = null }
        )
    }

    selectedWorkout?.let { workout ->
        WorkoutDetailSheet(
            workout = workout,
            unitSystem = state.unitSystem,
            darkTheme = state.darkTheme,
            onDismiss = { selectedWorkout = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Compact Watch Connection Pill Bar (never wraps battery vertically)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when (state.connectionState) {
                                ConnectionState.CONNECTED -> connectedColor
                                ConnectionState.ERROR -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = state.pairedName ?: "Realme Watch 5",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        append(
                            when (state.connectionState) {
                                ConnectionState.CONNECTED -> "Connected"
                                ConnectionState.CONNECTING -> "Connecting..."
                                ConnectionState.DISCOVERING -> "Reading watch..."
                                ConnectionState.SCANNING -> "Scanning..."
                                ConnectionState.ERROR -> state.errorMessage ?: "Connection failed"
                                ConnectionState.DISCONNECTED -> if (state.pairedAddress != null) "Disconnected" else "Not paired"
                            }
                        )
                        state.batteryPercent?.let { append(" · $it%") }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isConnected) connectedColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isConnected) {
                    Button(
                        onClick = onSyncWatch,
                        enabled = !state.isSyncingWatch,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        if (state.isSyncingWatch) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Sync,
                                contentDescription = "Sync watch",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync", maxLines = 1, softWrap = false)
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = onOpenDeviceTab,
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = if (state.pairedAddress != null) "Connect" else "Pair",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // Hero Activity Ring Card (Realme Link style)
        val steps = state.health.steps
        val stepGoal = state.profile.stepGoal.coerceAtLeast(1)
        val progress = ((steps ?: 0).toFloat() / stepGoal).coerceIn(0f, 1f)
        val distMeters = state.health.distanceMeters ?: 0
        val distText = if (state.unitSystem == UnitSystem.IMPERIAL) {
            "%.2f mi".format(distMeters / 1609.34)
        } else {
            "%.2f km".format(distMeters / 1000.0)
        }
        val activeMin = state.health.activeMinutes ?: 0
        val calories = state.health.caloriesKcal ?: 0

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .clickable { activeTrendMetric = TrendMetric.STEPS }
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Daily Activity", style = MaterialTheme.typography.titleMedium)
                    state.health.updatedAt?.let { ts ->
                        val formatted = DateTimeFormatter.ofPattern("HH:mm")
                            .withZone(ZoneId.systemDefault())
                            .format(ts)
                        Text(
                            text = "Updated $formatted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Activity Progress Ring
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(184.dp)
                ) {
                    val trackColor = MaterialTheme.colorScheme.outline
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 16.dp.toPx()
                        val inset = strokeWidth / 2f
                        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                        drawArc(
                            color = trackColor,
                            startAngle = 140f,
                            sweepAngle = 260f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                        if (progress > 0f) {
                            drawArc(
                                color = stepsAccent,
                                startAngle = 140f,
                                sweepAngle = (260f * progress).coerceAtLeast(8f),
                                useCenter = false,
                                topLeft = Offset(inset, inset),
                                size = arcSize,
                                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.DirectionsWalk,
                            contentDescription = null,
                            tint = stepsAccent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = steps?.let { "%,d".format(it) } ?: "--",
                            style = MaterialTheme.typography.displayLarge
                        )
                        Text(
                            text = "Goal %,d".format(stepGoal),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 3-Column Sub-metrics Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ActivitySubStat(
                        icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
                        tint = stepsAccent,
                        label = "Distance",
                        value = if (steps != null) distText else "--"
                    )
                    ActivitySubStat(
                        icon = Icons.Outlined.Timer,
                        tint = MaterialTheme.colorScheme.primary,
                        label = "Active",
                        value = if (steps != null) "$activeMin min" else "--"
                    )
                    ActivitySubStat(
                        icon = Icons.Outlined.LocalFireDepartment,
                        tint = RealLinkPalette.CaloriesAmber,
                        label = "Calories",
                        value = if (steps != null) "$calories kcal" else "--"
                    )
                }
            }
        }

        // Heart Rate Card + Live 24h Sparkline Chart
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable { activeTrendMetric = TrendMetric.HEART_RATE }
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Favorite,
                            contentDescription = null,
                            tint = RealLinkPalette.HeartRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Heart Rate", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = state.health.heartRateBpm?.toString() ?: "--",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "bpm",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                    }
                }

                if (state.health.heartRateHistory.size >= 2) {
                    HeartRateSparkline(
                        points = state.health.heartRateHistory,
                        lineColor = RealLinkPalette.HeartRed,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(76.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Min ${state.health.minHeartRateBpm ?: "--"} bpm",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        state.health.restingHeartRateBpm?.let { rest ->
                            Text(
                                text = "Resting $rest bpm",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Max ${state.health.maxHeartRateBpm ?: "--"} bpm",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Text(
                        text = "Sync with your watch to load today's 5-minute heart rate timeline.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2-Column Secondary Metrics: SpO2 & Sleep (tap for 7-day trend)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricTileCard(
                icon = Icons.Outlined.Air,
                tint = RealLinkPalette.Spo2Blue,
                title = "SpO2",
                value = state.health.spo2Percent?.let { "$it%" } ?: "--",
                subtitle = if (state.health.spo2Percent != null) "Tap for 7d trend" else "No reading today",
                onClick = { activeTrendMetric = TrendMetric.SPO2 },
                modifier = Modifier.weight(1f)
            )
            MetricTileCard(
                icon = Icons.Outlined.Bedtime,
                tint = RealLinkPalette.SleepIndigo,
                title = "Sleep",
                value = state.health.sleepMinutes?.let { "${it / 60}h ${it % 60}m" } ?: "--",
                subtitle = if (state.health.sleepMinutes != null) "Tap for 7d trend" else "No sleep log",
                onClick = { activeTrendMetric = TrendMetric.SLEEP },
                modifier = Modifier.weight(1f)
            )
        }

        // Recent Workouts & 5-GNSS GPS Sessions
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.DirectionsRun,
                            contentDescription = null,
                            tint = stepsAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Text("Recent Workouts", style = MaterialTheme.typography.titleMedium)
                    }
                    if (state.workouts.isNotEmpty()) {
                        Text(
                            text = "${state.workouts.size} logged",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (state.workouts.isEmpty()) {
                    Text(
                        text = "Sync your watch or Health Connect to view workouts and 5-GNSS GPS routes here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.workouts.take(4).forEachIndexed { idx, w ->
                        val dateStr = DateTimeFormatter.ofPattern("MMM d · HH:mm")
                            .withZone(ZoneId.systemDefault())
                            .format(Instant.ofEpochMilli(w.startEpochMs))
                        val distStr = if (w.distanceMeters > 0) {
                            if (state.unitSystem == UnitSystem.IMPERIAL) {
                                " · %.2f mi".format(w.distanceMeters / 1609.34)
                            } else {
                                " · %.2f km".format(w.distanceMeters / 1000.0)
                            }
                        } else ""
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedWorkout = w }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(w.sportLabel, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    if (w.gpsTrack.size >= 2) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = "GPS route",
                                            tint = stepsAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "$dateStr · ${formatDuration(w.durationSeconds)}$distStr",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = "View workout",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < minOf(state.workouts.size, 4) - 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f))
                        }
                    }
                }
            }
        }

        // Google Health Connect Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Google Health Connect", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = when {
                        state.healthConnectStatus == HealthConnectStatus.UNAVAILABLE ->
                            "Health Connect is not installed on this device."
                        state.healthConnectStatus == HealthConnectStatus.UPDATE_REQUIRED ->
                            "Update Google Health Connect from the Play Store to sync."
                        !state.healthConnectGranted ->
                            "Grant access to push Steps, Heart Rate timeline, SpO2, and Sleep directly into Google Health Connect."
                        else ->
                            "Two-way sync: upserts watch metrics without duplicates and imports external weight & workouts."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                state.lastHealthSyncMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                if (state.healthConnectStatus == HealthConnectStatus.AVAILABLE) {
                    if (!state.healthConnectGranted) {
                        OutlinedButton(
                            onClick = onRequestHealthPermissions,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Grant Health Connect Access")
                        }
                    } else {
                        Button(
                            onClick = onSyncHealthConnect,
                            enabled = !state.isSyncingHealthConnect && state.health.hasAnyMetric,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            if (state.isSyncingHealthConnect) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text("Sync Two-Way with Health Connect")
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
private fun ActivitySubStat(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MetricTileCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    value: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun HeartRateSparkline(
    points: List<HeartRatePoint>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sample = if (points.size > 60) {
            val step = points.size / 60
            points.filterIndexed { idx, _ -> idx % step == 0 || idx == points.lastIndex }
        } else points

        val minVal = (sample.minOf { it.bpm } - 5).coerceAtLeast(30)
        val maxVal = (sample.maxOf { it.bpm } + 5).coerceAtLeast(minVal + 10)
        val range = (maxVal - minVal).toFloat()

        val linePath = Path()
        val fillPath = Path()
        val dx = size.width / (sample.size - 1).coerceAtLeast(1)

        sample.forEachIndexed { idx, pt ->
            val x = idx * dx
            val y = size.height - ((pt.bpm - minVal) / range) * size.height
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

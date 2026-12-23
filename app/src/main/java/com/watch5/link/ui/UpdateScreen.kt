package com.watch5.link.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.watch5.link.R
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ReleaseEntry
import com.watch5.link.ui.theme.RealLinkPalette

private enum class UpdateScreenStage {
    LOADING,
    DETAILS,
    DOWNLOADING,
    INSTALLING,
    ERROR
}

internal sealed interface ChangelogBlock {
    data class Heading(val text: String) : ChangelogBlock
    data class Bullet(val text: String) : ChangelogBlock
    data class Paragraph(val text: String) : ChangelogBlock
}

private val INLINE_MD_REGEX = Regex("""`([^`]+)`|\*\*(.+?)\*\*""")

internal fun parseMarkdownBlocks(raw: String): List<ChangelogBlock> {
    val result = mutableListOf<ChangelogBlock>()
    raw.lines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return@forEach
        when {
            trimmed.startsWith("#") -> {
                val heading = trimmed.trimStart('#').trim()
                if (heading.isNotEmpty()) result.add(ChangelogBlock.Heading(heading))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                val item = trimmed.drop(2).trim()
                if (item.isNotEmpty()) result.add(ChangelogBlock.Bullet(item))
            }
            else -> result.add(ChangelogBlock.Paragraph(trimmed))
        }
    }
    return result
}

@Composable
private fun rememberFormattedMarkdownText(text: String): AnnotatedString {
    val codeBg = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
    val codeFg = MaterialTheme.colorScheme.onSecondaryContainer
    val ink = MaterialTheme.colorScheme.onSurface
    return buildAnnotatedString {
        var cursor = 0
        for (match in INLINE_MD_REGEX.findAll(text)) {
            if (match.range.first > cursor) {
                append(text.substring(cursor, match.range.first))
            }
            val codeText = match.groups[1]?.value
            val boldText = match.groups[2]?.value
            when {
                codeText != null -> {
                    withStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            background = codeBg,
                            color = codeFg
                        )
                    ) {
                        append(" $codeText ")
                    }
                }
                boldText != null -> {
                    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = ink)) {
                        append(boldText)
                    }
                }
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(
    state: Watch5UiState,
    appVersion: String,
    onRetry: () -> Unit,
    onDownload: () -> Unit,
    onBack: () -> Unit
) {
    val stage = when {
        state.isDownloadingUpdate -> UpdateScreenStage.DOWNLOADING
        state.updateInstallTriggered -> UpdateScreenStage.INSTALLING
        state.isCheckingUpdate -> UpdateScreenStage.LOADING
        state.updateError != null -> UpdateScreenStage.ERROR
        else -> UpdateScreenStage.DETAILS
    }

    val hasNewer = state.updateInfo?.isNewer == true
    val targetVersion = state.updateInfo?.versionTag ?: "v$appVersion"

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_reallink_mark),
                            contentDescription = "Real-link icon",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                        )
                        Column {
                            Text(
                                text = when (stage) {
                                    UpdateScreenStage.DOWNLOADING -> "Downloading Update"
                                    UpdateScreenStage.INSTALLING -> "Ready to Install"
                                    else -> if (hasNewer) "Update Available" else "Changelog"
                                },
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Real-link · $targetVersion",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = stage != UpdateScreenStage.DOWNLOADING
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    AnimatedContent(
                        targetState = stage,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                        label = "updateFooter"
                    ) { footerStage ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (footerStage) {
                                UpdateScreenStage.DETAILS -> {
                                    val info = state.updateInfo
                                    if (info?.isNewer == true && !info.apkDownloadUrl.isNullOrBlank()) {
                                        OutlinedButton(
                                            onClick = onBack,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier.heightIn(min = 50.dp)
                                        ) {
                                            Text("Later")
                                        }
                                        Button(
                                            onClick = onDownload,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 50.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Download,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Update to ${info.versionTag}")
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = onRetry,
                                            shape = RoundedCornerShape(999.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 50.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Check Again")
                                        }
                                    }
                                }

                                UpdateScreenStage.ERROR -> {
                                    Button(
                                        onClick = onRetry,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                    ) {
                                        Text("Retry")
                                    }
                                }

                                UpdateScreenStage.INSTALLING -> {
                                    Button(
                                        onClick = onBack,
                                        shape = RoundedCornerShape(999.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 50.dp)
                                    ) {
                                        Text("Done")
                                    }
                                }

                                UpdateScreenStage.DOWNLOADING -> {
                                    Text(
                                        text = "Downloading signed release APK from GitHub...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                UpdateScreenStage.LOADING -> {
                                    Text(
                                        text = "Fetching release history...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = stage,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            label = "updateBody"
        ) { current ->
            when (current) {
                UpdateScreenStage.LOADING -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Checking latest releases...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                UpdateScreenStage.DOWNLOADING -> {
                    MorpheDownloadRingStage(
                        downloadedBytes = state.downloadProgressBytes,
                        totalBytes = state.downloadTotalBytes,
                        targetTag = targetVersion
                    )
                }

                UpdateScreenStage.INSTALLING -> {
                    val okColor = if (state.darkTheme) RealLinkPalette.ConnectedDark else RealLinkPalette.ConnectedLight
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(CircleShape)
                                    .background(okColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = okColor,
                                    modifier = Modifier.size(44.dp)
                                )
                            }
                            Text(
                                text = "Package Ready",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "The Android installer has been launched. Tap Install to upgrade Real-link in place.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                UpdateScreenStage.ERROR -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(48.dp)
                            )
                            Text("Update Check Failed", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = state.updateError ?: "Could not reach GitHub Releases.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                UpdateScreenStage.DETAILS -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Top summary banner (Morphe-style)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (hasNewer) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (hasNewer) {
                                        "v$appVersion  ->  $targetVersion"
                                    } else {
                                        "Up to date (v$appVersion)"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (hasNewer) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = if (hasNewer) {
                                        "A newer signed release is ready to download and install."
                                    } else {
                                        "You are running the latest version of Real-link."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (state.releaseHistory.isEmpty()) {
                            Text(
                                text = "No published releases found yet.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            state.releaseHistory.forEachIndexed { idx, entry ->
                                val isInstalled = entry.versionTag.removePrefix("v").removePrefix("V") == appVersion
                                ChangelogTimelineNode(
                                    entry = entry,
                                    isFirst = idx == 0,
                                    isLast = idx == state.releaseHistory.lastIndex,
                                    isInstalled = isInstalled
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MorpheDownloadRingStage(
    downloadedBytes: Long,
    totalBytes: Long,
    targetTag: String
) {
    val rawProgress = if (totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 200f),
        label = "dlProgress"
    )
    val infinite = rememberInfiniteTransition(label = "ringSpin")
    val orbitAngle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitAngle"
    )
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(220.dp)) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 12.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    drawArc(
                        color = track,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                    if (totalBytes > 0L) {
                        drawArc(
                            color = primary,
                            startAngle = -90f,
                            sweepAngle = (360f * animatedProgress).coerceAtLeast(8f),
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    } else {
                        drawArc(
                            color = primary,
                            startAngle = orbitAngle,
                            sweepAngle = 95f,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (totalBytes > 0L) "${(animatedProgress * 100).toInt()}%" else "...",
                        style = MaterialTheme.typography.displayLarge
                    )
                    Text(
                        text = targetTag,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val dlMb = downloadedBytes / (1024.0 * 1024.0)
            val totalMb = totalBytes / (1024.0 * 1024.0)
            Text(
                text = if (totalBytes > 0L) "%.1f MB / %.1f MB".format(dlMb, totalMb) else "%.1f MB downloaded".format(dlMb),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChangelogTimelineNode(
    entry: ReleaseEntry,
    isFirst: Boolean,
    isLast: Boolean,
    isInstalled: Boolean
) {
    val railColor = MaterialTheme.colorScheme.outline
    val nodeColor = if (isFirst || isInstalled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val blocks = parseMarkdownBlocks(entry.releaseNotes)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Vertical timeline rail + node
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight()
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val nodeY = 16.dp.toPx()
                if (!isFirst) {
                    drawLine(
                        color = railColor,
                        start = Offset(cx, 0f),
                        end = Offset(cx, nodeY - 6.dp.toPx()),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                if (!isLast) {
                    drawLine(
                        color = railColor,
                        start = Offset(cx, nodeY + 6.dp.toPx()),
                        end = Offset(cx, size.height),
                        strokeWidth = 2.dp.toPx()
                    )
                }
                if (isFirst) {
                    drawCircle(
                        color = nodeColor.copy(alpha = 0.22f),
                        radius = 10.dp.toPx(),
                        center = Offset(cx, nodeY)
                    )
                }
                drawCircle(
                    color = nodeColor,
                    radius = 5.5.dp.toPx(),
                    center = Offset(cx, nodeY)
                )
            }
        }

        // Release card
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        Text(
                            text = entry.versionTag,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (isInstalled) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Installed",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                    if (entry.publishedAt.isNotBlank()) {
                        Text(
                            text = entry.publishedAt,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                blocks.forEach { block ->
                    when (block) {
                        is ChangelogBlock.Heading -> {
                            Text(
                                text = block.text,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                        is ChangelogBlock.Bullet -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                                Text(
                                    text = rememberFormattedMarkdownText(block.text),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        is ChangelogBlock.Paragraph -> {
                            Text(
                                text = rememberFormattedMarkdownText(block.text),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

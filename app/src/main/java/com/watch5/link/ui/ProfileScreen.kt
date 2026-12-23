package com.watch5.link.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.UserProfile

@Composable
fun ProfileScreen(
    state: Watch5UiState,
    onAutoSaveProfile: (UserProfile) -> Unit,
    onSaveProfile: (UserProfile) -> Unit,
    onPickAvatar: (Uri) -> Unit
) {
    val p = state.profile
    var name by remember { mutableStateOf(p.displayName) }
    var isMale by remember { mutableStateOf(p.genderMale) }
    var height by remember { mutableStateOf(p.heightCm.toString()) }
    var weight by remember { mutableStateOf(p.weightKg.toString()) }
    var birthYear by remember { mutableStateOf(p.birthYear.toString()) }
    var stepGoal by remember { mutableStateOf(p.stepGoal.toString()) }
    var calGoal by remember { mutableStateOf(p.calorieGoalKcal.toString()) }
    var savedFeedback by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onPickAvatar(uri)
        }
    }

    val avatarBitmap = remember(p.avatarPath, state.statusBanner) {
        p.avatarPath?.let { path -> runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull() }
    }

    // Auto-save edits immediately so profile data never gets lost across tab switches or app updates
    LaunchedEffect(name, isMale, height, weight, birthYear, stepGoal, calGoal) {
        val hVal = height.toIntOrNull()
        val wVal = weight.toIntOrNull()
        val yVal = birthYear.toIntOrNull()
        val sVal = stepGoal.toIntOrNull()
        val cVal = calGoal.toIntOrNull()
        if (hVal != null && hVal in 100..230 &&
            wVal != null && wVal in 20..250 &&
            yVal != null && yVal in 1920..2025 &&
            sVal != null && sVal in 1000..100000 &&
            cVal != null && cVal in 100..5000
        ) {
            onAutoSaveProfile(
                p.copy(
                    displayName = name,
                    genderMale = isMale,
                    heightCm = hVal,
                    weightKg = wVal,
                    birthYear = yVal,
                    stepGoal = sVal,
                    calorieGoalKcal = cVal
                )
            )
        }
    }

    val hMeters = (height.toDoubleOrNull() ?: p.heightCm.toDouble()) / 100.0
    val wKg = weight.toDoubleOrNull() ?: p.weightKg.toDouble()
    val bmi = if (hMeters > 0.5) wKg / (hMeters * hMeters) else 0.0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Profile Header Card with tappable Gallery Photo Avatar
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clickable {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                ) {
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name.trim().firstOrNull()?.uppercase() ?: "U",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoCamera,
                            contentDescription = "Change photo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(name.ifBlank { "User" }, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "BMI %.1f · %d cm · %d kg".format(
                            bmi,
                            height.toIntOrNull() ?: p.heightCm,
                            weight.toIntOrNull() ?: p.weightKg
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Tap avatar to choose photo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Body Metrics Form
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Personal Metrics", style = MaterialTheme.typography.titleMedium)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24); savedFeedback = null },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isMale,
                        onClick = { isMale = true },
                        label = { Text("Male") }
                    )
                    FilterChip(
                        selected = !isMale,
                        onClick = { isMale = false },
                        label = { Text("Female") }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = height,
                        onValueChange = { height = it.filter(Char::isDigit).take(3); savedFeedback = null },
                        label = { Text("Height (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { weight = it.filter(Char::isDigit).take(3); savedFeedback = null },
                        label = { Text("Weight (kg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = birthYear,
                    onValueChange = { birthYear = it.filter(Char::isDigit).take(4); savedFeedback = null },
                    label = { Text("Birth Year") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Daily Activity Goals
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Daily Goals", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = stepGoal,
                        onValueChange = { stepGoal = it.filter(Char::isDigit).take(6); savedFeedback = null },
                        label = { Text("Step Goal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = calGoal,
                        onValueChange = { calGoal = it.filter(Char::isDigit).take(4); savedFeedback = null },
                        label = { Text("Calories (kcal)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                savedFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Button(
                    onClick = {
                        onSaveProfile(
                            p.copy(
                                displayName = name,
                                genderMale = isMale,
                                heightCm = height.toIntOrNull() ?: p.heightCm,
                                weightKg = weight.toIntOrNull() ?: p.weightKg,
                                birthYear = birthYear.toIntOrNull() ?: p.birthYear,
                                stepGoal = stepGoal.toIntOrNull() ?: p.stepGoal,
                                calorieGoalKcal = calGoal.toIntOrNull() ?: p.calorieGoalKcal
                            )
                        )
                        savedFeedback = if (state.connectionState == ConnectionState.CONNECTED) {
                            "Profile saved and synced to Realme Watch 5"
                        } else {
                            "Profile saved locally"
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(
                        if (state.connectionState == ConnectionState.CONNECTED) {
                            "Save & Sync to Watch"
                        } else {
                            "Save Profile"
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}

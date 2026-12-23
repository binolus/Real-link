package com.watch5.link.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.watch5.link.data.Watch5UiState
import com.watch5.link.protocol.ConnectionState
import com.watch5.link.protocol.UserProfile

@Composable
fun ProfileScreen(
    state: Watch5UiState,
    onSaveProfile: (UserProfile) -> Unit
) {
    val p = state.profile
    var name by remember(p.displayName) { mutableStateOf(p.displayName) }
    var isMale by remember(p.genderMale) { mutableStateOf(p.genderMale) }
    var height by remember(p.heightCm) { mutableStateOf(p.heightCm.toString()) }
    var weight by remember(p.weightKg) { mutableStateOf(p.weightKg.toString()) }
    var birthYear by remember(p.birthYear) { mutableStateOf(p.birthYear.toString()) }
    var stepGoal by remember(p.stepGoal) { mutableStateOf(p.stepGoal.toString()) }
    var calGoal by remember(p.calorieGoalKcal) { mutableStateOf(p.calorieGoalKcal.toString()) }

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
        // Profile Header Card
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
                        .size(56.dp)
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
                    onValueChange = { name = it.take(24) },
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
                        onValueChange = { height = it.filter(Char::isDigit).take(3) },
                        label = { Text("Height (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = weight,
                        onValueChange = { weight = it.filter(Char::isDigit).take(3) },
                        label = { Text("Weight (kg)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = birthYear,
                    onValueChange = { birthYear = it.filter(Char::isDigit).take(4) },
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
                        onValueChange = { stepGoal = it.filter(Char::isDigit).take(6) },
                        label = { Text("Step Goal") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = calGoal,
                        onValueChange = { calGoal = it.filter(Char::isDigit).take(4) },
                        label = { Text("Calories (kcal)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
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

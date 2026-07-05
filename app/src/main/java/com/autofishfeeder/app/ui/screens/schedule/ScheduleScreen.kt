package com.autofishfeeder.app.ui.screens.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autofishfeeder.app.data.repository.FeederRepository
import com.autofishfeeder.app.ui.components.InfoCard
import com.autofishfeeder.app.ui.components.StatusChip
import com.autofishfeeder.app.ui.shared.DeviceClockViewModel
import com.autofishfeeder.app.ui.theme.Coral
import com.autofishfeeder.app.ui.theme.OceanBlue
import com.autofishfeeder.app.ui.theme.SuccessGreen

@Composable
fun ScheduleScreen(
    repository: FeederRepository,
    deviceClock: DeviceClockViewModel,
    viewModel: ScheduleViewModel = viewModel(
        factory = ScheduleViewModel.Factory(repository, deviceClock)
    )
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val clockState by deviceClock.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Feeding Schedule",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = OceanBlue
        )
        Text(
            text = "Each schedule has its own countdown to the set feed time.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )

        uiState.message?.let { message ->
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isSuccessMessage) {
                        SuccessGreen.copy(alpha = 0.12f)
                    } else {
                        Coral.copy(alpha = 0.12f)
                    }
                )
            ) {
                Text(
                    text = message,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.isSuccessMessage) SuccessGreen else Coral,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        InfoCard(title = "RTC Status") {
            when (clockState.rtcOk) {
                true -> StatusChip(label = "RTC OK — auto feed can run", isPositive = true)
                false -> StatusChip(
                    label = "RTC not detected — schedule will NOT auto-feed",
                    isPositive = false
                )
                null -> Text(
                    text = "RTC status unknown",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        uiState.slots.forEachIndexed { index, slot ->
            val countdown = uiState.slotCountdowns.getOrNull(index)
            InfoCard(title = "Schedule ${slot.slotNumber}") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable")
                    Switch(
                        checked = slot.enabled,
                        onCheckedChange = { viewModel.toggleSlot(index, it) },
                        enabled = !uiState.isLoading && !uiState.isSaving
                    )
                }
                OutlinedTextField(
                    value = slot.timeInput,
                    onValueChange = { viewModel.updateTimeInput(index, it) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Feed time (HH:MM)") },
                    placeholder = { Text("08:00") },
                    enabled = slot.enabled && !uiState.isLoading && !uiState.isSaving,
                    singleLine = true
                )
                Text(
                    text = scheduleCountdownLabel(
                        enabled = slot.enabled,
                        countdown = countdown
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                )
            }
        }

        if (uiState.isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        Button(
            onClick = viewModel::saveSchedule,
            modifier = Modifier.fillMaxWidth(),
            enabled = !uiState.isLoading && !uiState.isSaving
        ) {
            if (uiState.isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Text("Send Schedule to ESP32")
            }
        }

        Button(
            onClick = viewModel::loadSchedule,
            modifier = Modifier.fillMaxWidth(),
            enabled = !uiState.isLoading && !uiState.isSaving
        ) {
            Text("Reload from ESP32")
        }
    }
}

private fun scheduleCountdownLabel(enabled: Boolean, countdown: String?): String = when {
    !enabled -> "Disabled"
    countdown == null -> "Syncing ESP32 time..."
    countdown == "Invalid time" -> "Enter valid HH:MM"
    else -> "Feeds in $countdown"
}

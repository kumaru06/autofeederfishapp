package com.autofishfeeder.app.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.autofishfeeder.app.ui.components.StatusRow
import com.autofishfeeder.app.ui.theme.Coral
import com.autofishfeeder.app.ui.theme.DeepBlue
import com.autofishfeeder.app.ui.theme.OceanBlue
import com.autofishfeeder.app.ui.theme.SuccessGreen
import com.autofishfeeder.app.ui.util.StatusFormatter

@Composable
fun HomeScreen(
    repository: FeederRepository,
    viewModel: HomeViewModel = viewModel(factory = HomeViewModel.Factory(repository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val status = uiState.status
    val isOnline = uiState.isConnected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "pHisda",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = OceanBlue
                )
                Text(
                    text = "Main Dashboard",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
            FilledTonalIconButton(onClick = viewModel::refreshStatus) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh")
            }
        }

        StatusChip(
            label = StatusFormatter.onlineLabel(isConnected = isOnline),
            isPositive = isOnline
        )

        if (uiState.isLoading && status == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        uiState.message?.let {
            Text(text = it, color = Coral, style = MaterialTheme.typography.bodyMedium)
        }

        InfoCard(title = "pH Monitoring") {
            status?.ph?.let {
                StatusRow("Current pH", String.format("%.2f", it))
                StatusRow("pH Status", StatusFormatter.phStatusLabel(status.phStatus, status.ph))
            } ?: StatusRow("Current pH", "--")
        }

        InfoCard(title = "System Status") {
            StatusRow("System State", StatusFormatter.systemStateLabel(status?.systemState, status?.feeding == true))
            StatusRow("Feeder Condition", StatusFormatter.feederConditionLabel(status, isOnline))
            StatusRow("RTC Status", StatusFormatter.rtcLabel(status?.rtcOk))
            StatusRow("ESP32", StatusFormatter.onlineLabel(isConnected = isOnline))
        }

        InfoCard(title = "Blower Control") {
            if (status?.blowerApi == false || status?.firmwareVersion == null) {
                Text(
                    text = "Old ESP32 firmware — re-upload FishFeederMain.ino (need v2.1+)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Coral
                )
            }
            val blowerOn = status?.blowerOn == true
            Button(
                onClick = viewModel::toggleBlower,
                enabled = !uiState.isBlowerLoading && isOnline,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (blowerOn) OceanBlue else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (blowerOn) MaterialTheme.colorScheme.onPrimary else DeepBlue
                )
            ) {
                if (uiState.isBlowerLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = if (blowerOn) MaterialTheme.colorScheme.onPrimary else DeepBlue
                    )
                } else {
                    Icon(Icons.Default.Air, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(
                        text = if (blowerOn) "  Blower ON" else "  Blower OFF",
                        modifier = Modifier.padding(start = 4.dp),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            uiState.blowerMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (msg.contains("failed", ignoreCase = true) || msg.contains("404", ignoreCase = true)) {
                        Coral
                    } else {
                        SuccessGreen
                    }
                )
            }
        }

        InfoCard(title = "Last Feed Status") {
            val time = status?.lastFeedTime ?: "--"
            val date = status?.lastFeedDate ?: "--"
            val type = status?.lastFeedType
            StatusRow("Last feed time", time)
            StatusRow("Last feed date", date)
            StatusRow("Feed type", StatusFormatter.lastFeedTypeLabel(type))
            StatusRow("Connection", StatusFormatter.onlineLabel(isConnected = isOnline))
        }

        InfoCard(title = "Feed Now") {
            Text(
                text = "Remotely activate servo, stepper, and blower sequence.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = viewModel::feedNow,
                enabled = !uiState.isFeeding && isOnline && status?.feeding != true,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (uiState.isFeeding) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text("  Feeding...", modifier = Modifier.padding(start = 8.dp))
                } else {
                    Icon(Icons.Default.Restaurant, contentDescription = null)
                    Text("  Feed Now", modifier = Modifier.padding(start = 8.dp))
                }
            }
            StatusRow(
                "Feed status",
                when {
                    uiState.isFeeding || status?.feeding == true -> "Feeding"
                    uiState.feedMessage?.contains("complete", ignoreCase = true) == true -> "Finished"
                    else -> "Idle"
                }
            )
        }

        uiState.feedMessage?.let {
            Text(text = it, color = SuccessGreen, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

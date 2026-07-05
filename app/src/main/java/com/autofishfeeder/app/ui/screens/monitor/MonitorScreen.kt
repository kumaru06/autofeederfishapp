package com.autofishfeeder.app.ui.screens.monitor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import com.autofishfeeder.app.ui.components.PhLineChart
import com.autofishfeeder.app.ui.components.StatusChip
import com.autofishfeeder.app.ui.components.StatusRow
import com.autofishfeeder.app.ui.theme.Coral
import com.autofishfeeder.app.ui.theme.OceanBlue
import com.autofishfeeder.app.ui.theme.PhAcidAmber
import com.autofishfeeder.app.ui.theme.PhAlkalineCoral
import com.autofishfeeder.app.ui.theme.PhSafeGreen
import com.autofishfeeder.app.ui.util.StatusFormatter

@Composable
fun MonitorScreen(
    repository: FeederRepository,
    viewModel: MonitorViewModel = viewModel(factory = MonitorViewModel.Factory(repository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val status = uiState.status
    val isConnected = uiState.isConnected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "System Monitor",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = OceanBlue
        )

        InfoCard(title = "pH Monitoring") {
            status?.ph?.let { ph ->
                Text(
                    text = String.format("%.2f", ph),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = phColor(ph)
                )
                StatusRow("Status", StatusFormatter.phStatusLabel(status.phStatus, status.ph))
            } ?: Text(
                text = "No reading yet",
                style = MaterialTheme.typography.bodyLarge
            )

            if (uiState.phHistory.isEmpty()) {
                Text(
                    text = "Graph builds as readings arrive (auto-refresh every 15s).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            } else {
                PhLineChart(readings = uiState.phHistory)
            }

            Button(
                onClick = { viewModel.refresh(forceGraphSample = true) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Text("  Refresh pH Reading", modifier = Modifier.padding(start = 4.dp))
            }
        }

        InfoCard(title = "System Status") {
            StatusRow("Feeder condition", StatusFormatter.feederConditionLabel(status, isConnected))
            StatusRow("System state", StatusFormatter.systemStateLabel(status?.systemState, status?.feeding == true))
            StatusRow("RTC module", StatusFormatter.rtcLabel(status?.rtcOk))
            StatusChip(
                label = "ESP32: ${StatusFormatter.onlineLabel(isConnected = isConnected)}",
                isPositive = isConnected
            )
        }

        InfoCard(title = "Last Feed Record") {
            StatusRow("Date", status?.lastFeedDate ?: "--")
            StatusRow("Time", status?.lastFeedTime ?: "--")
            StatusRow("Type", StatusFormatter.lastFeedTypeLabel(status?.lastFeedType))
            StatusRow("Device", StatusFormatter.onlineLabel(isConnected = isConnected))
        }

        if (uiState.isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                color = OceanBlue
            )
        }

        uiState.message?.let {
            Text(text = it, color = Coral, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun phColor(ph: Float) = when {
    ph < 6.5f -> PhAcidAmber
    ph > 8.0f -> PhAlkalineCoral
    else -> PhSafeGreen
}

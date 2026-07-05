package com.autofishfeeder.app.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.repository.FeederRepository
import com.autofishfeeder.app.ui.components.InfoCard

@Composable
fun SettingsScreen(
    repository: FeederRepository,
    onChangeDevice: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(repository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "pHisda Setup",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "MQTT remote setup — control your feeder from any network.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )

        InfoCard(title = "MQTT Connection") {
            OutlinedTextField(
                value = uiState.deviceId,
                onValueChange = viewModel::onDeviceIdChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Device ID") },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.mqttBroker,
                onValueChange = viewModel::onBrokerChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("MQTT Broker") },
                singleLine = true
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = uiState.mqttPort,
                onValueChange = viewModel::onPortChanged,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("MQTT Port") },
                singleLine = true
            )
        }

        InfoCard(title = "Default Feed Duration") {
            Text("${uiState.feedSeconds} seconds")
            Slider(
                value = uiState.feedSeconds.toFloat(),
                onValueChange = { viewModel.onFeedSecondsChanged(it.toInt()) },
                valueRange = 1f..30f,
                steps = 28
            )
        }

        if (uiState.isLoading) {
            CircularProgressIndicator(modifier = Modifier.fillMaxWidth())
        } else {
            Button(
                onClick = viewModel::testConnection,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test MQTT Connection")
            }
            Button(
                onClick = viewModel::saveSettings,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Settings")
            }
        }

        InfoCard(title = "App") {
            Text("pHisda — Auto Fish Feeder")
            Text("Remote feeding, blower, schedule, and pH monitoring via MQTT.")
        }

        Button(
            onClick = onChangeDevice,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Setup New Device")
        }

        uiState.message?.let { message ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

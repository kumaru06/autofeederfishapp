package com.autofishfeeder.app.ui.screens.connect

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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.repository.FeederRepository

@Composable
fun ConnectScreen(
    repository: FeederRepository,
    onConnected: () -> Unit,
    viewModel: ConnectViewModel = viewModel(factory = ConnectViewModel.Factory(repository))
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "pHisda",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Connect via MQTT — works on any network (WiFi, mobile data, etc.).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Text(
            text = "Device ID must match MQTT_DEVICE_ID in FishFeederMain.ino.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Spacer(modifier = Modifier.height(24.dp))

        OutlinedTextField(
            value = uiState.deviceId,
            onValueChange = viewModel::onDeviceIdChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Device ID") },
            placeholder = { Text("phisfda01") },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = uiState.mqttBroker,
            onValueChange = viewModel::onBrokerChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("MQTT Broker") },
            placeholder = { Text(SettingsDataStore.DEFAULT_MQTT_BROKER) },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = uiState.mqttPort,
            onValueChange = viewModel::onPortChanged,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("MQTT Port") },
            placeholder = { Text(SettingsDataStore.DEFAULT_MQTT_PORT.toString()) },
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (uiState.isLoading) {
            CircularProgressIndicator()
        } else {
            OutlinedButton(
                onClick = viewModel::testConnection,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Test MQTT Connection")
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { viewModel.saveAndContinue(onConnected) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save & Continue")
            }
        }

        uiState.message?.let { message ->
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = message,
                color = if (uiState.isSuccess) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

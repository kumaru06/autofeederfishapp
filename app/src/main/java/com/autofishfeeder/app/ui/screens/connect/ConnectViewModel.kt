package com.autofishfeeder.app.ui.screens.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.mqtt.FeederMqttClient
import com.autofishfeeder.app.data.repository.FeederRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConnectUiState(
    val deviceId: String = "",
    val mqttBroker: String = SettingsDataStore.DEFAULT_MQTT_BROKER,
    val mqttPort: String = SettingsDataStore.DEFAULT_MQTT_PORT.toString(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val isSuccess: Boolean = false
)

class ConnectViewModel(
    private val repository: FeederRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.deviceId.collect { id ->
                if (id.isNotBlank() && _uiState.value.deviceId.isBlank()) {
                    _uiState.update { it.copy(deviceId = id) }
                }
            }
        }
        viewModelScope.launch {
            repository.mqttBroker.collect { broker ->
                _uiState.update { it.copy(mqttBroker = broker) }
            }
        }
        viewModelScope.launch {
            repository.mqttPort.collect { port ->
                _uiState.update { it.copy(mqttPort = port.toString()) }
            }
        }
    }

    fun onDeviceIdChanged(value: String) {
        _uiState.update { it.copy(deviceId = value, message = null, isSuccess = false) }
    }

    fun onBrokerChanged(value: String) {
        _uiState.update { it.copy(mqttBroker = value, message = null, isSuccess = false) }
    }

    fun onPortChanged(value: String) {
        _uiState.update { it.copy(mqttPort = value, message = null, isSuccess = false) }
    }

    fun testConnection() {
        val validationError = validateInput()
        if (validationError != null) {
            _uiState.update { it.copy(message = validationError) }
            return
        }

        val deviceId = _uiState.value.deviceId.trim()
        val broker = _uiState.value.mqttBroker.trim()
        val port = _uiState.value.mqttPort.trim().toInt()

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null, isSuccess = false) }
            repository.testConnection(deviceId, broker, port)
                .onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = true,
                            message = "Connected via MQTT! pH: ${status.ph ?: "--"}"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            message = error.message ?: "MQTT connection failed."
                        )
                    }
                }
        }
    }

    fun saveAndContinue(onSaved: () -> Unit) {
        val validationError = validateInput()
        if (validationError != null) {
            _uiState.update { it.copy(message = validationError) }
            return
        }

        val deviceId = _uiState.value.deviceId.trim()
        val broker = _uiState.value.mqttBroker.trim()
        val port = _uiState.value.mqttPort.trim().toInt()

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            repository.testConnection(deviceId, broker, port)
                .onSuccess {
                    repository.saveDeviceId(deviceId)
                    repository.saveMqttBroker(broker)
                    repository.saveMqttPort(port)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = true,
                            message = "Device saved successfully."
                        )
                    }
                    onSaved()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isSuccess = false,
                            message = error.message ?: "Could not save device. Test connection first."
                        )
                    }
                }
        }
    }

    private fun validateInput(): String? {
        val deviceId = _uiState.value.deviceId.trim()
        val broker = _uiState.value.mqttBroker.trim()
        val portText = _uiState.value.mqttPort.trim()

        if (deviceId.isBlank()) {
            return "Enter the Device ID first."
        }
        if (!FeederMqttClient.isValidDeviceId(deviceId)) {
            return "Invalid Device ID. Use 3-32 letters, numbers, _ or -."
        }
        if (broker.isBlank()) {
            return "Enter the MQTT broker address."
        }
        val port = portText.toIntOrNull()
        if (port == null || port !in 1..65535) {
            return "Enter a valid MQTT port (1-65535)."
        }
        return null
    }

    class Factory(
        private val repository: FeederRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ConnectViewModel(repository) as T
        }
    }
}

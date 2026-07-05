package com.autofishfeeder.app.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.repository.FeederRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val deviceId: String = "",
    val mqttBroker: String = SettingsDataStore.DEFAULT_MQTT_BROKER,
    val mqttPort: String = SettingsDataStore.DEFAULT_MQTT_PORT.toString(),
    val feedSeconds: Int = SettingsDataStore.DEFAULT_FEED_SECONDS,
    val isLoading: Boolean = false,
    val message: String? = null
)

class SettingsViewModel(
    private val repository: FeederRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.deviceId.collect { id ->
                _uiState.update { it.copy(deviceId = id) }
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
        viewModelScope.launch {
            repository.defaultFeedSeconds.collect { seconds ->
                _uiState.update { it.copy(feedSeconds = seconds) }
            }
        }
    }

    fun onDeviceIdChanged(value: String) {
        _uiState.update { it.copy(deviceId = value, message = null) }
    }

    fun onBrokerChanged(value: String) {
        _uiState.update { it.copy(mqttBroker = value, message = null) }
    }

    fun onPortChanged(value: String) {
        _uiState.update { it.copy(mqttPort = value, message = null) }
    }

    fun onFeedSecondsChanged(value: Int) {
        _uiState.update { it.copy(feedSeconds = value.coerceIn(1, 30)) }
    }

    fun testConnection() {
        viewModelScope.launch {
            val deviceId = _uiState.value.deviceId.trim()
            val broker = _uiState.value.mqttBroker.trim()
            val port = _uiState.value.mqttPort.trim().toIntOrNull()

            if (deviceId.isBlank()) {
                _uiState.update { it.copy(message = "Enter Device ID first.") }
                return@launch
            }
            if (broker.isBlank() || port == null) {
                _uiState.update { it.copy(message = "Enter valid MQTT broker and port.") }
                return@launch
            }

            _uiState.update { it.copy(isLoading = true, message = null) }
            repository.testConnection(deviceId, broker, port)
                .onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            message = "Connected! pH: ${status.ph ?: "--"} | ${if (status.online) "Online" else "Offline"}"
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            message = error.message ?: "MQTT connection failed."
                        )
                    }
                }
        }
    }

    fun saveSettings() {
        viewModelScope.launch {
            val deviceId = _uiState.value.deviceId.trim()
            val broker = _uiState.value.mqttBroker.trim()
            val port = _uiState.value.mqttPort.trim().toIntOrNull()

            if (deviceId.isBlank()) {
                _uiState.update { it.copy(message = "Device ID cannot be empty.") }
                return@launch
            }
            if (broker.isBlank() || port == null) {
                _uiState.update { it.copy(message = "Enter valid MQTT broker and port.") }
                return@launch
            }

            _uiState.update { it.copy(isLoading = true, message = null) }
            repository.testConnection(deviceId, broker, port)
                .onSuccess {
                    repository.saveDeviceId(deviceId)
                    repository.saveMqttBroker(broker)
                    repository.saveMqttPort(port)
                    repository.saveDefaultFeedSeconds(_uiState.value.feedSeconds)
                    _uiState.update {
                        it.copy(isLoading = false, message = "Settings saved.")
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            message = error.message ?: "Could not reach device."
                        )
                    }
                }
        }
    }

    class Factory(
        private val repository: FeederRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository) as T
        }
    }
}

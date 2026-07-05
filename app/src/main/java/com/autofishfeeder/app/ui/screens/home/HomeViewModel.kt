package com.autofishfeeder.app.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.api.StatusResponse
import com.autofishfeeder.app.data.repository.FeederRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardUiState(
    val isLoading: Boolean = false,
    val isConnected: Boolean = false,
    val isFeeding: Boolean = false,
    val isBlowerLoading: Boolean = false,
    val status: StatusResponse? = null,
    val message: String? = null,
    val feedMessage: String? = null,
    val blowerMessage: String? = null
)

class HomeViewModel(
    private val repository: FeederRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()

    init {
        refreshStatus()
    }

    fun refreshStatus() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, message = null) }
            repository.getStatus()
                .onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isConnected = true,
                            status = status,
                            message = null
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isConnected = false,
                            status = null,
                            message = error.message ?: "Device offline or unreachable."
                        )
                    }
                }
        }
    }

    fun feedNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(isFeeding = true, feedMessage = null) }
            repository.feed()
                .onSuccess { response ->
                    _uiState.update {
                        it.copy(
                            isFeeding = false,
                            feedMessage = response.message ?: "Feed complete!"
                        )
                    }
                    refreshStatus()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isFeeding = false,
                            feedMessage = error.message ?: "Feed command failed."
                        )
                    }
                }
        }
    }

    fun setBlower(on: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBlowerLoading = true, blowerMessage = null) }
            repository.setBlower(on)
                .onSuccess { response ->
                    val blowerState = response.blowerOn ?: on
                    _uiState.update {
                        it.copy(
                            isBlowerLoading = false,
                            blowerMessage = response.message ?: if (blowerState) "Blower ON" else "Blower OFF",
                            status = it.status?.copy(blowerOn = blowerState) ?: it.status
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isBlowerLoading = false,
                            blowerMessage = error.message ?: "Blower failed — re-upload FishFeederMain.ino"
                        )
                    }
                }
        }
    }

    fun toggleBlower() {
        val current = _uiState.value.status?.blowerOn ?: false
        setBlower(!current)
    }

    class Factory(
        private val repository: FeederRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(repository) as T
        }
    }
}

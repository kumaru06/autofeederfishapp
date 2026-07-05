package com.autofishfeeder.app.ui.screens.monitor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.api.StatusResponse
import com.autofishfeeder.app.data.repository.FeederRepository
import com.autofishfeeder.app.ui.components.PhReading
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MonitorUiState(
    val isLoading: Boolean = false,
    val isConnected: Boolean = false,
    val status: StatusResponse? = null,
    val phHistory: List<PhReading> = emptyList(),
    val message: String? = null
)

class MonitorViewModel(
    private val repository: FeederRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(MonitorUiState())
    val uiState: StateFlow<MonitorUiState> = _uiState.asStateFlow()

    init {
        refresh()
        startAutoRefresh()
    }

    fun refresh(showLoading: Boolean = true, forceGraphSample: Boolean = false) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = showLoading, message = null) }
            repository.getStatus()
                .onSuccess { status ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isConnected = true,
                            status = status,
                            phHistory = appendPhReading(it.phHistory, status.ph, forceGraphSample)
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isConnected = false,
                            status = null,
                            message = error.message ?: "Could not refresh pH reading."
                        )
                    }
                }
        }
    }

    private fun startAutoRefresh() {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                refresh(showLoading = false)
            }
        }
    }

    private fun appendPhReading(
        history: List<PhReading>,
        ph: Float?,
        forceSample: Boolean
    ): List<PhReading> {
        if (ph == null) return history
        val last = history.lastOrNull()
        if (!forceSample && last != null) {
            val elapsedMs = System.currentTimeMillis() - last.timestampMs
            val delta = kotlin.math.abs(last.value - ph)
            if (elapsedMs < 10_000 && delta < 0.25f) {
                return history
            }
        }
        val updated = history + PhReading(timestampMs = System.currentTimeMillis(), value = ph)
        return if (updated.size > MAX_HISTORY) {
            updated.takeLast(MAX_HISTORY)
        } else {
            updated
        }
    }

    companion object {
        private const val MAX_HISTORY = 24
    }

    class Factory(
        private val repository: FeederRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MonitorViewModel(repository) as T
        }
    }
}

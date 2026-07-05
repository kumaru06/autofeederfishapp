package com.autofishfeeder.app.ui.screens.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.api.ScheduleSlotRequest
import com.autofishfeeder.app.data.repository.FeederRepository
import com.autofishfeeder.app.ui.shared.DeviceClockViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import retrofit2.HttpException

data class ScheduleSlotUi(
    val slotNumber: Int,
    val enabled: Boolean = false,
    val hour: Int = 8,
    val minute: Int = 0,
    val timeInput: String = "08:00"
)

data class ScheduleUiState(
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val slots: List<ScheduleSlotUi> = defaultSlots(),
    val message: String? = null,
    val isSuccessMessage: Boolean = false,
    val slotCountdowns: List<String?> = listOf(null, null, null)
)

fun defaultSlots(): List<ScheduleSlotUi> = listOf(
    ScheduleSlotUi(1, true, 8, 0, "08:00"),
    ScheduleSlotUi(2, true, 12, 0, "12:00"),
    ScheduleSlotUi(3, false, 18, 0, "18:00")
)

class ScheduleViewModel(
    private val repository: FeederRepository,
    private val deviceClock: DeviceClockViewModel
) : ViewModel() {

    private val _uiState = MutableStateFlow(ScheduleUiState())
    val uiState: StateFlow<ScheduleUiState> = _uiState.asStateFlow()

    init {
        loadSchedule()
        startCountdownTicker()
    }

    fun loadSchedule() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            repository.getSchedule()
                .onSuccess { response ->
                    val slots = if (response.slots.isEmpty()) {
                        defaultSlots()
                    } else {
                        response.slots.map { apiSlot ->
                            ScheduleSlotUi(
                                slotNumber = apiSlot.slot ?: 1,
                                enabled = apiSlot.enabled,
                                hour = apiSlot.hour,
                                minute = apiSlot.minute,
                                timeInput = apiSlot.time ?: formatTime(apiSlot.hour, apiSlot.minute)
                            )
                        }
                    }
                    _uiState.update { it.copy(isLoading = false, slots = slots) }
                    updateCountdowns()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            message = formatError(error, "Load schedule"),
                            isSuccessMessage = false
                        )
                    }
                }
        }
    }

    fun toggleSlot(index: Int, enabled: Boolean) {
        _uiState.update { state ->
            state.copy(
                slots = state.slots.mapIndexed { i, slot ->
                    if (i == index) slot.copy(enabled = enabled) else slot
                }
            )
        }
        updateCountdowns()
    }

    fun updateTimeInput(index: Int, value: String) {
        _uiState.update { state ->
            state.copy(
                slots = state.slots.mapIndexed { i, slot ->
                    if (i == index) slot.copy(timeInput = value) else slot
                }
            )
        }
        updateCountdowns()
    }

    fun saveSchedule() {
        val slots = _uiState.value.slots
        val parsedSlots = mutableListOf<ScheduleSlotUi>()

        for (slot in slots) {
            if (!slot.enabled) {
                parsedSlots.add(slot)
                continue
            }

            val normalized = normalizeTimeInput(slot.timeInput.trim())
            if (normalized == null) {
                _uiState.update {
                    it.copy(
                        message = "Schedule ${slot.slotNumber}: use HH:MM (example: 08:00)",
                        isSuccessMessage = false
                    )
                }
                return
            }

            val parts = normalized.split(":")
            parsedSlots.add(
                slot.copy(
                    timeInput = normalized,
                    hour = parts[0].toInt(),
                    minute = parts[1].toInt()
                )
            )
        }

        val requests = parsedSlots.map { slot ->
            ScheduleSlotRequest(enabled = slot.enabled, hour = slot.hour, minute = slot.minute)
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, message = null) }
            repository.setSchedule(requests)
                .onSuccess { response ->
                    val msg = response.message?.takeIf { it.isNotBlank() }
                        ?: "Schedule saved on ESP32."
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            slots = parsedSlots,
                            message = msg,
                            isSuccessMessage = true
                        )
                    }
                    deviceClock.refreshNow()
                    updateCountdowns()
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            message = formatError(error, "Send schedule"),
                            isSuccessMessage = false
                        )
                    }
                }
        }
    }

    private fun startCountdownTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                updateCountdowns()
            }
        }
    }

    private fun updateCountdowns() {
        val slots = _uiState.value.slots
        val nowSec = deviceClock.currentDeviceSecondsOfDay()

        val slotCountdowns = slots.map { slot ->
            when {
                !slot.enabled -> "Disabled"
                nowSec == null -> null
                else -> {
                    val target = resolveSlotTime(slot)
                    if (target == null) {
                        "Invalid time"
                    } else {
                        formatSlotCountdown(
                            DeviceClockViewModel.secondsUntil(target.first, target.second, nowSec)
                        )
                    }
                }
            }
        }

        _uiState.update {
            it.copy(slotCountdowns = slotCountdowns)
        }
    }

    private fun resolveSlotTime(slot: ScheduleSlotUi): Pair<Int, Int>? {
        val trimmed = slot.timeInput.trim()
        if (trimmed.isEmpty()) {
            return slot.hour to slot.minute
        }
        val normalized = normalizeTimeInput(trimmed) ?: return null
        val parts = normalized.split(":")
        return parts[0].toInt() to parts[1].toInt()
    }

    private fun formatSlotCountdown(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return "%02d:%02d:%02d".format(hours, minutes, seconds)
    }

    companion object {
        private val TIME_PATTERN = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")

        private fun formatTime(hour: Int, minute: Int): String =
            "%02d:%02d".format(hour, minute)

        private fun normalizeTimeInput(input: String): String? {
            if (!TIME_PATTERN.matches(input)) return null
            val parts = input.split(":")
            return "%02d:%02d".format(parts[0].toInt(), parts[1].toInt())
        }

        private fun formatError(error: Throwable, action: String): String = when (error) {
            is HttpException -> when (error.code()) {
                404 -> "$action failed (HTTP 404). Re-upload FishFeederMain.ino to ESP32."
                else -> "$action failed (HTTP ${error.code()})."
            }
            is IllegalStateException -> error.message ?: "Set ESP32 IP in Settings first."
            else -> error.message ?: "$action failed."
        }
    }

    class Factory(
        private val repository: FeederRepository,
        private val deviceClock: DeviceClockViewModel
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScheduleViewModel(repository, deviceClock) as T
        }
    }
}

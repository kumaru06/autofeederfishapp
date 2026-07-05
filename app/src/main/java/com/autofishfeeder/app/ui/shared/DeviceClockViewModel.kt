package com.autofishfeeder.app.ui.shared

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.autofishfeeder.app.data.repository.FeederRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DeviceClockState(
    val deviceTime: String? = null,
    val deviceDate: String? = null,
    val rtcOk: Boolean? = null
)

class DeviceClockViewModel(
    private val repository: FeederRepository
) : ViewModel() {

    private val _state = MutableStateFlow(DeviceClockState())
    val state: StateFlow<DeviceClockState> = _state.asStateFlow()

    private var syncedAtMs = 0L
    private var syncedSecondsOfDay = 0

    init {
        startDeviceTimeSync()
        startCountdownTicker()
    }

    fun refreshNow() {
        viewModelScope.launch { syncFromDevice() }
    }

    fun currentDeviceSecondsOfDay(): Int? {
        if (syncedAtMs == 0L) return null
        val elapsed = ((System.currentTimeMillis() - syncedAtMs) / 1000).toInt()
        var nowSec = syncedSecondsOfDay + elapsed
        nowSec %= SECONDS_PER_DAY
        if (nowSec < 0) nowSec += SECONDS_PER_DAY
        return nowSec
    }

    private fun startDeviceTimeSync() {
        viewModelScope.launch {
            while (isActive) {
                syncFromDevice()
                delay(15_000)
            }
        }
    }

    private fun startCountdownTicker() {
        viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                updateLiveTime()
            }
        }
    }

    private suspend fun syncFromDevice() {
        repository.getStatus()
            .onSuccess { status ->
                val time = status.deviceTime
                if (time != null) {
                    val parts = time.split(":")
                    if (parts.size >= 3) {
                        val hour = parts[0].toIntOrNull()
                        val minute = parts[1].toIntOrNull()
                        val second = parts[2].toIntOrNull()
                        if (hour != null && minute != null && second != null) {
                            syncedAtMs = System.currentTimeMillis()
                            syncedSecondsOfDay = hour * 3600 + minute * 60 + second
                        }
                    }
                }
                _state.update {
                    it.copy(
                        deviceDate = status.deviceDate ?: it.deviceDate,
                        rtcOk = status.rtcOk
                    )
                }
                updateLiveTime()
            }
    }

    private fun updateLiveTime() {
        val nowSec = currentDeviceSecondsOfDay()
        _state.update {
            it.copy(deviceTime = nowSec?.let(::secondsOfDayToTime) ?: it.deviceTime)
        }
    }

    companion object {
        private const val SECONDS_PER_DAY = 86400

        fun secondsOfDayToTime(seconds: Int): String {
            val hours = seconds / 3600
            val minutes = (seconds % 3600) / 60
            val secs = seconds % 60
            return "%02d:%02d:%02d".format(hours, minutes, secs)
        }

        fun secondsUntil(hour: Int, minute: Int, nowSec: Int): Int {
            val targetSec = hour * 3600 + minute * 60
            var diff = targetSec - nowSec
            if (diff <= 0) diff += SECONDS_PER_DAY
            return diff
        }

        fun formatCountdown(totalSeconds: Int): String {
            val hours = totalSeconds / 3600
            val minutes = (totalSeconds % 3600) / 60
            val seconds = totalSeconds % 60
            return if (hours > 0) {
                "%d:%02d:%02d".format(hours, minutes, seconds)
            } else {
                "%02d:%02d".format(minutes, seconds)
            }
        }
    }

    class Factory(
        private val repository: FeederRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DeviceClockViewModel(repository) as T
        }
    }
}

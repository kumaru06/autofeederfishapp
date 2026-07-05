package com.autofishfeeder.app.ui.util

import com.autofishfeeder.app.data.api.StatusResponse

object StatusFormatter {
    fun phStatusLabel(phStatus: String?, ph: Float? = null): String {
        phStatus?.lowercase()?.let {
            return when (it) {
                "acidic" -> "Acidic"
                "alkaline" -> "Alkaline"
                "normal" -> "Normal"
                else -> "Unknown"
            }
        }
        ph ?: return "Unknown"
        return when {
            ph < 6.5f -> "Acidic"
            ph > 8.0f -> "Alkaline"
            else -> "Normal"
        }
    }

    fun systemStateLabel(systemState: String?, feeding: Boolean): String {
        if (feeding || systemState == "feeding") return "Feeding"
        return when (systemState?.lowercase()) {
            "finished" -> "Finished"
            "idle" -> "Idle"
            else -> "Idle"
        }
    }

    fun lastFeedTypeLabel(type: String?): String = when (type?.lowercase()) {
        "manual" -> "Manual"
        "automatic" -> "Automatic"
        else -> "None"
    }

    fun onlineLabel(status: StatusResponse? = null, isConnected: Boolean = false): String {
        if (isConnected) return "Online"
        if (status != null && (status.esp32Online || status.online)) return "Online"
        return "Offline"
    }

    fun rtcLabel(rtcOk: Boolean?): String = when (rtcOk) {
        true -> "OK"
        false -> "Not detected — check SDA/SCL wiring"
        null -> "Update ESP32 firmware"
    }

    fun feederConditionLabel(status: StatusResponse?, isConnected: Boolean): String {
        if (!isConnected || status == null) return "Not connected"
        return when {
            status.feeding -> "Feeding in progress"
            status.rtcOk == false -> "RTC error — check clock module (SDA 21, SCL 22)"
            status.feederReady -> "Ready"
            status.rtcOk == true -> "Connected"
            else -> "Connected — waiting for RTC report"
        }
    }
}

package com.autofishfeeder.app.data.repository

import com.autofishfeeder.app.data.api.ActionResponse
import com.autofishfeeder.app.data.api.ScheduleResponse
import com.autofishfeeder.app.data.api.ScheduleSlotRequest
import com.autofishfeeder.app.data.api.StatusResponse
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.mqtt.FeederMqttClient
import kotlinx.coroutines.flow.first

class FeederRepository(
    private val settingsDataStore: SettingsDataStore,
    private val mqttClient: FeederMqttClient
) {
    val deviceId = settingsDataStore.deviceId
    val mqttBroker = settingsDataStore.mqttBroker
    val mqttPort = settingsDataStore.mqttPort
    val defaultFeedSeconds = settingsDataStore.defaultFeedSeconds
    val isConfigured = settingsDataStore.isConfigured

    suspend fun saveDeviceId(deviceId: String) {
        settingsDataStore.saveDeviceId(deviceId)
    }

    suspend fun saveMqttBroker(broker: String) {
        settingsDataStore.saveMqttBroker(broker)
    }

    suspend fun saveMqttPort(port: Int) {
        settingsDataStore.saveMqttPort(port)
    }

    suspend fun saveDefaultFeedSeconds(seconds: Int) {
        settingsDataStore.saveDefaultFeedSeconds(seconds)
    }

    suspend fun testConnection(
        deviceId: String,
        broker: String,
        port: Int
    ): Result<StatusResponse> {
        return runCatching {
            mqttClient.connect(broker, port, deviceId)
            mqttClient.getStatus()
        }
    }

    suspend fun getStatus(): Result<StatusResponse> {
        return runWithMqtt { client -> client.getStatus() }
    }

    suspend fun feed(): Result<ActionResponse> {
        return runWithMqtt { client -> client.feed() }
    }

    suspend fun setBlower(on: Boolean): Result<ActionResponse> {
        return runWithMqtt { client -> client.setBlower(on) }
    }

    suspend fun getSchedule(): Result<ScheduleResponse> {
        return runWithMqtt { client -> client.getSchedule() }
    }

    suspend fun setSchedule(slots: List<ScheduleSlotRequest>): Result<ActionResponse> {
        return runWithMqtt { client -> client.setSchedule(slots) }
    }

    private suspend fun <T> runWithMqtt(
        block: suspend (FeederMqttClient) -> T
    ): Result<T> {
        val deviceId = settingsDataStore.deviceId.first()
        val broker = settingsDataStore.mqttBroker.first()
        val port = settingsDataStore.mqttPort.first()

        if (deviceId.isBlank()) {
            return Result.failure(IllegalStateException("Device ID not configured"))
        }

        return runCatching {
            mqttClient.connect(broker, port, deviceId)
            block(mqttClient)
        }
    }
}

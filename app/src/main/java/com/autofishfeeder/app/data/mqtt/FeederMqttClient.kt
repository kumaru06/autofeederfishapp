package com.autofishfeeder.app.data.mqtt

import com.autofishfeeder.app.BuildConfig
import com.autofishfeeder.app.data.api.ActionResponse
import com.autofishfeeder.app.data.api.ScheduleResponse
import com.autofishfeeder.app.data.api.ScheduleSlotRequest
import com.autofishfeeder.app.data.api.StatusResponse
import com.autofishfeeder.app.data.api.StatusResponseDeserializer
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.hivemq.client.mqtt.MqttClient
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class FeederMqttClient {
    private val gson: Gson = GsonBuilder()
        .registerTypeAdapter(StatusResponse::class.java, StatusResponseDeserializer())
        .create()

    private var client: Mqtt5AsyncClient? = null
    private var connectedBroker: String? = null
    private var connectedPort: Int? = null
    private var connectedDeviceId: String? = null

    private val responseWaiters = ConcurrentHashMap<String, CompletableDeferred<String>>()

    suspend fun connect(brokerHost: String, port: Int, deviceId: String) {
        val broker = brokerHost.trim()
        val id = deviceId.trim()
        require(broker.isNotBlank()) { "MQTT broker is required." }
        require(id.isNotBlank()) { "Device ID is required." }

        if (client != null &&
            connectedBroker == broker &&
            connectedPort == port &&
            connectedDeviceId == id
        ) {
            return
        }

        disconnect()

        withContext(Dispatchers.IO) {
            val mqttClient = MqttClient.builder()
                .useMqttVersion5()
                .identifier("phisfda-app-${UUID.randomUUID().toString().take(8)}")
                .serverHost(broker)
                .serverPort(port)
                .buildAsync()

            mqttClient.connectWith()
                .cleanStart(true)
                .keepAlive(30)
                .send()
                .get(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)

            val responseTopic = topic(deviceId, "response")
            val statusTopic = topic(deviceId, "status")

            mqttClient.subscribeWith()
                .topicFilter(responseTopic)
                .callback { publish ->
                    val payload = StandardCharsets.UTF_8.decode(publish.payload.get()).toString()
                    dispatchResponse(payload)
                }
                .send()
                .get(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)

            mqttClient.subscribeWith()
                .topicFilter(statusTopic)
                .callback { }
                .send()
                .get(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)

            client = mqttClient
            connectedBroker = broker
            connectedPort = port
            connectedDeviceId = id
        }
    }

    suspend fun disconnect() {
        withContext(Dispatchers.IO) {
            runCatching {
                client?.disconnect()?.get(5, TimeUnit.SECONDS)
            }
            client = null
            connectedBroker = null
            connectedPort = null
            connectedDeviceId = null
            responseWaiters.values.forEach { it.cancel() }
            responseWaiters.clear()
        }
    }

    suspend fun getStatus(): StatusResponse {
        val response = sendCommand("status")
        ensureOk(response)
        return gson.fromJson(response.getAsJsonObject("data"), StatusResponse::class.java)
    }

    suspend fun feed(): ActionResponse {
        val response = sendCommand("feed")
        ensureOk(response)
        return parseActionResponse(response)
    }

    suspend fun setBlower(on: Boolean): ActionResponse {
        val response = sendCommand("blower", mapOf("on" to on))
        ensureOk(response)
        return parseActionResponse(response)
    }

    suspend fun getSchedule(): ScheduleResponse {
        val response = sendCommand("get_schedule")
        ensureOk(response)
        return gson.fromJson(response.getAsJsonObject("data"), ScheduleResponse::class.java)
    }

    suspend fun setSchedule(slots: List<ScheduleSlotRequest>): ActionResponse {
        val response = sendCommand(
            "set_schedule",
            mapOf("slots" to slots)
        )
        ensureOk(response)
        return parseActionResponse(response)
    }

    private fun parseActionResponse(response: JsonObject): ActionResponse {
        val data = response.getAsJsonObject("data")
        return ActionResponse(
            ok = response.get("ok")?.asBoolean ?: true,
            message = data?.get("message")?.asString,
            systemState = data?.get("systemState")?.asString,
            blowerOn = data?.get("blowerOn")?.asBoolean
        )
    }

    private suspend fun sendCommand(
        action: String,
        extras: Map<String, Any?> = emptyMap()
    ): JsonObject = withContext(Dispatchers.IO) {
        val mqttClient = client ?: throw IllegalStateException("MQTT not connected.")
        val deviceId = connectedDeviceId ?: throw IllegalStateException("Device ID not configured.")

        val requestId = UUID.randomUUID().toString().take(8)
        val deferred = CompletableDeferred<String>()
        responseWaiters[requestId] = deferred

        val payload = JsonObject().apply {
            addProperty("id", requestId)
            addProperty("action", action)
            extras.forEach { (key, value) ->
                when (value) {
                    null -> add(key, null)
                    is Boolean -> addProperty(key, value)
                    is Number -> addProperty(key, value)
                    is String -> addProperty(key, value)
                    else -> add(key, gson.toJsonTree(value))
                }
            }
        }

        try {
            mqttClient.publishWith()
                .topic(topic(deviceId, "cmd"))
                .payload(payload.toString().toByteArray(StandardCharsets.UTF_8))
                .send()
                .get(COMMAND_TIMEOUT_SEC, TimeUnit.SECONDS)

            val responsePayload = withTimeout(COMMAND_TIMEOUT_MS) {
                deferred.await()
            }
            JsonParser.parseString(responsePayload).asJsonObject
        } catch (error: Exception) {
            responseWaiters.remove(requestId)
            throw IllegalStateException(
                error.message ?: "MQTT command timed out. Check device ID and broker."
            )
        } finally {
            responseWaiters.remove(requestId)
        }
    }

    private fun dispatchResponse(payload: String) {
        runCatching {
            val json = JsonParser.parseString(payload).asJsonObject
            val id = json.get("id")?.asString ?: return
            responseWaiters.remove(id)?.complete(payload)
        }
    }

    private fun ensureOk(response: JsonObject) {
        val ok = response.get("ok")?.asBoolean ?: false
        if (!ok) {
            val message = response.getAsJsonObject("data")?.get("message")?.asString
                ?: "Device rejected the command."
            throw IllegalStateException(message)
        }
    }

    private fun topic(deviceId: String, suffix: String): String {
        return "${TOPIC_PREFIX}/${deviceId.trim()}/$suffix"
    }

    companion object {
        private val TOPIC_PREFIX = BuildConfig.MQTT_TOPIC_PREFIX
        private const val CONNECT_TIMEOUT_SEC = 12L
        private const val COMMAND_TIMEOUT_SEC = 12L
        private const val COMMAND_TIMEOUT_MS = 12_000L

        fun isValidDeviceId(value: String): Boolean {
            val id = value.trim()
            return id.length in 3..32 && id.matches(Regex("^[A-Za-z0-9_-]+$"))
        }
    }
}

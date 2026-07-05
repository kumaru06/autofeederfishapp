package com.autofishfeeder.app.data.api

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import java.lang.reflect.Type

class StatusResponseDeserializer : JsonDeserializer<StatusResponse> {
    override fun deserialize(
        json: JsonElement,
        typeOfT: Type,
        context: JsonDeserializationContext
    ): StatusResponse {
        val obj = json.asJsonObject

        var lastFeedTime = obj.get("lastFeedTime")?.takeIf { !it.isJsonNull }?.asString
        var lastFeedDate = obj.get("lastFeedDate")?.takeIf { !it.isJsonNull }?.asString
        var lastFeedType = obj.get("lastFeedType")?.takeIf { !it.isJsonNull }?.asString

        val lastFeed = obj.get("lastFeed")
        if (lastFeed != null && !lastFeed.isJsonNull) {
            when {
                lastFeed.isJsonObject -> {
                    val nested = lastFeed.asJsonObject
                    lastFeedTime = lastFeedTime ?: nested.get("time")?.asString
                    lastFeedDate = lastFeedDate ?: nested.get("date")?.asString
                    lastFeedType = lastFeedType ?: nested.get("type")?.asString
                }
                lastFeed.isJsonPrimitive && lastFeed.asJsonPrimitive.isString -> {
                    lastFeedTime = lastFeedTime ?: lastFeed.asString
                }
                else -> throw JsonParseException("Unexpected lastFeed format")
            }
        }

        return StatusResponse(
            online = obj.get("online")?.asBoolean ?: true,
            esp32Online = obj.get("esp32Online")?.asBoolean ?: obj.get("online")?.asBoolean ?: true,
            systemState = obj.get("systemState")?.asString ?: "idle",
            ph = obj.get("ph")?.takeIf { !it.isJsonNull }?.asFloat,
            phStatus = obj.get("phStatus")?.asString,
            blowerOn = obj.get("blowerOn")?.asBoolean ?: false,
            blowerManual = obj.get("blowerManual")?.asBoolean ?: false,
            rtcOk = if (obj.has("rtcOk") && !obj.get("rtcOk").isJsonNull) {
                obj.get("rtcOk").asBoolean
            } else {
                null
            },
            feederReady = if (obj.has("feederReady") && !obj.get("feederReady").isJsonNull) {
                obj.get("feederReady").asBoolean
            } else {
                obj.get("feeding")?.asBoolean != true
            },
            feeding = obj.get("feeding")?.asBoolean ?: false,
            lastFeedTime = lastFeedTime,
            lastFeedDate = lastFeedDate,
            lastFeedType = lastFeedType,
            firmwareVersion = obj.get("firmwareVersion")?.asString,
            blowerApi = if (obj.has("blowerApi") && !obj.get("blowerApi").isJsonNull) {
                obj.get("blowerApi").asBoolean
            } else {
                null
            },
            deviceTime = obj.get("deviceTime")?.takeIf { !it.isJsonNull }?.asString,
            deviceDate = obj.get("deviceDate")?.takeIf { !it.isJsonNull }?.asString
        )
    }
}

package com.autofishfeeder.app.data.api

import com.google.gson.annotations.SerializedName

data class StatusResponse(
    @SerializedName("online") val online: Boolean = false,
    @SerializedName("esp32Online") val esp32Online: Boolean = false,
    @SerializedName("systemState") val systemState: String = "idle",
    @SerializedName("ph") val ph: Float? = null,
    @SerializedName("phStatus") val phStatus: String? = null,
    @SerializedName("blowerOn") val blowerOn: Boolean = false,
    @SerializedName("blowerManual") val blowerManual: Boolean = false,
    @SerializedName("rtcOk") val rtcOk: Boolean? = null,
    @SerializedName("feederReady") val feederReady: Boolean = false,
    @SerializedName("feeding") val feeding: Boolean = false,
    @SerializedName("lastFeedTime") val lastFeedTime: String? = null,
    @SerializedName("lastFeedDate") val lastFeedDate: String? = null,
    @SerializedName("lastFeedType") val lastFeedType: String? = null,
    @SerializedName("firmwareVersion") val firmwareVersion: String? = null,
    @SerializedName("blowerApi") val blowerApi: Boolean? = null,
    @SerializedName("deviceTime") val deviceTime: String? = null,
    @SerializedName("deviceDate") val deviceDate: String? = null
)

data class FeedRequest(
    @SerializedName("seconds") val seconds: Int = 0
)

data class BlowerRequest(
    @SerializedName("on") val on: Boolean
)

data class ActionResponse(
    @SerializedName("ok") val ok: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("systemState") val systemState: String? = null,
    @SerializedName("blowerOn") val blowerOn: Boolean? = null
)

data class ScheduleSlot(
    @SerializedName("slot") val slot: Int? = null,
    @SerializedName("enabled") val enabled: Boolean = false,
    @SerializedName("hour") val hour: Int = 0,
    @SerializedName("minute") val minute: Int = 0,
    @SerializedName("time") val time: String? = null
)

data class ScheduleResponse(
    @SerializedName("slots") val slots: List<ScheduleSlot> = emptyList()
)

data class ScheduleRequest(
    @SerializedName("slots") val slots: List<ScheduleSlotRequest>
)

data class ScheduleSlotRequest(
    @SerializedName("enabled") val enabled: Boolean,
    @SerializedName("hour") val hour: Int,
    @SerializedName("minute") val minute: Int
)

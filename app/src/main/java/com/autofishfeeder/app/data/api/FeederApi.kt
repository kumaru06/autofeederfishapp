package com.autofishfeeder.app.data.api

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface FeederApi {
    @GET("status")
    suspend fun getStatus(): StatusResponse

    @POST("feed")
    suspend fun feed(@Body request: FeedRequest): ActionResponse

    @POST("bloweron")
    suspend fun blowerOn(): ActionResponse

    @POST("bloweroff")
    suspend fun blowerOff(): ActionResponse

    @GET("bloweron")
    suspend fun blowerOnGet(): ActionResponse

    @GET("bloweroff")
    suspend fun blowerOffGet(): ActionResponse

    @POST("blower/on")
    suspend fun blowerOnLegacy(): ActionResponse

    @POST("blower/off")
    suspend fun blowerOffLegacy(): ActionResponse

    @POST("blower")
    suspend fun setBlower(@Body request: BlowerRequest): ActionResponse

    @GET("schedule")
    suspend fun getSchedule(): ScheduleResponse

    @POST("schedule")
    suspend fun setSchedule(@Body request: ScheduleRequest): ActionResponse
}

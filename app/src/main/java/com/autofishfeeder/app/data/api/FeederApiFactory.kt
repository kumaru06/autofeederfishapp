package com.autofishfeeder.app.data.api

import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object FeederApiFactory {
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BASIC
    }

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .addInterceptor(loggingInterceptor)
        .build()

    private val gson = GsonBuilder()
        .registerTypeAdapter(StatusResponse::class.java, StatusResponseDeserializer())
        .create()

    fun create(baseUrl: String): FeederApi {
        val normalizedUrl = normalizeBaseUrl(baseUrl)
        return Retrofit.Builder()
            .baseUrl(normalizedUrl)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(FeederApi::class.java)
    }

    fun normalizeBaseUrl(raw: String): String {
        var url = raw.trim()
        url = url.removePrefix("http://").removePrefix("https://")
        url = url.removeSuffix("/")

        // Common mistake: typing ".80" instead of ":80" for port
        if (url.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}\\.80$"))) {
            url = url.removeSuffix(".80")
        }

        // Strip default HTTP port if included
        if (url.endsWith(":80")) {
            url = url.removeSuffix(":80")
        }

        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            url = "http://$url"
        }
        if (!url.endsWith("/")) {
            url = "$url/"
        }
        return url
    }

    fun isValidHost(raw: String): Boolean {
        val host = raw.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .removeSuffix("/")
            .substringBefore(":")

        return Regex(
            "^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$"
        ).matches(host)
    }
}

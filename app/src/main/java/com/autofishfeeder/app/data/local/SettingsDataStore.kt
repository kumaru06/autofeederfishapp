package com.autofishfeeder.app.data.local

import android.content.Context
import com.autofishfeeder.app.BuildConfig
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "feeder_settings")

class SettingsDataStore(private val context: Context) {
    val deviceId: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_DEVICE_ID] ?: ""
    }

    val mqttBroker: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_MQTT_BROKER] ?: DEFAULT_MQTT_BROKER
    }

    val mqttPort: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_MQTT_PORT] ?: DEFAULT_MQTT_PORT
    }

    val defaultFeedSeconds: Flow<Int> = context.dataStore.data.map { prefs ->
        prefs[KEY_FEED_SECONDS] ?: DEFAULT_FEED_SECONDS
    }

    val isConfigured: Flow<Boolean> = deviceId.map { it.isNotBlank() }

    suspend fun saveDeviceId(deviceId: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_DEVICE_ID] = deviceId.trim()
        }
    }

    suspend fun saveMqttBroker(broker: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MQTT_BROKER] = broker.trim().ifBlank { DEFAULT_MQTT_BROKER }
        }
    }

    suspend fun saveMqttPort(port: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MQTT_PORT] = port.coerceIn(1, 65535)
        }
    }

    suspend fun saveDefaultFeedSeconds(seconds: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FEED_SECONDS] = seconds.coerceIn(1, 30)
        }
    }

    companion object {
        const val DEFAULT_FEED_SECONDS = 3
        val DEFAULT_MQTT_BROKER: String = BuildConfig.DEFAULT_MQTT_BROKER
        val DEFAULT_MQTT_PORT: Int = BuildConfig.DEFAULT_MQTT_PORT
        val DEFAULT_DEVICE_ID: String = BuildConfig.DEFAULT_DEVICE_ID

        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_MQTT_BROKER = stringPreferencesKey("mqtt_broker")
        private val KEY_MQTT_PORT = intPreferencesKey("mqtt_port")
        private val KEY_FEED_SECONDS = intPreferencesKey("feed_seconds")
    }
}

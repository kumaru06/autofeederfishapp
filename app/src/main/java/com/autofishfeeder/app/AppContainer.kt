package com.autofishfeeder.app

import android.content.Context
import com.autofishfeeder.app.data.local.SettingsDataStore
import com.autofishfeeder.app.data.mqtt.FeederMqttClient
import com.autofishfeeder.app.data.repository.FeederRepository

class AppContainer(context: Context) {
    private val settingsDataStore = SettingsDataStore(context.applicationContext)
    private val mqttClient = FeederMqttClient()
    val repository = FeederRepository(settingsDataStore, mqttClient)
}

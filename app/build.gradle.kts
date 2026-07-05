plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun loadDotEnv(rootDir: java.io.File): Map<String, String> {
    val envFile = rootDir.resolve(".env")
    if (!envFile.exists()) {
        logger.warn(".env not found — using default MQTT settings for BuildConfig")
        return emptyMap()
    }
    return envFile.readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && "=" in it }
        .associate { line ->
            val index = line.indexOf('=')
            line.substring(0, index).trim() to line.substring(index + 1).trim().trim('"')
        }
}

val dotenv = loadDotEnv(rootProject.projectDir)

android {
    namespace = "com.autofishfeeder.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.autofishfeeder.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField(
            "String",
            "DEFAULT_MQTT_BROKER",
            "\"${dotenv["MQTT_BROKER"] ?: "broker.hivemq.com"}\""
        )
        buildConfigField(
            "int",
            "DEFAULT_MQTT_PORT",
            "${dotenv["MQTT_PORT"]?.toIntOrNull() ?: 1883}"
        )
        buildConfigField(
            "String",
            "MQTT_TOPIC_PREFIX",
            "\"${dotenv["MQTT_TOPIC_PREFIX"] ?: "phisfda"}\""
        )
        buildConfigField(
            "String",
            "DEFAULT_DEVICE_ID",
            "\"${dotenv["MQTT_DEVICE_ID"] ?: "phisfda01"}\""
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/io.netty.versions.properties"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE"
            excludes += "META-INF/LICENSE.txt"
            excludes += "META-INF/NOTICE"
            excludes += "META-INF/NOTICE.txt"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp.logging)
    implementation(libs.hivemq.mqtt.client)
}

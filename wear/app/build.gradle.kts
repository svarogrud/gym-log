plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "app.gymlog.wear"
    compileSdk = 34
    defaultConfig {
        applicationId = "app.gymlog.wear"
        minSdk = 30
        targetSdk = 34
        versionCode = run
        versionName = "1.0.$run"
    }
    // Особистий ключ лише для встановлення на свій годинник (не Play Store)
    signingConfigs {
        create("gl") {
            storeFile = file("gymlog.jks")
            storePassword = "gymlog"
            keyAlias = "gymlog"
            keyPassword = "gymlog"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("gl")
        }
        getByName("debug") { signingConfig = signingConfigs.getByName("gl") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.wear.compose:compose-material:1.4.0")
    implementation("androidx.wear.compose:compose-foundation:1.4.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}

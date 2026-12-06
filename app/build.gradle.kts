plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.suzyndep.wifibooster"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.suzyndep.wifibooster"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
// Sengaja tanpa dependensi AndroidX: hanya API bawaan Android, supaya build minim risiko.

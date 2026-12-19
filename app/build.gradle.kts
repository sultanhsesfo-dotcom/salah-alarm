plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.salahalarm.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.salahalarm.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 10
        versionName = "0.10"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Offline prayer time calculation (open source, MIT licence)
    implementation("com.batoulapps.adhan:adhan:1.2.1")
}

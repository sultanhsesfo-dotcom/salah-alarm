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
        versionCode = 15
        versionName = "0.15"
    }

    flavorDimensions += "edition"
    productFlavors {
        create("play") { dimension = "edition" }
        // Family version: same app plus the son's reminder voice, installs beside the Play version
        create("family") {
            dimension = "edition"
            applicationIdSuffix = ".family"
        }
    }

    // Fixed signing key from GitHub secrets, so new versions install over old ones.
    // Without the secrets (e.g. a local build) the normal debug key is used.
    val keyFile = file("salah.keystore")
    val keyPass: String? = System.getenv("KEYSTORE_PASSWORD")
    val haveKey = keyFile.exists() && !keyPass.isNullOrEmpty()
    signingConfigs {
        create("shared") {
            if (haveKey) {
                storeFile = keyFile
                storePassword = keyPass
                keyAlias = "salah"
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (haveKey) signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            if (haveKey) signingConfig = signingConfigs.getByName("shared")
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

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystore = System.getenv("KEYSTORE_FILE")

android {
    namespace = "hu.fakotibor.kertmero"
    compileSdk = 35
    defaultConfig {
        applicationId = "hu.fakotibor.kertmero"
        minSdk = 29
        targetSdk = 34
        // Verziókövetés: kiadásonként mindkettőt növelni, és beírni a CHANGELOG.md-be
        versionCode = 1
        versionName = "0.1.0-beta"
    }
    signingConfigs {
        if (keystore != null) create("own") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "kertmero"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        getByName("debug") {
            if (keystore != null) signingConfig = signingConfigs.getByName("own")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("com.google.ar:core:1.48.0")
    testImplementation("junit:junit:4.13.2")
}

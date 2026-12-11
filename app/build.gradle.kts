plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.gidic.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.gidic.kliktorrent"
        minSdk = 24
        // targetSdk 28: agar Android 10+ mengizinkan eksekusi binary TorrServer dari data aplikasi
        targetSdk = 28
        versionCode = 10
        versionName = "6.3"
        // Hanya ARM 64-bit (LibVLC memuat semua ABI -> APK jadi sangat besar kalau tidak dibatasi)
        ndk { abiFilters += "arm64-v8a" }
    }

    // Kunci tetap: build baru bisa menimpa app lama tanpa uninstall (data dan model aman)
    signingConfigs {
        getByName("debug") {
            storeFile = file("kliktorrent.keystore")
            storePassword = "kliktorrent123"
            keyAlias = "kliktorrent"
            keyPassword = "kliktorrent123"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("debug") }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.videolan.android:libvlc-all:3.6.0")
    // Terjemahan offline Google ML Kit (sama dengan Kamus 3)
    implementation("com.google.mlkit:translate:17.0.3")
}

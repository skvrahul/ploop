plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val ploopVersionName = (findProperty("ploop.versionName") as String?) ?: "0.1.0"
val ploopVersionCode = (findProperty("ploop.versionCode") as String?)?.toIntOrNull() ?: 1
val releaseStoreFile = System.getenv("PLOOP_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "app.ploop"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.ploop"
        minSdk = 33
        targetSdk = 35
        versionCode = ploopVersionCode
        versionName = ploopVersionName
    }
    signingConfigs {
        create("release") {
            if (releaseStoreFile != null) {
                storeFile = file(releaseStoreFile)
                storePassword = System.getenv("PLOOP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("PLOOP_KEY_ALIAS")
                keyPassword = System.getenv("PLOOP_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (releaseStoreFile != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":shared"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.sqldelight.android)
    implementation("com.github.polarofficial:polar-ble-sdk:9.0.0")
    implementation("com.google.protobuf:protobuf-javalite:3.20.0")
    testImplementation(kotlin("test"))
    testImplementation(libs.kotlinx.coroutines.test)
}

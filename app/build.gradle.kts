plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.ytnx.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ytnx.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.4-m2"
        resourceConfigurations += listOf("th", "en")
    }

    flavorDimensions += "screen"
    productFlavors {
        create("phone") {
            dimension = "screen"
        }
        create("tv") {
            dimension = "screen"
            applicationIdSuffix = ".tv"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    lint {
        abortOnError = false
    }
}

dependencies {
    implementation(project(":yt-api"))
    implementation(project(":player"))
    implementation("androidx.media3:media3-ui:1.5.1")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")

    "tvImplementation"("androidx.tv:tv-material:1.0.0")
}

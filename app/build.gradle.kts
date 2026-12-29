import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// boAt login API settings from local.properties (not committed to Git)
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { stream -> this.load(stream) }
}

android {
    namespace = "com.boat.dashcamcompanion"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.boat.dashcamcompanion"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // boAt login API (OTP). The key is NOT stored in the code: put these two lines in
        // local.properties (not committed to Git):
        //   boat.apiUrl=https://dev-hmd-api.boat-lifestyle.com
        //   boat.apiKey=<x-api-key from the backend team>
        buildConfigField("String", "BOAT_API_URL", "\"${localProps.getProperty("boat.apiUrl", "")}\"")
        buildConfigField("String", "BOAT_API_KEY", "\"${localProps.getProperty("boat.apiKey", "")}\"")
    }

    buildTypes {
        debug {
            // boAt Unified App API (login with OTP, profile, FAQ, ...). Optional for debug builds.
            // If missing, the boAt dev server is used:
            //   boat.unifiedUrl=https://dev-unified-api.boat-lifestyle.com/v1
            buildConfigField("String", "BOAT_UNIFIED_URL",
                "\"${localProps.getProperty("boat.unifiedUrl", "https://dev-unified-api.boat-lifestyle.com/v1")}\"")
        }
        release {
            isMinifyEnabled = false
            // boAt Unified App API: release builds must point at production, never the dev
            // server. Put the production URL in local.properties (not committed to Git):
            //   boat.unifiedUrlProd=<production boAt Unified API URL>
            val prodUnifiedUrl = localProps.getProperty("boat.unifiedUrlProd", "")
            buildConfigField("String", "BOAT_UNIFIED_URL", "\"$prodUnifiedUrl\"")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
            buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }

    // keep the .tflite model uncompressed so it can be loaded directly
    androidResources {
        noCompress += "tflite"
    }
}

// Refuse to package a release build with no production boAt Unified API URL set, so a release
// can never silently ship pointed at the dev server (see the "release" buildType above).
tasks.configureEach {
    if (name.matches(Regex("(?:assemble|bundle|install|package)\\w*Release\\w*"))) {
        doFirst {
            if (localProps.getProperty("boat.unifiedUrlProd", "").isBlank()) {
                throw GradleException(
                    "Release builds need boat.unifiedUrlProd (production boAt Unified API URL) " +
                        "in local.properties. Debug builds don't need it; they use the dev server."
                )
            }
        }
    }
}

dependencies {
    // On-device text recognition: reads the GPS line burned into dashcam video (video test)
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)

    // Pothole detection (LiteRT / TensorFlow Lite)
    implementation("com.google.ai.edge.litert:litert:1.0.1")
    implementation("com.google.ai.edge.litert:litert-gpu:1.0.1")
    implementation("com.google.ai.edge.litert:litert-gpu-api:1.0.1")

    // Map view (OpenStreetMap tiles, no API key needed)
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
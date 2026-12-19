plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.sundayroom.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.sundayroom.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // An optional development keystore retained outside of the repository
    // keeps preview updates installable after the build environment restarts.
    val previewDebugKeystore = providers.environmentVariable("SUNDAYROOM_PREVIEW_KEYSTORE").orNull
    if (previewDebugKeystore != null) {
        signingConfigs.create("previewDebug") {
            storeFile = file(previewDebugKeystore)
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        create("androidTv") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".tv"
            versionNameSuffix = "-tv"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
        }
        // Side-by-side TV testing when the original package signing key is unavailable.
        create("androidTvBeta") {
            initWith(getByName("androidTv"))
            applicationIdSuffix = ".tv.beta"
            versionNameSuffix = "-tv-beta"
            resValue("string", "app_name", "Sunday Room Beta")
        }
        create("androidTvPreview") {
            initWith(getByName("androidTv"))
            applicationIdSuffix = ".tv.preview"
            versionNameSuffix = "-tv-preview"
            resValue("string", "app_name", "Sunday Room Preview")
            if (previewDebugKeystore != null) signingConfig = signingConfigs.getByName("previewDebug")
        }
        create("mobile") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".mobile"
            versionNameSuffix = "-mobile"
            isDebuggable = true
            matchingFallbacks += listOf("debug")
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    sourceSets.getByName("androidTvBeta").manifest.srcFile("src/androidTv/AndroidManifest.xml")
    sourceSets.getByName("androidTvPreview").manifest.srcFile("src/androidTvPreview/AndroidManifest.xml")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-exoplayer-dash:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

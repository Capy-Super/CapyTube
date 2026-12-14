plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Raised by hand when Manager changes; every CapyTube release ships the current one.
val version = "1.0.2"
val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull

android {
    namespace = "app.capytube.manager"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.capytube.manager"
        minSdk = 30
        targetSdk = 36
        versionCode = version.split('.').fold(0) { sum, part -> sum * 100 + part.toInt() }
        versionName = version
    }

    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = providers.environmentVariable("KEYSTORE_PASSWORD").get()
            keyAlias = "capytube"
            keyPassword = storePassword
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":common"))
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.work)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}

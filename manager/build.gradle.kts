plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Same as CapyTube: GitHub Actions passes the version of a "manager-v" tag and the signing key.
val version = providers.environmentVariable("VERSION").orNull ?: "1.0.0"
val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull

android {
    namespace = "app.capytube.manager"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.capytube.manager"
        minSdk = 33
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

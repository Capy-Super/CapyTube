plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// GitHub Actions passes the version of the tag and the signing key. A build at home has neither.
val version = providers.environmentVariable("VERSION").orNull ?: "0.5.0"
val keystore = providers.environmentVariable("KEYSTORE_FILE").orNull

android {
    namespace = "app.capytube"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.capytube"
        minSdk = 30
        targetSdk = 36
        // 1.2.3 becomes 10203, so a newer version always has the higher number.
        versionCode = version.split('.').fold(0) { sum, part -> sum * 100 + part.toInt() }
        versionName = version
        buildConfigField("String", "REPOSITORY", "\"CodeForFee/CapyTube\"")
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
        debug {
            applicationIdSuffix = ".debug"
            ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            ndk { abiFilters += "arm64-v8a" }
            // Without the real key it is signed for testing only and cannot update an installed release.
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true; aidl = true }
    packaging { resources.excludes += listOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.version", "META-INF/LICENSE*", "META-INF/NOTICE*") }
    testOptions { unitTests.isReturnDefaultValues = true }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":common"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.bundles.media3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.work)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.backdrop)
    implementation(libs.shapes)
    implementation(libs.newpipe.extractor)
    coreLibraryDesugaring(libs.desugar)
    testImplementation(libs.junit)
}

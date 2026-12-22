import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Secrets live in local.properties (git-ignored) so no key is ever committed.
val localSecrets = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val youtubeApiKey: String = localSecrets.getProperty("YOUTUBE_API_KEY").orEmpty()
val mbClientId: String = localSecrets.getProperty("MB_CLIENT_ID").orEmpty()
val mbClientSecret: String = localSecrets.getProperty("MB_CLIENT_SECRET").orEmpty()
val listenBrainzToken: String = localSecrets.getProperty("LISTENBRAINZ_TOKEN").orEmpty()
val lastFmApiKey: String = localSecrets.getProperty("LASTFM_API_KEY").orEmpty()

android {
    namespace = "com.dubtonic.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.dubtonic.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "1.6.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "YOUTUBE_API_KEY", "\"$youtubeApiKey\"")
        buildConfigField("String", "MB_CLIENT_ID", "\"$mbClientId\"")
        buildConfigField("String", "MB_CLIENT_SECRET", "\"$mbClientSecret\"")
        buildConfigField("String", "LISTENBRAINZ_TOKEN", "\"$listenBrainzToken\"")
        buildConfigField("String", "LASTFM_API_KEY", "\"$lastFmApiKey\"")
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        // The bundled FFmpeg CLI is executed with Runtime.exec, and Android 10+ only allows
        // that from the package's extracted native-library directory. `useLegacyPackaging`
        // keeps extractNativeLibs=true so lib/arm64-v8a/libffmpeg.so exists as a file.
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/libffmpeg.so"
        }
        resources.excludes += setOf(
            "/META-INF/{AL2.0,LGPL2.1}",
            "/META-INF/DEPENDENCIES",
            "META-INF/LICENSE*",
        )
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Processor tests exercise Media3 classes that touch android.os stubs; default
        // values are enough there because no device behaviour is under test.
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.work.runtime)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.datasource)
    implementation(libs.media3.database)
    implementation(libs.mediapipe.tasks.text)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)

    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.datastore.preferences)
    implementation(libs.security.crypto)
    implementation(libs.palette)
    implementation(libs.haze)
    implementation(libs.haze.blur)

    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
}

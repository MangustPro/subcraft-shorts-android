plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mangustpro.subcraft"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mangustpro.subcraft"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "GITHUB_REPO", "\"MangustPro/subcraft-shorts-android\"")

        ndk {
            // Максимально легкий APK: тільки 64-bit ARM (OnePlus 15 та всі сучасні флагмани)
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        create("release") {
            val ks = rootProject.file("keystore/subcraft-release.jks")
            if (ks.exists()) {
                storeFile = ks
                storePassword = System.getenv("SUBCRAFT_KEYSTORE_PASS") ?: "subcraft2026"
                keyAlias = System.getenv("SUBCRAFT_KEY_ALIAS") ?: "subcraft"
                keyPassword = System.getenv("SUBCRAFT_KEY_PASS") ?: "subcraft2026"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val ks = rootProject.file("keystore/subcraft-release.jks")
            if (ks.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
        jniLibs {
            useLegacyPackaging = false
        }
    }
}

dependencies {
    // Локальний on-device AI (NVIDIA Parakeet-TDT-0.6B-v3 через sherpa-onnx ARM64)
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))

    // Розпакування tar.bz2 моделі Parakeet v3 один раз після встановлення
    implementation("org.apache.commons:commons-compress:1.27.1")

    // Jetpack Compose UI (легкий нативний інтерфейс)
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Media3: плеєр + апаратний GPU/MediaCodec експорт MP4 із субтитрами та склеюванням
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("androidx.media3:media3-transformer:$media3")
    implementation("androidx.media3:media3-effect:$media3")
    implementation("androidx.media3:media3-common:$media3")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}

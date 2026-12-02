plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// CI passes -PfastBuild for test builds: arm64 only, no R8, no lint. Slower full builds are for releases.
val fastBuild = project.hasProperty("fastBuild")

android {
    namespace = "com.novavpn.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.novavpn.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }

    // The Xray AAR ships a native library per CPU architecture (~4x the size). Build one small
    // APK per ABI instead of a single fat one; each phone only needs the one matching its CPU.
    // The Play bundle must be built without ABI splits (they are APK-only; with them AGP 8.9 fails in
    // buildReleasePreBundle: "Sequence contains more than one matching element"). CI passes -PnoAbiSplits for it.
    splits {
        abi {
            isEnable = !project.hasProperty("noAbiSplits")
            reset()
            include(*(if (fastBuild) arrayOf("arm64-v8a") else arrayOf("arm64-v8a", "armeabi-v7a", "x86_64")))
            isUniversalApk = false
        }
    }

    signingConfigs {
        create("release") {
            // CI supplies these from GitHub secrets; locally it falls back to the debug key below.
            System.getenv("KEYSTORE_FILE")?.let { path ->
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = !fastBuild
            isShrinkResources = !fastBuild
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (System.getenv("KEYSTORE_FILE") != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
    }

    lint {
        checkReleaseBuilds = !fastBuild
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
    }
    packaging {
        // Compressed native libs keep the download small.
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.version",
                "/META-INF/versions/**",
                "/kotlin/**",
                "DebugProbesKt.bin",
            )
        }
    }
}

dependencies {
    // Xray-core for Android (AndroidLibXrayLite). Drop libv2ray.aar into app/libs/ – see README.
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))

    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    // Play services (QR scanner) drags in a very old Fragment; lint fails the release build on it.
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // In-app QR scanner: CameraX preview + ML Kit (bundled model, works offline) for camera frames and album images.
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
}

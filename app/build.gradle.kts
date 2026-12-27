plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// The only place to change for a release. Its tag is the same with a "v" before it.
val version = "0.1.0"

/** Where the key for releases is; .github/workflows/release.yml sets this and the passwords. Without it they are unsigned. */
val keystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.abhinavxt.voicer"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.abhinavxt.voicer"
        minSdk = 26
        targetSdk = 36
        // Android installs an update only over a lower number: 1.2.3 is 10203.
        versionCode = version.split(".").fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = version
    }

    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
        buildTypes.getByName("release") { signingConfig = signingConfigs.getByName("release") }
    }

    // One APK per processor type: GeckoView is large, and a phone needs only its own.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Compressed libraries: a third of the download, for a slower install.
    packaging {
        jniLibs.useLegacyPackaging = true
        // Sherpa-ONNX's interfaces for C and C++ programs.
        jniLibs.excludes += listOf("**/libsherpa-onnx-c-api.so", "**/libsherpa-onnx-cxx-api.so")
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.geckoview)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.icons)
    implementation(libs.coroutines.android)
    implementation(variantOf(libs.sherpa.onnx) { artifactType("aar") })
    implementation(libs.commons.compress)
    // The text of e-books and PDFs.
    implementation(libs.jsoup)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    // Android's own copy is only a stub in unit tests.
    testImplementation(libs.json)
    testImplementation(libs.coroutines.test)
    // Screens, in unit tests.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test)
    debugImplementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

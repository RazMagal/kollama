plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.kollama"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kollama"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"

        ndk {
            // Onyx Boox and virtually all modern e-ink Android devices are arm64.
            abiFilters.add("arm64-v8a")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Release signing. The keystore is NEVER committed — CI reconstructs it from a
    // repo secret (see .github/workflows/release.yml) and passes its path + passwords
    // through these env vars. When the env vars are absent (local dev, or a repo with
    // no signing secret configured yet) the release build simply stays unsigned and CI
    // falls back to shipping the debug-signed APK, so nothing breaks.
    val releaseKeystore = System.getenv("KEYSTORE_FILE")
    val hasReleaseKeystore = !releaseKeystore.isNullOrBlank() && file(releaseKeystore).exists()

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = file(releaseKeystore!!)
                storeType = "PKCS12"
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // The bundled `llama-server` is a native executable shipped as libllamaserver.so.
    // useLegacyPackaging + extractNativeLibs (manifest) makes it a real, executable file
    // on disk under nativeLibraryDir so we can launch it with ProcessBuilder.
    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(17))
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
}

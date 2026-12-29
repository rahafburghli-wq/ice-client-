plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.iceclient.app"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    androidResources {
        // Keep Ice/AppCompat resource IDs distinct from Minecraft (normally 0x7f).
        // minSdk 28 is Android 9+, which supports app package IDs above 0x7f.
        additionalParameters += listOf("--package-id", "0x80")
        // The clean CI diagnostic prints the linked package and generated R-class IDs.
        // Keep this link-time package byte fixed so the clean CI diagnostic can compare APK and R constants.
        // Also print host-generated AndroidX AppCompat R constants for the classloader comparison.
    }

    buildTypes {
        getByName("debug") {
            // Keep AppCompat layouts and IDs intact in the experimental host APK.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    defaultConfig {
        applicationId = "com.iceclient.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 36
        versionName = "0.9.24-no-discord"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        jniLibs {
            // Preserve Levi gxcore's appended ZIP payload. AGP's ELF strip step
            // otherwise truncates this data even though it is outside ELF sections.
            keepDebugSymbols += listOf("**/libgxcore.so", "**/libice_core.so")
            useLegacyPackaging = true
        }
        resources {
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    // Clawz Client 2.2.2 Android ARM64 source port, built from the pinned upstream source in CI.
    implementation(files("libs/clawz-android-release.aar"))

    // GameActivity extends AppCompatActivity; Ice owns the Activity theme resources.
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("net.raphimc:MinecraftAuth:5.0.2")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("net.lenni0451.commons:httpclient:1.9.2")
    implementation("net.lenni0451.commons:gson:1.9.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

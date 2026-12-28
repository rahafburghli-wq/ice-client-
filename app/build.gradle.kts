plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val discordSdkAar = layout.projectDirectory.file("libs/discord_partner_sdk.aar").asFile
val expectedDiscordSdkAarSha256 =
    "b1b2491f1e1848c79fd6f1986d5aa1e0c8019e88a6e62c7be06b89e8e4870933"

val verifyDiscordPartnerSdkAar = tasks.register("verifyDiscordPartnerSdkAar") {
    doLast {
        check(discordSdkAar.isFile) {
            "Missing app/libs/discord_partner_sdk.aar. Supply Discord Social SDK 1.10.19337."
        }

        val actualSha256 = java.security.MessageDigest.getInstance("SHA-256")
            .digest(discordSdkAar.readBytes())
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        check(actualSha256 == expectedDiscordSdkAarSha256) {
            "Discord Social SDK AAR mismatch. Ice requires the Levi-compatible 1.10.19337 build " +
                "(expected SHA-256 $expectedDiscordSdkAarSha256, got $actualSha256)."
        }

        java.util.zip.ZipFile(discordSdkAar).use { aar ->
            check(aar.getEntry("jni/arm64-v8a/libdiscord_partner_sdk.so") != null) {
                "Discord Social SDK AAR is missing jni/arm64-v8a/libdiscord_partner_sdk.so."
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(verifyDiscordPartnerSdkAar)
}

android {
    namespace = "com.iceclient.app"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    buildFeatures {
        // The Discord AAR exposes its native package through Android Prefab.
        prefab = true
    }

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
        versionCode = 34
        versionName = "0.9.22-discord-sdk-fix"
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
            keepDebugSymbols += "**/libgxcore.so"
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
    // gxcore has a DT_NEEDED dependency on this exact Discord Social SDK native runtime.
    // Keep the vendor AAR local/private and validate its version and arm64 payload above.
    implementation(files(discordSdkAar))

    // GameActivity extends AppCompatActivity; Ice owns the Activity theme resources.
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("net.raphimc:MinecraftAuth:5.0.2")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("net.lenni0451.commons:httpclient:1.9.2")
    implementation("net.lenni0451.commons:gson:1.9.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

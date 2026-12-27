plugins {
    id("com.android.application")
}

android {
    namespace = "com.iceclient.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.iceclient.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 29
        versionName = "1.0.0-rust-alpha"
        ndk {
            abiFilters += setOf("arm64-v8a")
        }
    }

    sourceSets {
        getByName("main") {
            // Only the tiny GameActivity entry-point bridge remains on the JVM.
            // Every screen, page, state model and launcher action belongs to Rust.
            java.setSrcDirs(listOf("src/rustbridge/java"))
            jniLibs.setSrcDirs(listOf("src/main/jniLibs"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt"
            )
        }
    }

    ndkVersion = "28.2.13676358"
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    // GameActivity supplies Android's text-input bridge for the Rust UI.
    implementation("androidx.games:games-activity:4.4.0")
}

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.kapt")
}

val leviRoot = rootProject.file("third_party/LeviLauncher-Android")

android {
    namespace = "org.levimc.launcher"
    compileSdk = 36

    defaultConfig {
        minSdk = 28
        targetSdk = 35
        ndk {
            abiFilters += setOf("arm64-v8a")
        }
        buildConfigField("String", "CURSEFORGE_API_KEY", "\"\")
        buildConfigField("long", "DISCORD_APPLICATION_ID", "0L")
        buildConfigField("String", "DISCORD_LARGE_IMAGE", "\"\")
        buildConfigField("boolean", "SKIP_PLAY_STORE_CHECK", "false")
        buildConfigField("boolean", "IS_BETA", "false")
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }

    buildFeatures {
        buildConfig = true
        viewBinding = true
        prefab = true
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile(leviRoot.resolve("app/src/main/AndroidManifest.xml"))
            java.srcDirs(
                "src/main/java",
                leviRoot.resolve("app/src/main/java")
            )
            java.exclude("**/MinecraftProcessRestarter.kt")
            res.setSrcDirs(listOf(leviRoot.resolve("app/src/main/res")))
            assets.setSrcDirs(listOf(
                leviRoot.resolve("app/src/main/assets"),
                leviRoot.resolve("resources")
            ))
            jniLibs.setSrcDirs(listOf(leviRoot.resolve("app/src/main/jniLibs")))
        }
    }

    externalNativeBuild {
        cmake {
            path = file("../third_party/LeviLauncher-Android/app/src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    ndkVersion = "28.2.13676358"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            excludes += listOf("**/libMediaDecoders_Android.so", "**/libmaesdk.so")
            keepDebugSymbols += listOf("**/libpreloader.so", "**/libgxcore.so", "**/libinbuiltmods.so")
        }
        resources {
            excludes += listOf(
                "META-INF/AL2.0",
                "META-INF/LGPL2.1",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/ASL2.0",
                "META-INF/INDEX.LIST",
                "META-INF/*.kotlin_module",
                "DebugProbesKt.bin"
            )
            pickFirsts += listOf(
                "META-INF/INDEX.LIST",
                "META-INF/DEPENDENCIES",
                "META-INF/io.netty.versions.properties"
            )
        }
    }
}

dependencies {
    implementation(project(":minecraft"))
    implementation(project(":pojav_controls"))
    implementation(files(leviRoot.resolve("app/libs/discord_partner_sdk.aar")))

    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.autolink)
    implementation("net.raphimc:MinecraftAuth:5.0.2")
    implementation(libs.commons.httpclient)
    implementation(libs.commons.gson)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.crashlytics.ndk)
    implementation(libs.firebase.messaging)
    implementation(libs.core.splashscreen)
    implementation(libs.appcompat)
    implementation(libs.conscrypt.android)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.gson)
    implementation(libs.androidx.preference.ktx)
    implementation(libs.androidx.games.activity)
    implementation(libs.okhttp)
    implementation(libs.androidx.dynamicanimation)
    implementation(libs.androidx.browser)
    implementation(libs.xcrash)
    implementation(libs.play.services.games.v2)
    implementation(libs.glide)
}

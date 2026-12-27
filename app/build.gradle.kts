plugins {
    id("com.android.application")
    // Generates the Crashlytics build ID consumed by FirebaseInitProvider.
    id("com.google.firebase.crashlytics")
}
android {
    namespace = "com.iceclient.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.iceclient.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 28
        versionName = "0.9.16-launcher-mode"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
dependencies {
    implementation(project(":levi_runtime"))
    implementation("net.raphimc:MinecraftAuth:5.0.2")
    testImplementation("junit:junit:4.13.2")
    // Android's local-unit-test org.json stubs throw "not mocked".
    // Use the real JSON implementation while running JVM tests.
    testImplementation("org.json:json:20240303")
}

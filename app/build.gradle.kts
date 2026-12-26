plugins {
    id("com.android.application")
}
android {
    namespace = "com.iceclient.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.iceclient.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 25
        versionName = "0.9.13-levimc-library-delete-fix"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("net.raphimc:MinecraftAuth:5.0.2")
    testImplementation("junit:junit:4.13.2")
    // Android's local-unit-test org.json stubs throw "not mocked".
    // Use the real JSON implementation while running JVM tests.
    testImplementation("org.json:json:20240303")
}

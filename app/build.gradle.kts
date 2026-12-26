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
        versionCode = 21
        versionName = "0.9.9-module-editor-touch-controls"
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
}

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
        versionCode = 5
        versionName = "0.5.0-reference-dashboard-alpha"
        testInstrumentationRunner = "android.test.InstrumentationTestRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
}

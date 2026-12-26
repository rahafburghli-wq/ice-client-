pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
        maven { url = uri("https://repo.opencollab.dev/maven-snapshots") }
        maven { url = uri("https://repo.opencollab.dev/maven-releases") }
    }
}
rootProject.name = "IceClient"
include(":app", ":minecraft", ":pojav_controls", ":levi_runtime")
project(":minecraft").projectDir = file("third_party/LeviLauncher-Android/minecraft")
project(":pojav_controls").projectDir = file("third_party/LeviLauncher-Android/pojav_controls")

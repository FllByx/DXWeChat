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
        maven("https://jitpack.io")
        maven("https://maven.luckypray.org")
        maven("https://api.xposed.info/")
    }
}

rootProject.name = "dx-module"
include(":dxapi", ":dxcore", ":app")

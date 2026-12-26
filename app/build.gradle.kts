plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.dx.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.dx.opensource"
        minSdk = 26
        targetSdk = 35
        versionCode = 102
        versionName = "1.0.2-opensource"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":dxapi"))
    implementation(project(":dxcore"))
}

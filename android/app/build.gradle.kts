import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    androidResources { noCompress += "task" }
    namespace = "fitwithform.app"
    compileSdk = 35

    defaultConfig {
        // Include only ABIs shipped by both CameraX and MediaPipe.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86") }
        applicationId = "fitwithform.app"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation("androidx.activity:activity-ktx:1.9.3")
    val camera = "1.4.2"
    implementation("androidx.camera:camera-camera2:$camera")
    implementation("androidx.camera:camera-lifecycle:$camera")
    implementation("androidx.camera:camera-view:$camera")
    implementation("com.google.mediapipe:tasks-vision:0.10.21")
    testImplementation(kotlin("test-junit"))
    testImplementation("org.json:json:20240303")
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.fitnesssupernova"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fitnesssupernova"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // the pose model's native code: phones (64- and 32-bit ARM) and the x86_64 emulator
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    // MediaPipe memory-maps the pose model, so it must be stored uncompressed
    androidResources { noCompress += "task" }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // counting reps with the camera (camera/): CameraX for the images, MediaPipe Pose Landmarker for the joints
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mediapipe:tasks-vision:0.10.35") {
        // -PnoNativeRuntime also leaves out what MediaPipe needs only when it runs (where those can't be downloaded):
        // the code still compiles and the unit tests run, but the camera can't count in such a build
        if (project.hasProperty("noNativeRuntime")) listOf("com.google.flogger", "com.google.protobuf", "org.codehaus.mojo",
            "org.checkerframework", "com.google.errorprone", "com.google.j2objc").forEach { exclude(group = it) }
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1") {
        // The native graphics runtime draws the screenshots in ScreensTest. Pass -PnoNativeRuntime
        // to build the tests without it where it can't be downloaded (ScreensTest then can't run).
        if (project.hasProperty("noNativeRuntime")) exclude(group = "org.robolectric", module = "nativeruntime-dist-compat")
    }
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

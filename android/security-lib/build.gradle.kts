plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "io.idnow.sentinel"
    compileSdk = 35
    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        externalNativeBuild {
            cmake {
                cppFlags("-std=c++17")
                arguments("-DCMAKE_BUILD_TYPE=Release")
            }
        }
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            consumerProguardFiles("consumer-rules.pro")
        }
    }
    externalNativeBuild {
        cmake { path("src/main/cpp/CMakeLists.txt"); version = "3.22.1" }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    buildFeatures { buildConfig = true }

    testOptions {
        unitTests { isReturnDefaultValues = true }
    }
}

dependencies {
    // All android SDK deps are compileOnly or provided by the host app
    compileOnly("androidx.core:core-ktx:1.13.1")
    // OkHttp for NetworkSecurityHelper — compileOnly; host SDK provides runtime dep
    compileOnly("com.squareup.okhttp3:okhttp:4.12.0")
    // Play Integrity API for S-035 attestation — compileOnly; host app provides runtime dep
    compileOnly("com.google.android.play:integrity:1.4.0")
    // MLKit face detection for S-031 video injection correlation — compileOnly; host SDK provides runtime dep
    compileOnly("com.google.mlkit:face-detection:16.1.7")
    // TFLite for S-041 passive liveness — compileOnly; host SDK provides runtime dep
    compileOnly("org.tensorflow:tensorflow-lite:2.14.0")
    // Coroutines for suspend functions
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:okhttp:4.12.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.3.1")
    testImplementation("io.mockk:mockk:1.13.10")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("androidx.test:core:1.5.0")
    testImplementation("org.robolectric:robolectric:4.12.2")
    testImplementation("org.json:json:20231013")
    testImplementation("com.google.mlkit:face-detection:16.1.7")
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.paperdesk.bridge"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.paperdesk.bridge"
        minSdk = 26
        targetSdk = 34
        versionCode = 8
        versionName = "1.6.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Minimal standard AndroidX only — zero analytics, zero ads, zero third-party SDKs
    implementation("androidx.appcompat:appcompat:1.6.1")
}

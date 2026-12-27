plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("app.cash.paparazzi")
}

android {
    namespace = "app.expensetracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.expensetracker"
        minSdk = 26
        targetSdk = 35
        versionCode = 48
        versionName = "1.25.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        // The app looks here for new versions (a public GitHub repo, see updates/latest.json).
        val repo = (project.findProperty("updateRepo") as String?) ?: "Isco23-coder/expense-ocr"
        // Reading payment notifications needs a NotificationListenerService in the manifest,
        // and Play Protect blocks sideloaded apps that declare one. Off until the app is on Play.
        buildConfigField("boolean", "PAYMENT_NOTIFICATIONS", "false")
        buildConfigField("String", "UPDATE_URL", "\"https://raw.githubusercontent.com/$repo/main/updates/latest.json\"")
    }

    signingConfigs {
        // The same key that signed the first install, so every update installs over it.
        // It is kept encrypted in the repo (signing/release.jks.enc); see signing/README.md.
        create("release") {
            storeFile = rootProject.file("signing/release.jks")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        // Tables for ciphers no PDF uses; they come with the PDF library and weigh 4 MB.
        resources.excludes += "org/bouncycastle/pqc/**/*.properties"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Reads the text stored in statement PDFs, locked ones too. Only its public-key security uses
    // Bouncy Castle, which statements don't have.
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // Reads Thai shop names (assets/thai-names.ort), which ML Kit can't. The small build of the engine.
    implementation("com.microsoft.onnxruntime:onnxruntime-mobile:1.18.0")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.18.0")

    testImplementation("junit:junit:4.13.2")
    // On-device text recognition: reads the amount and date from a receipt or slip.
    implementation("com.google.mlkit:text-recognition:16.0.1")
}

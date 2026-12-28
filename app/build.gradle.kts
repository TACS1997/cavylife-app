import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The release key is not in this repository; without it, builds are signed with the debug key.
val keystoreProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "com.cavylife"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.cavylife"
        minSdk = 30 // Android 11
        targetSdk = 36
        versionCode = 138
        versionName = "1.100"
        buildConfigField("String", "FEEDBACK_TOKEN", "\"${keystoreProps.getProperty("feedbackToken", "")}\"")
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file(keystoreProps.getProperty("storeFile", "keystore/cavylife-release.jks"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keystoreProps.isEmpty) "debug" else "release") // no key: signed with the debug one
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("shots", project.findProperty("shots")?.toString() ?: "false")
            it.systemProperty("shotlang", project.findProperty("shotlang")?.toString() ?: "")
            it.systemProperty("shotw", project.findProperty("shotw")?.toString() ?: "")
            it.maxHeapSize = "2g"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.09.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.appcompat:appcompat:1.7.1") // in-app language on Android 11-12
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0") // weekly backup
    implementation("com.google.android.gms:play-services-auth:21.3.0") // Google Drive auto-sync: sign-in for the hidden app folder
    implementation("com.google.android.gms:play-services-nearby:19.3.0") // two phones: Nearby Connections, no internet
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0") // two phones: read the pairing QR (no camera permission)
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1") // read a Renpho screenshot on the phone (model comes with Play services)
    implementation("com.google.zxing:core:3.5.3") // two phones: draw the pairing QR
    implementation("androidx.health.connect:connect-client:1.1.0") // weight import (read only)

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517") // real org.json; Android's is a stub in unit tests
    // Screenshots of screens in unit tests (ShotTest, run with -Pshots): no phone needed.
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.81.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.81.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

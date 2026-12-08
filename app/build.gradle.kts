// BRAVO COMMS Android app. Author: SVINTWHITE_BRAVO
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Firebase push: switched on when app/google-services.json is present (GitHub writes it from the GOOGLE_SERVICES_JSON secret)
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")
// Your live BRAVO COMMS link. GitHub builds pass it in (-PappUrl=...); otherwise edit the default here.
val appUrl = (findProperty("appUrl") as String?)?.trim()?.takeIf { it.startsWith("http") }?.let { if (it.endsWith("/")) it else "$it/" } ?: "https://bravo-comms.pages.dev/"
val buildNo = (findProperty("buildNo") as String?)?.toIntOrNull() ?: 1
val ks = System.getenv("BRAVO_KEYSTORE_FILE")
android {
    namespace = "com.bravoaems.comms"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.bravoaems.comms"
        minSdk = 26          // Android 8.0+
        targetSdk = 35
        versionCode = buildNo
        versionName = "1.0.$buildNo"
        buildConfigField("String", "APP_URL", "\"$appUrl\"")
    }
    signingConfigs {
        // the same key must sign every update, or phones refuse to update the app
        if (ks != null && file(ks).exists()) create("bravo") {
            storeFile = file(ks)
            storePassword = System.getenv("BRAVO_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("BRAVO_KEY_ALIAS")
            keyPassword = System.getenv("BRAVO_KEY_PASSWORD")
        }
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("bravo") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.webkit:webkit:1.12.1")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
}

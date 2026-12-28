plugins {
    id("com.android.application")
    kotlin("android")
}

android {
    namespace = "com.aqua_ix.showcase"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.aqua_ix.companion.showcase"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.13" }
    kotlinOptions { jvmTarget = "1.8" }
}

dependencies {
    implementation(project(":companion:chat"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.material3:material3")
}

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    androidLibrary {
        namespace = "com.aqua_ix.companion.ui"
        compileSdk = 36
        minSdk = 24
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        androidMain.dependencies {
            implementation("androidx.core:core-ktx:1.15.0")
            implementation("androidx.webkit:webkit:1.14.0")
            implementation("androidx.activity:activity-compose:1.11.0")
            implementation("androidx.navigation:navigation-compose:2.9.5")
            implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
        }
        jvmMain.dependencies { implementation(compose.desktop.currentOs) }
        commonMain.dependencies {
            api(project(":companion:chat"))
            api(project(":companion:progress"))
            api(compose.runtime)
            api(compose.foundation)
            api("org.jetbrains.compose.material3:material3:1.9.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
        }
    }
}

compose.desktop {
    application { mainClass = "ShowcaseKt" }
}

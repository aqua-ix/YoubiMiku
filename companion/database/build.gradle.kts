plugins {
    id("com.google.devtools.ksp")
    id("androidx.room")
    kotlin("multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    androidLibrary {
        namespace = "com.aqua_ix.companion.database"
        compileSdk = 36
        minSdk = 24
    }
    jvm()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api("androidx.room:room-runtime:2.8.4")
        }
        androidMain.dependencies { api("androidx.sqlite:sqlite-framework:2.6.2") }
        jvmMain.dependencies { api("androidx.sqlite:sqlite-bundled:2.6.2") }
        iosMain.dependencies { api("androidx.sqlite:sqlite-bundled:2.6.2") }
        commonTest.dependencies { implementation(kotlin("test")) }
    }
}

room { schemaDirectory("$projectDir/schemas") }

dependencies {
    listOf("kspAndroid", "kspJvm", "kspIosArm64", "kspIosSimulatorArm64").forEach {
        add(it, "androidx.room:room-compiler:2.8.4")
    }
}

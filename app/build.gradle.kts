import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension

plugins {
    id("com.android.application")
    kotlin("android")
    id("kotlin-parcelize")
    id("com.google.gms.google-services")
    // google-servicesの後に適用する（google-services.jsonからアプリIDを読む）
    id("com.google.firebase.crashlytics")
    id("com.google.android.libraries.mapsplatform.secrets-gradle-plugin")
    id("com.google.devtools.ksp")
}

android {
    compileSdk = 36
    defaultConfig {
        val gatewayHost = providers.gradleProperty("youbimikuGatewayHost").orElse("").get()
        require(gatewayHost.matches(Regex("[a-zA-Z0-9.-]*")))
        buildConfigField("String", "GATEWAY_HOST", "\"$gatewayHost\"")
        applicationId = "comviewaquahp.google.sites.youbimiku"
        minSdk = 24
        targetSdk = 36
        versionCode = 42
        versionName = "9.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ksp {
            arg("room.schemaLocation", "$projectDir/schemas")
        }
    }
    packaging {
        resources.excludes.add("META-INF/INDEX.LIST")
        resources.excludes.add("META-INF/DEPENDENCIES")
    }
    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
            manifestPlaceholders["imobile_Testing"] = "true"
            configure<CrashlyticsExtension> {
                // 難読化していないマッピングを毎ビルド送っても意味がなく、ビルドが遅くなるだけ
                mappingFileUploadEnabled = false
            }
        }
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
            manifestPlaceholders["imobile_Testing"] = "false"
            configure<CrashlyticsExtension> {
                // R8を有効にする（#24）までマッピングは出ないので実質何も送らないが、
                // 有効にしておけば難読化を始めた時点でスタックトレースが読める形で届く
                mappingFileUploadEnabled = true
            }
        }
    }
    flavorDimensions += listOf("main", "support")
    productFlavors {
        create("ads") {
            dimension = "main"
        }
        create("noAds") {
            dimension = "main"
        }
        // 寄付（支援）機能。noSupport には寄付関連のコード・リソースを含めない
        create("support") {
            dimension = "support"
        }
        create("noSupport") {
            dimension = "support"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        buildConfig = true
    }
    buildFeatures.viewBinding = true
    namespace = "com.aqua_ix.youbimiku"
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    sourceSets {
        // Adds exported schema location as test app assets.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

dependencies {
    testImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation("androidx.test.ext:junit-ktx:1.2.1")

    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    annotationProcessor("androidx.room:room-compiler:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")

    implementation("org.jetbrains.kotlin:kotlin-stdlib:1.9.23")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.1.0") {
        exclude(group = "com.android.support", module = "support-annotations")
    }
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.legacy:legacy-support-v4:1.0.0")
    implementation("androidx.media:media:1.7.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.gridlayout:gridlayout:1.0.0")
    implementation("com.google.firebase:firebase-core:21.1.1")
    implementation("com.google.cloud:google-cloud-dialogflow:0.105.0-alpha")
    implementation("io.grpc:grpc-okhttp:1.32.2")
    implementation("com.github.bassaer:chatmessageview:2.0.1")
    implementation("com.google.android.play:review:2.0.2")
    implementation("com.google.android.play:review-ktx:2.0.2")
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    implementation("io.ktor:ktor-client-okhttp:2.3.12")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-appcheck-playintegrity")
    implementation(platform("com.google.firebase:firebase-bom:33.5.1"))
    implementation("com.google.firebase:firebase-config-ktx")
    implementation("com.google.firebase:firebase-analytics-ktx")
    implementation("com.google.firebase:firebase-crashlytics-ktx")
    implementation("com.google.android.gms:play-services-basement:18.4.0")

    // 広告SDKは ads フレーバーにのみ同梱する
    "adsImplementation"(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    "adsImplementation"("com.ironsource.sdk:mediationsdk:8.12.0")
    "adsImplementation"("com.google.android.gms:play-services-appset:16.1.0")
    "adsImplementation"("com.google.android.gms:play-services-ads-identifier:18.1.0")
}

secrets {
    propertiesFileName = "secrets.properties"
    defaultPropertiesFileName = "secrets.defaults.properties"
}
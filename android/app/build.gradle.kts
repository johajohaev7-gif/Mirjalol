plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "uz.mirjalol.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "uz.mirjalol.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.4.1-webavatar"
        // Server manzili va qurilma tokeni ilovaning Sozlamalar ekranida kiritiladi.
        // AI (Claude) API kaliti faqat serverda turadi va ilovaga hech qachon tushmaydi.
    }

    // Har bir CI yig'ishi bir xil kalit bilan imzolanadi, shunda yangi APK eskisining ustidan o'rnatiladi.
    // Bu faqat sinov (debug) kaliti: parol maxfiy emas. Play Store uchun alohida maxfiy kalit kerak bo'ladi.
    signingConfigs {
        getByName("debug") {
            storeFile = file("mirjalol-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Hozircha debug kaliti bilan imzolanadi (sinov uchun). Do'konga chiqarishdan oldin
            // shaxsiy release kaliti qo'shiladi (kodga emas, maxfiy sozlamaga).
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    androidResources { noCompress += "glb" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    // 3D avatar: Google Filament (glTF/GLB, morph target orqali lab harakati)
    implementation(libs.androidx.webkit)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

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
        versionCode = 14
        versionName = "0.9.0-live"
        // Telefondagi AI faqat 64-bit protsessorlarda ishlaydi: 32-bit kutubxonalar APK hajmini behuda oshiradi.
        // x86_64 emulatorda o'rnatish sinovi uchun qoldirilgan.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        // Server manzili va qurilma tokeni ilovaning Sozlamalar ekranida kiritiladi.
        // AI (Claude) API kaliti faqat serverda turadi va ilovaga hech qachon tushmaydi.
    }

    // CI'da har yig'ish bir xil kalit bilan imzolanadi (kalit Actions keshida, repoda emas), shunda
    // yangi APK telefondagi eski ilova ustidan o'rnatiladi. Lokal yig'ishda standart debug kaliti.
    System.getenv("MIRJALOL_DEBUG_KEYSTORE")?.let { path ->
        if (file(path).exists()) signingConfigs.getByName("debug") {
            storeFile = file(path)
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
    implementation(libs.litertlm.android)
    implementation(libs.camerax.camera2)
    implementation(libs.camerax.lifecycle)
    implementation(libs.camerax.view)
    implementation(libs.mlkit.labeling)
    implementation(libs.mlkit.face)
    implementation(libs.mlkit.text)
    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

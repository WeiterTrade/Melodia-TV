import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Ключи OAuth-приложения Яндекса берутся из local.properties (не коммитьте их в git):
//   yandex.clientId=...
//   yandex.clientSecret=...
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "app.melodia"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.melodia.tv"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // По умолчанию — публичный client_id клиента Яндекс Музыки, который используют
        // открытые библиотеки (например, yandex-music-api). Вход идёт через страницу Яндекса.
        val clientId = localProps.getProperty("yandex.clientId").orEmpty()
            .ifBlank { "23cabbbdc6cd418abb4b39c32c41195d" }
        buildConfigField("String", "YANDEX_CLIENT_ID", "\"$clientId\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${localProps.getProperty("google.clientId", "")}\"")
        buildConfigField("String", "GOOGLE_CLIENT_SECRET", "\"${localProps.getProperty("google.clientSecret", "")}\"")
        buildConfigField("String", "YOUTUBE_API_KEY", "\"${localProps.getProperty("youtube.apiKey", "")}\"")
        buildConfigField("String", "YANDEX_CLIENT_SECRET", "\"${localProps.getProperty("yandex.clientSecret", "")}\"")
    }

    // Подпись релиза: свой ключ из GitHub Secrets (тогда обновления ставятся поверх),
    // а если его нет — стандартный debug-ключ сборщика.
    val releaseKeystore = System.getenv("ARMUSIC_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = System.getenv("ARMUSIC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ARMUSIC_KEY_ALIAS")
                keyPassword = System.getenv("ARMUSIC_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // Оптимизированная сборка: R8 + удаление лишних ресурсов — заметно быстрее debug на слабых ТВ
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.01.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-database:$media3")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.webkit:webkit:1.12.1") // прокси для WebView (обход замедления)
    implementation("com.google.zxing:core:3.5.3") // QR-код для входа на ТВ
}

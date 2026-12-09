plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.yerel.forum"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.yerel.forum"
        minSdk = 26
        targetSdk = 36
        // CI'da her derleme numarası sürüm olur (v1.0.<numara>) → uygulama içi güncelleme bunu karşılaştırır
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = 100 + run
        versionName = "1.0.$run"
    }

    // Sabit imza. Anahtar depoda DEĞİL: GitHub Actions onu Secrets'tan oluşturur.
    // Yerelde derlemek için android/keystore/release.jks dosyasını koyup
    // KEYSTORE_PASSWORD ortam değişkenini ayarla. Yoksa debug imzasıyla derlenir.
    val ksFile = rootProject.file("keystore/release.jks")
    val ksPass = System.getenv("KEYSTORE_PASSWORD")
    val hasKey = ksFile.exists() && !ksPass.isNullOrBlank()

    signingConfigs {
        if (hasKey) create("release") {
            storeFile = ksFile
            storePassword = ksPass
            keyAlias = System.getenv("KEY_ALIAS") ?: "yerelforum"
            keyPassword = System.getenv("KEY_PASSWORD") ?: ksPass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (hasKey) "release" else "debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    // Material Symbols (Rounded) — kullanılmayanları R8 küçültmede atar
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Arka planda bildirim kontrolü
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    // Avatar resimleri
    implementation("io.coil-kt.coil3:coil-compose:3.1.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.1.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}

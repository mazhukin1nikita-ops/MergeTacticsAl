plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.mergetacticsai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.mergetacticsai"
        minSdk = 30
        targetSdk = 35
        versionCode = 49
        versionName = "0.41.0"
        // ONNX Runtime весит около 15 МБ на каждый тип процессора: берём только телефонные.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // Одна подпись на все сборки: иначе каждая сборка GitHub подписана новым ключом и новая версия не ставится поверх старой.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    // Отладочную сборку Android выполняет без оптимизаций, и расчёты ИИ идут в разы медленнее. Отладчик нам не нужен.
    buildTypes { release { isMinifyEnabled = false }; debug { isDebuggable = false } }
    lint { checkReleaseBuilds = false; abortOnError = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.23.2")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.android.gms:play-services-tasks:18.2.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
}

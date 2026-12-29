import java.time.Duration
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Firebase (Gemini) включается, только если рядом лежит app/google-services.json. Без него приложение собирается и работает как раньше.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
}

// Опциональный ключ для LLM-фолбэка категоризации. Кладётся в local.properties:
//   anthropic.apiKey=sk-ant-...
// ВНИМАНИЕ: ключ, зашитый в APK, можно извлечь. Для релиза используйте свой прокси-бэкенд.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// Схемы Room (JSON) сохраняются в app/schemas — по ним проверяются миграции. Коммитить обязательно.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.example.voicewallet"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.voicewallet"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "1.16.0"

        // Секретного ключа Claude в приложении нет. ИИ работает через ваш прокси (см. server/README.md).
        // Адрес и токен прокси не секрет в строгом смысле (они видны в APK), но и в репозиторий не попадают.
        buildConfigField("String", "AI_PROXY_URL", "\"${localProps.getProperty("ai.proxyUrl", "")}\"")
        buildConfigField("String", "AI_APP_TOKEN", "\"${localProps.getProperty("ai.appToken", "")}\"")
    }

    // Фиксированный ключ подписи, чтобы новые сборки ставились поверх старых.
    // Это debug-ключ для личного приложения; для публикации в магазине нужен отдельный release-ключ.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Личное приложение: тот же ключ, что и раньше, чтобы обновление ставилось поверх без потери данных.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // Образы Android для Robolectric берём с того же зеркала.
        unitTests.all { it.systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2") }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val bom = platform(libs.compose.bom)
    implementation(bom)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.coroutines.android)
    implementation(libs.firebase.ai)

    // Блокировка приложения: официальный BiometricPrompt, FragmentActivity для него и
    // зашифрованное хранилище настроек (PIN-хэш, переключатели) под Android Keystore.
    implementation(libs.biometric)
    implementation(libs.fragment.ktx)
    implementation(libs.security.crypto)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.test.core)
    testImplementation(bom)
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Полный текст падения теста прямо в логе CI.
tasks.withType<Test>().configureEach {
    // Каждый класс в своём процессе: тесты экранов не должны зависеть от того, что осталось после соседних.
    forkEvery = 1
    // Зависший тест должен ронять сборку, а не держать её часами.
    timeout.set(Duration.ofMinutes(5))
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true; events("started", "passed", "failed") }
}

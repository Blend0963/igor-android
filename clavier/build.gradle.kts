// Le clavier d'Igor (croquis 73) : une petite application À PART, un clavier du système (InputMethodService).
// SANS INTERNET NI MICRO — la garantie « rien de ce qu'on tape ne part » tient par l'absence de ces permissions
// dans le manifeste, pas par le code. Les suggestions et la dictée passent par l'application Igor (IPC signé), jamais
// par le réseau depuis ici. Les écrans se dessinent avec Compose et se capturent avec Paparazzi aux deux gabarits de
// l'autoradio (1024 × 600 et 1280 × 720) et au téléphone / Fold.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.paparazzi)
}

val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val ciTag = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
val ciSha = System.getenv("GITHUB_SHA")?.take(7)

android {
    namespace = "work.igor.clavier"
    compileSdk = 36

    defaultConfig {
        applicationId = "work.igor.clavier"
        minSdk = 26
        targetSdk = 36
        versionCode = ciRun ?: 1
        versionName = ciTag?.removePrefix("v") ?: "0.0.0-${ciSha ?: "local"}"
    }

    val keystore = System.getenv("SIGNING_KEYSTORE_FILE")
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("SIGNING_STORE_PASSWORD")
            keyAlias = System.getenv("SIGNING_KEY_ALIAS")
            keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(project(":clavier-noyau"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    // Aligne kotlinx-serialization-core sur la version du dépôt (1.13.0), déjà en cache : lifecycle-viewmodel-compose
    // en tire sinon une 1.7.3 absente du cache hors ligne. Le clavier ne sérialise rien lui-même.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    // Draws the screens on the JVM, without a phone: captures to look at, and to compare later.
    alias(libs.plugins.paparazzi)
}

// versionCode : numéro de la construction dans GitHub Actions (1 en local) ; versionName : la version demandée au lancement
// (APP_VERSION_NAME), sinon l'étiquette v1.2.3, sinon 0.0.0-<sha>.
val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val ciTag = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
val ciSha = System.getenv("GITHUB_SHA")?.take(7)

android {
    namespace = "work.igor.telephone"
    compileSdk = 36

    defaultConfig {
        applicationId = "work.igor.telephone"
        minSdk = 26
        targetSdk = 36
        versionCode = ciRun ?: 1
        versionName = ciTag?.removePrefix("v") ?: "0.0.0-${ciSha ?: "local"}"
    }

    // La signature de publication vient des secrets de GitHub Actions ; sans eux, seul l'APK de débogage est construit.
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
        // Java 17, demandé par la bibliothèque WireGuard : en Java 11, ses « records » empêchent de fabriquer l’APK.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures { compose = true }
    // Le modèle YAMNet (assets/yamnet.tflite) est lu en place, sans être décompressé.
    androidResources { noCompress += "tflite" }
    testOptions { unitTests.isReturnDefaultValues = true }
    // The captures draw the real phone dashboard (anonymised), kept once, in commun's test resources.
    sourceSets["test"].resources.srcDir("../commun/src/test/resources")
}

dependencies {
    implementation(project(":commun"))
    implementation(project(":theme-ecrans"))
    // Igor Connect (la montre) : le contrat du service lié.
    implementation(project(":connect-contrat"))
    // L'autoradio (plan 7) : toujours dans l'APK, allumé seulement pour le rôle « autoradio ».
    implementation(project(":voiture"))
    implementation(project(":voiture-android"))
    implementation(project(":voiture-ecrans"))
    // Explorer (la carte, moteur de Mapbox) : seulement quand il est construit (jeton de téléchargement de Mapbox donné).
    if (findProject(":explorer") != null) implementation(project(":explorer"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.litert)
    implementation(libs.mlkit.texte)
    implementation(libs.wireguard.tunnel)
    implementation(libs.media3.exoplayer)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.coroutines.test)
}

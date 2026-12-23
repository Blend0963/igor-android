// Igor Liaison : une petite application à part, déclarée pour Android 11 (targetSdk 30) exprès. Ainsi déclarée, Android lui
// laisse allumer le Bluetooth (BluetoothAdapter.enable, refusé aux applications déclarées pour Android 13 et plus) et
// appeler la connexion cachée des profils Bluetooth (méthodes cachées permises jusqu'à la cible 30), comme le fait Tasker.
// Elle n'a pas Internet ; elle n'obéit qu'à l'application Igor signée de la même clé (permission de signature).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.paparazzi)
}

// La même numérotation que l'application Igor (module telephone).
val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val ciTag = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
val ciSha = System.getenv("GITHUB_SHA")?.take(7)

android {
    namespace = "work.igor.liaison"
    compileSdk = 36

    defaultConfig {
        applicationId = "work.igor.liaison"
        minSdk = 26
        // Voulu : voir plus haut. Ne pas augmenter.
        @Suppress("ExpiredTargetSdkVersion", "OldTargetApi")
        targetSdk = 30
        versionCode = ciRun ?: 1
        versionName = ciTag?.removePrefix("v") ?: "0.0.0-${ciSha ?: "local"}"
    }

    // La même clé que l'application Igor (les mêmes secrets de GitHub Actions) : la permission de signature l'exige.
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
            // Réduite par R8 (la bibliothèque commune n'y laisse que le contrat) ; les seules réflexions visent Android.
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // La cible 30 est voulue : l'avertissement de Play (« cible expirée ») ne doit pas bloquer la construction.
    lint { disable += setOf("ExpiredTargetSdkVersion", "OldTargetApi") }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    // Le contrat (ordres, adresse, résultats), partagé avec l'application Igor.
    implementation(project(":commun"))
    // L'habillage des deux petites applications (vues d'Android dans le thème d'Igor, MIT).
    implementation(project(":compagnon-vues"))
    testImplementation(libs.junit)
}

// Igor Connect : la petite application à part qui tient la montre Garmin (Instinct 2), sous licence AGPL-3.0 (LICENSE ;
// d'où vient le code : README.md et les GADGETBRIDGE.md des modules connect-fit et connect-garmin). Elle n'a pas
// Internet ; elle n'obéit qu'à l'application Igor signée de la même clé (permission de signature), par un service lié.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.paparazzi)
}

// La même numérotation que l'application Igor (module telephone) et Igor Liaison.
val ciRun = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
val ciTag = System.getenv("APP_VERSION_NAME")?.takeIf { it.isNotBlank() }
    ?: System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
val ciSha = System.getenv("GITHUB_SHA")?.take(7)

android {
    namespace = "work.igor.connect"
    compileSdk = 36

    defaultConfig {
        applicationId = "work.igor.connect"
        minSdk = 26
        targetSdk = 36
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
            // Réduite par R8 ; les règles gardent protobuf-lite et le contrat (kotlinx.serialization).
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    // Le code repris de Gadgetbridge (connect-fit, connect-garmin) est en Java 17.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    // Le protocole Garmin (Session, Notifications), la lecture FIT (Lecteur) et le contrat avec Igor.
    implementation(project(":connect-garmin"))
    // L'habillage des deux petites applications (vues d'Android dans le thème d'Igor, MIT).
    implementation(project(":compagnon-vues"))
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // La fausse montre et la fabrique de fichiers FIT (copiées des essais de connect-garmin et connect-fit) emploient
    // les annotations et les classes générées de protobuf.
    testImplementation(libs.protobuf.javalite)
    testCompileOnly(libs.androidx.annotation.jvm)
}

// ManifesteTest lit le manifeste fusionné (celui de l'APK, dépendances comprises) : il doit exister avant les essais.
tasks.withType<Test>().configureEach {
    dependsOn("processDebugMainManifest")
}

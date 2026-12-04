// La voiture, le matériel : Bluetooth, USB, service au premier plan, démarrage, stockage. Aucun écran ici.
// Son manifeste (permissions Bluetooth, service, récepteurs) s'ajoute à celui de l'application par la fusion des manifestes.
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "work.igor.voiture.android"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    api(project(":voiture"))
    // Rien d'AndroidX ici, exprès : sans écran, ce module résoudrait seul des versions plus anciennes que celles de
    // l'application. Les API d'Android suffisent à partir de l'API 26 (Notification.Builder et ses canaux, checkSelfPermission).
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

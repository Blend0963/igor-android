// Explorer, les écrans : tout ce qui se dessine sans le moteur de Mapbox (barre de recherche, boutons, barre du bas,
// panneaux), l'état d'Explorer et l'interface Carte que le module `explorer` met en œuvre avec Mapbox.
// Toujours construit (sans jeton) : ses essais et ses captures Paparazzi tournent partout.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.paparazzi)
}

android {
    namespace = "work.igor.explorer.ecrans"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    api(project(":commun"))
    api(project(":theme-ecrans"))
    implementation(project(":fleches-ecrans"))
    implementation(project(":frise-ecrans"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.gms.code.scanner)
    implementation(libs.androidx.activity.compose)
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    api(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

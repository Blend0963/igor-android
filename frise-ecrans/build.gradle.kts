// La frise et les vignettes des points de la route (croquis 68, 79 et 93), dessinées en Compose depuis `commun` : un seul
// dessin pour l'autoradio (voiture-ecrans) et Explorer sur le téléphone (explorer-ecrans).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "work.igor.frise"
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
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    api(libs.kotlinx.coroutines.core)
}

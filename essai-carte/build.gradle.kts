// L'essai de la carte Mapbox hors ligne (croquis 62, piste A) : une petite application à part, à installer à côté d'Igor.
// Elle n'est construite que si le jeton de téléchargement de Mapbox est donné (voir settings.gradle.kts).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "work.igor.essai.carte"
    compileSdk = 36

    defaultConfig {
        applicationId = "work.igor.essai.carte"
        minSdk = 26
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionName = "essai-" + (System.getenv("GITHUB_SHA")?.take(7) ?: "local")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":commun"))
    implementation(libs.mapbox.maps)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
}

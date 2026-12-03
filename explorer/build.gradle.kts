// Explorer : la carte d'Igor dans l'application (piste A, moteur de Mapbox, en ligne seulement).
// Module à part : il n'est construit que si le jeton de téléchargement de Mapbox est donné (voir settings.gradle.kts),
// et l'application l'ouvre par le nom de son activité, sans dépendre de son code.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "work.igor.explorer"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":commun"))
    implementation(project(":explorer-ecrans"))
    implementation(libs.mapbox.maps)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
}

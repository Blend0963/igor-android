// La voiture, les écrans de l'autoradio : ils reçoivent un état et rendent des gestes, sans Bluetooth ni réseau.
// C'est ce qui permet les captures Paparazzi aux deux gabarits (1024 × 600 et 1280 × 720).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.paparazzi)
}

android {
    namespace = "work.igor.voiture.ecrans"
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
    api(project(":voiture"))
    api(project(":theme-ecrans"))
    implementation(project(":fleches-ecrans"))
    implementation(project(":frise-ecrans"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

// Le thème « verre fumé » d'Igor en Compose (croquis 171 et 172) : couleurs, matière, lettres. Un seul socle pour le
// téléphone, la tablette, l'autoradio, Explorer et Igor Sport ; les valeurs viennent de `commun` (ThemeIgor).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "work.igor.theme"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

// Un essai lit les sources de tous les modules : sans les déclarer, Gradle le croirait à jour quand elles changent.
tasks.withType<Test>().configureEach {
    inputs.files(rootProject.fileTree(rootProject.projectDir) { include("*/src/main/**/*.kt", "*/src/main/AndroidManifest.xml") })
        .withPropertyName("sourcesDesModules").withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    api(project(":commun"))
    api(platform(libs.androidx.compose.bom))
    api(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.junit)
}

// L'habillage des deux petites applications à part, Igor Liaison et Igor Connect (croquis 185) : de simples vues d'Android
// dans le thème d'Igor, sans Compose ni bibliothèque. Sous licence MIT (LICENSE), pour qu'Igor Connect (AGPL-3.0) puisse
// l'embarquer. Les couleurs sont celles de ThemeIgor, recopiées (Connect ne dépend pas de `commun`).
plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "work.igor.compagnon"
    compileSdk = 36
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

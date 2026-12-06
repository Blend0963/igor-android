// Le noyau du clavier d'Igor (croquis 73), sans rien d'Android : les règles pures du clavier — dispositions,
// règle de vitesse (en roulant), type de champ (mot de passe), recherche d'émojis hors ligne, bornes de la dictée,
// repli vers le clavier système. Tout s'essaie sur la JVM. Ce module est partagé : le clavier système (module
// « clavier ») s'appuie dessus, et l'écran Chercher de l'autoradio pourra l'adopter pour n'avoir qu'un seul clavier.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
}
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}

dependencies {
    testImplementation(libs.junit)
}

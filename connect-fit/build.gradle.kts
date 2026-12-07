// La lecture des fichiers FIT de la montre (Igor Connect). Le décodeur FIT est repris de Gadgetbridge (AGPL-3.0, voir
// LICENSE et GADGETBRIDGE.md) ; le Lecteur le traduit en données du contrat (:connect-contrat). Rien d'Android : il
// s'essaie sur la JVM. Java 17 : le code repris utilise les filtres de type (instanceof final X x) et les switch fléchés.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(project(":connect-contrat"))
    // Les annotations @Nullable/@NonNull du code repris (bibliothèque JVM d'AndroidX, sans Android).
    implementation(libs.androidx.annotation.jvm)
    // Les journaux du code repris : sans liaison slf4j, rien n'est écrit.
    implementation(libs.slf4j.api)
    // StringUtils et ToStringBuilder du code repris.
    implementation(libs.commons.lang3)
    testImplementation(libs.junit)
}

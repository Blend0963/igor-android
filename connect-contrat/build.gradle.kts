// Le contrat entre Igor Connect (AGPL-3.0) et l'application Igor : Kotlin pur, sous licence MIT (LICENSE), pour que les
// deux applications puissent l'embarquer. Rien d'Android : il s'essaie sur la JVM.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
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
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
}

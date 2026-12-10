// Le protocole de la montre Garmin (Instinct 2), repris de Gadgetbridge : bibliothèque JVM pure, sans Android, sous
// licence AGPL-3.0 (LICENSE ; d'où vient chaque fichier : GADGETBRIDGE.md). L'application Igor Connect en dépend et
// fournit l'implémentation Android de Gatt. Tout s'essaie sur la JVM, contre une fausse montre.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.protobuf)
}

kotlin {
    jvmToolchain(21)
    // Le code de Gadgetbridge emploie Java 17 (switch en expression, instanceof avec motif).
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

protobuf {
    protoc { artifact = libs.protoc.get().toString() }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins { findByName("java")?.option("lite") }
        }
    }
}

dependencies {
    api(project(":connect-contrat"))
    // Les classes communes reprises de Gadgetbridge (lecteur d'octets, CRC, temps Garmin, types de fichiers) et le
    // décodeur FIT : une seule copie dans l'application.
    api(project(":connect-fit"))
    api(libs.kotlinx.coroutines.core)
    implementation(libs.protobuf.javalite)
    implementation(libs.slf4j.api)
    implementation(libs.commons.lang3)
    // Les réponses locales aux requêtes web de la montre (météo, faux OAuth), comme Gadgetbridge.
    implementation(libs.gson)
    compileOnly(libs.androidx.annotation.jvm)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testCompileOnly(libs.androidx.annotation.jvm)
}

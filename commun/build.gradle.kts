// Le protocole du site d'Igor, sans rien d'Android : il s'essaie sur la JVM.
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
    implementation(libs.kotlinx.coroutines.core)
    api(libs.kotlinx.serialization.json)
    // Le contrat avec Igor Connect (la montre) : ses données sont lues et envoyées au site par commun/montre.
    api(project(":connect-contrat"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

tasks.test {
    // The cross test runs the site's real code (Node) when its folder is given.
    val server = System.getenv("IGOR_SERVER_DIR") ?: ""
    environment("IGOR_SERVER_DIR", server)
    // With or without the site, the results differ: never reuse one for the other.
    inputs.property("igorServer", server)
}

// Deux essais lisent des fichiers d'autres modules : déclarés, pour qu'ils se relancent quand ces fichiers changent.
tasks.withType<Test>().configureEach {
    inputs.files(rootProject.fileTree(rootProject.projectDir) { include("explorer*/src/main/**/*.kt", "telephone/src/main/res/raw/igor_world.json") })
        .withPropertyName("fichiersDesAutresModules").withPathSensitivity(PathSensitivity.RELATIVE)
}

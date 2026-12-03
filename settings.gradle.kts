pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
// L'essai de la carte Mapbox (croquis 62, piste A) : le moteur de Mapbox ne se télécharge qu'avec un jeton secret
// (portée Downloads:Read), donné par les secrets de GitHub (MAPBOX_DOWNLOADS_TOKEN). Sans lui, l'essai n'existe pas
// et l'application se construit comme avant.
val mapboxDownloads: String? = (System.getenv("MAPBOX_DOWNLOADS_TOKEN")
    ?: providers.gradleProperty("MAPBOX_DOWNLOADS_TOKEN").orNull)?.takeIf { it.isNotBlank() }

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        if (mapboxDownloads != null) {
            maven {
                url = uri("https://api.mapbox.com/downloads/v2/releases/maven")
                credentials {
                    username = "mapbox"
                    password = mapboxDownloads
                }
                authentication { create<BasicAuthentication>("basic") }
                content { includeGroupByRegex("com\\.mapbox.*") }
            }
        }
    }
}

rootProject.name = "igor-android"
// commun : le protocole du site (Kotlin pur, essayé sur la JVM) ; telephone : l'application.
include(":commun", ":telephone")
if (mapboxDownloads != null) include(":essai-carte")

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
// Explorer (la carte, moteur de Mapbox) : le moteur ne se télécharge qu'avec un jeton secret (portée Downloads:Read),
// donné par les secrets de GitHub (MAPBOX_DOWNLOADS_TOKEN). Sans lui (construction locale), l'application se construit
// sans Explorer : ni icône ni bouton de carte.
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
// commun : le protocole du site (Kotlin pur, essayé sur la JVM) ; telephone : l'application ;
// explorer-ecrans : les écrans d'Explorer sans Mapbox (toujours construits, captures comprises).
include(":commun", ":telephone", ":explorer-ecrans")
// L'autoradio (plan 7) : voiture, Kotlin pur essayé sur la JVM (OBD, trajets, NMEA, file d'envoi) ; voiture-android, le
// matériel sans écran (Bluetooth, USB, service, démarrage), avec son propre manifeste ; voiture-ecrans, les écrans
// (Compose et captures), sans Bluetooth ni réseau.
include(":voiture", ":voiture-android", ":voiture-ecrans")
// Les flèches et les voies du guidage (croquis 78), le même dessin Compose pour l'autoradio et le téléphone.
include(":theme-ecrans")
include(":fleches-ecrans")
// La frise et les vignettes des points de la route (croquis 79 et 93), le même dessin pour l'autoradio et Explorer.
include(":frise-ecrans")
// L'habillage commun de ces deux petites applications (simples vues d'Android, MIT).
include(":compagnon-vues")
// Igor Liaison : la petite application à part (cible Android 11) qui allume le Bluetooth et le connecte à la voiture.
include(":liaison")
// Igor Connect : la montre Garmin (application à part, AGPL-3.0, sans Internet) et son contrat avec Igor (MIT).
include(":connect-contrat")
// La lecture des fichiers FIT de la montre (code repris de Gadgetbridge, AGPL-3.0), Kotlin et Java purs, sans Android.
include(":connect-fit")
// Le protocole Garmin repris de Gadgetbridge (bibliothèque JVM, AGPL-3.0), utilisé par l'application Igor Connect.
include(":connect-garmin")
// L'application Igor Connect (AGPL-3.0, sans Internet) : Bluetooth, service lié, dépôt, pilote, écran « Essai ».
include(":connect")
if (mapboxDownloads != null) include(":explorer")

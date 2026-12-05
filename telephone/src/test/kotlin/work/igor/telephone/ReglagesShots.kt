package work.igor.telephone

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.ServiceKey

/** « Réglages d'Igor », clés des services (plan 2026-12-03-reglages-cles), clés inventées : seulement « réglée » ou non. */
class ReglagesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3000))

    private val keys = listOf(
        ServiceKey("mapbox_public_token", "Mapbox (jeton public)", "Carte", true),
        ServiceKey("mapbox_token", "Mapbox (jeton secret)", "Carte", true),
        ServiceKey("traffic_key", "TomTom", "Carte", false),
        ServiceKey("here_key", "HERE", "Carte", false),
        ServiceKey("foursquare_key", "Foursquare", "Lieux et recherche", true),
        ServiceKey("tavily_key", "Tavily", "Lieux et recherche", false),
        ServiceKey("prim_key", "PRIM (Île-de-France Mobilités)", "Transports", true),
        ServiceKey("sncf_key", "SNCF", "Transports", false),
        ServiceKey("nextcloud_url", "Nextcloud (adresse)", "Nextcloud", true),
        ServiceKey("nextcloud_password", "Nextcloud (mot de passe d'application)", "Nextcloud", false),
    )

    @Test fun cles() = paparazzi.snapshot { ReglagesView(ReglagesUi(lockSet = true, keys = keys, said = "TomTom : clé remplacée."), ReglagesActions()) }

    /** « Remplacer » ouvert : la saisie est masquée. */
    @Test fun remplacer() = paparazzi.snapshot {
        ReglagesView(ReglagesUi(lockSet = true, keys = keys).replace("traffic_key").type("valeur-inventee-123"), ReglagesActions())
    }

    @Test fun effacer() = paparazzi.snapshot {
        ReglagesView(ReglagesUi(lockSet = true, keys = keys).askClear("foursquare_key"), ReglagesActions())
    }

    @Test fun siteTropAncien() = paparazzi.snapshot {
        ReglagesView(ReglagesUi(lockSet = true, problem = "Le site n'a pas encore les réglages : mettez Igor à jour."), ReglagesActions())
    }

    /** Sans verrou (il est un choix) : les clés sont là ; un envoi demande une confirmation à l'écran. */
    @Test fun sansVerrou() = paparazzi.snapshot { ReglagesView(ReglagesUi(lockSet = false, keys = keys), ReglagesActions()) }
}

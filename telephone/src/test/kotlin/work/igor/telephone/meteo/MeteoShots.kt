package work.igor.telephone.meteo

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.meteo.AirMeteo
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMeteo
import work.igor.commun.meteo.JourMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.LieuTrouve
import work.igor.commun.meteo.Maintenant
import work.igor.commun.meteo.MeteoComplete
import work.igor.commun.meteo.Pluie15
import work.igor.commun.meteo.Pollen
import work.igor.commun.meteo.RisqueVigilance
import work.igor.commun.meteo.Vigilance
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** L'écran Météo (croquis 97, § 3), avec des données inventées : la maison sous vigilance orange, ici sans. */
private object Donnees {

    val zone = ZoneId.of("Europe/Paris")
    private fun a(h: Int, m: Int = 0, j: Int = 11) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, zone).toInstant().toEpochMilli()
    val maintenant = a(16, 25)
    val bureau = LieuMeteo("0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f", "Bureau")

    private fun jours(pluie: List<Int>) = listOf(3 to 11, 4 to 10, 2 to 8, 0 to 7, 1 to 9, 3 to 12, 5 to 13, 4 to 11, 2 to 9, 1 to 8).mapIndexed { i, (min, max) ->
        JourMeteo(LocalDate.of(2026, 12, 11).plusDays(i.toLong()), min.toDouble(), max.toDouble(), if (i in pluie) 61 else if (i % 3 == 0) 3 else 1,
            if (i in pluie) 80 else 10, if (i in pluie) 4.0 else 0.0, 1.2, 40.0, a(8, 32).plus(i * 86_400_000L), a(16, 53).plus(i * 86_400_000L))
    }

    val maison = MeteoComplete(
        LieuMeteo("maison", "Maison"), maintenant - 6 * 60_000, "92",
        Maintenant(8.0, 5.0, 61, true, 82.0, 24.0, 60.0, 250.0, 1008.0, 1.0, 9000.0),
        listOf(60, 70, 55, 40, 30, 22, 15, 6).mapIndexed { i, v -> Pluie15(a(16, 15) + i * 900_000L, v / 50.0) },
        listOf(70, 55, 30, 10, 0, 0, 0, 0, 0, 0, 0, 0).mapIndexed { i, p -> HeureMeteo(a(16) + i * 3_600_000L, 8.0 - i / 2, if (p > 20) 61 else 3, i < 1, p, if (p > 20) 0.6 else 0.0) },
        jours(listOf(0, 1, 5, 6)),
        AirMeteo(2, 31.0, 8.0, 14.0, 40.0, 12.0, "pm10"),
        listOf(Pollen("graminees", 0, 0.0), Pollen("aulne", 1, 4.0), Pollen("armoise", 0, 0.0), Pollen("bouleau", 0, 0.0)),
        Vigilance(CouleurVigilance.ORANGE, listOf(RisqueVigilance("vent violent", CouleurVigilance.ORANGE), RisqueVigilance("pluie-inondation", CouleurVigilance.JAUNE)), a(6, 0, 12), "ha"),
        listOf("Prévisions : Météo-France (AROME, ARPEGE) par Open-Meteo", "Air et pollens : CAMS (Copernicus) par Open-Meteo"),
    )

    val ici = MeteoComplete(
        LieuMeteo("ici", "Ville-sur-Essai"), maintenant - 2 * 60_000, "92",
        Maintenant(9.0, 7.0, 3, true, 76.0, 18.0, 35.0, 230.0, 1009.0, 1.0, 12000.0),
        listOf(0, 0, 0, 8, 18, 30, 42, 35).mapIndexed { i, v -> Pluie15(a(16, 15) + i * 900_000L, v / 50.0) },
        listOf(0, 60, 40, 20, 0, 0, 0, 0, 0, 0, 0, 0).mapIndexed { i, p -> HeureMeteo(a(16) + i * 3_600_000L, 9.0 - i / 2, if (p > 20) 61 else 3, i < 1, p, if (p > 20) 0.6 else 0.0) },
        jours(listOf(0, 1, 5)),
        AirMeteo(4, 72.0, 30.0, 40.0, 50.0, 20.0, "pm25"),
        listOf(Pollen("graminees", 0, 0.0), Pollen("aulne", 2, 30.0), Pollen("armoise", 0, 0.0)),
        null,
        listOf("Prévisions : Météo-France (AROME, ARPEGE) par Open-Meteo", "Air et pollens : CAMS (Copernicus) par Open-Meteo"),
    )

    val onglets = OngletsMeteo.de(listOf(bureau), procheMaison = false)
}

/** Les pages entières (un écran très haut, pour tout voir d'un coup). */
class MeteoShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 4200)))
    private val zone = Donnees.zone
    private val maintenant = Donnees.maintenant
    private val maison = Donnees.maison
    private val ici = Donnees.ici
    private val bureau = Donnees.bureau
    private val onglets = Donnees.onglets

    @Test fun maisonVigilance() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(onglets, "maison", mapOf("maison" to PageMeteo.Prete(maison, "Maison", maintenant - 6 * 60_000))), ActionsMeteo(), maintenant, zone)
    }

    @Test fun ici() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(onglets, "ici", mapOf("ici" to PageMeteo.Prete(ici, "Ici · Ville-sur-Essai", maintenant - 2 * 60_000))), ActionsMeteo(), maintenant, zone)
    }

    @Test fun aLaMaison() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(OngletsMeteo.de(listOf(bureau), procheMaison = true), "ici", mapOf("ici" to PageMeteo.Prete(maison, "Vous êtes à la maison", maintenant))), ActionsMeteo(), maintenant, zone)
    }
}

/** La recherche d'un lieu et la page sans position, sur un écran ordinaire. */
class MeteoFeuillesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val maintenant = Donnees.maintenant

    @Test fun ajouterUnLieu() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(Donnees.onglets, "ici", mapOf("ici" to PageMeteo.Prete(Donnees.ici, "Ici · Ville-sur-Essai", maintenant)),
            FeuilleMeteo.Recherche("Saint", listOf(LieuTrouve("Saint-Exemple", "Bretagne, France", 48.1, -1.6), LieuTrouve("Saint-Essai", "Occitanie, France", 43.6, 1.4)))),
            ActionsMeteo(), maintenant, Donnees.zone)
    }

    @Test fun sansPosition() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(Donnees.onglets, "ici", mapOf("ici" to PageMeteo.Erreur("La position du téléphone est inconnue : autorisez la position pour Igor, ou choisissez un autre lieu."))),
            ActionsMeteo(), maintenant, Donnees.zone)
    }

    @Test fun accordIci() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(Donnees.onglets, "ici", mapOf("ici" to PageMeteo.Accord)), ActionsMeteo(), maintenant, Donnees.zone)
    }
}

/** Sans le site : la dernière lecture gardée, avec sa ligne discrète (application sans la maison). */
class MeteoHorsLigneShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))

    @Test fun maisonHorsLigne() = paparazzi.snapshot {
        MeteoVue(EtatMeteoEcran(Donnees.onglets, "maison", mapOf("maison" to PageMeteo.Prete(Donnees.maison, "Maison", Donnees.maintenant - 3 * 3_600_000, horsLigne = true))),
            ActionsMeteo(), Donnees.maintenant, Donnees.zone)
    }
}

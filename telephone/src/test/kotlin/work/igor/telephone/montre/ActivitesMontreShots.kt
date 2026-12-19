package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.ApercuSante
import work.igor.commun.montre.DetectionSite
import work.igor.commun.montre.Detections
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.SeanceResume

/**
 * Les types d'activité de la montre (squash, tactique, jeux, natation en piscine…) avec leurs pictogrammes, et les
 * activités détectées par la montre, à part et discrètes. Données inventées.
 */
class ActivitesMontreShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 3600)))
    private val m = MaquetteMontre
    private val MIN = 60_000L
    private val JOUR = 24 * 60 * MIN

    private val liste = ListeSeances(listOf(
        SeanceResume("s-a1", "autre", m.h - 3 * 60 * MIN, 2_400, poulsMoy = 146, gps = false, activite = "squash", nomProfil = "Squash match - Player 1"),
        SeanceResume("s-a2", "autre", m.h - JOUR, 900, 1_100.0, poulsMoy = 98, activite = "tactique", nomProfil = "Tactique", gps = false),
        SeanceResume("s-a3", "autre", m.h - JOUR - 4 * 60 * MIN, 2_700, poulsMoy = 74, gps = false, activite = "jeux"),
        SeanceResume("s-a4", "natation", m.h - 2 * JOUR, 1_500, 1_200.0, poulsMoy = 121, gps = false, activite = "piscine"),
        SeanceResume("s-a5", "autre", m.h - 2 * JOUR - 60 * MIN, 120, poulsMoy = 64, gps = false, activite = "apercu_sante"),
        SeanceResume("s-a6", "autre", m.h - 3 * JOUR, 300, gps = false, activite = "calcul_zone"),
        SeanceResume("s-a7", "autre", m.h - 4 * JOUR, 3_600, gps = false, activite = "inconnue_demain"),
        m.liste.seances[0], m.liste.seances[3],
    ), m.liste.records)

    private val detections = Detections(
        listOf(
            DetectionSite(m.h - 4 * 60 * MIN, 1_500, "marche"),
            DetectionSite(m.h - JOUR - 7 * 60 * MIN, 1_260, "course"),
            DetectionSite(m.h - 2 * JOUR - 5 * 60 * MIN, 2_100, "marche"),
        ),
        listOf(ApercuSante("s-a8", m.h - 5 * 60 * MIN, 120, 63)),
    )

    @Test fun sportTypesEtDetections() = paparazzi.snapshot { Cadre { SportVue(DonneesSport(m.appairee, liste, detections = detections), m.h, m.zone, onPlus = {}) {} } }
    @Test fun santeAvecDetections() = paparazzi.snapshot {
        Cadre { SanteVue(DonneesSante(m.appairee, m.resume, zonesMax = 188, detections = detections), OngletSante.Aujourdhui, {}, {}, m.h, m.zone) }
    }
}

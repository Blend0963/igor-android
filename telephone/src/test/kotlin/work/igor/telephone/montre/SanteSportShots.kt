package work.igor.telephone.montre

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Rule
import org.junit.Test
import work.igor.commun.montre.BilanMontre
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.DefiBilan
import work.igor.commun.montre.FormeJour
import work.igor.commun.montre.LigneBilan
import work.igor.commun.montre.ModeCouleur
import work.igor.commun.montre.MotIgor

/** Croquis 145 B et C : le mot d'Igor du matin, la forme selon la montre, le Training Effect de la séance, le bilan de l'année. */
class SanteSportShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5))
    private val m = MaquetteMontre
    private val mot = MotIgor("Nuit courte et pouls au repos un peu haut : gardez la sortie de ce soir facile.", listOf("montre"), "2026-12-20")
    private val forme = FormeJour(vo2max = 52.0, ageForme = 31, chargeAigue = 420, chargeChronique = 380, recuperationH = 18)
    private val sante = DonneesSante(m.appairee, m.resume.copy(jours = m.resume.jours.mapIndexed { i, j -> if (i == m.resume.jours.lastIndex) j.copy(forme = forme) else j }),
        zonesMax = 188, motMatin = mot)
    private val bilan = BilanMontre(2026,
        listOf(LigneBilan(Categorie.Velo, 31, 1_204.6, 9_870, 190_000), LigneBilan(Categorie.Course, 48, 412.5, 6_100, 160_000),
            LigneBilan(Categorie.Randonnee, 12, 168.0, 8_420, 140_000)),
        LigneBilan(Categorie.Autre, 91, 1_785.1, 24_390, 490_000), 31.2, 1_820, emptyList(),
        listOf(DefiBilan("Tout", 2_000.0, 1_785.1), DefiBilan("Course", 400.0, 412.5)))

    @Test fun santeMotDuMatin() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Aujourdhui, {}, {}, m.h, m.zone) } }
    @Test fun santeForme() = paparazzi.snapshot { Cadre { SanteVue(sante, OngletSante.Semaine, {}, {}, m.h, m.zone) } }
    @Test fun bilanAnnee() = paparazzi.snapshot { Cadre { BilanVue(2026, bilan, null) {} } }
    @Test fun bilanVide() = paparazzi.snapshot { Cadre { BilanVue(2025, bilan.copy(annee = 2025, parSport = emptyList(), total = LigneBilan(Categorie.Autre, 0, 0.0, 0, 0)), null) {} } }
}

/** La séance en entier, avec ce que la montre a calculé (Training Effect, récupération, VO2max). */
class SanteSportLonguesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(DeviceConfig.PIXEL_5.copy(screenHeight = 5600)))
    private val m = MaquetteMontre

    @Test fun seanceTrainingEffect() = paparazzi.snapshot {
        val d = m.detail.copy(seance = m.detail.seance.copy(teAerobie = 3.4, teAnaerobie = 1.2, recuperationH = 18))
        Cadre { SeanceVue(d, ModeCouleur.Effort, {}, 188, m.h, m.zone, {}, {}, onRenommer = {}, onCarte = {}) }
    }
}

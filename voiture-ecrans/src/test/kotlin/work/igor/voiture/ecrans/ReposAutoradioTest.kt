package work.igor.voiture.ecrans

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Aucun redessin au repos : une fois les fondus finis, l'écran entier n'attend plus aucune image, page par page. */
abstract class ReposAutoradio(config: DeviceConfig) {
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, snapshotHandler = garde)

    private fun repos(nom: String, portes: FaussesPortes, etat: EtatEcrans) {
        garde.vide()
        paparazzi.joue(garde, 4000, fps = 20) { HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE) }
        val fin = 20
        assertTrue("$nom : le banc n'a rien joué", garde.demandes.last() > 5)
        assertEquals("$nom : images demandées au repos", garde.demandes[garde.demandes.size - fin], garde.demandes.last())
        assertTrue("$nom : l'image change au repos", garde.empreintes.takeLast(fin).toSet().size == 1)
    }

    /** La voiture arrêtée : en roulant, la distance avance encore trois secondes (vraies) sans nouvelle position, ce n'est pas un repos. */
    private val arretee = Jeu.LECTURE.copy(mesures = Jeu.LECTURE.mesures.let { it + (Pids.VITESSE to it.getValue(Pids.VITESSE).copy(valeur = 0.0)) })

    private fun tel(r: RouteVue) = FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = r)

    @Test fun sansTrajet() = repos("sans trajet", tel(JeuRoute.route(voiture = arretee)), EtatEcrans())
    @Test fun guidage() = repos("guidage", tel(JeuRoute.route(JeuRoute.LOIN, voiture = arretee)), EtatEcrans())
    @Test fun virage() = repos("virage", tel(JeuRoute.route(JeuRoute.JONCTION, voiture = arretee)), EtatEcrans())
    @Test fun telemetrie() = repos("télémétrie", FaussesPortes(Jeu.LECTURE), EtatEcrans(Onglet.Telemetrie))
    @Test fun diagnostic() = repos("diagnostic", FaussesPortes(Jeu.DEFAUTS), EtatEcrans(Onglet.Diagnostic))
    @Test fun carnet() = repos("carnet", FaussesPortes(Jeu.CONTACT), EtatEcrans(Onglet.Carnet))
    @Test fun reglages() = repos("réglages", FaussesPortes(Jeu.CONTACT), EtatEcrans(Onglet.Reglages))
}
class ReposAutoradio1024 : ReposAutoradio(ECRAN_1024)
class ReposAutoradio1280 : ReposAutoradio(ECRAN_1280)

/** La lueur du haut est une seule nappe derrière tout l'écran : aucune bande coupée net sous les onglets ni au-dessus de la barre. */
abstract class LueurContinue(config: DeviceConfig, private val hauteur: Float) {
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, snapshotHandler = garde)

    @Test fun aucuneBande() {
        val pages = listOf(
            FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = JeuRoute.route()) to EtatEcrans(),
            FaussesPortes(Jeu.LECTURE, telephone = Jeu.TELEPHONE, route = JeuRoute.route(JeuRoute.JONCTION)) to EtatEcrans(),
            FaussesPortes(Jeu.LECTURE) to EtatEcrans(Onglet.Telemetrie), FaussesPortes(Jeu.DEFAUTS) to EtatEcrans(Onglet.Diagnostic),
            FaussesPortes(Jeu.CONTACT) to EtatEcrans(Onglet.Carnet), FaussesPortes(Jeu.CONTACT) to EtatEcrans(Onglet.Reglages),
        )
        for ((portes, etat) in pages) {
            garde.vide()
            paparazzi.snapshot {
                androidx.compose.runtime.CompositionLocalProvider(work.igor.theme.LocalLueursFigees provides true) { HoteAutoradio(portes, etat, horloge = { Jeu.MAINTENANT }, zone = Jeu.ZONE) }
            }
            val i = garde.images.last(); val u = i.height / hauteur
            // Les bords de l'écran et, sur la page Route, les deux gouttières : rien n'y est posé, on n'y voit que la lueur et les ombres.
            val xs = listOf(5f, i.width / u - 5f) + if (etat.onglet == Onglet.Route) listOf(319f, i.width / u - 319f) else emptyList()
            val bas = ((i.height / u - 112) * u).toInt()
            for (x in xs) {
                val c = (0 until bas).map { y -> i.clarte((x * u).toInt(), y) }
                // Sous la tête (62) : d'une ligne à la suivante, jamais une marche.
                for (y in (60 * u).toInt() until bas - 1) assertTrue("${etat.onglet} x=$x y=${y / u} : ${c[y]} puis ${c[y + 1]}", kotlin.math.abs(c[y] - c[y + 1]) <= 3)
            }
        }
    }
}
class LueurContinue1024 : LueurContinue(ECRAN_1024, 698f)
class LueurContinue1280 : LueurContinue(ECRAN_1280, 720f)

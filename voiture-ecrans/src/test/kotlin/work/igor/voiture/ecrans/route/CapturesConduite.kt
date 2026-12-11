package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.MeteoArriveeTrame
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Engage
import work.igor.voiture.conduite.Sens
import work.igor.voiture.conduite.UniteConso
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Jeu
import work.igor.voiture.ecrans.Oeil
import work.igor.voiture.ecrans.Pids
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Titre
import work.igor.voiture.ecrans.Tuile
import work.igor.voiture.guidage.BarreMoteur
import work.igor.voiture.guidage.ChronoMoteur
import work.igor.commun.guidage.frise.Frise
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.NiveauRadar
import work.igor.voiture.guidage.PanneauRadar
import work.igor.voiture.guidage.VueDuMilieu
import work.igor.commun.guidage.frise.VueFrise
import work.igor.voiture.guidage.VueMoteur
import work.igor.voiture.guidage.VueRadar
import work.igor.voiture.guidage.ZoneRegime
import java.time.ZoneOffset
import kotlin.math.sin

/**
 * Les écrans de la conduite (croquis 68) : la carte de vitesse, la frise élargie, les trois vues du milieu. Chacun est
 * posé dans un montage qui suit la maquette (colonne de gauche, milieu, colonne de droite, frise sous le milieu et la
 * droite, lanceurs) ; les parties des autres lots y sont des cartes grises nommées. Données inventées.
 */
abstract class CapturesConduite(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private val t0 = Jeu.MAINTENANT

    private fun m(pid: Int, v: Double) = pid to Mesure(pid, v, t0 - 500)
    private val enRoute = Jeu.LECTURE.copy(mesures = Jeu.MESURES + mapOf(m(Pids.VITESSE, 92.0), m(Pids.REGIME, 2150.0)))

    private val vitesseGuidee = CarteVitesseRegles.vue(
        enRoute, 90, Engage.Rapport(4, 32.0), Conseil(Sens.Monter, 5), ConsoInstant(5.4, UniteConso.L100), 5.9,
    )

    /** Une trame guidée inventée : radar proche, deux stations, bouchon puis ralenti, péage, pluie, étape, arrivée. */
    private val trame = TrameGuidage(
        seq = 1, a = t0, guide = true, destination = DestinationTrame("Bureau", 48.9, 2.3),
        reste = ResteTrame(27_000, 33 * 60, t0 + 33 * 60_000L),
        meteoArrivee = MeteoArriveeTrame(9, "Averses", "rainy"),
        devant = listOf(
            PointDevant(SortePoint.Radar, 1_200, "Radar fixe"),
            PointDevant(SortePoint.Station, 4_500, "Station du Marché", prix = 1.689),
            PointDevant(SortePoint.Bouchon, 6_800, "Bouchon", long = 2_300, niveau = 2),
            PointDevant(SortePoint.Bouchon, 9_200, "Ralenti", long = 700, niveau = 1),
            PointDevant(SortePoint.Radar, 10_600, "Radar de feu"),
            PointDevant(SortePoint.Peage, 11_900, "Péage"),
            PointDevant(SortePoint.Station, 14_000, "Station de la Gare", prix = 1.712),
            PointDevant(SortePoint.Meteo, 15_700, "Forte pluie", long = 12_000, sorte = "rain"),
            PointDevant(SortePoint.Etape, 19_000, "Boulangerie"),
        ),
    )
    private val frise: VueFrise = Frise.vue(trame, t0, t0, 92.0, ZoneOffset.UTC)!!

    private val moteur = VueMoteur(
        "accélération · sortie de péage", 6, 3850, ZoneRegime.Ambre, 0.77, 0.82, 0.7, 0.86,
        listOf(BarreMoteur("turbo", "1,4 bar", 0.7, 0.75), BarreMoteur("charge", "92 %", 0.92, 0.95), BarreMoteur("accélération", "0,38 g", 0.63, 0.7)),
        "", ChronoMoteur("0 → 100", "7,2 s", true), "88 °C", "31 °C",
    )
    private val croisiere = CroisiereVue(
        "trajet en cours · conduite souple", "parti à 16:42 · 18 min", 21.4, 2.37, 84, "consommation · 15 dernières minutes",
        (0 until 90).map { i -> 5.6 + 1.2 * sin(i / 3.0) + (if (i in 62..66) 14.0 - 3 * kotlin.math.abs(i - 64) else 0.0) },
        ConsoInstant(5.4, UniteConso.L100), 5.9, 1.3, 1,
    )
    private val radarRouge = VueRadar(PanneauRadar.Limite, 90, "Radar fixe", "420 m", 0.58, "96 km/h · ralentissez de 6 km/h", NiveauRadar.Rouge, null)
    private val feu = VueRadar(PanneauRadar.Feu, null, "Radar de feu · environ", "≈ 250 m", 0.5, "arrêtez-vous au rouge", NiveauRadar.Ambre, "sans téléphone : position de l'autoradio, moins précise")

    private fun milieu(m: Milieu) = VueDuMilieu(m, false, false, 200)

    // ── Le montage (pour voir les pièces à leur place ; le vrai est EcranRoute, lot A) ──

    @Composable
    private fun Montage(vitesse: VitesseVue, voiture: EtatVoiture, centre: @Composable (Modifier) -> Unit, friseVue: VueFrise?) {
        Planche {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Oeil(26.dp)
                    Texte("Igor", 20, poids = FontWeight.Medium, modifier = Modifier.padding(start = 9.dp), lignes = 1)
                    // Le bandeau reçoit l'eau et la tension (CarteVitesseRegles.motBandeau).
                    Texte(listOf("Voiture", CarteVitesseRegles.motBandeau(voiture)).filter { it.isNotEmpty() }.joinToString(" · "), 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 9.dp).weight(1f))
                    Texte("17:00", 28, poids = FontWeight.Light, lignes = 1)
                }
                Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 14.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.width(250.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CarteVitesse(vitesse, Modifier.fillMaxWidth())
                            Autre("colonne de guidage (lot E1)", Modifier.fillMaxWidth().weight(1f))
                        }
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                centre(Modifier.weight(1f).fillMaxHeight())
                                Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Autre("téléphone", Modifier.fillMaxWidth().weight(0.6f))
                                    Autre("messages et musique", Modifier.fillMaxWidth().weight(1f))
                                }
                            }
                            if (friseVue != null) FriseRoute(friseVue, Modifier.fillMaxWidth().height(HAUTEUR_FRISE), choisi = friseVue.points.firstOrNull { it.sorte == work.igor.commun.guidage.frise.SorteFrise.Meteo }?.id)
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(80.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tuile("Parler à Igor", Modifier.weight(1f).fillMaxHeight(), oeil = true, centre = true) {}
                        repeat(6) { Tuile("lanceur", Modifier.weight(1f).fillMaxHeight(), centre = true, actif = false) {} }
                        Tuile("Plus", Modifier.weight(1f).fillMaxHeight(), centre = true) {}
                    }
                }
            }
        }
    }

    @Composable
    private fun Autre(nom: String, modifier: Modifier) = Carte(modifier) { Titre(nom) }

    private fun capture(contenu: @Composable () -> Unit) {
        var petites = listOf<String>()
        var cibles = 0
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned {
                val densite = racine.resources.displayMetrics.density
                val min = 48 * densite - 0.5f
                val noeuds = (racine as RootForTest).semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
                cibles = noeuds.size
                petites = noeuds.filter { it.size.width < min || it.size.height < min }.map { n ->
                    (n.config.getOrNull(SemanticsActions.OnClick)?.label ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }) + " (${n.size})"
                }
            }) { contenu() }
        }
        assertTrue("aucune cible relevée", cibles > 0)
        assertTrue("cibles de moins de 48 dp : $petites", petites.isEmpty())
    }

    // ── Écran 2 : route guidée, conseil « passez la 5e », frise élargie, la consommation au milieu ──
    @Test fun routeGuidee() = capture {
        Montage(vitesseGuidee, enRoute, { VueMilieuRoute(milieu(Milieu.TrajetEnCours), croisiere, it) }, frise)
    }

    // ── Écran 3 : les trois vues automatiques ──
    @Test fun milieuMoteur() = capture {
        Montage(vitesseGuidee.copy(conseil = null, regime = 3850.0, rapport = Engage.Rapport(3, 23.0)), enRoute, {
            VueMilieuRoute(milieu(Milieu.Moteur(moteur)), croisiere, it, MoteurEnPlus(Conseil(Sens.Monter, 4), 148.0, 312.0))
        }, null)
    }
    @Test fun milieuRadar() = capture {
        Montage(vitesseGuidee.copy(vitesseKmh = 96.0, conseil = null), enRoute, { VueMilieuRoute(milieu(Milieu.Radar(radarRouge)), croisiere, it) }, frise)
    }
    @Test fun milieuFeuSansTelephone() = capture {
        Montage(vitesseGuidee.copy(limite = null, vitesseKmh = 42.0, conseil = null), enRoute, { VueMilieuRoute(milieu(Milieu.Radar(feu)), croisiere, it) }, null)
    }

    // ── La carte de vitesse dans ses autres états ──
    /** Écran 4b : « rétrogradez en 2e », la case liserée de rouge. */
    @Test fun vitesseRetrograder() = capture {
        val v = vitesseGuidee.copy(limite = 50, vitesseKmh = 31.0, regime = 1050.0, rapport = Engage.Rapport(3, 23.0), conseil = Conseil(Sens.Descendre, 2), conso = ConsoInstant(4.9, UniteConso.L100))
        Montage(v, enRoute, { VueMilieuRoute(milieu(Milieu.TrajetEnCours), croisiere, it) }, null)
    }
    /** Retour de route : 130 km/h sous un panneau 130, la case du rapport ne cache plus « km/h ». */
    @Test fun vitesseAutoroute() = capture {
        val v = vitesseGuidee.copy(limite = 130, vitesseKmh = 132.0, regime = 2600.0, rapport = Engage.Rapport(6, 50.0), conseil = null, conso = ConsoInstant(6.1, UniteConso.L100))
        Montage(v, enRoute, { VueMilieuRoute(milieu(Milieu.TrajetEnCours), croisiere, it) }, null)
    }
    /** Écran 5 : à l'arrêt, « N » et des L/h. */
    @Test fun vitessePointMort() = capture {
        val v = vitesseGuidee.copy(limite = 50, vitesseKmh = 0.0, regime = 800.0, rapport = Engage.PointMort, conseil = null, conso = ConsoInstant(0.7, UniteConso.Lh))
        Montage(v, enRoute, { VueMilieuRoute(milieu(Milieu.TrajetEnCours), croisiere, it) }, null)
    }
    /** Liaison arrêtée : « Démarrer la lecture », rien d'autre à lire. */
    @Test fun vitesseArret() = capture {
        val v = CarteVitesseRegles.vue(EtatVoiture.ARRET, null, Engage.Rapport(4, 32.0), Conseil(Sens.Monter, 5), ConsoInstant(5.4, UniteConso.L100), null)
        assertEquals(Engage.Inconnu, v.rapport)
        Montage(v, EtatVoiture.ARRET, { VueMilieuRoute(milieu(Milieu.DernierTrajet), null, it, dernierTrajet = { m -> Autre("dernier trajet (EcranRoute)", m) }) }, null)
    }
    /** Liaison coupée : le message de l'adaptateur. */
    @Test fun vitesseCoupee() = capture {
        val e = Jeu.COUPEE
        Montage(CarteVitesseRegles.vue(e, 90, Engage.Inconnu, null, null, 6.1), e, { VueMilieuRoute(milieu(Milieu.TrajetEnCours), croisiere, it) }, null)
    }

    @Test fun bandeauDitEauEtTension() {
        assertEquals("eau 88 °C · 14,1 V", CarteVitesseRegles.motBandeau(Jeu.LECTURE))
        assertEquals("", CarteVitesseRegles.motBandeau(EtatVoiture.ARRET))
        assertEquals(EtatLiaison.Lecture, Jeu.LECTURE.liaison)
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Conduite1024Shots : CapturesConduite(gabarit(1024, 600, 160, Density.MEDIUM))
class Conduite1280Shots : CapturesConduite(gabarit(1280, 720, 240, Density.HIGH))

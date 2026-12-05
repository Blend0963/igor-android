package work.igor.voiture.ecrans.igor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.voiture.Trajet
import work.igor.voiture.ecrans.CIBLE
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Grand
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Titre
import work.igor.voiture.ecrans.Tuile
import work.igor.voiture.igor.Declencheurs
import work.igor.voiture.igor.EcheanceIgor
import work.igor.voiture.igor.EntreeIgor
import work.igor.voiture.igor.IgorRoute
import work.igor.voiture.igor.MemoireIgor
import work.igor.voiture.igor.MessageIgor
import work.igor.voiture.igor.MessagesSite
import work.igor.voiture.igor.PluieRoute
import work.igor.voiture.igor.ReglagesIgor
import work.igor.voiture.igor.Rendu
import work.igor.voiture.igor.SorteIgor
import work.igor.voiture.igor.SortieIgor
import work.igor.voiture.igor.StationRoute

/**
 * Les trois formes d'Igor sur la route et son écran de réglages, aux deux gabarits. Le bandeau et les colonnes autour
 * sont de simples gabarits de place (l'écran Route est monté par l'assembleur) ; les messages viennent des vraies
 * règles ([Declencheurs], [IgorRoute]). Chiffres inventés.
 */
abstract class CapturesIgor(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private val t0 = 1_765_472_400_000L
    private val min = 60_000L
    private fun e(a: Long, v: Double = 84.0, eau: Double = 90.0, autonomie: Double? = null, stations: List<StationRoute>? = null, trajet: Trajet? = null,
                  pluie: PluieRoute? = null, echeances: List<EcheanceIgor> = emptyList(), moteur: Boolean = true) =
        EntreeIgor(a, 17 * 60, 20_000, moteur, v, eau, 14.1, emptyList(), trajet, autonomie, stations, pluie, echeances)

    private fun trajet(id: Long, actif: Boolean = true, creux: Double? = 10.2, pause: Boolean = false, z: Double? = 9.8) = Trajet(
        id = id, active = actif, startMs = id, endMs = id + 34 * min, distanceKm = 27.4, drivingSeconds = 1800.0, idleSeconds = 240.0, maxSpeedKmh = 110.0,
        maxRpm = 3200.0, maxCoolantC = 92.0, fuelLitres = 1.56, harshAccelerations = 0, harshBrakings = 1, overRevs = 0, coldOverRevs = 0,
        crankVoltage = creux, zeroTo100Seconds = z, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null, paused = pause, best0to100Seconds = 9.6,
    )

    private val stations = listOf(StationRoute("Aire de la Vallée", 1.689, 5.0, 0.0, 48.84, 2.34))

    // ── Les écrans ──

    @Composable
    private fun Ecran(s: SortieIgor, milieu: (@Composable (Modifier) -> Unit)? = null) {
        Planche {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().height(CIBLE).fondBandeauIgor(s.bandeauRougi).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    OeilIgor(s) {}
                    Texte("Igor", 20, poids = FontWeight.Medium, modifier = Modifier.padding(start = 9.dp), lignes = 1)
                    Texte("prête", 15, Couleurs.pale, lignes = 1, modifier = Modifier.padding(start = 9.dp))
                    if (s.occupeBandeau()) Box(Modifier.weight(1f)) { BandeauIgor(s) {} }
                    else Row(Modifier.padding(start = 14.dp).weight(1f)) {
                        for ((i, o) in listOf("Route", "Télémétrie", "Diagnostic", "Carnet", "Réglages").withIndex()) {
                            Texte(o, 16, if (i == 0) Couleurs.texte else Couleurs.sourd, lignes = 1, modifier = Modifier.padding(horizontal = 11.dp))
                        }
                    }
                    Texte("17:54", 28, poids = FontWeight.Light, lignes = 1, modifier = Modifier.padding(start = 16.dp))
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
                Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Carte(Modifier.width(250.dp).fillMaxHeight()) {
                            Titre("Vitesse")
                            Grand("84", "km/h", 52)
                        }
                        val m = Modifier.weight(1f).fillMaxHeight()
                        val enc = s.encart
                        when {
                            milieu != null -> milieu(m)
                            enc != null -> EncartIgor(enc, s.encartReste, m) {}
                            else -> Carte(m) { Titre("Trajet en cours", "conduite souple") }
                        }
                        Carte(Modifier.width(270.dp).fillMaxHeight()) { Titre("Téléphone") }
                    }
                    Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val m = Modifier.weight(1f).fillMaxHeight()
                        Tuile("Parler à Igor", m, oeil = true, centre = true) {}
                        Tuile("Téléphone", m, Icone.Telephone, centre = true) {}
                        Tuile("Radio", m, Icone.Radio, centre = true) {}
                        Tuile("Plus", m, Icone.Plus, centre = true) {}
                    }
                }
            }
        }
    }

    private fun capture(contenu: @Composable () -> Unit): List<String> {
        var cibles = emptyList<String>(); var petites = emptyList<String>()
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned {
                val r = racine as RootForTest
                val min = 48 * racine.resources.displayMetrics.density - 0.5f
                val c = ArrayList<String>(); val p = ArrayList<String>()
                for (n in r.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)) {
                    val clic = n.config.getOrNull(SemanticsActions.OnClick) ?: continue
                    val nom = clic.label ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
                    c += nom
                    if (n.size.width < min || n.size.height < min) p += "$nom (${n.size.width} × ${n.size.height} px)"
                }
                cibles = c; petites = p
            }) { contenu() }
        }
        assertTrue("cibles de moins de 48 dp : $petites", petites.isEmpty())
        return cibles
    }

    private fun sortie(r: IgorRoute, vararg l: EntreeIgor): SortieIgor = l.map { r.avance(it) }.last()

    // a · La bulle de l'œil, dans le bandeau.
    @Test fun bulle() {
        val r = IgorRoute()
        val s = sortie(r, e(t0, pluie = PluieRoute("averse", "18:05", 16.0)))
        val c = capture { Ecran(s) }
        assertTrue(c.contains("Ouvrir le message d'Igor"))
    }

    /** La bulle d'un message de la maison (un colis : une information, en bleu). */
    @Test fun bulleMaison() {
        val r = IgorRoute()
        r.recoit(MessagesSite.lit("""{"id":"c1","a":$t0,"sorte":"colis","titre":"Colis livré à la maison","texte":"","urgence":"info","expire":${t0 + 600_000}}""")!!, t0)
        capture { Ecran(sortie(r, e(t0))) }
    }

    // b · L'encart du carburant, dans la vue du milieu.
    @Test fun encartCarburant() {
        val r = IgorRoute()
        val s = sortie(r, e(t0, autonomie = 95.0, stations = stations), e(t0 + 9_000, autonomie = 95.0, stations = stations))
        assertTrue(s.encart!!.titre.startsWith("Gazole bas"))
        val c = capture { Ecran(s) }
        assertTrue(c.contains("Me guider vers la station"))
        assertTrue(c.contains("Plus tard"))
    }

    /** La pause et le plein réunis (sur autoroute). */
    @Test fun encartPauseEtPlein() {
        val r = IgorRoute()
        r.avance(e(t0))
        val s = sortie(r, e(t0 + 124 * min, v = 127.0, autonomie = 95.0, stations = stations))
        assertTrue(s.encart!!.titre.contains("pause et plein"))
        capture { Ecran(s) }
    }

    // c · L'alerte : la voix, l'œil qui parle, le bandeau rougi, sous-titres réglés.
    @Test fun alerteVoix() {
        val r = IgorRoute(ReglagesIgor(sousTitres = true))
        val s = sortie(r, e(t0, eau = 104.0), e(t0 + min, eau = 112.0))
        assertTrue(s.bandeauRougi)
        assertTrue(s.aDire != null)
        capture { Ecran(s) }
    }

    /** L'alerte après la voix : l'encart rouge reste. */
    @Test fun alerteReste() {
        val r = IgorRoute()
        r.avance(e(t0, eau = 104.0)); r.avance(e(t0 + min, eau = 112.0))
        r.voixFinie(t0 + min + 5_000)
        val s = r.avance(e(t0 + 2 * min, eau = 113.0))
        val c = capture { Ecran(s) }
        assertTrue(c.contains("J'ai compris"))
    }

    /** Le bilan du matin, à l'arrêt : batterie faible comparée aux démarrages gardés, vidange, pluie. */
    @Test fun bilanMatin() {
        val r = IgorRoute(memoire = MemoireIgor(creux = listOf(10.2, 10.3, 10.1, 10.2)))
        val t = trajet(t0, creux = 9.1, z = null)
        val ech = listOf(EcheanceIgor("Vidange", 900.0, null))
        val s = sortie(r, e(t0 + 20_000, v = 0.0, trajet = t, echeances = ech, pluie = PluieRoute("matin", "8:00", null)), e(t0 + 26_000, v = 0.0, trajet = t))
        assertTrue(s.encart!!.cle.startsWith("matin"))
        capture { Ecran(s) }
    }

    /** Le bilan d'arrivée (écrit par défaut). */
    @Test fun bilanArrivee() {
        val r = IgorRoute()
        r.avance(e(t0, trajet = trajet(t0)))
        val s = r.avance(e(t0 + 34 * min, v = 0.0, moteur = false, trajet = trajet(t0, pause = true)))
        assertTrue(s.encart!!.arrivee)
        assertTrue("écrit par défaut", s.aDire == null)
        val c = capture { Ecran(s) }
        assertTrue(c.contains("Voir dans le carnet"))
    }

    /** L'œil garde le point de couleur d'un message non lu. */
    @Test fun pointNonLu() {
        val r = IgorRoute()
        r.ajoute(MessageIgor("x", work.igor.voiture.igor.Urgence.Conseil, SorteIgor.Conseil, work.igor.voiture.igor.Forme.Bulle, "Consommation plus haute que d'habitude", cree = t0, expire = t0 + 30 * min, pied = "+24 %"))
        r.avance(e(t0))
        val s = r.avance(e(t0 + 9_000))
        assertTrue(s.pointNonLu != null && s.bulle == null)
        val c = capture { Ecran(s) }
        assertTrue(c.contains("Message d'Igor non lu"))
    }

    // Réglages → Igor sur la route.
    @Test fun reglages() {
        val reglages = ReglagesIgor(nuit = true).avec(SorteIgor.Maison, Rendu.Voix).avecDetour(5)
        val c = capture {
            Planche {
                Row(Modifier.fillMaxSize().padding(top = 61.dp)) {
                    Column(Modifier.width(218.dp).fillMaxHeight().padding(horizontal = 8.dp, vertical = 10.dp)) {
                        for ((i, n) in listOf("Retour", "Voiture · OBD", "GPS", "Igor", "Igor sur la route", "À propos").withIndex()) {
                            val on = i == 4
                            Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Couleurs.carte2 else Couleurs.fond).padding(horizontal = 11.dp), contentAlignment = Alignment.CenterStart) {
                                Texte(n, 15, lignes = 1)
                            }
                        }
                    }
                    Box(Modifier.fillMaxHeight().width(1.dp).background(Couleurs.trait))
                    Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp)) {
                        PageIgorRoute(reglages) {}
                    }
                }
            }
        }
        for (n in listOf("Discret", "Normal", "Bavard", "Voix haute", "Écrit seulement", "Sur la route", "10 min", "Silence de nuit", "Sous-titres de la voix")) assertTrue(n, c.contains(n))
        assertFalse(c.isEmpty())
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Igor1024Shots : CapturesIgor(gabarit(1024, 600, 160, Density.MEDIUM))
class Igor1280Shots : CapturesIgor(gabarit(1280, 720, 240, Density.HIGH))

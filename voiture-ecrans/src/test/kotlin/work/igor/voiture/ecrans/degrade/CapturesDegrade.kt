package work.igor.voiture.ecrans.degrade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.RadarTrame
import work.igor.commun.guidage.TrameGuidage
import work.igor.voiture.ecrans.tropPetite
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Grand
import work.igor.voiture.ecrans.Icone
import work.igor.voiture.ecrans.Niveau
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Titre
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.VueArrivee
import work.igor.voiture.guidage.VueDegrade
import work.igor.voiture.guidage.VueGuidage
import work.igor.voiture.guidage.VueInterrompu
import work.igor.voiture.guidage.VueVirage
import work.igor.voiture.trajet.QuestionReprise

/**
 * Les écrans du lot D, posés dans un écran Route schématique (la vitesse en haut à gauche, le milieu, la colonne de
 * droite) pour juger leur taille ; le vrai montage est celui d'EcranRoute. Données inventées, aucun lieu réel.
 */
abstract class CapturesDegrade(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    private val interrompu = VueInterrompu("Vers Bureau", "La carte du téléphone ne répond plus (appli fermée, écran éteint, batterie…).", "⇣ reliez le téléphone en Bluetooth : le guidage reprend")
    private val calcule = VueInterrompu("Vers Bureau", "L'autoradio calcule l'itinéraire pour reprendre le guidage…", "⇣ reliez le téléphone en Bluetooth : le guidage reprend")
    private val degrade = VueGuidage(
        EtatColonne.Degrade, "guidage",
        virage = VueVirage("arrow-right-top", "800 m", true, "Tournez à droite", "Avenue des Tilleuls", "", "", emptyList(), "", emptyList(), null, false, false),
        arrivee = VueArrivee("18:27", "27 km", 33, 0, "fluide", true, "Bureau"),
        degrade = VueDegrade("mode dégradé", "GPS de l'autoradio", "annonces un peu plus tôt, distances arrondies"),
        frise = true, waze = true,
        trame = TrameGuidage(seq = 1, a = 0, guide = true, radar = RadarTrame(400, "Radar fixe")),
    )
    private val vehicule = listOf(
        LigneVehicule(Icone.Jauge, "eau", "88 °C", Niveau.Ok), LigneVehicule(Icone.Demarrage, "batterie", "14,1 V", Niveau.Ok),
        LigneVehicule(Icone.Plein, "réservoir", "≈ 38 L"), LigneVehicule(Icone.Moteur, "voyant moteur", "éteint", Niveau.Ok),
        LigneVehicule(Icone.Huile, "vidange", "dans 8 800 km"),
    )

    private fun capture(gauche: @Composable (Modifier) -> Unit, droite: @Composable ColumnScope.(Modifier) -> Unit): List<String> {
        var cibles = emptyList<String>()
        var petites = emptyList<String>()
        paparazzi.snapshot {
            val racine = LocalView.current
            Box(Modifier.fillMaxSize().onGloballyPositioned {
                val r = racine as RootForTest
                val min = 48 * racine.resources.displayMetrics.density - 0.5f
                val n = r.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
                fun nom(x: androidx.compose.ui.semantics.SemanticsNode) = x.config.getOrNull(SemanticsActions.OnClick)?.label
                    ?: x.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
                cibles = n.map(::nom)
                petites = n.filter { it.tropPetite(min) }.map(::nom)
            }) {
                Planche {
                    Column(Modifier.fillMaxSize().padding(top = 54.dp, start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.width(240.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Carte(Modifier.fillMaxWidth().height(118.dp)) { Titre("Vitesse"); Grand("74", "km/h", 46) }
                                gauche(Modifier.fillMaxWidth().weight(1f))
                            }
                            Carte(Modifier.weight(1f).fillMaxHeight()) { Titre("vue du milieu"); Texte("(montée par l'assembleur)", 14, Couleurs.sourd) }
                            Column(Modifier.width(270.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) { droite(Modifier.fillMaxWidth()) }
                        }
                        Carte(Modifier.fillMaxWidth().height(80.dp)) { Texte("lanceurs", 14, Couleurs.sourd) }
                    }
                }
            }
        }
        assertTrue("cibles de moins de 48 dp : $petites", petites.isEmpty())
        return cibles
    }

    @Composable private fun Vide(m: Modifier) = Carte(m.height(140.dp)) { Titre("Téléphone") }

    @Test fun interrompuAvecWaze() {
        val c = capture({ ColonneInterrompue(interrompu, wazeInstalle = true, {}, {}, it) }, { Vide(it) })
        assertEquals(listOf("Continuer avec Waze", "Arrêter"), c)
    }

    @Test fun interrompuSansWaze() {
        val c = capture({ ColonneInterrompue(calcule, wazeInstalle = false, {}, {}, it) }, { Vide(it) })
        assertEquals(listOf("Arrêter"), c)
    }

    @Test fun degrade() {
        val c = capture({ m -> assertTrue(ColonneSansTelephone(degrade, wazeInstalle = true, {}, {}, m)) }, { Vide(it) })
        assertEquals(listOf("Continuer avec Waze"), c)
    }

    /** Croquis 144 : « Rouvrir la carte » et Waze ensemble, chacun à sa taille (aucun écrasé). */
    @Test fun degradeAvecRouvrir() {
        val c = capture({ m -> assertTrue(ColonneSansTelephone(degrade.copy(rouvrir = true), wazeInstalle = true, {}, {}, m, onRouvrir = {})) }, { Vide(it) })
        assertEquals(listOf(TextesDegrade.ROUVRIR, "Continuer avec Waze"), c)
    }

    @Test fun interrompuAvecRouvrir() {
        val c = capture({ ColonneInterrompue(interrompu, wazeInstalle = true, {}, {}, it, onRouvrir = {}) }, { Vide(it) })
        assertEquals(listOf(TextesDegrade.ROUVRIR, "Continuer avec Waze", "Arrêter"), c)
    }

    @Test fun degradeSansWaze() {
        val c = capture({ ColonneDegradee(degrade.copy(trame = degrade.trame!!.copy(radar = null)), wazeInstalle = false, {}, it) }, { Vide(it) })
        assertFalse(c.contains("Continuer avec Waze"))
    }

    @Test fun reprendre() {
        val c = capture({ m ->
            Carte(m) {
                Titre("Trajet en cours")
                PastillePauses("2 pauses · 25 min")
                Grand("72,4", "km", 40)
            }
        }, { m -> EncartRepriseTrajet(work.igor.voiture.trajet.Reprise.encart(work.igor.voiture.trajet.PasReprise(null, QuestionReprise(64, 40.2)))!!, {}, m); Vide(m) })
        assertEquals(listOf("Oui", "Nouveau trajet"), c)
    }

    @Test fun horsLigne() {
        capture({ CarteVehicule(vehicule, it) }, { m -> EncartHorsLigne(VueHorsLigne(true, 3 * 60_000L, 20_000), m.weight(1f)) }, )
    }

    @Test fun nonAppaire() {
        capture({ CarteVehicule(vehicule, it) }, { m -> EncartHorsLigne(VueHorsLigne(appaire = false), m.weight(1f)) })
    }
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Degrade1024Shots : CapturesDegrade(gabarit(1024, 600, 160, Density.MEDIUM))
class Degrade1280Shots : CapturesDegrade(gabarit(1280, 720, 240, Density.HIGH))

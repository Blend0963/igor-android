package work.igor.voiture.ecrans.route

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.DestinationTrame
import work.igor.commun.guidage.JonctionTrame
import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.ResteTrame
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.VirageTrame
import work.igor.fleches.Manoeuvre
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.guidage.Ambiance
import work.igor.voiture.guidage.EtatGuidage
import work.igor.voiture.guidage.JonctionModele
import java.time.ZoneOffset

/*
 * Les captures permanentes du croquis 78 (flèches de manœuvre et voies) : toute la famille aux tailles d'usage, les
 * voies de 1 à 12 dans la colonne réelle, la colonne en situation, chaque modèle de jonction, aux deux gabarits de
 * l'autoradio. Chaque barre de voies est mesurée : elle ne sort jamais de sa place (« rien hors du cadre »).
 */

private val CODES = listOf(
    "s*s", "s,r*r", "l*l,s,s", "l,s,s,sr*r", "ul*l,l*l,s,s,sr", "l,ls*s,s*s,s,s,r", "u,l,s,s,s,s*s,b*b", "l,l,s,s,s,s,s*s,r*r",
    "l,l,s,s,s,s,s*s,s*s,r", "l,l,s,s,s,s,s,s,s*s,r", "l,l,s,s,s,s,s,s,s,s*s,r", "l,s,s,s,s,s,s,s,s,s,s*s,sd*s",
)
private val MULTI = listOf("ls*l,s,sr", "l,ls*s,s,sr*s", "u,ul*l,s,s,sb,b*b", "a*a,s,s,sd", "s*s,a*a,l*l,c*c,u*u,b*b,r*r,d*d", "lsr*s,ls*l,sr*r,ul*u")

private val T0 = 1_796_480_000_000L

abstract class CapturesFleches(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config)

    /** Les barres mesurées : (nom, largeur en dp, place en dp). */
    private val mesures = mutableListOf<Triple<String, Float, Float>>()

    private fun verifie() {
        assertTrue("aucune barre mesurée", mesures.isNotEmpty())
        for ((nom, l, place) in mesures) assertTrue("$nom : $l dp dans $place dp", l <= place + 0.5f)
    }

    @Composable
    private fun Mesure(nom: String, place: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current.density
        // Le contenu se mesure librement (sans borne) : s'il voulait plus que sa place, on le verrait.
        Box(Modifier.width(place.dp)) {
            Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).onGloballyPositioned { mesures += Triple(nom, it.size.width / d, place) }) { contenu() }
        }
    }

    @Test fun manoeuvres() = paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (rang in Pictos.NOUVEAUX.chunked(12)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in rang) Tuile(p, null, null)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (k in 1..7) Tuile(Pictos.ROND_POINT, k, null)
                    Tuile(Pictos.ROND_POINT, 2, 25); Tuile(Pictos.ROND_POINT, 3, -120); Tuile(Pictos.ROND_POINT, 4, 180)
                    Tuile(Pictos.TOURNER_DROITE, null, null, Couleurs.ambre)
                }
            }
        }
    }

    @Composable
    private fun Tuile(p: String, rang: Int?, angle: Int?, k: androidx.compose.ui.graphics.Color = CouleursRoute.arrivee) {
        Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // Comme la colonne (croquis 116) : la case pleine de la couleur du trajet, le dessin dans le noir d'Igor.
            val fond = work.igor.fleches.couleurDe(p, k, CouleursRoute.etape, CouleursRoute.arrivee)
            Box(Modifier.size(56.dp).background(fond, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                Manoeuvre(p, Couleurs.fond, 44.dp, fond = fond, rang = rang, angle = angle, police = work.igor.voiture.ecrans.Barlow, plein = true)
            }
            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Manoeuvre(p, Couleurs.pale, 24.dp, rang = rang, angle = angle); Manoeuvre(p, Couleurs.pale, 20.dp, rang = rang, angle = angle)
            }
            Texte(p + (rang?.let { " $it" } ?: "") + (angle?.let { " ${it}°" } ?: ""), 9, Couleurs.pale, lignes = 2)
        }
    }

    @Test fun voiesColonne() {
        paparazzi.snapshot {
            Planche {
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for ((i, groupe) in listOf(CODES.take(6), CODES.drop(6), MULTI).withIndex()) Column(
                        Modifier.width(250.dp).clip(RoundedCornerShape(16.dp)).background(Couleurs.carte).padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (c in groupe) {
                            Texte(c, 10, Couleurs.pale, lignes = 1)
                            Mesure("colonne $i $c", 224f) { Voies(JonctionModele.voies(c)) }
                        }
                    }
                }
            }
        }
        verifie()
    }

    private fun trame(picto: String, texte: String, voies: String?, rang: Int? = null, angle: Int? = null, puis: String? = null, puisPicto: String? = null, m: Int = 300) =
        TrameGuidage(
            seq = 1, a = T0, guide = true, destination = DestinationTrame("Bureau", 48.85, 2.35),
            virage = VirageTrame(picto, m, texte, puis = puis, puisM = puis?.let { 150 }, voies = voies, voiesM = 250, rang = rang, angle = angle, puisPicto = puisPicto,
                direction = "Saint-Imaginaire", sortie = if (picto.startsWith("sortie")) "17" else null),
            reste = ResteTrame(27_000, 33 * 60, T0 + 33 * 60_000),
        )

    @Test fun colonnes() = colonnes(CAS.take(2))
    @Test fun colonnesSuite() = colonnes(CAS.drop(2))

    private val CAS get() = listOf(
            trame(Pictos.TOURNER_DROITE, "Tournez à droite", "l,s,s,sr*r", puis = "puis tournez à gauche", puisPicto = Pictos.TOURNER_GAUCHE),
            trame(Pictos.SORTIE_DROITE, "Prenez la sortie 17", "l,ls,s,s,sb*b,b*b", puis = "puis restez à gauche", puisPicto = Pictos.FOURCHE_GAUCHE, m = 1200),
            trame(Pictos.ROND_POINT, "Au rond-point, 4e sortie", "l,l,s,s,s,s,s*s,s*s,r", rang = 4, angle = -60, m = 40),
            trame(Pictos.SORTIE_GAUCHE, "Prenez la sortie 4", "l,s,s,s,s,s,s,s,s,s,s*s,sd*s", puis = "puis à gauche", puisPicto = Pictos.LEGER_GAUCHE),
        )

    private fun colonnes(cas: List<TrameGuidage>) {
        paparazzi.snapshot {
            Planche {
                Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (t in cas) {
                        val vue = EtatGuidage(ZoneOffset.UTC).apply { recoit(t, T0) }.vue(Ambiance(T0))
                        Mesure("colonne ${t.virage!!.voies}", 250f) { ColonneGuidage(vue, Modifier.width(250.dp).height(480.dp)) }
                    }
                }
            }
        }
        verifie()
    }

    @Composable
    private fun Cadre(j: JonctionTrame) {
        Box(Modifier.width(456.dp).height(360.dp).clip(RoundedCornerShape(16.dp))) {
            CadreJonction(JonctionModele.vue(j, j.m.toDouble(), null))
        }
    }

    private fun paire(a: JonctionTrame, b: JonctionTrame) = paparazzi.snapshot {
        Planche { Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Cadre(a); Cadre(b) } }
    }

    private fun sd(n: Int, code: String) = JonctionTrame("sortie_droite", 600, cote = "d", voies = n + 1, voiesSortie = 1, codeVoies = code, sortieNumero = "17", numeros = listOf("N 999"), vers = "Saint-Imaginaire", route = listOf("A 99"))
    @Test fun jonctionSortie12() = paire(sd(1, "s,r*r"), sd(2, "s,s,r*r"))
    @Test fun jonctionSortie34() = paire(sd(3, "s,s,s,r*r"), sd(4, "s,s,s,s,r*r"))
    @Test fun jonctionSortie56() = paire(sd(5, "s,s,s,s,s,r*r"), sd(6, "s,s,s,s,s,s,r*r"))
    @Test fun jonctionSortieGauche() = paire(
        JonctionTrame("sortie_gauche", 600, cote = "g", voies = 4, voiesSortie = 1, codeVoies = "l*l,s,s,s", sortieNumero = "4", vers = "Valombre"),
        JonctionTrame("echangeur", 400, cote = "d", voies = 4, voiesSortie = 2, codeVoies = "s,s,sr*r,r*r", sortieNumero = "8"),
    )
    @Test fun jonctionBifurcation() = paire(JonctionTrame("bifurcation", 500, cote = "g", voies = 4, codeVoies = "s*s,s*s,s,s"), JonctionTrame("bifurcation", 500, cote = "d", voies = 6, codeVoies = "s,s,s,s*s,s*s,s*s"))
    @Test fun jonctionPreselection34() = paire(JonctionTrame("preselection", 200, angle = -90, codeVoies = "l*l,s,r"), JonctionTrame("preselection", 200, angle = 90, codeVoies = "l,s,s,sr*r"))
    @Test fun jonctionPreselection56() = paire(JonctionTrame("preselection", 200, angle = 90, codeVoies = "u,l,s,s,r*r"), JonctionTrame("preselection", 200, angle = -90, codeVoies = "u,l*l,l*l,s,s,r"))
    @Test fun jonctionPreselection12() = paire(
        JonctionTrame("preselection", 200, angle = 90, codeVoies = "l,l,s,s,s,s,s,s,s,s,r*r,r*r"),
        JonctionTrame("preselection", 200, angle = 0, codeVoies = "l,l,s,s,s*s,s*s,s,s,r"),
    )
    @Test fun jonctionRondPoint() = paire(JonctionTrame("rond_point", 150, branches = 5, sortie = 3), JonctionTrame("rond_point", 150, branches = 7, sortie = 6))
    @Test fun jonctionInsertion() = paire(JonctionTrame("insertion", 300, voies = 3), JonctionTrame("fin_de_voie", 300, voies = 4))
}

private fun gabarit(largeur: Int, hauteur: Int, dpi: Int, densite: Density) = DeviceConfig.NEXUS_7.copy(
    screenWidth = largeur, screenHeight = hauteur, xdpi = dpi, ydpi = dpi, density = densite, orientation = ScreenOrientation.LANDSCAPE,
)

class Fleches1024Shots : CapturesFleches(gabarit(1024, 600, 160, Density.MEDIUM))
class Fleches1280Shots : CapturesFleches(gabarit(1280, 720, 240, Density.HIGH))

package work.igor.explorer.ecrans

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.Voie
import work.igor.commun.explorer.VoiesTroncon
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.Pictos
import work.igor.explorer.ecrans.ui.BandeauVirage
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.fleches.BarreDeVoies
import work.igor.fleches.Manoeuvre

/*
 * Croquis 78 sur le téléphone : la famille des manœuvres en cyan, le bandeau du virage avec 1 à 12 voies, et la
 * vérification « rien hors du cadre » (chaque barre, mesurée sans borne, tient dans la largeur du bandeau).
 */

/** n voies : tout droit, sauf la dernière qui tourne à droite ; on suit les deux dernières. */
private fun troncon(n: Int) = VoiesTroncon(0, 1, List(n) { i ->
    when {
        i == n - 1 && n > 1 -> Voie(listOf("STRAIGHT", "RIGHT"), "RIGHT")
        i == n - 2 -> Voie(listOf("STRAIGHT"), "STRAIGHT")
        n == 1 -> Voie(listOf("SLIGHT_RIGHT"), "SLIGHT_RIGHT")
        i == 0 -> Voie(listOf("LEFT_U_TURN", "LEFT"), "")
        else -> Voie(listOf("STRAIGHT"), "")
    }
})

private fun bandeau(n: Int) = Bandeau(
    "sortie-droite", "${n * 100} m", "Prenez la sortie $n · Cergy", "puis à gauche", "direction Pontoise", listOf("A 15"), troncon(n),
)

class FlechesTelephoneShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private val mesures = mutableListOf<Triple<String, Float, Float>>()

    @Composable
    private fun Mesure(nom: String, place: Float, contenu: @Composable () -> Unit) {
        val d = LocalDensity.current.density
        Box(Modifier.width(place.dp)) {
            Box(Modifier.wrapContentWidth(Alignment.Start, unbounded = true).onGloballyPositioned { mesures += Triple(nom, it.size.width / d, place) }) { contenu() }
        }
    }

    private fun verifie() {
        assertTrue("aucune barre mesurée", mesures.isNotEmpty())
        for ((nom, l, place) in mesures) assertTrue("$nom : $l dp dans $place dp", l <= place + 0.5f)
    }

    @Composable
    private fun Planche(contenu: @Composable () -> Unit) = Box(Modifier.fillMaxSize().background(Couleurs.fond)) { contenu() }

    @Test fun manoeuvres() = paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (rang in Pictos.NOUVEAUX.chunked(6)) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in rang) Manoeuvre(p, Couleurs.cyan, 56.dp, Modifier.background(Couleurs.carte), fond = Couleurs.carte, rang = 3, angle = 60)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in 1..6) Manoeuvre(Pictos.ROND_POINT, Couleurs.cyan, 56.dp, Modifier.background(Couleurs.carte), fond = Couleurs.carte, rang = r, angle = -90 + 50 * r)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (p in Pictos.NOUVEAUX.take(8)) Manoeuvre(p, Couleurs.cyan, 22.dp)
                }
            }
        }
    }

    /** Croquis 116 : la case pleine de la couleur du trajet (turquoise, violet vers une étape), chaque dessin sombre dessus. */
    @Test fun manoeuvresPleines() = paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((i, rang) in Pictos.NOUVEAUX.chunked(6).withIndex()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (p in rang) {
                        val k = work.igor.fleches.couleurDe(p, if (i % 2 == 0) Couleurs.trajetArrivee else Couleurs.trajetEtape, Couleurs.trajetEtape, Couleurs.trajetArrivee)
                        Box(Modifier.size(52.dp).background(k, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                            Manoeuvre(p, Couleurs.fond, 38.dp, fond = k, rang = 3, angle = 60, plein = true)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (r in 1..6) Box(Modifier.size(52.dp).background(Couleurs.trajetArrivee, androidx.compose.foundation.shape.RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                        Manoeuvre(Pictos.ROND_POINT, Couleurs.fond, 38.dp, fond = Couleurs.trajetArrivee, rang = r, angle = -90 + 50 * r, plein = true)
                    }
                }
            }
        }
    }

    /** La place des voies dans le bandeau : l'écran moins les marges de l'écran (10) et du bandeau (12). */
    private val place = 393f - 2 * 10 - 2 * 12

    @Test fun voies() {
        paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (n in 1..CodeVoies.MAX_VOIES) Mesure("$n voies", place) {
                    BarreDeVoies(CodeVoies.lire(work.igor.explorer.ecrans.etat.ConversionGuidage.codeVoies(troncon(n))), place.dp, Couleurs.cyan)
                }
            }
        }
        }
        verifie()
    }

    /**
     * Toutes les formes de voie, seules et ensemble, dans des cases de 40, 30 et 20 dp (retour du 11 décembre 2026) :
     * chaque flèche centrée tête comprise, jamais au bord, à la même hauteur et au même trait.
     */
    @Test fun voiesToutesFormes() {
        val codes = listOf("l*l,s,s", "s*s,a,l,c,u", "b,r*r,d,s", "sl*l,sr*s,lsr*r,ul*u", "as*a,sb,cl*c,sd*d,usr")
        paparazzi.snapshot {
            Planche {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (largeur in listOf(place, 150f, 100f)) for (c in codes) Mesure("$c dans $largeur", largeur) {
                        BarreDeVoies(CodeVoies.lire(c), largeur.dp, Couleurs.cyan)
                    }
                }
            }
        }
        verifie()
    }

    @Test fun bandeaux() = paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in listOf(1, 3, 6, 12)) BandeauVirage(bandeau(n))
            }
        }
    }

    @Test fun bandeauxRondPoint() = paparazzi.snapshot {
        Planche {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BandeauVirage(Bandeau(Pictos.ROND_POINT, "250 m", "Au rond-point, 3e sortie", direction = "direction Osny", rang = 3, angle = 40, voies = troncon(2)))
                BandeauVirage(Bandeau(Pictos.FOURCHE_GAUCHE, "800 m", "Restez à gauche", direction = "direction Paris", numeros = listOf("A 15", "E 5")))
                BandeauVirage(Bandeau(Pictos.ARRIVEE_DROITE, "120 m", "Vous arrivez · à droite", sorte = "arrive"))
                BandeauVirage(Bandeau(Pictos.ETAPE, "2,1 km", "Étape 2 · Boulangerie", rang = 2))
            }
        }
    }
}

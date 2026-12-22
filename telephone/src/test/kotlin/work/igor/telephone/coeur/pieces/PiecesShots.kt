package work.igor.telephone.coeur.pieces

import work.igor.theme.fondIgor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import org.junit.Rule
import org.junit.Test
import work.igor.commun.coeur.Composition
import work.igor.commun.coeur.PiecesIgor
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt

/** Les exemples du cœur (contrat v1) et trois pièces que le cœur ne remplit pas encore (musique, morceau, passages). */
internal object ExemplesPieces {
    fun lu(n: String): Composition = PiecesIgor.lis(javaClass.getResource("/pieces/$n.json")!!.readText())!!

    private fun une(type: String, ref: String, donnees: String, boutons: String = "[]") =
        PiecesIgor.lis("""{"v":1,"phrase":"p","pieces":[{"id":"p${type.take(4).padEnd(10, 'x')}","type":"$type","sorte":"native","ref":$ref,"donnees":$donnees,"boutons":$boutons}],"suite":[]}""")!!.pieces

    val musique get() = une(
        "musique", "{}", """{"titre":"Clair de lune","artiste":"Claude Debussy","album":"Suite bergamasque","etat":"playing","lecteur":{"nom":"Salon"}}""",
        """[{"id":"bPrec","libelle":"Précédent","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU1"},{"id":"bPause","libelle":"Pause","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU2"},{"id":"bSuiv","libelle":"Suivant","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU3"}]""",
    )
    val morceau get() = une(
        "morceau", """{"deezer":"3135556"}""", """{"titre":"Harder, Better, Faster, Stronger","artiste":"Daft Punk","album":"Discovery"}""",
        """[{"id":"bJouer","libelle":"Jouer à la maison","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU4"},{"id":"bFav","libelle":"Ajouter à mes favoris","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU5"},{"id":"bFile","libelle":"Mettre dans la file","genre":"action","jeton":"AbCdEfGhIjKlMnOpQrStU6"}]""",
    )
    val passages get() = une("passages", "{}", """{"arret":{"nom":"Gare"},"passages":[{"ligne":"7","direction":"Centre-ville","minutes":4},{"ligne":"12","direction":"Hôpital","minutes":11}]}""")
}

private val TELEPHONE = DeviceConfig.PIXEL_5.copy(screenHeight = 2400)
private val TABLETTE = DeviceConfig.NEXUS_7.copy(screenWidth = 2000, screenHeight = 1200, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE)

@Composable
private fun Reponse(c: Composition, actif: Boolean = true, large: Boolean = false) {
    Column(Modifier.fillMaxSize().fondIgor().padding(if (large) 28.dp else 16.dp)) {
        if (!large) Text(c.phrase, style = txt.copy(fontSize = 16.sp), modifier = Modifier.padding(bottom = 10.dp))
        CompositionIgor(c, actif, ActionsPieces(maintenant = { 1765540800000 }), largeurMax = if (large) 1180.dp else 560.dp, large = large, phrase = c.phrase)
    }
}

class PiecesShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TELEPHONE))

    @Test fun meteo() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("meteo")) }
    @Test fun meteoIndisponible() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("meteo-indisponible")) }
    @Test fun question() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("question")) }
    @Test fun formulaire() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("formulaire")) }
    @Test fun graphique() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("graphique-valeurs")) }
    @Test fun composees() = paparazzi.snapshot {
        val t = ExemplesPieces.lu("texte")
        Reponse(t.copy(pieces = t.pieces + ExemplesPieces.lu("tableau").pieces + ExemplesPieces.lu("recette").pieces))
    }
    @Test fun appareilsEtCommandes() = paparazzi.snapshot {
        val a = ExemplesPieces.lu("appareils")
        Reponse(a.copy(pieces = a.pieces + ExemplesPieces.lu("commandes").pieces))
    }
    @Test fun musiqueMorceauPassages() = paparazzi.snapshot {
        Reponse(Composition("Voici ce qui joue.", ExemplesPieces.musique + ExemplesPieces.morceau + ExemplesPieces.passages))
    }
    @Test fun aVoirAilleurs() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("explorer")) }
    @Test fun ancienneReponse() = paparazzi.snapshot { Reponse(ExemplesPieces.lu("question"), actif = false) }
}

class PiecesTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = work.igor.telephone.Pliant.ou(TABLETTE))

    @Test fun tablette() = paparazzi.snapshot {
        val m = ExemplesPieces.lu("meteo")
        Reponse(m.copy(pieces = m.pieces + ExemplesPieces.lu("appareils").pieces + ExemplesPieces.lu("question").pieces), large = true)
    }
}

/** L'écran complet de la tablette (croquis 175, planche B) au gabarit du croquis, 1180 × 760 : l'en-tête, la bulle, la réponse en pièces, la barre. */
class PiecesEcranTabletteShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_7.copy(screenWidth = 1770, screenHeight = 1140, xdpi = 240, ydpi = 240, density = Density.HIGH, orientation = ScreenOrientation.LANDSCAPE))

    @Test fun ecranComplet() = paparazzi.snapshot {
        val m = ExemplesPieces.lu("meteo")
        val c = m.copy(pieces = m.pieces + ExemplesPieces.lu("appareils").pieces + ExemplesPieces.lu("question").pieces)
        work.igor.telephone.ConversationView(
            lines = listOf(
                work.igor.commun.Said(true, "Quel temps fait-il, et qu'est-ce qui est allumé ?"),
                work.igor.commun.Said(false, "Il fait 8° à la maison, couvert, avec de la pluie vers 14 h. Le salon est allumé, la cuisine éteinte.", composition = c),
            ),
            busy = null, recording = false, typed = "", onTyped = {}, onSend = {}, onEye = {}, onBack = {}, env = work.igor.telephone.Maquette.env, icons = work.igor.telephone.Maquette.icons,
            pieces = ActionsPieces(maintenant = { 1765540800000 }),
        )
    }
}

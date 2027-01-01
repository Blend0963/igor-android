package work.igor.voiture.ecrans.route

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.TeinteFrise
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.dessineTrait
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.touche
import work.igor.voiture.guidage.GenreCase
import work.igor.voiture.guidage.VueAire
import work.igor.voiture.guidage.VueAlerte

/* Croquis 247 : l'alerte à l'approche et l'aire touchée, au milieu de l'écran Route ; la frise reste dessous. */

private val ROUGE = listOf(Color(0xFFEF6A5C), Color(0xFFB73A32))
private val VERT = listOf(Color(0xFF6FBF8C), Color(0xFF3F7F5A))
internal val PILULE_AMBRE = listOf(Color(0xFFF0C069), Color(0xFFCF9434))
internal val PILULE_GRISE = listOf(Color(0xFF555452), Color(0xFF434241))
internal val PILULE_ENCRE = Color(0xFF2A1C05)

@Composable
internal fun CarteAlerte(v: VueAlerte, modifier: Modifier = Modifier, onContourne: () -> Unit, onContinue: () -> Unit) {
    Column(modifier.bosse(24.dp).padding(28.dp), Arrangement.SpaceBetween) {
        Titre(v.icone, if (v.icone.teinte == TeinteFrise.Alerte) ROUGE else PILULE_AMBRE, v.titre, v.detail)
        if (v.retard != null || v.autre != null) Row(horizontalArrangement = Arrangement.spacedBy(70.dp)) {
            v.retard?.let { Chiffre("retard", it, Color(0xFFF08A80)) }
            v.autre?.let { Chiffre("autre route", it, Color(0xFF86D0A2)) }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            if (v.autre != null) BoutonPilule("Contourner", PILULE_AMBRE, PILULE_ENCRE, Modifier.weight(1f), onContourne)
            BoutonPilule("Continuer", PILULE_GRISE, Tons.texte, Modifier.weight(1f), onContinue)
        }
    }
}

@Composable
internal fun CarteAire(v: VueAire, modifier: Modifier = Modifier, onEtape: () -> Unit) {
    Column(modifier.bosse(24.dp).padding(28.dp), Arrangement.SpaceBetween) {
        Titre(IconeFrise.Aire, VERT, v.nom, v.detail)
        if (v.cases.isNotEmpty()) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            for (c in v.cases) Column(Modifier.weight(1f).gorge(16.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
                Canvas(Modifier.size(22.dp)) { dessineTrait(trait(c.icone), VERT_CLAIR, Offset.Zero, size.minDimension, 1.7f) }
                Nombre(c.valeur, 24, modifier = Modifier.padding(top = 4.dp))
                Mot(c.nom, 17f, Tons.gris)
            }
        }
        BoutonPilule("Ajouter en étape", PILULE_AMBRE, PILULE_ENCRE, Modifier.fillMaxWidth(), onEtape)
    }
}

internal val VERT_CLAIR = Color(0xFF9BE0B6)
private fun trait(g: GenreCase) = when (g) { GenreCase.Gazole -> Trait.Pompe; GenreCase.Restaurants -> Trait.Couverts; GenreCase.Cafe -> Trait.Tasse; GenreCase.Toilettes -> Trait.Toilettes }

@Composable
private fun Titre(i: IconeFrise, fond: List<Color>, titre: String, detail: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(76.dp).pleine(20.dp, Brush.linearGradient(fond), fond[1].copy(alpha = .35f)), Alignment.Center) {
            val k = if (fond === PILULE_AMBRE) PILULE_ENCRE else Color.White
            Canvas(Modifier.size(40.dp)) { dessinJeton(i, k, Color.Transparent, Offset.Zero, size.minDimension, 1.7f) }
        }
        Column(Modifier.weight(1f)) {
            Mot(titre, 32f, poids = FontWeight.Light)
            if (detail.isNotEmpty()) Mot(detail, 20f, Tons.gris)
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, k: Color) = Column { Mot(nom, 18f, Tons.gris); Nombre(valeur, 44, couleur = k, interligne = 1.15f) }

@Composable
internal fun BoutonPilule(nom: String, fond: List<Color>, encre: Color, modifier: Modifier, onClick: () -> Unit) =
    Box(modifier.height(62.dp).pleine(31.dp, Brush.linearGradient(fond), Color(0x66000000)).touche(nom, onClick = onClick), Alignment.Center) { Mot(nom, 21f, encre, FontWeight.Medium) }

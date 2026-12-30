package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import work.igor.theme.verreFlottant
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.arreteToucher
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.ReglesPartout

/** Où en est la musique qu'on retrouve en montant. */
sealed interface PasArrivee {
    data object Propose : PasArrivee
    data object EnCours : PasArrivee
    /** Elle joue ici : dit un instant. */
    data object Prise : PasArrivee
    data class Refusee(val phrase: String) : PasArrivee
}

/** La musique qui joue ailleurs au moment où l'autoradio arrive ; sa position vaut à [lueA] (l'heure de l'appareil). */
data class ArriveeMusique(val e: EnceintePartout, val lueA: Long, val image: ImageBitmap? = null, val pas: PasArrivee = PasArrivee.Propose) {
    fun ligne(maintenant: Long): String = when (pas) {
        PasArrivee.Propose -> listOfNotNull(ReglesPartout.ou(e), ReglesPartout.position(e, maintenant - lueA)?.let(ReglesMusique::duree)).joinToString(", ")
        PasArrivee.EnCours -> "Passage en cours"
        PasArrivee.Prise -> "La musique continue ici"
        is PasArrivee.Refusee -> pas.phrase
    }
}

/**
 * La carte en montant (croquis 239, planche 4) : au milieu à l'arrêt ; en roulant ou en guidage ([petite]), et pour dire ce
 * qui s'est passé, une petite carte à la place de la case Musique, qui laisse voir la carte, la flèche et la frise.
 */
@Composable
internal fun BoxScope.CarteContinuer(a: ArriveeMusique, petite: Boolean, maintenant: Long, leve: Modifier, onIci: () -> Unit, onPlusTard: () -> Unit) {
    val boutons = a.pas == PasArrivee.Propose || a.pas == PasArrivee.EnCours
    val gris = if (a.pas is PasArrivee.Refusee) Tons.or else Color(0xFFA9A398)
    if (petite || !boutons) {
        Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 114.dp).then(leve).width(292.dp).heightIn(min = 172.dp).arreteToucher().verreFlottant(24.dp, VIOLET_CLAIR).padding(14.dp),
            Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Pochette(a.image, Trait.Note, Modifier.size(68.dp), 16.dp)
                Column(Modifier.weight(1f)) {
                    Mot(a.e.titre.orEmpty(), 21f)
                    Mot(a.ligne(maintenant), 17f, gris, modifier = Modifier.padding(top = 2.dp), lignes = if (boutons) 1 else 3)
                }
            }
            if (boutons) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f).height(62.dp).violet(31.dp).touche("Continuer ici", a.pas == PasArrivee.Propose, onIci), Alignment.Center) { Mot("Continuer ici", 19f, ENCRE_VIOLETTE, FontWeight.Medium) }
                Box(Modifier.height(62.dp).relief(31.dp).touche("Plus tard", a.pas == PasArrivee.Propose, onPlusTard).padding(horizontal = 15.dp), Alignment.Center) { Mot("Plus tard", 19f) }
            }
        }
        return
    }
    Box(Modifier.fillMaxSize().background(Color(0x99141312)).arreteToucher())
    Row(Modifier.align(Alignment.Center).then(leve).width(860.dp).verreFlottant(44.dp, VIOLET_CLAIR).padding(40.dp), Arrangement.spacedBy(40.dp), Alignment.CenterVertically) {
        Pochette(a.image, Trait.Note, Modifier.size(270.dp), 28.dp, grande = true)
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { AuTrait(traitDe(a.e.genre), gris, 24.dp); Mot(a.ligne(maintenant), 21f, gris) }
            Mot(a.e.titre.orEmpty(), 42f, Color(0xFFF4EFE6), FontWeight.Light, Modifier.padding(top = 12.dp), lignes = 2, interligne = 1.1f)
            a.e.artiste?.let { Mot(it, 22f, gris, modifier = Modifier.padding(top = 6.dp)) }
            Row(Modifier.fillMaxWidth().padding(top = 30.dp), Arrangement.spacedBy(16.dp)) {
                Box(Modifier.weight(1f).height(76.dp).violet(38.dp).touche("Continuer ici", a.pas == PasArrivee.Propose, onIci), Alignment.Center) { Mot("Continuer ici", 23f, ENCRE_VIOLETTE, FontWeight.Medium) }
                Box(Modifier.height(76.dp).relief(38.dp).touche("Plus tard", a.pas == PasArrivee.Propose, onPlusTard).padding(horizontal = 30.dp), Alignment.Center) { Mot("Plus tard", 23f, poids = FontWeight.Medium) }
            }
        }
    }
}

package work.igor.voiture.ecrans.parler

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreBouton
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.PiecesIgor
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible

/*
 * Les pièces d'Igor sur l'autoradio, en roulant (conception des pièces, équipe B3) : seulement `musique` et
 * `question`, en 2 à 4 grands boutons ; le reste reste rangé dans le fil (la composition entière part avec la réponse).
 * Un choix de question part comme un message de la personne (« question : choix ») ; un bouton ⚡ de la musique passe
 * par `/pieces/agir` (l'hôte s'en charge) ; les boutons « local » et « ouvrir » ne sont pas montrés en roulant.
 */

/** Ce que fait un grand bouton : dire une phrase à Igor, ou agir par le jeton du bouton ⚡. */
sealed interface GesteRoulant {
    data class Dire(val texte: String) : GesteRoulant
    data class Agir(val jeton: String) : GesteRoulant
}

data class BoutonRoulant(val libelle: String, val geste: GesteRoulant)

object PiecesEnRoulant {
    const val MAX = 4

    /** Les grands boutons, question d'abord, au plus [MAX] ; les pièces périmées ne donnent rien. */
    fun boutons(pieces: List<PieceIgor>, maintenant: Long = System.currentTimeMillis()): List<BoutonRoulant> {
        val vivantes = pieces.filter { it.type in PiecesIgor.EN_ROULANT && it.vivante(maintenant) }
        val questions = vivantes.mapNotNull { it.contenu as? ContenuPiece.Question }.flatMap { q ->
            q.choix.indices.mapNotNull { i -> PiecesIgor.reponse(q, setOf(i))?.let { BoutonRoulant(q.choix[i].texte, GesteRoulant.Dire(it)) } }
        }
        val musique = vivantes.filter { it.contenu is ContenuPiece.Musique }.flatMap { p ->
            p.boutons.mapNotNull { b ->
                when (b.genre) {
                    GenreBouton.ACTION -> b.jeton?.let { BoutonRoulant(b.libelle, GesteRoulant.Agir(it)) }
                    GenreBouton.DEMANDE -> b.texte?.let { BoutonRoulant(b.libelle, GesteRoulant.Dire(it)) }
                    else -> null
                }
            }
        }
        return (questions + musique).take(MAX)
    }

    /** « Titre · Artiste · Enceinte » de la première pièce musique, sous la réponse. */
    fun ligneMusique(pieces: List<PieceIgor>): String? =
        pieces.firstNotNullOfOrNull { it.contenu as? ContenuPiece.Musique }
            ?.let { m -> listOfNotNull(m.titre, m.artiste, m.lecteur).joinToString(" · ").ifEmpty { null } }
}

/** La rangée des grands boutons (72 de haut, comme « Arrêter »), à gauche d'« Arrêter ». */
@Composable
internal fun RangeeEnRoulant(boutons: List<BoutonRoulant>, onGeste: (GesteRoulant) -> Unit, modifier: Modifier = Modifier, hauteur: androidx.compose.ui.unit.Dp = 72.dp) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val forme = RoundedCornerShape(14.dp)
        boutons.forEach { b ->
            val k = if (b.geste is GesteRoulant.Agir) Couleurs.ambre else Couleurs.texte
            Row(
                Modifier.weight(1f).height(hauteur).clip(forme).background(Couleurs.carte2).border(1.5.dp, k.copy(alpha = 0.6f), forme)
                    .cible(b.libelle, onClick = { onGeste(b.geste) }).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Texte(if (b.geste is GesteRoulant.Agir) "⚡ ${b.libelle}" else b.libelle, 19, k, lignes = 2, centre = true)
            }
        }
    }
}

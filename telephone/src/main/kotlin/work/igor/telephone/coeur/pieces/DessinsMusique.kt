package work.igor.telephone.coeur.pieces

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreBouton
import work.igor.commun.coeur.PieceIgor
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.txt

/*
 * La musique, le morceau et les passages. Le cœur n'a pas encore leurs résolveurs (contrat v1 : « déclarés, pas encore
 * construits ») : leurs données sont lues avec tolérance (PiecesIgor.kt) et leurs commandes sont les boutons ⚡ que le
 * cœur leur donnera (lecture, pause, suivant ; jouer à la maison, favoris, file). Rien ne part à Home Assistant d'ici.
 */

@Composable
fun PieceMusique(c: ContenuPiece.Musique) {
    Text(c.titre ?: "Rien ne joue", style = txt.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
    val sous = listOfNotNull(c.artiste, c.album, c.lecteur).joinToString(" · ")
    if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(if (c.enLecture) "En lecture" else "En pause", style = txt.copy(fontSize = 12.sp, color = if (c.enLecture) CouleursPieces.native else IgorColors.sourd))
}

@Composable
fun PieceMorceau(p: PieceIgor, c: ContenuPiece.Morceau, g: GestesEcran) {
    Text(c.titre ?: "Morceau", style = txt.copy(fontSize = 19.sp, fontWeight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis)
    val sous = listOfNotNull(c.artiste, c.album).joinToString(" · ")
    if (sous.isNotEmpty()) Text(sous, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
    // Le morceau dans l'application Deezer du téléphone (local, rien ne part au site), si le cœur ne l'offre pas déjà.
    val deezer = c.deezer
    if (deezer != null && p.boutons.none { it.genre == GenreBouton.OUVRIR }) {
        Pilule("Ouvrir dans Deezer", IgorColors.carte2, IgorColors.texte) { g.ouvrir(mapOf("ecran" to "deezer", "deezer" to deezer), p) }
    }
}

@Composable
fun PiecePassages(c: ContenuPiece.Passages) {
    c.arret?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale)) }
    if (c.passages.isEmpty()) Text("Aucun passage annoncé.", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
    c.passages.forEach { x ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(x.ligne, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium), modifier = Modifier.width(44.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) { Text(x.direction, style = txt.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(x.minutes?.let { if (it == 0) "à quai" else "$it min" } ?: "—", style = txt.copy(fontSize = 14.sp, color = CouleursPieces.native))
        }
    }
}

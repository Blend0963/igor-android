package work.igor.explorer.ecrans.panneaux

import work.igor.explorer.ecrans.ui.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.ouvreFiche
import work.igor.explorer.ecrans.ui.Bloc
import work.igor.explorer.ecrans.ui.BulleIgor
import work.igor.explorer.ecrans.ui.ContexteExplorer
import work.igor.explorer.ecrans.ui.Couleurs
import work.igor.explorer.ecrans.ui.LienTexte
import work.igor.explorer.ecrans.ui.LigneLieu
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.hex

/** « Demander à Igor » sur la carte (§ 25) : la question, sa réponse marquée de l'œil, ses lieux (épingles cyan). */
@Composable
fun PanneauLieuxIgor(etat: ExplorerEtat, ctx: ContexteExplorer) {
    val question by etat.lieuxIgor.question.collectAsState()
    val phrase by etat.lieuxIgor.phrase.collectAsState()
    val lieux by etat.lieuxIgor.lieux.collectAsState()
    val enCours by etat.lieuxIgor.enCours.collectAsState()
    val position by etat.carte.position.collectAsState()
    VueLieuxIgor(question, phrase, lieux, enCours, position?.point, onLieu = { etat.ouvreFiche(it) }, onAller = { etat.allerVers(it) })
}

@Composable
fun VueLieuxIgor(question: String?, phrase: String?, lieux: List<Lieu>, enCours: Boolean, ici: PointGeo?, onLieu: (Lieu) -> Unit, onAller: (Lieu) -> Unit) {
    TitrePanneau("Igor", dessous = 12.dp)
    question?.let { Texte("« $it »", Couleurs.pale, 14.sp); Spacer(Modifier.height(8.dp)) }
    when {
        enCours && phrase == null -> BulleIgor("Igor regarde autour de vous…", Couleurs.pale)
        phrase != null -> BulleIgor(phrase)
    }
    if (lieux.isNotEmpty()) {
        Spacer(Modifier.height(10.dp))
        Bloc {
            lieux.forEachIndexed { i, l ->
                val g = Genres.de(l)
                val d = ici?.let { Distance.metres(it, l.position) } ?: l.distanceM?.toDouble()
                LigneLieu(l.nom.ifBlank { g.nom }, listOfNotNull(g.nom.ifBlank { null }, d?.let(Formats::distance)).joinToString(" · "), null,
                    g.picto, hex(g.famille.couleur), derniere = true) { onLieu(l) }
                LienTexte("Y aller") { onAller(l) }
                Spacer(Modifier.height(6.dp))
                if (i < lieux.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(Couleurs.trait))
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    Texte("Les lieux nommés par Igor sont marqués en cyan sur la carte.", Couleurs.sourd, 12.sp)
}

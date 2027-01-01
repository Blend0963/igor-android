package work.igor.telephone.page205

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import work.igor.commun.bourse.ActuBourse
import work.igor.commun.bourse.ArticleExplique
import work.igor.commun.bourse.ExplicationBourse
import work.igor.commun.bourse.LigneBourse
import work.igor.commun.bourse.MotsActus
import java.time.Instant
import java.time.ZoneId

/*
 * ===== L'actualité financière (croquis 246 A, B, C) =====
 * Ce qui fait bouger les marchés ou une valeur, dit par Igor d'après des articles cités ; leurs titres ; un titre ouvert.
 */

/** [mots] : un mot d'Igor par valeur ; [nouvelles] : celles de la valeur regardée, les numérotées sont posées sur sa courbe. */
data class ActusDeBourse(
    val titres: List<ActuBourse> = emptyList(), val marches: ExplicationBourse? = null, val marchesEnLecture: Boolean = false, val mots: Map<String, String> = emptyMap(),
    val valeur: ExplicationBourse? = null, val valeurEnLecture: Boolean = false, val nouvelles: List<ActuBourse> = emptyList(),
)

/** L'étiquette d'une carte et, à droite, un mot ; [onDroite] : il se touche. */
@Composable
internal fun EtiquetteEt(texte: String, droite: String?, onDroite: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().padding(bottom = 10.u), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Etiquette(texte, Modifier.weight(1f))
    if (droite != null) Text(droite, style = mots(21, if (onDroite != null) Tons.chiffre else Tons.pale), maxLines = 1,
        modifier = if (onDroite != null) Modifier.offset(x = 14.u).clip(CircleShape).clickable(role = Role.Button, onClick = onDroite).heightIn(min = 48.u).padding(horizontal = 14.u, vertical = 10.u) else Modifier)
}

@Composable
private fun Paragraphes(l: List<String>) = Column(verticalArrangement = Arrangement.spacedBy(14.u)) { l.forEach { Text(it, style = mots(26, Tons.clair, ligne = 1.42f)) } }

/** Une explication ; pendant que les articles se lisent, la carte le dit ; sans explication, pas de carte. */
@Composable
internal fun CarteExplique(titre: String, e: ExplicationBourse?, enLecture: Boolean, heure: Boolean, zone: ZoneId) {
    if (e == null && !enLecture) return
    Carte {
        EtiquetteEt(titre, e?.quand?.takeIf { heure }?.let { q -> Instant.ofEpochMilli(q).atZone(zone).let { "à %02d:%02d".format(it.hour, it.minute) } })
        if (e == null) Text("Lecture des articles", style = mots(26, Tons.pale))
        else {
            Paragraphes(e.texte)
            MotsActus.dApres(e)?.let { Text(it, style = mots(20, Tons.pale), modifier = Modifier.padding(top = 16.u)) }
        }
    }
}

/** Le numéro d'une nouvelle : le même que sur la courbe. */
@Composable
private fun Numero(n: Int) = Box(Modifier.size(38.u).clip(CircleShape).background(Tons.ambre), contentAlignment = Alignment.Center) { Text("$n", style = chiffres(20, Color(0xFF2A1C05)).copy(fontWeight = FontWeight.Medium)) }

@Composable
internal fun CarteTitres(titre: String, l: List<ActuBourse>, maintenant: Long, zone: ZoneId, heureDAbord: Boolean, onTitre: (ActuBourse) -> Unit) {
    if (l.isEmpty()) return
    Carte(titre) {
        l.forEachIndexed { i, a ->
            Row(Modifier.fillMaxWidth().filetHaut(i > 0).clickable(role = Role.Button) { onTitre(a) }.heightIn(min = 88.u).padding(vertical = 14.u),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u)) {
                Column(Modifier.weight(1f)) {
                    Text(a.titre, style = mots(25, Tons.clair, ligne = 1.3f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    MotsActus.sous(a, maintenant, zone, heureDAbord).takeIf { it.isNotEmpty() }?.let { Text(it, style = mots(20, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.u)) }
                }
                a.n?.let { Numero(it) }
            }
        }
    }
}

sealed interface EtatArticle {
    data object Lecture : EtatArticle
    /** L'article ne se laisse pas résumer : le lien reste. */
    data object Absent : EtatArticle
    data class Lu(val a: ArticleExplique) : EtatArticle
}

/** Un titre ouvert (croquis 246 C). */
@Composable
fun PageArticle(a: ActuBourse, e: EtatArticle, valeurs: List<LigneBourse>, maintenant: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), onDemander: () -> Unit, onLire: () -> Unit) =
    CompositionLocalProvider(LocalMargesSocle provides MargesSocle(24.dp, 24.dp)) {
        PageObjet(objet = {
            MotsActus.sous(a, maintenant, zone).takeIf { it.isNotEmpty() }?.let { Text(it, style = mots(25, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Text(a.titre, style = mots(42, Tons.clair, FontWeight.Light, 1.2f), modifier = Modifier.padding(top = 12.u), maxLines = 7, overflow = TextOverflow.Ellipsis)
        }) {
            when (e) {
                EtatArticle.Lecture -> Carte("L'essentiel") { Text("Lecture de l'article", style = mots(26, Tons.pale)) }
                EtatArticle.Absent -> Carte("L'essentiel") { Text("Résumé indisponible", style = mots(26, Tons.pale)) }
                is EtatArticle.Lu -> {
                    Carte("L'essentiel") { Paragraphes(listOf(e.a.essentiel)) }
                    e.a.comprendre?.let { Carte("Pour comprendre") { Paragraphes(listOf(it)) } }
                    val citees = e.a.valeurs.mapNotNull { n -> valeurs.firstOrNull { it.nom == n } }
                    if (citees.isNotEmpty()) Carte("Valeurs citées") {
                        citees.forEachIndexed { i, v ->
                            Ligne(null, v.nom, "dans vos valeurs", premiere = i == 0) { Text(v.variation?.let(::pourcent) ?: "—", style = chiffres(24, teinteBourse(v.variation)), maxLines = 1) }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(18.u)) {
                Pilule("Demander à Igor", Modifier.weight(1f), trait = Traits205.bulle, hauteur = 96, onClick = onDemander)
                Pilule("Lire l'article", Modifier.weight(1f), TonPilule.FORT, Traits205.notes, hauteur = 96, onClick = onLire)
            }
        }
    }

package work.igor.telephone.coeur.pieces

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreChamp
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.PiecesIgor
import work.igor.commun.coeur.RenduFil
import work.igor.telephone.IgorColors
import work.igor.telephone.coeur.RenduRiche
import work.igor.telephone.coeur.txt
import work.igor.telephone.coeur.vert
import work.igor.telephone.meteo.Ciel
import work.igor.telephone.meteo.IconeCiel
import java.time.Instant
import java.time.ZoneId

/*
 * Les dessins des pièces d'Igor (contrat v1) : la météo, la question, le formulaire, le graphique de valeurs, le
 * tableau, le texte, la recette, les appareils et les commandes. La musique, le morceau et les passages sont dans
 * DessinsMusique.kt. Le graphique et le tableau sont ceux du fil (RenduRiche), pour qu'ils se ressemblent partout.
 */

private fun degres(v: Double?) = v?.let { "${Math.round(it)}°" } ?: "—"

@Composable
fun PieceMeteo(p: PieceIgor, m: ContenuPiece.Meteo, g: GestesEcran, mot: MotPiece?) {
    if (!m.ok) {
        Text("La météo ne répond pas", style = txt.copy(fontSize = 15.sp, color = IgorColors.ambre))
        if (mot?.texte != "…") Pilule("Réessayer", IgorColors.carte2, IgorColors.texte) { g.meteo(p, m.lieu.id) }
        else Text("…", style = txt.copy(color = IgorColors.pale))
        return
    }
    val n = m.maintenant
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconeCiel(Ciel.sorte(n?.code, n?.jour ?: true), 44.dp)
        Column(Modifier.padding(start = 12.dp)) {
            Text(degres(n?.temp), style = txt.copy(fontSize = 34.sp, fontWeight = FontWeight.Light))
            val dit = listOfNotNull(Ciel.texte(n?.code, n?.jour ?: true), n?.ressentie?.let { "ressenti ${degres(it)}" }, n?.ventKmh?.let { "vent ${Math.round(it)} km/h" })
            if (dit.isNotEmpty()) Text(dit.joinToString(" · "), style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
        m.jours.firstOrNull()?.let { j ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text("${degres(j.min)} / ${degres(j.max)}", style = txt.copy(fontSize = 14.sp))
                j.pluieProba?.let { Text("pluie $it %", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale)) }
            }
        }
    }
    if (m.heures.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        m.heures.take(8).forEach { h ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Instant.ofEpochMilli(h.t).atZone(ZoneId.systemDefault()).let { "%02dh".format(it.hour) }, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale))
                IconeCiel(Ciel.sorte(h.code, h.jour), 22.dp)
                Text(degres(h.temp), style = txt.copy(fontSize = 13.sp))
            }
        }
    }
    if (mot?.texte == "…") Text("…", style = txt.copy(color = IgorColors.pale))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PieceQuestion(p: PieceIgor, q: ContenuPiece.Question, etat: EtatComposition, g: GestesEcran) {
    val figee = p.id in etat.repondu || !g.actif || !p.vivante(g.maintenant())
    val choisis = etat.choix[p.id].orEmpty()
    Text(q.question, style = txt.copy(fontSize = 16.sp))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        q.choix.forEachIndexed { i, c ->
            val oui = i in choisis
            val forme = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().clip(forme).background(if (oui) CouleursPieces.question.copy(alpha = 0.16f) else IgorColors.carte2)
                    .border(1.dp, if (oui) CouleursPieces.question else IgorColors.trait, forme)
                    .clickable(enabled = !figee, role = Role.Button) { g.choisit(p.id, i, q.multiple) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(16.dp).clip(if (q.multiple) RoundedCornerShape(4.dp) else CircleShape).border(1.5.dp, if (oui) CouleursPieces.question else IgorColors.pale, if (q.multiple) RoundedCornerShape(4.dp) else CircleShape)
                    .background(if (oui) CouleursPieces.question else androidx.compose.ui.graphics.Color.Transparent))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(c.texte, style = txt.copy(fontSize = 15.sp, color = if (figee && !oui) IgorColors.pale else IgorColors.texte))
                    c.detail?.let { Text(it, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd)) }
                }
            }
        }
    }
    if (q.multiple && !figee) Pilule("Envoyer", IgorColors.texte, IgorColors.fond, actif = choisis.isNotEmpty()) { g.envoieQuestion(p.id) }
    if (p.id in etat.repondu) Text("Réponse envoyée.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PieceFormulaire(p: PieceIgor, f: ContenuPiece.Formulaire, etat: EtatComposition, g: GestesEcran) {
    val figee = p.id in etat.repondu || !g.actif
    val valeurs = etat.valeurs[p.id].orEmpty()
    f.champs.forEach { c ->
        val v = valeurs[c.nom] ?: PiecesIgor.valeurDepart(c)
        Text(c.libelle, style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
        when (c.genre) {
            GenreChamp.NOMBRE -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val actuel = nombre(v) ?: c.min ?: 0.0
                Pilule("−", IgorColors.carte2, IgorColors.texte, actif = !figee) { g.valeur(p.id, c.nom, RenduFil.nombre(PiecesIgor.pas(c, actuel, -1))) }
                Text(v, style = txt.copy(fontSize = 20.sp), modifier = Modifier.width(72.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Pilule("+", IgorColors.carte2, IgorColors.texte, actif = !figee) { g.valeur(p.id, c.nom, RenduFil.nombre(PiecesIgor.pas(c, actuel, +1))) }
            }
            GenreChamp.CHOIX, GenreChamp.TUILES -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                c.options.forEach { o -> Pilule(o, if (o == v) CouleursPieces.composee else IgorColors.carte2, if (o == v) IgorColors.fond else IgorColors.texte, actif = !figee) { g.valeur(p.id, c.nom, o) } }
            }
        }
    }
    if (!figee) Pilule(f.action ?: "Envoyer", IgorColors.texte, IgorColors.fond) { g.envoieFormulaire(p.id) }
    if (p.id in etat.repondu) Text("Envoyé à Igor.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
}

/** « 20,5 » → 20.5 (les nombres sont montrés à la française). */
internal fun nombre(t: String): Double? = t.replace(" ", "").replace(" ", "").replace(" ", "").replace(',', '.').toDoubleOrNull()

@Composable
fun PieceGraphique(c: ContenuPiece.Graphique) {
    RenduRiche(listOf(RenduFil.Bloc.Graphique(c.spec)), onCopier = {})
}

@Composable
fun PieceTexte(c: ContenuPiece.Texte) {
    Text(c.corps, style = txt.copy(fontSize = 15.sp, lineHeight = 21.sp))
}

@Composable
fun PieceTableau(c: ContenuPiece.Tableau) {
    fun cellule(t: String) = RenduFil.Cellule(t, listOf(RenduFil.EnLigne.Texte(t)))
    RenduRiche(listOf(RenduFil.Bloc.Tableau(c.colonnes.map(::cellule), c.lignes.map { l -> l.map { cellule(it.texte) } })), onCopier = {})
}

@Composable
fun PieceRecette(c: ContenuPiece.Recette) {
    c.etapes.forEachIndexed { i, e ->
        Row(verticalAlignment = Alignment.Top) {
            Text("${i + 1}", style = txt.copy(fontSize = 13.sp, color = CouleursPieces.composee, fontWeight = FontWeight.Medium),
                modifier = Modifier.width(22.dp).padding(top = 1.dp))
            Text(e, style = txt.copy(fontSize = 15.sp, lineHeight = 21.sp))
        }
    }
}

@Composable
fun PieceAppareils(p: PieceIgor, c: ContenuPiece.Appareils, g: GestesEcran) {
    if (c.appareils.isEmpty()) { Text("Aucun appareil à montrer ici.", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale)); return }
    c.appareils.forEach { a ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            val allume = GestesPieces.allume(a.etat)
            Box(Modifier.size(10.dp).clip(CircleShape).background(if (allume) IgorColors.ambre else IgorColors.sourd))
            Text(a.nom, style = txt.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp).weight(1f))
            Text(GestesPieces.etat(a.etat), style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(horizontal = 8.dp))
            // Le jeton de l'appareil : un ⚡ « basculer » (répétable), revérifié par le cœur à chaque toucher.
            a.jeton?.let { j -> Pilule(if (allume) "Éteindre" else "Allumer", IgorColors.carte2, IgorColors.texte, actif = p.vivante(g.maintenant())) { g.agir(p.id, j, false) } }
        }
    }
}

@Composable
fun PieceCommandes(c: ContenuPiece.Commandes) {
    c.lignes.forEach { l ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (l.ok) "✓" else "✗", style = txt.copy(fontSize = 14.sp, color = if (l.ok) vert else IgorColors.rouge), modifier = Modifier.width(20.dp))
            Text(l.nom, style = txt.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            val apres = l.apres?.let(GestesPieces::etat) ?: if (l.ok) "fait" else "échec"
            Text(apres, style = txt.copy(fontSize = 13.sp, color = if (l.ok) IgorColors.pale else IgorColors.ambre))
        }
    }
}


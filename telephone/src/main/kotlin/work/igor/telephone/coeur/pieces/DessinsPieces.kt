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
import work.igor.telephone.meteo.IconeCielTrait
import work.igor.telephone.meteo.SorteCiel
import work.igor.telephone.coeur.chiffres
import work.igor.telephone.coeur.voile5
import work.igor.telephone.coeur.voile6
import work.igor.telephone.coeur.voile8
import work.igor.theme.Teintes
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import java.time.Instant
import java.time.ZoneId

/*
 * Les dessins des pièces d'Igor (contrat v1) : la météo, la question, le formulaire, le graphique de valeurs, le
 * tableau, le texte, la recette, les appareils et les commandes. La musique, le morceau et les passages sont dans
 * DessinsMusique.kt. Le graphique et le tableau sont ceux du fil (RenduRiche), pour qu'ils se ressemblent partout.
 */

internal fun degres(v: Double?) = v?.let { "${Math.round(it)}°" } ?: "—"

@Composable
fun PieceMeteo(p: PieceIgor, m: ContenuPiece.Meteo, g: GestesEcran, mot: MotPiece?) {
    if (!m.ok) {
        Text("La météo ne répond pas", style = txt.copy(fontSize = 15.sp, color = IgorColors.ambre))
        if (mot?.texte != "…") Pilule("Réessayer", IgorColors.carte2, IgorColors.texte) { g.meteo(p, m.lieu.id) }
        else Text("…", style = txt.copy(color = IgorColors.pale))
        return
    }
    val n = m.maintenant
    // Croquis 172, planche B : le grand chiffre, le ciel en mots, son dessin au trait ; puis cinq heures par largeur.
    val sorte = Ciel.sorte(n?.code, n?.jour ?: true)
    Row(verticalAlignment = Alignment.Bottom) {
        Text(degres(n?.temp), style = chiffres.copy(fontSize = 64.sp, lineHeight = 60.sp, letterSpacing = (-1.5).sp))
        Column(Modifier.padding(start = 14.dp, bottom = 6.dp).weight(1f)) {
            Ciel.texte(n?.code, n?.jour ?: true)?.let { Text(it, style = txt.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium)) }
            val dit = listOfNotNull(n?.ressentie?.let { "ressenti ${degres(it)}" }, n?.ventKmh?.let { "vent ${Math.round(it)} km/h" })
            if (dit.isNotEmpty()) Text(dit.joinToString(" · "), style = txt.copy(fontSize = 13.sp, color = IgorColors.pale))
        }
        IconeCielTrait(sorte, 46.dp, IgorColors.pale, Modifier.padding(bottom = 6.dp), trait = 1.4f)
    }
    if (m.heures.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 6.dp).drawBehind { drawLine(Teintes.lisere, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }.padding(top = 12.dp)) {
        val large = maxWidth / 5
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            m.heures.take(8).forEach { h ->
                val s = Ciel.sorte(h.code, h.jour)
                val pluie = s == SorteCiel.PLUIE || s == SorteCiel.ORAGE || s == SorteCiel.NEIGE
                Column(Modifier.width(large), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(Instant.ofEpochMilli(h.t).atZone(ZoneId.systemDefault()).let { "${it.hour} h" }, style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale))
                    IconeCielTrait(s, 22.dp, if (pluie) IgorColors.bleu else IgorColors.texte)
                    Text(degres(h.temp), style = txt.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium))
                    // Le petit trait bleu dit le risque de pluie.
                    Box(Modifier.size(30.dp, 3.dp).clip(RoundedCornerShape(2.dp)).background(voile8)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth((h.pluieProba ?: 0).coerceIn(0, 100) / 100f).background(IgorColors.bleu))
                    }
                }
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
    Text(q.question, style = txt.copy(fontSize = 18.sp, lineHeight = 24.sp))
    // Peu de choix courts, un seul à prendre : des boutons côte à côte (croquis 172, planche B) ; sinon, la liste.
    val cote = !q.multiple && q.choix.size in 2..3 && q.choix.all { it.detail == null && it.texte.length <= 14 }
    if (cote) Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        q.choix.forEachIndexed { i, c ->
            val oui = i in choisis
            val forme = RoundedCornerShape(24.dp)
            Box(Modifier.weight(1f).height(48.dp).clip(forme).background(if (oui) CouleursPieces.question.copy(alpha = 0.16f) else voile6)
                .border(1.dp, if (oui) CouleursPieces.question.copy(alpha = 0.5f) else Teintes.lisere, forme)
                .semantics { selected = oui }.clickable(enabled = !figee, role = Role.Button) { g.choisit(p.id, i, false) }.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                Text(c.texte, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (oui) CouleursPieces.question else if (figee) IgorColors.pale else IgorColors.texte), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        q.choix.forEachIndexed { i, c ->
            val oui = i in choisis
            val forme = RoundedCornerShape(16.dp)
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(forme).background(if (oui) CouleursPieces.question.copy(alpha = 0.16f) else voile5)
                    .border(1.dp, if (oui) CouleursPieces.question.copy(alpha = 0.5f) else Teintes.lisere, forme)
                    .semantics { selected = oui }.clickable(enabled = !figee, role = Role.Button) { g.choisit(p.id, i, q.multiple) }.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(16.dp).clip(if (q.multiple) RoundedCornerShape(4.dp) else CircleShape).border(1.5.dp, if (oui) CouleursPieces.question else IgorColors.pale, if (q.multiple) RoundedCornerShape(4.dp) else CircleShape)
                    .background(if (oui) CouleursPieces.question else androidx.compose.ui.graphics.Color.Transparent))
                Column(Modifier.padding(start = 10.dp)) {
                    Text(c.texte, style = txt.copy(fontSize = 15.sp, color = if (figee && !oui) IgorColors.pale else IgorColors.texte))
                    c.detail?.let { Text(it, style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale)) }
                }
            }
        }
    }
    if (q.multiple && !figee) Pilule("Envoyer", IgorColors.ambre, Teintes.encre, actif = choisis.isNotEmpty()) { g.envoieQuestion(p.id) }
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
                c.options.forEach { o -> Pilule(o, if (o == v) IgorColors.texte else IgorColors.carte2, if (o == v) work.igor.telephone.coeur.encreSurClair else IgorColors.texte, actif = !figee) { g.valeur(p.id, c.nom, o) } }
            }
        }
    }
    if (!figee) Pilule(f.action ?: "Envoyer", IgorColors.ambre, Teintes.encre) { g.envoieFormulaire(p.id) }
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
    Column {
        c.appareils.forEachIndexed { i, a ->
            val allume = GestesPieces.allume(a.etat)
            // Une ligne par appareil, un trait fin entre deux ; le point ambre et son halo disent « allumé ».
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).drawBehind { if (i > 0) drawLine(Teintes.lisere, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }, verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.padding(horizontal = 4.dp).size(17.dp), contentAlignment = Alignment.Center) {
                    if (allume) Box(Modifier.size(17.dp).clip(CircleShape).background(IgorColors.ambre.copy(alpha = 0.18f)))
                    Box(Modifier.size(9.dp).clip(CircleShape).background(if (allume) IgorColors.ambre else IgorColors.sourd))
                }
                Column(Modifier.padding(start = 8.dp).weight(1f)) {
                    Text(a.nom, style = txt.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(GestesPieces.etat(a.etat), style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale), maxLines = 1)
                }
                // Le jeton de l'appareil : un ⚡ « basculer » (répétable), revérifié par le cœur à chaque toucher.
                a.jeton?.let { j -> Pilule(if (allume) "Éteindre" else "Allumer", IgorColors.carte2, IgorColors.texte, actif = p.vivante(g.maintenant())) { g.agir(p.id, j, false) } }
            }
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


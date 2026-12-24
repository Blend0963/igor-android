package work.igor.telephone.page205

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.ModeFil
import work.igor.telephone.coeur.FiltreFils
import work.igor.telephone.coeur.FilsActions
import work.igor.telephone.coeur.FilsEtat
import work.igor.telephone.coeur.Heures
import work.igor.theme.degradeEnBiais
import java.time.ZoneId

/*
 * ===== Conversations (croquis 205) =====
 * La dernière conversation, ses derniers mots ; « Reprendre » l'ouvre en entier. À côté, les autres, par jour. L'appui long
 * donne le menu d'un fil (renommer, supprimer), comme avant.
 */

/** Une réponse d'Igor en quelques lignes : le gras reste, les autres signes de mise en forme s'en vont. */
internal fun motsSimples(texte: String): String = texte.lineSequence()
    .filter { !it.trimStart().startsWith("```") && !Regex("^\\s*\\|?[\\s:|-]+\\|?\\s*$").matches(it) }
    .map { it.trim().replace(Regex("^#+\\s+"), "").replace(Regex("^[-*]\\s+"), "• ").replace(Regex("!?\\[([^\\]]*)\\]\\([^)]*\\)"), "$1").replace("`", "") }
    .filter { it.isNotEmpty() }.joinToString("\n").trim()

private const val MONTRES = 12

@Composable
fun PageConversations(e: FilsEtat, dernier: Fil?, a: FilsActions, maintenant: Long, zone: ZoneId) {
    var loupe by rememberSaveable { mutableStateOf(false) }
    var tous by rememberSaveable { mutableStateOf(false) }
    val cherche = e.recherche.isNotBlank() || e.filtre != FiltreFils.TOUS
    val groupes = e.groupes(maintenant, zone)
    val une = if (cherche) null else e.fils?.maxByOrNull { it.maj }
    PageObjet(objet = {
        when {
            e.fils == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, a.onActualiser) }
            e.fils == null -> CarteFeuille { Text("Lecture…", style = mots(26, Tons.pale)) }
            une != null -> Derniere(une, dernier?.takeIf { it.id == une.id }, a)
            cherche -> CarteFeuille { groupes.sumOf { it.second.size }.let { n -> Phrase(if (e.recherche.isNotBlank()) "« ${e.recherche.trim()} »" else "Igor Code", if (n == 0) "Rien ne correspond" else if (n == 1) "Une conversation" else "$n conversations") } }
            else -> PageVide("Aucune conversation", "Une conversation se reprend quand on veut. Commencez-en une, ou partagez une photo vers Igor depuis une autre application.")
        }
    }) {
        if (loupe) ChampCreux(e.recherche, "Chercher dans les conversations", droite = { PictoTouche(Traits205.croix, "Fermer la recherche") { loupe = false; a.onRecherche("") } }) { a.onRecherche(it) }
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (e.fils != null && e.probleme != null) Text(e.probleme, style = mots(24, Tons.ambre))
        // « Aujourd'hui », puis « Avant » : les deux paquets du croquis.
        val jour = groupes.firstOrNull { it.first == "Aujourd'hui" }?.second.orEmpty().filter { it.id != une?.id }
        val avant = groupes.filter { it.first != "Aujourd'hui" }.flatMap { it.second }.filter { it.id != une?.id }
        if (jour.isNotEmpty()) Carte("Aujourd'hui") { jour.forEachIndexed { i, f -> LigneFil205(f, a, maintenant, zone, i == 0) } }
        if (avant.isNotEmpty()) Carte("Avant") { (if (tous || cherche) avant else avant.take(MONTRES)).forEachIndexed { i, f -> LigneFil205(f, a, maintenant, zone, i == 0) } }
        Discrets {
            Discret("Nouvelle conversation", onClick = a.onCreer)
            if (!tous && !cherche && avant.size > MONTRES) Discret("Toutes (${avant.size})") { tous = true }
            if (!loupe && !e.fils.isNullOrEmpty()) Discret("Chercher") { loupe = true }
            if (e.filtre == FiltreFils.CODE || e.fils.orEmpty().any { it.mode == ModeFil.CODE }) Discret(if (e.filtre == FiltreFils.CODE) "Toutes les conversations" else "Igor Code") { a.onFiltre(if (e.filtre == FiltreFils.CODE) FiltreFils.TOUS else FiltreFils.CODE) }
        }
    }
}

@Composable
private fun Derniere(f: FilResume, fil: Fil?, a: FilsActions) = Column(Modifier.fillMaxWidth()) {
    val moi = fil?.messages?.lastOrNull { it.deMoi }?.texte ?: f.titre
    val igor = if (f.enCours) null else fil?.messages?.lastOrNull { !it.deMoi }?.texte?.let(::motsSimples)?.ifEmpty { null } ?: f.extrait.ifBlank { null }
    Column(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, role = Role.Button) { a.onOuvre(f.id) }) {
        Box(Modifier.fillMaxWidth().padding(start = 80.u, bottom = 34.u), contentAlignment = Alignment.CenterEnd) {
            Text(moi, style = mots(27, Tons.clair, ligne = 1.42f), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.bulleMoi().padding(horizontal = 36.u, vertical = 24.u))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.u)) {
            Box(Modifier.size(44.u), contentAlignment = Alignment.Center) { OeilTrait(31.u, Tons.rouge) }
            Text(if (igor == null) buildAnnotatedString { append(if (f.enCours) "Igor écrit…" else "") } else enGras(igor), style = mots(27, if (f.enCours) Tons.ambre else Tons.doux, ligne = 1.42f), maxLines = 9, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
    }
    Pilules(Modifier.padding(top = 28.u)) {
        Pilule("Reprendre", ton = TonPilule.FORT) { a.onOuvre(f.id) }
        a.onRappeler?.let { r -> Pilule("Me le rappeler") { r(f) } }
    }
}

/** La bulle de la personne : du verre, un coin moins rond du côté de qui parle. */
private fun Modifier.bulleMoi(): Modifier = clip(BULLE).background(degradeEnBiais(145f, Color(0xFF3A3A3A), Color(0xFF2D2D2D)))
/** Aujourd'hui, l'heure (« 18:40 ») ; avant, le jour, comme partout. */
internal fun heureDuFil(t: Long, maintenant: Long, zone: ZoneId): String {
    val z = java.time.Instant.ofEpochMilli(t).atZone(zone)
    return if (z.toLocalDate() == java.time.Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()) "%02d:%02d".format(z.hour, z.minute) else Heures.court(t, maintenant, zone)
}
private val BULLE = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)

/** `**gras**` rendu en gras. */
private fun enGras(t: String) = buildAnnotatedString {
    t.split("**").forEachIndexed { i, x -> if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(x) } else append(x) }
}

@Composable
private fun LigneFil205(f: FilResume, a: FilsActions, maintenant: Long, zone: ZoneId, premiere: Boolean) {
    val sous = listOfNotNull(if (f.enCours) "Igor écrit…" else f.extrait.let(::motsSimples).replace("**", "").lineSequence().firstOrNull()?.ifBlank { null }, if (f.memoire == MemoireFil.SEULE) "mémoire à part" else null, f.projet?.nom).joinToString(" · ")
    LigneTouche(if (f.mode == ModeFil.CODE) Traits205.clavier else Traits205.bulle, f.titre, sous, heureDuFil(f.maj, maintenant, zone), if (f.enCours) Tons.ambre else Tons.gris, premiere, if (f.enCours) Tons.ambre else Tons.pale,
        onLong = { a.onMenu(f.id) }) { a.onOuvre(f.id) }
}

package work.igor.telephone.page205

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import work.igor.commun.coeur.LigneNote
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote
import work.igor.telephone.Haptics
import work.igor.voiture.ecrans.parler.BandeauDictee
import work.igor.telephone.coeur.FeuilleNote
import work.igor.telephone.coeur.Heures
import work.igor.telephone.coeur.NotesActions
import work.igor.telephone.coeur.NotesEtat
import work.igor.telephone.coeur.ResumeNote
import work.igor.telephone.coeur.VueDictee
import java.time.Instant
import java.time.ZoneId

/*
 * ===== Notes (croquis 205) =====
 * La note épinglée en grand (sinon la dernière modifiée), ses cases à cocher sur place ; à côté, « Dicter ou écrire » et
 * les autres notes. Une note s'ouvre en entier par-dessus ; l'appui long donne son menu, comme avant.
 */

/** « ce matin », « cet après-midi », « ce soir », « hier », « lundi », « le 3 déc. » : quand la note a changé. */
internal fun quandModifiee(t: Long, maintenant: Long, zone: ZoneId): String {
    val z = Instant.ofEpochMilli(t).atZone(zone); val n = Instant.ofEpochMilli(maintenant).atZone(zone)
    if (z.toLocalDate() == n.toLocalDate()) return if (z.hour < 12) "ce matin" else if (z.hour < 18) "cet après-midi" else "ce soir"
    val c = Heures.court(t, maintenant, zone)
    return if (c.firstOrNull()?.isDigit() == true) "le $c" else c
}

/** Le bout d'une ligne : un compte de cases « 9/14 », sinon quand la note a changé. */
internal fun boutDeNote(n: Note, maintenant: Long, zone: ZoneId): String {
    val (reste, tout) = LignesNote.compte(n.corps)
    return if (n.sorte == SorteNote.LISTE && tout > 0) "${tout - reste}/$tout" else Heures.court(n.modifiee, maintenant, zone)
}

/** Sous le titre : ce que dit la note, et ce qui la distingue (commune, en conflit, ouverte à Igor). */
internal fun sousDeNote(n: Note): String = buildList {
    val (reste, tout) = LignesNote.compte(n.corps)
    if (n.sorte == SorteNote.LISTE) add(if (tout == 0) "liste vide" else "${tout - reste} chose${if (tout - reste > 1) "s" else ""} sur $tout") else ResumeNote.apercu(n)?.let(::add)
    if (n.commune) add("commune")
    if (n.conflit) add("copie en conflit")
    if (n.local || n.igor != NiveauIgor.FERMEE) add(ResumeNote.igor(n))
}.joinToString(" · ")

private const val CASES_MONTREES = 8
private const val NOTES_MONTREES = 10

@Composable
fun PageNotes(e: NotesEtat, a: NotesActions, maintenant: Long, zone: ZoneId, dictee: VueDictee? = null) {
    val l = e.visibles()
    val cherche = e.recherche.isNotBlank()
    // La note en grand ne change pas pendant une recherche.
    val une = if (cherche) null else l.firstOrNull()
    var loupe by rememberSaveable { mutableStateOf(false) }
    var toutes by rememberSaveable { mutableStateOf(false) }
    PageObjet(
        objet = {
            when {
                e.notes == null && e.probleme != null -> CarteFeuille { Souci(e.probleme, a.onActualiser) }
                e.notes == null -> CarteFeuille { Text("Lecture…", style = mots(26, Tons.pale)) }
                une != null -> EnGrand(une, a, maintenant, zone)
                cherche && l.isEmpty() -> PageVide("Rien trouvé", "Aucune note ne contient « ${e.recherche.trim()} ».")
                cherche -> CarteFeuille { Phrase("« ${e.recherche.trim()} »", if (l.size == 1) "Une note trouvée" else "${l.size} notes trouvées") }
                else -> PageVide("Aucune note", "Écrivez une note ou commencez une liste de courses. Igor ne les lit que si vous le permettez, note par note.")
            }
        },
    ) {
        Saisie(e, a, loupe, dictee) { loupe = it; if (!it) a.onRecherche("") }
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        if (e.horsLigne) {
            val n = e.file.attente.size
            Text("Hors ligne : la copie du téléphone." + if (n > 0) " $n changement${if (n > 1) "s" else ""} en attente." else "", style = mots(24, Tons.ambre))
        }
        val autres = if (une == null) l else l.drop(1)
        if (autres.isNotEmpty()) Carte(if (cherche) "Trouvées" else "Récentes") {
            (if (toutes || cherche) autres else autres.take(NOTES_MONTREES)).forEachIndexed { i, n ->
                val bout = boutDeNote(n, maintenant, zone); val liste = n.sorte == SorteNote.LISTE
                LigneTouche(
                    if (liste) Traits205.coche else Traits205.notes, n.titre, sousDeNote(n), bout, if (liste) Tons.vert else Tons.gris, i == 0,
                    detailCouleur = if (n.conflit) Tons.ambre else Tons.pale, onLong = { a.onFeuille(FeuilleNote.Menu(n.id)) },
                ) { a.onOuvrir(n.id) }
            }
        }
        Discrets {
            if (!cherche && !toutes && autres.size > NOTES_MONTREES) Discret("Toutes les notes (${l.size})") { toutes = true }
            Discret("Nouvelle note") { a.onFeuille(FeuilleNote.Nouvelle(SorteNote.NOTE)) }
            Discret("Nouvelle liste") { a.onFeuille(FeuilleNote.Nouvelle(SorteNote.LISTE)) }
            if (!loupe && !e.notes.isNullOrEmpty()) Discret("Chercher") { loupe = true }
        }
    }
}

/** « Dicter ou écrire » : une note toute neuve. La loupe prend sa place le temps d'une recherche. */
@Composable
private fun Saisie(e: NotesEtat, a: NotesActions, loupe: Boolean, dictee: VueDictee?, onLoupe: (Boolean) -> Unit) = when {
    dictee != null && e.ouverte == null -> BandeauDictee(
        niveau = dictee.niveau, texte = dictee.texte, sur = dictee.sur, transcrit = dictee.transcrit, onFini = a.onFiniDictee, onAnnuler = a.onAnnulerDictee, reduit = dictee.reduit, modifier = Modifier.fillMaxWidth(),
    )
    loupe -> ChampCreux(e.recherche, "Chercher dans les notes", droite = { PictoTouche(Traits205.croix, "Fermer la recherche") { onLoupe(false) } }) { a.onRecherche(it) }
    else -> {
        val texte = if (e.ouverte == null) e.saisie else ""
        ChampCreux(texte, if (e.dictee && e.ouverte == null) "J'écoute…" else "Dicter ou écrire", onEntree = a.onAjouter, droite = {
            if (texte.isBlank()) PictoTouche(Traits205.micro, "Dicter", actif = !e.dictee, onClick = a.onDicter) else PictoTouche(Traits205.coche, "Garder cette note", Tons.vert, onClick = a.onAjouter)
        }) { a.onSaisie(it) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EnGrand(n: Note, a: NotesActions, maintenant: Long, zone: ZoneId) {
    val vue = LocalView.current
    CarteFeuille {
        Column(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onLongClick = { Haptics.long(vue); a.onFeuille(FeuilleNote.Menu(n.id)) }, hapticFeedbackEnabled = false) { a.onOuvrir(n.id) }) {
            val quoi = listOfNotNull(if (n.epinglee) "Épinglée" else null, "modifiée " + quandModifiee(n.modifiee, maintenant, zone), if (n.commune) "commune" else null, if (n.local || n.igor != NiveauIgor.FERMEE) ResumeNote.igor(n) else null)
            Text(quoi.joinToString(" · ").replaceFirstChar { it.uppercase() }, style = mots(23, Tons.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(n.titre, style = mots(50, Tons.clair, FontWeight.Light), modifier = Modifier.padding(top = 6.u, bottom = 12.u), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val lignes = LignesNote.decoupe(n.corps)
        val cases = lignes.filterIsInstance<LigneNote.Case>()
        if (cases.isNotEmpty()) cases.take(CASES_MONTREES).forEach { c -> CaseACocher(c.texte, c.cochee) { a.onCaseDe(n.id, c.ligne) } }
        else {
            val texte = lignes.mapNotNull { x -> when (x) { is LigneNote.Texte -> x.texte; is LigneNote.Puce -> "•  " + x.texte; is LigneNote.Titre -> x.texte.takeIf { it != n.titre }; else -> null } }
            Text(if (texte.isEmpty()) if (n.sorte == SorteNote.LISTE) "Liste vide" else "Rien d'autre que le titre" else texte.joinToString("\n"), style = mots(27, if (texte.isEmpty()) Tons.pale else Tons.doux, ligne = 1.42f), maxLines = 9, overflow = TextOverflow.Ellipsis)
        }
        if (cases.size > CASES_MONTREES) Box(Modifier.padding(top = 8.u)) { Discret("et ${cases.size - CASES_MONTREES} autres") { a.onOuvrir(n.id) } }
    }
}

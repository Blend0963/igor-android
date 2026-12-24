package work.igor.telephone.coeur

import work.igor.theme.ListeSansCouper
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import work.igor.theme.defileEnLigne
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.coeur.ChoixModele
import work.igor.commun.coeur.EffortFil
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.LibelleModele
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.RenduFil
import work.igor.telephone.Eye
import work.igor.voiture.ecrans.parler.BandeauDictee
import work.igor.telephone.IgorColors
import java.time.ZoneId

/* Les fils, version téléphone (croquis 70, écrans 10 à 17) : la liste, un fil ouvert, les feuilles. */

class FilsActions(
    val onRetour: () -> Unit = {},
    val onRecherche: (String) -> Unit = {},
    val onFiltre: (FiltreFils) -> Unit = {},
    val onOuvre: (String) -> Unit = {},
    val onMenu: (String) -> Unit = {},
    val onCreer: () -> Unit = {},
    val onFeuille: (FeuilleFils?) -> Unit = {},
    val onCommencer: () -> Unit = {},
    val onRenommer: () -> Unit = {},
    val onSupprimer: () -> Unit = {},
    val onActualiser: () -> Unit = {},
    /** « Me le rappeler » : null si cet appareil n'a pas les rappels. */
    val onRappeler: ((FilResume) -> Unit)? = null,
    val onRappel: (String, Long) -> Unit = { _, _ -> },
)

@Composable
fun FilsListeVue(
    e: FilsEtat, a: FilsActions, maintenant: Long, zone: ZoneId,
    /** Le propriétaire : Igor Code se propose. */
    proprietaire: Boolean,
    onglets: @Composable () -> Unit = {},
    /** Le dernier fil, ses messages lus (croquis 205) ; null : pas encore. */
    dernier: Fil? = null,
) {
    // Le téléphone (croquis 205) : la page du socle, les mêmes feuilles.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageConversations(e, dernier, a, maintenant, zone)
        e.feuille?.let { FeuilleDesFils(it, e, a, proprietaire) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        PageCoeur {
            EnteteCoeur("Fils", a.onRetour)
            onglets()
            Champ(e.recherche, a.onRecherche, "Rechercher dans les fils…", Modifier.padding(horizontal = 16.dp).padding(top = 10.dp))
            Pastilles(listOf("Tous" to (e.filtre == FiltreFils.TOUS), "Igor Code" to (e.filtre == FiltreFils.CODE))) { a.onFiltre(if (it == 0) FiltreFils.TOUS else FiltreFils.CODE) }
            Dit(e.dit)
            val groupes = e.groupes(maintenant, zone)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    e.probleme != null && e.fils == null -> Column(Modifier.padding(16.dp)) {
                        Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    e.fils == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    groupes.isEmpty() && e.recherche.isBlank() && e.filtre == FiltreFils.TOUS -> Vide("Aucun fil pour le moment",
                        "Un fil est une conversation qu'on reprend quand on veut. Commencez-en un, ou partagez une photo vers Igor depuis une autre application.")
                    groupes.isEmpty() -> Text("Rien ne correspond.", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    else -> ListeSansCouper(modifier = Modifier.fillMaxSize()) {
                        groupes.forEach { (titre, l) ->
                            item(key = "t-$titre") { Section(titre) }
                            items(l, key = { it.id }) { f -> LigneFil(f, maintenant, zone, { a.onOuvre(f.id) }, { a.onMenu(f.id) }) }
                        }
                    }
                }
            }
            BoutonPouce("Nouveau fil", a.onCreer)
        }
        e.feuille?.let { FeuilleDesFils(it, e, a, proprietaire) }
    }
}

@Composable
private fun LigneFil(f: FilResume, maintenant: Long, zone: ZoneId, onOuvre: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOuvre).padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (f.enCours) Text("•••  ", style = txt.copy(color = IgorColors.ambre, fontSize = 13.sp))
                if (f.mode == ModeFil.CODE) Text("‹›  ", style = txt.copy(color = IgorColors.pale, fontSize = 13.sp))
                Text(f.titre, style = txt.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val sous = buildList {
                add(if (f.enCours) "Igor écrit…" else Heures.court(f.maj, maintenant, zone))
                if (f.memoire == MemoireFil.SEULE) add("fil seul")
                f.projet?.let { add(it.nom) }
            }.filter { it.isNotEmpty() }
            Text(sous.joinToString(" · "), style = txt.copy(fontSize = 12.sp, color = if (f.enCours) IgorColors.ambre else IgorColors.sourd), maxLines = 1)
        }
        Text("⋮", style = txt.copy(fontSize = 18.sp, color = IgorColors.sourd),
            modifier = Modifier.semantics { contentDescription = "Menu du fil" }.clickable(role = Role.Button, onClick = onMenu).padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun FeuilleDesFils(f: FeuilleFils, e: FilsEtat, a: FilsActions, proprietaire: Boolean) {
    val ferme = { a.onFeuille(null) }
    Feuille(ferme) {
        when (f) {
            is FeuilleFils.Creer -> {
                TitreFeuille("Nouveau fil")
                Etiquette("Nom")
                Champ(f.titre, { a.onFeuille(f.copy(titre = it)) }, "Facultatif")
                Etiquette("Mémoire")
                ChoixMemoire("Mémoire du fil seul", "Rien n'entre, rien ne sort. Effacée avec le fil.", f.memoire == MemoireFil.SEULE) { a.onFeuille(f.copy(memoire = MemoireFil.SEULE)) }
                if (proprietaire) ChoixMemoire("Mémoire partagée", "Igor se sert de ce qu'il sait de vous, et retient ce que vous dites ici.", f.memoire == MemoireFil.PARTAGEE) { a.onFeuille(f.copy(memoire = MemoireFil.PARTAGEE)) }
                Text("La mémoire se choisit maintenant et ne change plus.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
                if (proprietaire) {
                    Etiquette("Façon de répondre")
                    Case("Igor Code", f.code, "Commandes dans la Sandbox, invite et modèle propres.") { a.onFeuille(f.copy(code = !f.code)) }
                }
                DeuxBoutons("Annuler", ferme, "Commencer", a.onCommencer, droiteActif = !e.occupe)
            }
            is FeuilleFils.Menu -> {
                val fil = e.fil(f.id)
                TitreFeuille(fil?.titre ?: "Ce fil")
                Spacer(Modifier.height(8.dp))
                LigneMenu("Renommer") { a.onFeuille(FeuilleFils.Renommer(f.id, fil?.titre ?: "")) }
                LigneMenu("Supprimer le fil…", danger = true) { a.onFeuille(FeuilleFils.Supprimer(f.id)) }
            }
            is FeuilleFils.Rappel -> {
                val maintenant = System.currentTimeMillis(); val zone = ZoneId.systemDefault()
                TitreFeuille("Me le rappeler", "« ${e.fil(f.id)?.titre ?: "Cette conversation"} » : vos téléphones sonneront.")
                Spacer(Modifier.height(6.dp))
                RappelDeNote.choix(maintenant, zone).forEach { c ->
                    RappelDeNote.quand(c, maintenant, zone)?.let { t -> LigneMenu(c.titre, sous = java.time.Instant.ofEpochMilli(t).atZone(zone).let { z -> "%02d:%02d".format(z.hour, z.minute) }) { a.onRappel(f.id, t) } }
                }
            }
            is FeuilleFils.Renommer -> {
                TitreFeuille("Renommer", "Le nom se voit dans la liste, ici et sur vos autres écrans. Laissez vide : Igor le choisit.")
                Spacer(Modifier.height(10.dp))
                Champ(f.texte, { a.onFeuille(f.copy(texte = it.take(120))) }, "Nom du fil")
                DeuxBoutons("Annuler", ferme, if (f.texte.isBlank()) "Laisser Igor choisir" else "Renommer", a.onRenommer, droiteActif = !e.occupe)
            }
            is FeuilleFils.Supprimer -> {
                val fil = e.fil(f.id)
                TitreFeuille("Supprimer « ${fil?.titre ?: "ce fil"} » ?",
                    if (fil?.memoire == MemoireFil.SEULE) "Ses messages et sa mémoire seront effacés. Cela ne se défait pas." else "Ses messages seront effacés. Ce qu'Igor a retenu reste dans sa mémoire.")
                DeuxBoutons("Garder", ferme, "Supprimer", a.onSupprimer, SorteBouton.DANGER, !e.occupe)
            }
        }
    }
}

@Composable
private fun ChoixMemoire(titre: String, sous: String, oui: Boolean, onClick: () -> Unit) {
    Column(Modifier.padding(vertical = 3.dp).fillMaxWidth().verre(12.dp)
        .border(1.dp, if (oui) IgorColors.texte else IgorColors.trait, RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton, onClick = onClick).padding(12.dp)) {
        Text((if (oui) "◉  " else "○  ") + titre, style = txt.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (titre.contains("seul")) IgorColors.ambre else IgorColors.texte))
        Text(sous, style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
internal fun LigneMenu(t: String, danger: Boolean = false, sous: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t, style = txt.copy(fontSize = 15.sp, color = if (danger) IgorColors.rouge else IgorColors.texte), modifier = Modifier.weight(1f))
        sous?.let { Text(it, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd)) }
    }
}

// ── Un fil ouvert ────────────────────────────────────────────────────────────

class FilActions(
    val onRetour: () -> Unit = {},
    val onTape: (String) -> Unit = {},
    val onEnvoyer: () -> Unit = {},
    val onArreter: () -> Unit = {},
    val onPhoto: (() -> Unit)? = null,
    val onFichier: (() -> Unit)? = null,
    val onDicter: (() -> Unit)? = null,
    val onOuvreMedia: ((String) -> Unit)? = null,
    val onRetireFichier: (Int) -> Unit = {},
    val onRetireFile: (Int) -> Unit = {},
    val onRetireImage: (Int) -> Unit = {},
    val onCopier: (String) -> Unit = {},
    val onLire: ((String) -> Unit)? = null,
    val onReprendre: () -> Unit = {},
    val onMenu: () -> Unit = {},
    /** La réponse à un sondage d'Igor (croquis 77) : un message ordinaire, envoyé tout de suite. */
    val onRepondreSondage: (String) -> Unit = {},
    /** « Autre… » d'un sondage : « question : » dans la saisie, sans envoyer. */
    val onPreRemplir: (String) -> Unit = {},
    /** La dictée (demande 13) : « Fini » (le texte final arrive) et « Annuler » (rien n'est gardé). */
    val onFiniDictee: () -> Unit = {},
    val onAnnulerDictee: () -> Unit = {},
    /** Les boutons des pièces d'Igor (coeur/pieces/). */
    val pieces: work.igor.telephone.coeur.pieces.ActionsPieces = work.igor.telephone.coeur.pieces.ActionsPieces(),
)

@Composable
fun FilVue(e: FilEtat, a: FilActions, maintenant: Long, zone: ZoneId, lecture: String? = null, dictee: VueDictee? = null) {
    PageCoeur {
        val f = e.fil
        BarreRetour(f?.titre ?: "Fil", a.onRetour, sous = f?.let { {
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (it.memoire == MemoireFil.SEULE) Pastille("Mémoire du fil seul", false, IgorColors.ambre) else Pastille("Mémoire partagée", false, IgorColors.pale)
                if (it.mode == ModeFil.CODE) Pastille("Igor Code", false, IgorColors.pale)
                it.projet?.let { p -> Pastille(p.nom, false, IgorColors.pale) }
                it.modele?.let { m -> Pastille(LibelleModele.de(m), false, IgorColors.pale) }
                it.effort?.let { r -> Pastille("Réflexion : ${r.libelle.lowercase()}", false, IgorColors.pale) }
            }
        } }) {
            Text("⋮", style = txt.copy(fontSize = 20.sp, color = IgorColors.pale),
                modifier = Modifier.semantics { contentDescription = "Menu du fil" }.clickable(role = Role.Button, onClick = a.onMenu).padding(horizontal = 12.dp, vertical = 4.dp))
        }
        val liste = rememberLazyListState(0, work.igor.theme.DefilementDeDepart.px)
        val n = (f?.messages?.size ?: 0) + if (e.enCours) 1 else 0
        LaunchedEffect(n, e.partiel.length / 200) { if (n > 0) liste.animateScrollToItem(n - 1) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                f == null && e.probleme != null -> Text(e.probleme, style = txt.copy(color = IgorColors.ambre), modifier = Modifier.padding(18.dp))
                f == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                f.messages.isEmpty() && !e.enCours -> Vide("Que puis-je faire pour vous ?",
                    if (f.memoire == MemoireFil.SEULE) "Ce fil a sa propre mémoire : il ne sait rien de vous, et ce que vous dites ici y reste." else "Ce fil partage la mémoire d'Igor.")
                else -> ListeSansCouper(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp), state = liste, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Spacer(Modifier.height(4.dp)) }
                    itemsIndexed(f.messages) { i, m ->
                        Message(m, zone, a, lecture, SondagesFil(RenduFil.sondageActif(f.messages, i, e.enCours), RenduFil.reponseApres(f.messages, i), a.onRepondreSondage, a.onPreRemplir), RenduFil.sondageActif(f.messages, i, e.enCours))
                    }
                    if (e.enCours) item { EnTravail(e, a) }
                }
            }
        }
        e.erreur?.let { err ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth().verre(12.dp)
                .border(1.dp, IgorColors.rouge.copy(alpha = 0.5f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (e.coupe) "La réponse s'est arrêtée en route. $err" else "$err Le message n'est pas parti : il est resté dans la saisie.",
                    style = txt.copy(fontSize = 13.sp, color = IgorColors.texte), modifier = Modifier.weight(1f))
                if (e.coupe) Text("Reprendre", style = txt.copy(fontSize = 13.sp, color = IgorColors.texte, fontWeight = FontWeight.Medium),
                    modifier = Modifier.clickable(role = Role.Button, onClick = a.onReprendre).padding(start = 10.dp))
            }
        }
        e.dit?.let { Dit(it) }
        Saisie(e, a, dictee)
    }
}

@Composable
private fun Message(m: MessageFil, zone: ZoneId, a: FilActions, lecture: String?, sondages: SondagesFil, dernier: Boolean = false) {
    if (m.deMoi) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (m.dictee) Text("🎤 ", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
                if (m.pieces.isNotEmpty()) Text(m.pieces.joinToString(" · ") { "📎 ${it.nom}" }.take(120), style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
            }
            if (m.pieces.isNotEmpty()) Spacer(Modifier.height(3.dp))
            Text(m.texte, style = txt.copy(fontSize = 15.sp, lineHeight = 21.sp),
                modifier = Modifier.widthIn(max = 300.dp).verre(16.dp).padding(horizontal = 14.dp, vertical = 10.dp))
        }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Eye(12.dp)
            Text("  Igor" + (if (m.a > 0) " · " + java.time.Instant.ofEpochMilli(m.a).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) } else ""), style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        }
        // Toutes les actions d'Igor pour ce message, inscrites sous son nom, comme le fil d'un agent.
        if (m.etapes.isNotEmpty()) Column(Modifier.padding(top = 3.dp)) {
            m.etapes.forEach { s ->
                Text("·  " + s.resume.ifBlank { s.outil }, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
        RenduRiche(remember(m.texte) { RenduFil.blocs(m.texte) }, a.onCopier, sondages, Modifier.padding(top = 4.dp), a.onOuvreMedia)
        m.composition?.let { work.igor.telephone.coeur.pieces.CompositionIgor(it, dernier, a.pieces, Modifier.padding(top = 8.dp)) }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Copier", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), modifier = Modifier.clickable(role = Role.Button) { a.onCopier(m.texte) }.padding(vertical = 4.dp))
            a.onLire?.let { lire ->
                val enLecture = lecture == m.texte
                Text(if (enLecture) "Arrêter la lecture" else "Lire à voix haute", style = txt.copy(fontSize = 12.sp, color = if (enLecture) IgorColors.ambre else IgorColors.pale),
                    modifier = Modifier.clickable(role = Role.Button) { lire(m.texte) }.padding(vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun EnTravail(e: FilEtat, a: FilActions) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(RoundedCornerShape(6.dp)).background(IgorColors.ambre))
            Text("  " + (e.etat?.take(80) ?: if (e.etapes.isEmpty()) "Igor réfléchit…" else "Igor travaille…"), style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre))
        }
        e.etapes.forEachIndexed { i, s ->
            val derniere = i == e.etapes.lastIndex && e.partiel.isEmpty()
            Text((if (derniere) "⋯  " else "✓  ") + s.resume.ifBlank { s.outil },
                style = txt.copy(fontSize = 13.sp, color = if (derniere) IgorColors.texte else IgorColors.sourd), modifier = Modifier.padding(start = 4.dp, top = 3.dp))
        }
        if (e.partiel.isNotEmpty()) RenduRiche(remember(e.partiel) { RenduFil.blocs(e.partiel) }, a.onCopier, modifier = Modifier.padding(top = 6.dp), onOuvreMedia = a.onOuvreMedia)
    }
}

@Composable
private fun Saisie(e: FilEtat, a: FilActions, dictee: VueDictee?) {
    // La dictée (demande 13) : le bandeau prend la place de la saisie ; le texte dicté s'y ajoutera, sans partir seul.
    if (dictee != null) {
        BandeauDictee(
            niveau = dictee.niveau, texte = dictee.texte, sur = dictee.sur, transcrit = dictee.transcrit,
            onFini = a.onFiniDictee, onAnnuler = a.onAnnulerDictee, reduit = dictee.reduit,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
        return
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().verre(18.dp).padding(10.dp)) {
        if (e.fichiers.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp).defileEnLigne(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.fichiers.forEachIndexed { i, f ->
                Text("📎 ${f.nom} · ${(f.octets.size + 1023) / 1024} Ko  ×", style = txt.copy(fontSize = 12.sp),
                    modifier = Modifier.semantics { contentDescription = "Retirer ${f.nom}" }.verre(10.dp)
                        .clickable(role = Role.Button) { a.onRetireFichier(i) }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }
        if (e.file.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp).defileEnLigne(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.file.forEachIndexed { i, en ->
                Text("⏳ ${en.texte}  ×", style = txt.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { contentDescription = "Retirer le message en attente" }.verre(10.dp)
                        .clickable(role = Role.Button) { a.onRetireFile(i) }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }
        if (e.images.isNotEmpty()) Row(Modifier.padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.images.forEachIndexed { i, im ->
                Text("Image ${i + 1} · ${(im.octets.size + 1023) / 1024} Ko  ×", style = txt.copy(fontSize = 12.sp),
                    modifier = Modifier.semantics { contentDescription = "Retirer l'image ${i + 1}" }.verre(10.dp)
                        .clickable(role = Role.Button) { a.onRetireImage(i) }.padding(horizontal = 9.dp, vertical = 5.dp))
            }
        }
        // Le texte posé de dehors (« Autre… » d'un sondage, un message rendu) met le curseur à la fin.
        var champ by remember { mutableStateOf(TextFieldValue(e.saisie, TextRange(e.saisie.length))) }
        val valeur = if (champ.text == e.saisie) champ else TextFieldValue(e.saisie, TextRange(e.saisie.length))
        val focus = remember { FocusRequester() }
        LaunchedEffect(e.saisieDemandee) { if (e.saisieDemandee > 0) runCatching { focus.requestFocus() } }
        BasicTextField(
            value = valeur, onValueChange = { champ = it; a.onTape(it.text) }, maxLines = 6,
            textStyle = txt.copy(fontSize = 16.sp), cursorBrush = SolidColor(IgorColors.texte),
            decorationBox = { inner ->
                if (e.saisie.isEmpty()) Text(
                    when { e.dicteeEnCours -> "Je transcris…"; e.enCours -> "Igor travaille…"; else -> "Écrivez à Igor…" },
                    style = txt.copy(color = IgorColors.sourd, fontSize = 15.sp))
                inner()
            },
            modifier = Modifier.fillMaxWidth().focusRequester(focus).padding(horizontal = 4.dp, vertical = 6.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (a.onPhoto != null || a.onFichier != null) PlusMenu(a)
            Spacer(Modifier.weight(1f))
            a.onDicter?.let { dicter -> BoutonMicro(e.dicteeEnCours, dicter); Spacer(Modifier.width(6.dp)) }
            if (e.enCours) {
                Box(Modifier.semantics { contentDescription = "Arrêter Igor" }.size(36.dp).clip(RoundedCornerShape(18.dp)).background(IgorColors.texte).clickable(role = Role.Button, onClick = a.onArreter), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(12.dp).background(IgorColors.fond))
                }
                Spacer(Modifier.width(6.dp))
            }
            val pret = e.saisie.isNotBlank() || e.images.isNotEmpty() || e.fichiers.isNotEmpty()
            Box(Modifier.semantics { contentDescription = "Envoyer" }.size(36.dp).clip(RoundedCornerShape(18.dp)).background(if (pret) IgorColors.texte else IgorColors.carte2)
                .clickable(enabled = pret, role = Role.Button, onClick = a.onEnvoyer), contentAlignment = Alignment.Center) {
                Text("↑", style = txt.copy(fontSize = 18.sp, color = if (pret) IgorColors.fond else IgorColors.sourd, fontWeight = FontWeight.Medium))
            }
        }
    }
}

/** Le « + » à gauche : au clic, prendre une photo ou joindre un fichier de tout type. */
@Composable
private fun PlusMenu(a: FilActions) {
    var ouvert by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.semantics { contentDescription = "Joindre" }.size(36.dp).verre(18.dp)
            .clickable(role = Role.Button) { ouvert = true }, contentAlignment = Alignment.Center) {
            Icon(painterResource(work.igor.telephone.R.drawable.ic_plus), contentDescription = null, tint = IgorColors.texte, modifier = Modifier.size(20.dp))
        }
        // Dans la palette d'Igor (MenuIgor.kt) : sans elle, le menu de Material était blanc sous un texte crème.
        MenuDeroulantIgor(ouvert, { ouvert = false }) { EntreesPieces(a.onPhoto, a.onFichier) { ouvert = false } }
    }
}

/** Le micro à droite, à côté de l'envoi ; il pulse tant que la dictée se transcrit. */
@Composable
private fun BoutonMicro(enCours: Boolean, dicter: () -> Unit) {
    val pouls = rememberInfiniteTransition(label = "micro")
    val alpha by pouls.animateFloat(1f, 0.35f, infiniteRepeatable(tween(600), RepeatMode.Reverse), label = "microAlpha")
    Box(Modifier.semantics { contentDescription = "Dicter" }.size(36.dp)
        .clickable(enabled = !enCours, role = Role.Button, onClick = dicter), contentAlignment = Alignment.Center) {
        Icon(painterResource(work.igor.telephone.R.drawable.ic_micro), contentDescription = null,
            tint = if (enCours) IgorColors.ambre else IgorColors.texte,
            modifier = Modifier.size(20.dp).alpha(if (enCours) alpha else 1f))
    }
}

/** Le choix du modèle et de la réflexion d'un fil (propriétaire) : une ligne par modèle, puis la réflexion. */
@Composable
internal fun FeuilleModele(
    titre: String, choix: ChoixModele?, probleme: String?, modele: String?, effort: EffortFil?,
    onModele: (String?) -> Unit, onEffort: (EffortFil?) -> Unit, onFerme: () -> Unit,
) {
    Feuille(onFerme) {
        TitreFeuille(titre, "Pour ce fil seulement. « Par défaut » laisse Igor choisir.")
        probleme?.let { Text(it, style = txt.copy(color = IgorColors.ambre), modifier = Modifier.padding(top = 8.dp)) }
        Etiquette("Modèle")
        if (choix != null) choix.avec(modele).options.forEach { o ->
            LigneMenu((if (o.id == modele) "✓ " else "") + o.libelle) { onModele(o.id) }
        } else if (probleme == null) Text("Lecture des modèles…", style = txt.copy(color = IgorColors.sourd))
        Etiquette("Réflexion")
        LigneMenu((if (effort == null) "✓ " else "") + "Par défaut") { onEffort(null) }
        EffortFil.entries.forEach { r -> LigneMenu((if (r == effort) "✓ " else "") + r.libelle) { onEffort(r) } }
        Spacer(Modifier.height(10.dp))
    }
}

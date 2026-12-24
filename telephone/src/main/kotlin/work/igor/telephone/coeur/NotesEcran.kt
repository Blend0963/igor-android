package work.igor.telephone.coeur

import work.igor.theme.ListeSansCouper
import work.igor.theme.verre
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.coeur.LigneNote
import work.igor.commun.coeur.LignesNote
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote
import work.igor.telephone.IgorColors
import work.igor.voiture.ecrans.parler.BandeauDictee
import java.time.ZoneId

/* Les notes, version téléphone (croquis 92 : la liste et une note, la liste de courses, « Igor et cette note »). */

class NotesActions(
    val onRetour: () -> Unit = {},
    val onRecherche: (String) -> Unit = {},
    val onOuvrir: (String?) -> Unit = {},
    val onFeuille: (FeuilleNote?) -> Unit = {},
    val onCreer: () -> Unit = {},
    val onCase: (Int) -> Unit = {},
    val onSaisie: (String) -> Unit = {},
    val onAjouter: () -> Unit = {},
    val onDicter: () -> Unit = {},
    val onViderPanier: () -> Unit = {},
    val onEcouter: () -> Unit = {},
    val onModifier: () -> Unit = {},
    /** « Copier le texte » : le Markdown de la note dans le presse-papiers. */
    val onCopier: (String) -> Unit = {},
    val onEdition: (String) -> Unit = {},
    /** Le champ « Titre » de l'écriture. */
    val onTitreEdition: (String) -> Unit = {},
    val onEnregistrer: () -> Unit = {},
    val onAnnulerEdition: () -> Unit = {},
    val onIgor: (NiveauIgor) -> Unit = {},
    val onLocal: (Boolean) -> Unit = {},
    val onEpingler: (String) -> Unit = {},
    val onSupprimer: () -> Unit = {},
    val onActualiser: () -> Unit = {},
    /** La dictée (demande 13) : « Fini » et « Annuler ». */
    val onFiniDictee: () -> Unit = {},
    val onAnnulerDictee: () -> Unit = {},
    /** Cocher une case d'une note qui n'est pas ouverte (la note en grand du téléphone). */
    val onCaseDe: (String, Int) -> Unit = { _, _ -> },
    /** « Me le rappeler » : le rappel part (feuille [FeuilleNote.Rappel]). */
    val onRappeler: () -> Unit = {},
)

@Composable
fun NotesVue(e: NotesEtat, a: NotesActions, maintenant: Long, zone: ZoneId, lecture: Boolean = false, onglets: @Composable () -> Unit = {}, dictee: VueDictee? = null) {
    // Le téléphone (croquis 205) : la page du socle, et la note ouverte en entier par-dessus.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageNotes(e, a, maintenant, zone, dictee)
        e.courante?.let { n -> work.igor.telephone.page205.ParDessus(plein = true) { work.igor.telephone.page205.EcranEntier { UneNote(n, e, a, lecture, dictee) } } }
        e.feuille?.let { FeuilleDesNotes(it, e, a, maintenant, zone) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        val n = e.courante
        if (n == null) ListeDesNotes(e, a, maintenant, zone, onglets) else UneNote(n, e, a, lecture, dictee)
        e.feuille?.let { FeuilleDesNotes(it, e, a, maintenant, zone) }
    }
}

@Composable
private fun HorsLigne(e: NotesEtat) {
    if (!e.horsLigne) return
    val n = e.file.attente.size
    Text("Hors ligne : la copie du téléphone." + if (n > 0) " $n changement${if (n > 1) "s" else ""} en attente." else "",
        style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(horizontal = MARGE, vertical = 4.dp))
}

@Composable
private fun ListeDesNotes(e: NotesEtat, a: NotesActions, maintenant: Long, zone: ZoneId, onglets: @Composable () -> Unit) {
    PageCoeur {
        EnteteCoeur("Notes", a.onRetour)
        onglets()
        Box(Modifier.padding(horizontal = MARGE).padding(top = 8.dp)) { Champ(e.recherche, a.onRecherche, "Chercher dans les notes") }
        HorsLigne(e)
        Dit(e.dit)
        val l = e.visibles()
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                e.notes == null && e.probleme != null -> Column(Modifier.padding(16.dp)) {
                    Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                    Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                }
                e.notes == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                l.isEmpty() && e.recherche.isNotBlank() -> Vide("Rien trouvé", "Aucune note ne contient « ${e.recherche.trim()} ».")
                l.isEmpty() -> Vide("Aucune note", "Écrivez une note ou commencez une liste de courses. Igor ne les lit que si vous le permettez, note par note.")
                else -> ListeSansCouper(modifier = Modifier.fillMaxSize()) {
                    val (epinglees, autres) = l.partition { it.epinglee }
                    if (epinglees.isNotEmpty()) {
                        item(key = "t-ep") { Section("Épinglées") }
                        items(epinglees, key = { it.id }) { LigneDeNote(it, maintenant, zone) { a.onOuvrir(it.id) } }
                    }
                    if (autres.isNotEmpty()) {
                        if (epinglees.isNotEmpty()) item(key = "t-au") { Section("Les autres") }
                        items(autres, key = { it.id }) { LigneDeNote(it, maintenant, zone) { a.onOuvrir(it.id) } }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = MARGE).padding(top = 12.dp, bottom = sousLePouce()), horizontalArrangement = Arrangement.spacedBy(ECART)) {
            Bouton("Note", { a.onFeuille(FeuilleNote.Nouvelle(SorteNote.NOTE)) }, Modifier.weight(1f), SorteBouton.PRINCIPAL, picto = "plus")
            Bouton("Liste", { a.onFeuille(FeuilleNote.Nouvelle(SorteNote.LISTE)) }, Modifier.weight(1f), picto = "plus")
        }
    }
}

@Composable
private fun LigneDeNote(n: Note, maintenant: Long, zone: ZoneId, onClick: () -> Unit) {
    Carte(onClick, bord = if (n.conflit) IgorColors.ambre.copy(alpha = 0.5f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (n.sorte == SorteNote.LISTE) Text("☐ ", style = txt.copy(fontSize = 14.sp, color = IgorColors.pale))
                    Text(n.titre, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                ResumeNote.sous(n).takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = txt.copy(fontSize = 12.sp, color = if (n.conflit) IgorColors.ambre else IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(Heures.court(n.modifiee, maintenant, zone) + "  ·  " + ResumeNote.igor(n), style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
            }
            OeilNote(n)
        }
    }
}

/** L'œil de la note : plein si Igor peut la lire, barré (gris) si elle lui est fermée. */
@Composable
private fun OeilNote(n: Note, taille: Int = 22) {
    val ouvert = !n.local && n.igor != NiveauIgor.FERMEE
    Box(Modifier.size(taille.dp).clip(RoundedCornerShape(50)).border(2.dp, if (ouvert) IgorColors.rouge else IgorColors.sourd, RoundedCornerShape(50))
        .semantics { contentDescription = ResumeNote.igor(n) }, contentAlignment = Alignment.Center) {
        if (ouvert) Box(Modifier.size((taille / 3).dp).clip(RoundedCornerShape(50)).background(IgorColors.rouge))
        else Box(Modifier.width((taille - 6).dp).height(2.dp).background(IgorColors.sourd))
    }
}

@Composable
private fun UneNote(n: Note, e: NotesEtat, a: NotesActions, lecture: Boolean, dictee: VueDictee?) {
    PageCoeur {
        // Croquis 172, planche A : « ‹ Notes », à droite ce qu'Igor peut en faire (le toucher ouvre ce choix) et le menu ;
        // dessous, l'œil et le titre de la note.
        EnteteCoeur(n.titre, { a.onOuvrir(null) }, retour = "Notes") {
            Row(Modifier.weight(1f, fill = false).cible48(30.dp).clickable(role = Role.Button) { a.onFeuille(FeuilleNote.Igor(n.id)) }, verticalAlignment = Alignment.CenterVertically) {
                Text((if (n.commune) "commune · " else "") + ResumeNote.enTete(n), style = txt.copy(fontSize = 12.5.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
            }
            Box(Modifier.semantics { contentDescription = "Menu de la note" }.cible48(30.dp).clickable(role = Role.Button) { a.onFeuille(FeuilleNote.Menu(n.id)) }.padding(start = 12.dp),
                contentAlignment = Alignment.Center) { Text("⋯", style = txt.copy(fontSize = 20.sp, color = IgorColors.pale)) }
        }
        HorsLigne(e)
        Dit(e.dit)
        if (e.edition != null) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = MARGE)) {
                Champ(e.titreEdition, a.onTitreEdition, "Titre (facultatif)")
                Text(INDICATION_TITRE, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                Champ(e.edition, a.onEdition, "Votre texte, des cases - [ ] à cocher…", lignes = 10)
                Text("Markdown : ## sous-titre, - puce, - [ ] case à cocher.", style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 6.dp))
                DeuxBoutons("Annuler", a.onAnnulerEdition, "Enregistrer", a.onEnregistrer, droiteActif = !e.occupe)
            }
            return@PageCoeur
        }
        val lignes = LignesNote.decoupe(n.corps).let { l ->
            // Le titre est déjà en haut : la première ligne « # … » n'est pas répétée.
            val i = l.indexOfFirst { it != LigneNote.Vide }
            if (i >= 0 && (l[i] as? LigneNote.Titre)?.texte == n.titre) l.filterIndexed { j, _ -> j != i } else l
        }
        val liste = n.sorte == SorteNote.LISTE
        // Le texte se sélectionne (appui long) pour être copié ; les cases restent à toucher. Une liste tient dans une carte.
        Column(Modifier.weight(1f).fillMaxWidth()) {
        androidx.compose.foundation.text.selection.SelectionContainer(Modifier.weight(1f, fill = false).fillMaxWidth().padding(horizontal = MARGE)
            .then(if (liste) Modifier.verre(RAYON).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp) else Modifier)) {
            ListeSansCouper(modifier = Modifier.fillMaxWidth()) {
                val debut = lignes.indexOfFirst { it != LigneNote.Vide }
                itemsIndexed(lignes) { i, l -> LigneDuTexte(l, liste, a.onCase, premiere = i == debut) }
                if (liste && LignesNote.compte(n.corps).second == 0) item { Vide("Liste vide", "Écrivez ou dictez ce qu'il faut : « deux litres de lait et du pain ».") }
            }
        }
        // Écouter, et ce qui va avec la note : vider le panier d'une liste, modifier un texte.
        val (reste, tout) = LignesNote.compte(n.corps)
        RangBoutons(Modifier.padding(horizontal = MARGE).padding(top = 12.dp)) {
            Bouton(if (lecture) "Arrêter" else "Écouter", a.onEcouter, Modifier.weight(1f), picto = if (lecture) "stop" else "volume-high")
            if (liste && tout > reste) Bouton("Vider le panier (${tout - reste})", a.onViderPanier, Modifier.weight(1f))
            if (!liste) Bouton("Modifier", a.onModifier, Modifier.weight(1f))
        }
        }
        if (liste && dictee != null) {
            // La dictée (demande 13) : le bandeau prend la place de la saisie ; le texte s'y ajoutera, sans rien ajouter seul.
            BandeauDictee(
                niveau = dictee.niveau, texte = dictee.texte, sur = dictee.sur, transcrit = dictee.transcrit,
                onFini = a.onFiniDictee, onAnnuler = a.onAnnulerDictee, reduit = dictee.reduit,
                modifier = Modifier.padding(horizontal = 14.dp).padding(top = 6.dp, bottom = 16.dp),
            )
        } else if (liste) {
            // La barre du bas : « + » ajoute ce qui est écrit, le micro dicte.
            Row(Modifier.padding(horizontal = 14.dp).padding(top = 10.dp, bottom = 16.dp).fillMaxWidth().height(58.dp).verre(29.dp).padding(horizontal = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                val pret = e.saisie.isNotBlank() && !e.occupe
                // La pastille en relief de 42 n'est pas rognée par sa cible de 48 : ses deux ombres débordent, comme sur le croquis.
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(42.dp).verre(21.dp), contentAlignment = Alignment.Center) {
                        work.igor.telephone.MdiIcon("plus", if (pret) IgorColors.texte else IgorColors.pale, 20.dp)
                    }
                    Box(Modifier.matchParentSize().semantics { contentDescription = "Ajouter" }.clip(CircleShape).clickable(enabled = pret, role = Role.Button, onClick = a.onAjouter))
                }
                Spacer(Modifier.width(9.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = e.saisie, onValueChange = a.onSaisie, singleLine = true, textStyle = txt.copy(fontSize = 16.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(IgorColors.texte), modifier = Modifier.weight(1f),
                    decorationBox = { champ ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (e.saisie.isEmpty()) Text(if (e.dictee) "J'écoute…" else "Ajouter : lait, pain…", style = txt.copy(fontSize = 16.sp, color = IgorColors.pale), maxLines = 1)
                            champ()
                        }
                    },
                )
                Box(Modifier.size(48.dp).semantics { contentDescription = "Micro" }.clip(CircleShape).clickable(enabled = !e.dictee, role = Role.Button, onClick = a.onDicter), contentAlignment = Alignment.Center) {
                    work.igor.telephone.MdiIcon("microphone", if (e.dictee) IgorColors.sourd else IgorColors.pale, 22.dp)
                }
            }
        } else Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun LigneDuTexte(l: LigneNote, liste: Boolean, onCase: (Int) -> Unit, premiere: Boolean = false) {
    when (l) {
        // Croquis 172 : dans une liste, un sous-titre est un rayon, en étiquette.
        is LigneNote.Titre -> if (l.niveau <= 1) Text(l.texte, style = txt.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium), modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
            else EtiquetteCarte(l.texte, Modifier.padding(top = if (premiere) 0.dp else 14.dp))
        // Une case : vide, un carré au trait ; cochée, en vert discret, le texte barré au troisième niveau.
        is LigneNote.Case -> Row(Modifier.fillMaxWidth().heightIn(min = if (liste) 40.dp else 34.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox) { onCase(l.ligne) },
            verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp)).background(if (l.cochee) IgorColors.vert.copy(alpha = 0.18f) else Color.Transparent)
                .border(1.dp, if (l.cochee) IgorColors.vert.copy(alpha = 0.5f) else IgorColors.sourd, RoundedCornerShape(7.dp)), contentAlignment = Alignment.Center) {
                if (l.cochee) work.igor.telephone.MdiIcon("check", IgorColors.vert, 15.dp)
            }
            Spacer(Modifier.width(12.dp))
            Text(l.texte, style = txt.copy(fontSize = if (liste) 16.sp else 15.sp, color = if (l.cochee) IgorColors.sourd else IgorColors.texte,
                textDecoration = if (l.cochee) TextDecoration.LineThrough else null))
        }
        is LigneNote.Puce -> Text("•  " + l.texte, style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(vertical = 3.dp))
        is LigneNote.Texte -> Text(l.texte, style = txt.copy(fontSize = 15.sp), modifier = Modifier.padding(vertical = 3.dp))
        LigneNote.Vide -> Spacer(Modifier.height(if (liste) 0.dp else 8.dp))
    }
}

@Composable
private fun FeuilleDesNotes(f: FeuilleNote, e: NotesEtat, a: NotesActions, maintenant: Long, zone: ZoneId) {
    val ferme = { a.onFeuille(null) }
    Feuille(ferme) {
        when (f) {
            is FeuilleNote.Nouvelle -> {
                TitreFeuille(if (f.sorte == SorteNote.LISTE) "Nouvelle liste" else "Nouvelle note")
                Etiquette("Le titre (facultatif)")
                Champ(f.titre, { a.onFeuille(f.copy(titre = it.take(80))) }, if (f.sorte == SorteNote.LISTE) "Courses" else "Idées pour le week-end")
                Text(INDICATION_TITRE, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 4.dp))
                if (f.sorte == SorteNote.LISTE) {
                    Spacer(Modifier.height(8.dp))
                    Case("Liste de la maison", f.commune, "chacun la voit, la coche et la complète") { a.onFeuille(f.copy(commune = !f.commune)) }
                }
                Text("Fermée à Igor : vous pourrez la lui ouvrir ensuite.", style = txt.copy(fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 10.dp))
                DeuxBoutons("Annuler", ferme, "Créer", a.onCreer, droiteActif = !e.occupe)
            }
            is FeuilleNote.Igor -> {
                val n = e.note(f.id) ?: return@Feuille
                TitreFeuille("Igor et cette note", "Fermée par défaut. Vous choisissez note par note ; Igor n'efface ni ne réécrit jamais.")
                Spacer(Modifier.height(8.dp))
                NIVEAUX.forEach { (niveau, sous) -> Choix(niveau.nom, n.igor == niveau && !n.local, sous) { a.onIgor(niveau) } }
                Spacer(Modifier.height(10.dp))
                Case("Seulement le modèle local", n.local, "Igor en ligne ne la lit jamais ; il peut seulement y ajouter") { a.onLocal(!n.local) }
                Text("Une note lue par Igor ne lui apprend aucun souvenir, et il ne l'envoie nulle part sans vous le demander.",
                    style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
            }
            is FeuilleNote.Menu -> {
                val n = e.note(f.id)
                TitreFeuille(n?.titre ?: "Cette note", n?.let { ResumeNote.igor(it) })
                Spacer(Modifier.height(6.dp))
                LigneMenu(if (n?.epinglee == true) "Désépingler" else "Épingler") { a.onEpingler(f.id) }
                LigneMenu("Me le rappeler…") { a.onFeuille(FeuilleNote.Rappel(f.id, jour = java.time.Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate().plusDays(1))) }
                LigneMenu("Igor et cette note…") { a.onFeuille(FeuilleNote.Igor(f.id)) }
                LigneMenu("Copier le texte") { a.onCopier(f.id) }
                LigneMenu("Modifier le texte") { a.onModifier() }
                LigneMenu("Supprimer…", danger = true) { a.onFeuille(FeuilleNote.Supprimer(f.id)) }
            }
            is FeuilleNote.Rappel -> FeuilleRappelNote(f, e, a, ferme, maintenant, zone)
            is FeuilleNote.Supprimer -> {
                val n = e.note(f.id)
                TitreFeuille("Supprimer cette note ?", "« ${n?.titre ?: ""} » reste 30 jours dans la corbeille d'Igor.")
                DeuxBoutons("Garder", ferme, "Supprimer", a.onSupprimer, SorteBouton.DANGER, !e.occupe)
            }
        }
    }
}

/** « Me le rappeler » : dans 1 h, ce soir, demain matin, ou une date ; le rappel part par la page Rappels du site. */
@Composable
private fun FeuilleRappelNote(f: FeuilleNote.Rappel, e: NotesEtat, a: NotesActions, ferme: () -> Unit, maintenant: Long, zone: ZoneId) {
    val n = e.note(f.id)
    TitreFeuille("Me le rappeler", n?.let { "« ${RappelDeNote.texte(it)} » sonnera sur vos téléphones ; le rappel ouvre la note." })
    val choix = RappelDeNote.choix(maintenant, zone)
    Pastilles(choix.map { it.titre to (it == f.quand) }) { a.onFeuille(f.copy(quand = choix[it])) }
    if (f.quand == QuandNote.DATE) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("‹", style = txt.copy(fontSize = 22.sp), modifier = Modifier.semantics { contentDescription = "Jour d'avant" }
                .clickable(role = Role.Button) { a.onFeuille(f.copy(jour = f.jour.minusDays(1))) }.padding(horizontal = 10.dp))
            Text(f.jour.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.FRENCH)), style = txt.copy(fontSize = 15.sp),
                modifier = Modifier.width(120.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Text("›", style = txt.copy(fontSize = 22.sp), modifier = Modifier.semantics { contentDescription = "Jour d'après" }
                .clickable(role = Role.Button) { a.onFeuille(f.copy(jour = f.jour.plusDays(1))) }.padding(horizontal = 10.dp))
            Spacer(Modifier.width(8.dp))
            Champ(f.heure, { a.onFeuille(f.copy(heure = it.take(5))) }, "09:00", Modifier.width(90.dp), clavier = androidx.compose.ui.text.input.KeyboardType.Number,
                erreur = RappelDeNote.quand(f.quand, maintenant, zone, f.jour, f.heure) == null)
        }
    }
    val quand = RappelDeNote.quand(f.quand, maintenant, zone, f.jour, f.heure)
    Text(quand?.let { "Le " + java.time.Instant.ofEpochMilli(it).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern("EEEE d MMMM 'à' HH:mm", java.util.Locale.FRENCH)) + "." }
        ?: "Choisissez un moment à venir.", style = txt.copy(fontSize = 13.sp, color = if (quand == null) IgorColors.ambre else IgorColors.pale), modifier = Modifier.padding(top = 8.dp))
    DeuxBoutons("Annuler", ferme, "Me le rappeler", a.onRappeler, droiteActif = quand != null && !e.occupe)
}

/** Le titre vide (conception du 11 décembre 2026) : le cœur le choisit. */
private const val INDICATION_TITRE = "Laissez vide : Igor le choisira si la note lui est ouverte, sinon sa première ligne."

private val NIVEAUX = listOf(
    NiveauIgor.FERMEE to "Igor ne la voit pas, pas même son titre.",
    NiveauIgor.LECTURE to "Igor peut la lire et la chercher quand vous le lui demandez.",
    NiveauIgor.AJOUT to "Et y ajouter une ligne ou un élément (« ajoute du pain »).",
)

/** Un choix parmi plusieurs (un rond). */
@Composable
private fun Choix(t: String, oui: Boolean, sous: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp).verre(12.dp)
        .border(1.dp, if (oui) IgorColors.pale else Color.Transparent, RoundedCornerShape(12.dp))
        .clickable(role = Role.RadioButton, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(18.dp).clip(RoundedCornerShape(50)).border(1.5.dp, IgorColors.pale, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
            if (oui) Box(Modifier.size(9.dp).clip(RoundedCornerShape(50)).background(IgorColors.texte))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(t, style = txt.copy(fontSize = 14.sp))
            Text(sous, style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd))
        }
    }
}

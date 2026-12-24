package work.igor.telephone.coeur

import work.igor.theme.ListeSansCouper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.coeur.ClientRappels
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.telephone.IgorColors
import java.time.Instant
import java.time.ZoneId

/* Les rappels, version téléphone (croquis 71, écrans 22 à 26). */

class RappelsActions(
    val onRetour: () -> Unit = {},
    val onOnglet: (OngletRappels) -> Unit = {},
    val onFeuille: (FeuilleRappel?) -> Unit = {},
    val onNouveau: () -> Unit = {},
    val onModifier: (String) -> Unit = {},
    val onEnregistrer: () -> Unit = {},
    val onEssai: (String) -> Unit = {},
    val onSuspendre: (String, Boolean) -> Unit = { _, _ -> },
    val onSupprimer: () -> Unit = {},
    val onActualiser: () -> Unit = {},
    /** « C'est fait » : un rappel d'une seule fois, fini avant l'heure. */
    val onFait: (String) -> Unit = {},
    /** « Plus tard » : le même rappel, à un autre instant. */
    val onRepousser: (String, Long) -> Unit = { _, _ -> },
    /** La note attachée à un rappel : l'ouvrir. */
    val onNote: (String) -> Unit = {},
)

private val JOURS_COURTS = listOf("L", "M", "M", "J", "V", "S", "D")

@Composable
fun RappelsVue(e: RappelsEtat, a: RappelsActions, maintenant: Long, zone: ZoneId, proprietaire: Boolean, onglets: @Composable () -> Unit = {}) {
    // Le téléphone (croquis 205) : la page du socle, les mêmes feuilles.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageRappels(e, a, maintenant, zone)
        e.feuille?.let { FeuilleDesRappels(it, e, a, maintenant, zone, proprietaire) }
        return
    }
    Box(Modifier.fillMaxSize()) {
        PageCoeur {
            EnteteCoeur("Rappels", a.onRetour)
            onglets()
            Spacer(Modifier.height(8.dp))
            Segments(OngletRappels.entries.map { it.titre }, e.onglet.ordinal) { a.onOnglet(OngletRappels.entries[it]) }
            Dit(e.dit)
            val groupes = e.groupes(maintenant, zone)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    e.rappels == null && e.probleme != null -> Column(Modifier.padding(16.dp)) {
                        Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    e.rappels == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    groupes.isEmpty() -> Vide(when (e.onglet) {
                        OngletRappels.A_VENIR -> "Aucun rappel à venir"
                        OngletRappels.RECURRENTS -> "Aucun rappel récurrent"
                        OngletRappels.PASSES -> "Aucun rappel passé"
                    }, "Dites-le à Igor (« rappelle-moi demain à 10 h d'appeler le plombier »), ou créez-le ici. Un rappel est gratuit.")
                    else -> ListeSansCouper(modifier = Modifier.fillMaxSize()) {
                        groupes.forEach { (t, l) ->
                            if (t.isNotEmpty()) item(key = "t-$t") { Section(t) }
                            items(l, key = { it.id }) { r -> LigneRappel(r, e.noteDe(r), maintenant, zone) { a.onFeuille(FeuilleRappel.Menu(r.id)) } }
                        }
                    }
                }
            }
            BoutonPouce("Nouveau rappel", a.onNouveau)
        }
        e.feuille?.let { FeuilleDesRappels(it, e, a, maintenant, zone, proprietaire) }
    }
}

@Composable
private fun LigneRappel(r: Rappel, note: String?, maintenant: Long, zone: ZoneId, onMenu: () -> Unit) {
    val suspendu = r.etat == EtatRappel.SUSPENDU
    Carte(onMenu, bord = if (suspendu) IgorColors.ambre.copy(alpha = 0.4f) else null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.texte, style = txt.copy(fontSize = 14.sp, color = if (r.etat == EtatRappel.PASSE) IgorColors.pale else IgorColors.texte), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sous = buildList {
                    add(if (r.etat == EtatRappel.PASSE) "sonné " + Heures.court(r.passeA ?: r.quand, maintenant, zone) else Quand.texte(r, maintenant, zone))
                    if (suspendu) add("suspendu")
                    if (r.commun) add("commun")
                }
                Text(sous.joinToString(" · "), style = txt.copy(fontSize = 11.sp, color = if (suspendu) IgorColors.ambre else IgorColors.sourd))
                // La note attachée (« Me le rappeler ») : son titre, d'après la copie des notes du téléphone.
                note?.let { Text("Note : $it", style = txt.copy(fontSize = 12.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
            Text(r.ou.joinToString(" ") { it.nom.take(3).lowercase() }, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
            Text("  ⋯", style = txt.copy(fontSize = 16.sp, color = IgorColors.sourd), modifier = Modifier.semantics { contentDescription = "Menu du rappel" })
        }
    }
}

@Composable
private fun FeuilleDesRappels(f: FeuilleRappel, e: RappelsEtat, a: RappelsActions, maintenant: Long, zone: ZoneId, proprietaire: Boolean) {
    val ferme = { a.onFeuille(null) }
    Feuille(ferme) {
        when (f) {
            is FeuilleRappel.Edition -> {
                TitreFeuille(if (f.id == null) "Nouveau rappel" else "Modifier le rappel")
                Etiquette("Le texte")
                Champ(f.texte, { a.onFeuille(f.copy(texte = it.take(ClientRappels.TEXTE_MAX))) }, "Appeler le plombier")
                Etiquette("Quand")
                val jour = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", style = txt.copy(fontSize = 22.sp, color = if (f.jour > 0) IgorColors.texte else IgorColors.trait),
                        modifier = Modifier.semantics { contentDescription = "Jour d'avant" }.clickable(enabled = f.jour > 0, role = Role.Button) { a.onFeuille(f.copy(jour = f.jour - 1)) }.padding(horizontal = 10.dp))
                    Text(Quand.jourTexte(jour.plusDays(f.jour.toLong()), jour), style = txt.copy(fontSize = 15.sp), modifier = Modifier.width(130.dp))
                    Text("›", style = txt.copy(fontSize = 22.sp),
                        modifier = Modifier.semantics { contentDescription = "Jour d'après" }.clickable(role = Role.Button) { a.onFeuille(f.copy(jour = (f.jour + 1).coerceAtMost(366))) }.padding(horizontal = 10.dp))
                    Spacer(Modifier.width(8.dp))
                    Champ(f.heure, { a.onFeuille(f.copy(heure = it.take(5))) }, "10:00", Modifier.width(90.dp), clavier = KeyboardType.Number, erreur = f.quand(maintenant, zone) == null)
                }
                Etiquette("Répéter")
                val freq = listOf(null, Frequence.JOUR, Frequence.SEMAINE, Frequence.MOIS)
                Pastilles(listOf("Une fois", "Chaque jour", "Certains jours", "Chaque mois").mapIndexed { i, t -> t to (f.frequence == freq[i]) }) { a.onFeuille(f.copy(frequence = freq[it])) }
                if (f.frequence == Frequence.SEMAINE) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JOURS_COURTS.forEachIndexed { i, j ->
                        val n = i + 1
                        Pastille(j, n in f.jours) { a.onFeuille(f.copy(jours = if (n in f.jours) f.jours - n else f.jours + n)) }
                    }
                }
                Etiquette("Où il sonne")
                Ou.entries.forEach { o ->
                    Case(o.nom, o in f.ou, when (o) { Ou.TELEPHONE -> "vos téléphones"; Ou.AUTORADIO -> "si vous êtes en voiture"; Ou.MAISON -> "la voix d'Igor dans la pièce, et le mur" }) {
                        a.onFeuille(f.copy(ou = if (o in f.ou) f.ou - o else f.ou + o))
                    }
                }
                if (proprietaire) {
                    Spacer(Modifier.height(6.dp))
                    Case("Rappel commun", f.commun, "vu de toute la maison") { a.onFeuille(f.copy(commun = !f.commun)) }
                }
                DeuxBoutons("Annuler", ferme, if (f.id == null) "Créer" else "Enregistrer", a.onEnregistrer,
                    droiteActif = f.texte.isNotBlank() && f.ou.isNotEmpty() && f.quand(maintenant, zone) != null && !e.occupe)
            }
            is FeuilleRappel.Menu -> {
                val r = e.rappel(f.id)
                TitreFeuille(r?.texte ?: "Ce rappel", r?.let { Quand.texte(it, maintenant, zone) + " · " + it.ou.joinToString(", ") { o -> o.nom } })
                Spacer(Modifier.height(6.dp))
                r?.note?.let { id -> LigneMenu("Ouvrir la note", sous = e.noteDe(r)) { a.onFeuille(null); a.onNote(id) } }
                if (r?.etat != EtatRappel.PASSE) LigneMenu("Modifier") { a.onModifier(f.id) }
                LigneMenu("Faire sonner maintenant", sous = "essai") { a.onEssai(f.id) }
                if (r?.etat == EtatRappel.ACTIF) LigneMenu("Suspendre") { a.onSuspendre(f.id, true) }
                if (r?.etat == EtatRappel.SUSPENDU) LigneMenu("Reprendre") { a.onSuspendre(f.id, false) }
                LigneMenu("Supprimer…", danger = true) { a.onFeuille(FeuilleRappel.Supprimer(f.id)) }
            }
            is FeuilleRappel.PlusTard -> {
                TitreFeuille("Plus tard", e.rappel(f.id)?.texte)
                Spacer(Modifier.height(6.dp))
                RappelDeNote.choix(maintenant, zone).forEach { c ->
                    if (c == QuandNote.DATE) LigneMenu(c.titre) { a.onModifier(f.id) }
                    else RappelDeNote.quand(c, maintenant, zone)?.let { t -> LigneMenu(c.titre, sous = java.time.Instant.ofEpochMilli(t).atZone(zone).let { z -> "%02d:%02d".format(z.hour, z.minute) }) { a.onRepousser(f.id, t) } }
                }
            }
            is FeuilleRappel.Supprimer -> {
                val r = e.rappel(f.id)
                TitreFeuille("Supprimer ce rappel ?", "« ${r?.texte ?: ""} » ne sonnera plus." + if (r?.repete != null) " Vous pouvez aussi le suspendre." else "")
                DeuxBoutons("Garder", ferme, "Supprimer", a.onSupprimer, SorteBouton.DANGER, !e.occupe)
            }
        }
    }
}

/** Les rappels, écran vivant. */
@Composable
fun RappelsPage(onRetour: () -> Unit, proprietaire: Boolean, onglets: @Composable () -> Unit = {}, onNote: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(RappelsEtat()) }
    val zone = remember { ZoneId.systemDefault() }
    // Les titres des notes, lus dans la copie du téléphone (rien de plus n'est demandé au site).
    LaunchedEffect(Unit) {
        val t = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CopieNotes.lis(ctx.applicationContext).first }
        e = e.copy(notes = t?.filter { it.supprimee == null }?.associate { it.id to it.titre } ?: emptyMap())
    }

    fun relis() {
        scope.launch { appelCoeur(ctx) { ClientRappels(it.porte()).liste() }.fold({ e = e.copy(rappels = it, probleme = null) }, { e = e.copy(probleme = it.enMots()) }) }
    }
    fun geste(fait: String, bloc: suspend (ClientRappels) -> Unit) {
        e = e.copy(occupe = true)
        scope.launch {
            appelCoeur(ctx) { bloc(ClientRappels(it.porte())) }.fold({ e = e.copy(occupe = false, feuille = null, dit = fait); relis() }, { e = e.copy(occupe = false, dit = it.enMots()) })
        }
    }
    LaunchedEffect(Unit) { relis() }
    BackHandler(enabled = e.feuille != null) { e = e.copy(feuille = null) }

    RappelsVue(e, RappelsActions(
        onRetour = onRetour,
        onOnglet = { e = e.copy(onglet = it) },
        onFeuille = { e = e.copy(feuille = it) },
        onNouveau = { e = e.copy(feuille = FeuilleRappel.Edition.nouveau(), dit = null) },
        onModifier = { id -> e.rappel(id)?.let { e = e.copy(feuille = FeuilleRappel.Edition.de(it, System.currentTimeMillis(), zone)) } },
        onActualiser = { relis() },
        onNote = onNote,
        onEnregistrer = {
            val f = e.feuille as? FeuilleRappel.Edition ?: return@RappelsActions
            val n = f.nouveau(System.currentTimeMillis(), zone) ?: run { e = e.copy(dit = "L'heure s'écrit 10:00."); return@RappelsActions }
            val id = f.id
            if (id == null) geste("Rappel créé.") { it.cree(n) }
            else geste("Rappel modifié.") { it.modifie(id, n.texte, n.quand, n.repete, sansRepete = n.repete == null, ou = n.ou) }
        },
        onFait = { id -> geste("C'est noté : il ne sonnera plus.") { it.supprime(id) } },
        onRepousser = { id, t -> e.rappel(id)?.let { r -> geste("Repoussé.") { it.modifie(id, r.texte, t, null, sansRepete = true, ou = r.ou) } } },
        onEssai = { id -> geste("Il sonne là où il est réglé.") { it.essai(id) } },
        onSuspendre = { id, oui -> geste(if (oui) "Rappel suspendu." else "Rappel repris.") { it.etat(id, if (oui) EtatRappel.SUSPENDU else EtatRappel.ACTIF) } },
        onSupprimer = {
            val f = e.feuille as? FeuilleRappel.Supprimer ?: return@RappelsActions
            geste("Rappel supprimé.") { it.supprime(f.id) }
        },
    ), System.currentTimeMillis(), zone, proprietaire, onglets)
}

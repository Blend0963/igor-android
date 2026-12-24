package work.igor.telephone.coeur

import work.igor.theme.ListeSansCouper
import androidx.compose.ui.unit.Dp
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import work.igor.commun.Ouvre
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.FrequenceAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.Portee
import work.igor.telephone.IgorColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * L'agenda, version téléphone (croquis 91, planches 1 et 2 ; chantier « agenda et notes » § 2) : quatre vues, Jour (la
 * semaine en bandeau et le jour choisi), Semaine, Mois et Liste ; la dernière vue et les calendriers masqués sont retenus.
 */

class AgendaActions(
    val onRetour: () -> Unit = {},
    val onVue: (VueAgenda) -> Unit = {},
    val onJour: (LocalDate) -> Unit = {},
    val onFeuille: (FeuilleAgenda?) -> Unit = {},
    val onNouveau: () -> Unit = {},
    val onEnregistrer: () -> Unit = {},
    val onSupprimer: () -> Unit = {},
    val onSynchroniser: () -> Unit = {},
    val onActualiser: () -> Unit = {},
    /** « ‹ » (-1) et « › » (1) : la période d'avant ou d'après. */
    val onAvance: (Int) -> Unit = {},
    val onAujourdhui: () -> Unit = {},
    /** Un jour touché dans la semaine ou le mois : la vue Jour sur lui. */
    val onJourOuvert: (LocalDate) -> Unit = {},
    /** Montrer ou masquer un calendrier. */
    val onCalendrier: (String) -> Unit = {},
)

private val FR = Locale.FRENCH
private val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")
private val ALERTES = listOf<Pair<Int?, String>>(null to "Aucune", 0 to "À l'heure", 10 to "10 min", 30 to "30 min", 60 to "1 h", 1440 to "La veille")
private val REPETITIONS = listOf<Pair<FrequenceAgenda?, String>>(null to "Une fois", FrequenceAgenda.JOUR to "Chaque jour", FrequenceAgenda.SEMAINE to "Chaque semaine",
    FrequenceAgenda.MOIS to "Chaque mois", FrequenceAgenda.ANNEE to "Chaque année")
private val PORTEES = listOf(Portee.CELLE_CI to "Celle-ci", Portee.SUIVANTES to "Et les suivantes", Portee.SERIE to "Toute la série")

@Composable
fun AgendaVue(e: AgendaEtat, a: AgendaActions, aujourdhui: LocalDate, onglets: @Composable () -> Unit = {}) {
    val zone = e.zone()
    Box(Modifier.fillMaxSize()) {
        PageCoeur {
            EnteteCoeur("Agenda", a.onRetour) {
                if ((e.agenda?.calendriers?.size ?: 0) > 1) {
                    val n = e.agenda?.calendriers?.count { !e.montre(it.id) } ?: 0
                    Pastille(if (n == 0) "Calendriers" else "Calendriers · $n masqué" + if (n > 1) "s" else "", n > 0, IgorColors.texte) { a.onFeuille(FeuilleAgenda.Filtre) }
                    Spacer(Modifier.width(4.dp))
                }
                e.agenda?.synchro?.let { s ->
                    Text(if (s.etat == "erreur") "Nextcloud : ${s.erreur ?: "erreur"}" else "Nextcloud",
                        style = txt.copy(fontSize = 12.5.sp, color = if (s.etat == "erreur") IgorColors.ambre else IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { contentDescription = "Synchroniser avec Nextcloud" }.clickable(role = Role.Button, onClick = a.onSynchroniser).padding(8.dp))
                }
            }
            onglets()
            Spacer(Modifier.height(if (LocalPageTableau.current) 8.dp else 0.dp))
            Segments(VueAgenda.entries.map { it.titre }, e.vue.ordinal) { a.onVue(VueAgenda.entries[it]) }
            if (e.vue == VueAgenda.JOUR) BandeauSemaine(e, aujourdhui, zone, a) else NavigationPeriode(e, aujourdhui, a)
            Dit(e.dit)
            // Sans le site : la dernière lecture, dite d'une ligne discrète (le bandeau de l'application dit pourquoi).
            e.horsLigne?.let { lu ->
                Text("Hors ligne · dernière lecture : " + Heures.court(lu, System.currentTimeMillis(), zone),
                    style = txt.copy(fontSize = 12.sp, color = IgorColors.sourd), modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp))
            }
            // Croquis 172 : « Nouvel évènement » suit la liste ; il reste sous le pouce quand elle est longue.
            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                when {
                    e.occurrences == null && e.probleme != null -> Column(Modifier.padding(16.dp)) {
                        Text(e.probleme, style = txt.copy(color = IgorColors.ambre))
                        Bouton("Réessayer", a.onActualiser, Modifier.padding(top = 12.dp))
                    }
                    e.occurrences == null -> Text("Lecture…", style = txt.copy(color = IgorColors.sourd), modifier = Modifier.padding(18.dp))
                    e.vue == VueAgenda.JOUR -> {
                        val l = e.duJour(e.jour, zone)
                        ListeSansCouper(modifier = Modifier.fillMaxWidth()) {
                            item { Section(HeuresAgenda.jour(e.jour)) }
                            if (l.isEmpty()) item { Vide("Rien de prévu", "Ajoutez-le ici, ou dites à Igor : « ajoute dentiste jeudi à 15 h ».") }
                            else item { CarteDuJour(l, e, zone, a) }
                        }
                    }
                    e.vue == VueAgenda.SEMAINE -> VueSemaine(e, aujourdhui, zone, a)
                    e.vue == VueAgenda.MOIS -> VueMois(e, aujourdhui, zone, a)
                    else -> {
                        val g = e.parJour(zone)
                        if (g.isEmpty()) Vide("Rien de prévu", "Les quatre semaines à venir sont libres.")
                        else ListeSansCouper(modifier = Modifier.fillMaxWidth()) {
                            g.forEach { (d, l) ->
                                item(key = "j-$d") { Section((if (d == aujourdhui) "aujourd'hui · " else "") + HeuresAgenda.jour(d)) }
                                item(key = "c-$d") { CarteDuJour(l, e, zone, a) }
                            }
                        }
                    }
                }
            }
            BoutonPouce("Nouvel évènement", a.onNouveau)
        }
        e.feuille?.let { FeuilleDeLAgenda(it, e, a, zone) }
    }
}

/** La semaine du jour choisi (croquis 172) : la lettre, le numéro en Rubik, un point quand le jour a un événement ; le jour choisi en clair. */
@Composable
private fun BandeauSemaine(e: AgendaEtat, aujourdhui: LocalDate, zone: ZoneId, a: AgendaActions) {
    val jours = e.semaine()
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Chevron(false, "Semaine d'avant") { a.onJour(e.jour.minusDays(7)) }
        jours.forEachIndexed { i, d ->
            val choisi = d == e.jour
            val occupe = e.duJour(d, zone).isNotEmpty()
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (choisi) IgorColors.texte else Color.Transparent)
                .clickable(role = Role.Tab) { a.onJour(d) }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(LETTRES[i], style = txt.copy(fontSize = 11.sp, lineHeight = 13.sp, color = if (choisi) Color(0xFF55524C) else IgorColors.sourd))
                // Aujourd'hui : le numéro en plus gras (le rouge reste à l'œil d'Igor).
                Text("${d.dayOfMonth}", style = chiffres.copy(fontSize = 18.sp, lineHeight = 21.sp, fontWeight = if (d == aujourdhui) FontWeight.Medium else FontWeight.Normal,
                    color = if (choisi) encreSurClair else IgorColors.texte))
                Box(Modifier.size(4.dp).clip(CircleShape).background(if (!occupe) Color.Transparent else if (choisi) encreSurClair else IgorColors.pale))
            }
        }
        Chevron(true, "Semaine d'après") { a.onJour(e.jour.plusDays(7)) }
    }
}

/** « ‹ » ou « › » au trait, au deuxième niveau ; la cible tactile est de 48 de haut. */
@Composable
internal fun Chevron(droite: Boolean, description: String, onClick: () -> Unit) {
    Box(Modifier.size(16.dp, 48.dp).semantics { contentDescription = description }.clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        work.igor.telephone.MdiIcon("chevron-right", IgorColors.pale, 16.dp, if (droite) Modifier else Modifier.rotate(180f))
    }
}

/** Les événements d'un jour, dans une seule carte, séparés d'un trait fin. */
@Composable
private fun CarteDuJour(l: List<OccurrenceAgenda>, e: AgendaEtat, zone: ZoneId, a: AgendaActions) {
    CarteVerre(Modifier.padding(horizontal = MARGE), haut = 6.dp, bas = 8.dp) {
        l.forEachIndexed { i, o ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(work.igor.theme.Teintes.lisere))
            LigneAgenda(o, e, zone, if (i > 0) 53.dp else 54.dp) { a.onFeuille(FeuilleAgenda.Ouvert(o.id)) }
        }
    }
}

@Composable
private fun LigneAgenda(o: OccurrenceAgenda, e: AgendaEtat, zone: ZoneId, hauteur: Dp = 54.dp, onClick: () -> Unit) {
    // Croquis 172 : le trait de la couleur du calendrier, l'heure de début en Rubik, le titre ; dessous, le calendrier,
    // le lieu et l'heure de fin.
    val plage = HeuresAgenda.plage(o, zone)
    val debut = if (o.journee) "journée" else plage.substringBefore(" – ")
    Row(Modifier.fillMaxWidth().heightIn(min = hauteur).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(Color(e.couleur(o))))
        Spacer(Modifier.width(12.dp))
        Text(debut, style = chiffres.copy(fontWeight = FontWeight.Normal, fontSize = 13.sp, color = IgorColors.pale), modifier = Modifier.width(50.dp), maxLines = 1)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(o.titre, style = txt.copy(fontSize = 15.sp, lineHeight = 18.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sous = buildList {
                e.calendrier(o.calendrier)?.let { add(it.nom) }
                o.lieu?.let { add(it) }
                if (o.journee) { if (plage != "journée") add(plage) } else add("jusqu'à " + plage.substringAfter(" – "))
                if (o.recurrent) add("répété")
                if (o.enAttente) add("en attente d'envoi")
            }
            if (sous.isNotEmpty()) Text(sous.joinToString(" · "), style = txt.copy(fontSize = 12.5.sp, lineHeight = 16.sp, color = IgorColors.pale), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun FeuilleDeLAgenda(f: FeuilleAgenda, e: AgendaEtat, a: AgendaActions, zone: ZoneId) {
    val ferme = { a.onFeuille(null) }
    Feuille(ferme) {
        when (f) {
            is FeuilleAgenda.Ouvert -> {
                val o = e.occurrence(f.id)
                if (o == null) { TitreFeuille("Cet événement n'est plus là"); return@Feuille }
                val dl = java.time.Instant.ofEpochMilli(o.debut).atZone(zone).toLocalDate()
                TitreFeuille(o.titre, HeuresAgenda.jour(dl) + " · " + HeuresAgenda.plage(o, zone))
                Spacer(Modifier.height(8.dp))
                e.calendrier(o.calendrier)?.let { Info("Calendrier", it.nom + if (o.lectureSeule) " (lecture seule)" else "") }
                o.lieu?.let { Info("Lieu", it) }
                o.alerteMin?.let { m -> Info("Alerte", ALERTES.firstOrNull { it.first == m }?.second?.let { if (m in 1..1439) "$it avant" else it } ?: "$m min avant") }
                if (o.recurrent) Info("Répétition", "fait partie d'une série")
                if (o.enAttente) Info("Envoi", "en attente de Nextcloud")
                o.notes?.let { Text(it, style = txt.copy(fontSize = 14.sp, color = IgorColors.pale), modifier = Modifier.padding(top = 8.dp)) }
                if (!o.lectureSeule) {
                    Spacer(Modifier.height(8.dp))
                    LigneMenu("Modifier") { a.onFeuille(FeuilleAgenda.Edition.de(o, zone)) }
                    LigneMenu("Supprimer…", danger = true) { a.onFeuille(FeuilleAgenda.Supprimer(o.id)) }
                }
            }
            is FeuilleAgenda.Supprimer -> {
                val o = e.occurrence(f.id)
                TitreFeuille("Supprimer « ${o?.titre ?: ""} » ?", if (o?.recurrent == true) "Il fait partie d'une série." else "Il disparaît de l'agenda.")
                if (o?.recurrent == true) {
                    Etiquette("Pour quelles dates")
                    Pastilles(PORTEES.map { it.second to (f.portee == it.first) }) { a.onFeuille(f.copy(portee = PORTEES[it].first)) }
                }
                DeuxBoutons("Garder", ferme, "Supprimer", a.onSupprimer, SorteBouton.DANGER, !e.occupe)
            }
            is FeuilleAgenda.Edition -> Edition(f, e, a, ferme)
            FeuilleAgenda.Filtre -> FiltreCalendriers(e, a)
        }
    }
}

@Composable
private fun Info(cle: String, valeur: String) {
    Row(Modifier.padding(vertical = 3.dp)) {
        Text(cle, style = txt.copy(fontSize = 13.sp, color = IgorColors.sourd), modifier = Modifier.width(96.dp))
        Text(valeur, style = txt.copy(fontSize = 14.sp))
    }
}

@Composable
private fun Edition(f: FeuilleAgenda.Edition, e: AgendaEtat, a: AgendaActions, ferme: () -> Unit) {
    val maj = { g: FeuilleAgenda.Edition -> a.onFeuille(g) }
    TitreFeuille(if (f.id == null) "Nouvel évènement" else "Modifier l'événement", if (f.id == null) "Ou dites-le à Igor : « ajoute dentiste jeudi à 15 h »." else null)
    Etiquette("Titre")
    Champ(f.titre, { maj(f.copy(titre = it.take(ClientAgenda.TITRE_MAX))) }, "Dentiste")
    if (f.id == null) {
        Spacer(Modifier.height(8.dp))
        Case("Toute la journée", f.journee) { maj(f.copy(journee = !f.journee)) }
    }
    Etiquette(if (f.journee) "Du" else "Début")
    LigneDate(f.jour, { d -> maj(f.copy(jour = d, jourFin = if (f.jourFin < d) d else f.jourFin)) }, if (f.journee) null else f.debut, { maj(f.copy(debut = it.take(5))) }, f.probleme() == FeuilleAgenda.Edition.HEURE)
    Etiquette(if (f.journee) "Au" else "Fin")
    LigneDate(f.jourFin, { d -> maj(f.copy(jourFin = d)) }, if (f.journee) null else f.fin, { maj(f.copy(fin = it.take(5))) }, f.probleme() != null && f.titre.isNotBlank())
    Etiquette("Lieu")
    Champ(f.lieu, { maj(f.copy(lieu = it.take(ClientAgenda.LIEU_MAX))) }, "facultatif")
    Etiquette("Notes")
    Champ(f.notes, { maj(f.copy(notes = it.take(ClientAgenda.NOTES_MAX))) }, "facultatif", lignes = 2)
    if (f.id == null) {
        val cals = e.modifiables()
        if (cals.size > 1) {
            Etiquette("Calendrier")
            Pastilles(cals.map { it.nom to (it.id == f.calendrier) }) { maj(f.copy(calendrier = cals[it].id)) }
        }
        Etiquette("Répéter")
        Pastilles(REPETITIONS.map { it.second to (it.first == f.repetition) }) { maj(f.copy(repetition = REPETITIONS[it].first)) }
    }
    Etiquette("Alerte")
    Pastilles(ALERTES.map { it.second to (it.first == f.alerteMin) }) { maj(f.copy(alerteMin = ALERTES[it].first)) }
    if (f.recurrent) {
        Etiquette("Pour quelles dates")
        Pastilles(PORTEES.map { it.second to (f.portee == it.first) }) { maj(f.copy(portee = PORTEES[it].first)) }
    }
    f.probleme()?.takeIf { f.titre.isNotBlank() }?.let { Text(it, style = txt.copy(fontSize = 13.sp, color = IgorColors.ambre), modifier = Modifier.padding(top = 8.dp)) }
    DeuxBoutons("Annuler", ferme, if (f.id == null) "Ajouter" else "Enregistrer", a.onEnregistrer, droiteActif = f.probleme() == null && !e.occupe)
}

/** Un jour (‹ jour ›) et, sauf pour une journée entière, son heure. */
@Composable
private fun LigneDate(d: LocalDate, onJour: (LocalDate) -> Unit, heure: String?, onHeure: (String) -> Unit, erreur: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("‹", style = txt.copy(fontSize = 22.sp), modifier = Modifier.semantics { contentDescription = "Jour d'avant" }.clickable(role = Role.Button) { onJour(d.minusDays(1)) }.padding(horizontal = 10.dp))
        Text(d.format(DateTimeFormatter.ofPattern("EEE d MMM", FR)), style = txt.copy(fontSize = 15.sp), modifier = Modifier.width(120.dp), textAlign = TextAlign.Center)
        Text("›", style = txt.copy(fontSize = 22.sp), modifier = Modifier.semantics { contentDescription = "Jour d'après" }.clickable(role = Role.Button) { onJour(d.plusDays(1)) }.padding(horizontal = 10.dp))
        if (heure != null) {
            Spacer(Modifier.width(8.dp))
            Champ(heure, onHeure, "10:00", Modifier.width(90.dp), clavier = KeyboardType.Number, erreur = erreur)
        }
    }
}

/** Ce que l'agenda retient sur le téléphone : la dernière vue choisie, les calendriers masqués. */
private object PrefsAgenda {
    private fun p(ctx: Context) = ctx.getSharedPreferences("igor-agenda", Context.MODE_PRIVATE)
    fun vue(ctx: Context) = ChoixAgenda.vue(p(ctx).getString("vue", null))
    fun masques(ctx: Context) = ChoixAgenda.masques(p(ctx).getString("masques", null))
    fun garde(ctx: Context, vue: VueAgenda, masques: Set<String>) {
        p(ctx).edit().putString("vue", vue.name).putString("masques", ChoixAgenda.masquesTexte(masques)).apply()
    }
}

/**
 * L'agenda, écran vivant. [visible] : la page est celle qu'on regarde (page du tableau : le retour ne ferme sa feuille
 * qu'alors). [cible] : un événement à ouvrir, ou la création (une notification, le widget).
 */
@Composable
fun AgendaPage(onRetour: () -> Unit, onglets: @Composable () -> Unit = {}, visible: Boolean = true, cible: work.igor.telephone.OuvertureDemandee? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf(AgendaEtat(vue = PrefsAgenda.vue(ctx), masques = PrefsAgenda.masques(ctx))) }
    // L'événement cherché (une notification, le widget) ; [elargi] : déjà cherché sur trois mois.
    var cherche by remember { mutableStateOf<Ouvre.Agenda?>(null) }
    var elargi by remember { mutableStateOf(false) }
    var nouveauDemande by remember { mutableStateOf(false) }

    fun ouvreNouveau() {
        e = e.copy(feuille = FeuilleAgenda.Edition.nouveau(e.jour, e.modifiables().firstOrNull { it.defaut }?.id ?: e.modifiables().firstOrNull()?.id), dit = null)
    }

    // Une seule lecture à la fois : une réponse plus ancienne n'écrase jamais la période affichée.
    var lecture by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun relis() {
        val etat = e
        lecture?.cancel()
        lecture = scope.launch {
            val (de, a) = etat.periode()
            appelCoeur(ctx) { s ->
                val c = ClientAgenda(s.porte())
                val cal = c.calendriersBruts()
                val ev = c.evenementsBruts(de, a)
                val lu = ClientAgenda.lisAgenda(cal) to ClientAgenda.lisOccurrences(ev)
                // Gardée pour l'agenda sans le site (application sans la maison).
                CopieAgendaTelephone.garde(ctx, de, a, cal, ev)
                lu
            }.fold({ (ag, l) ->
                e = e.copy(agenda = ag, occurrences = l, probleme = null, horsLigne = null)
                if (nouveauDemande) { nouveauDemande = false; ouvreNouveau() }
                val c = cherche ?: return@fold
                val o = CibleAgenda.cherche(l, c)
                when {
                    o != null -> { cherche = null; e = e.copy(feuille = FeuilleAgenda.Ouvert(o.id)) }
                    c.debut == null && !elargi -> {
                        // Sans date : cherché sur trois mois autour d'aujourd'hui, puis montré à son jour.
                        elargi = true
                        val aujourdhui = LocalDate.now(e.zone())
                        appelCoeur(ctx) { s -> ClientAgenda(s.porte()).evenements(aujourdhui.minusDays(7), aujourdhui.plusDays(92)) }.onSuccess { large ->
                            val t = CibleAgenda.cherche(large, c)
                            if (t == null) { cherche = null; e = e.copy(dit = INTROUVABLE) }
                            else { e = e.copy(jour = java.time.Instant.ofEpochMilli(t.debut).atZone(e.zone()).toLocalDate(), vue = VueAgenda.JOUR); relis() }
                        }
                    }
                    else -> { cherche = null; e = e.copy(dit = INTROUVABLE) }
                }
            }, { x ->
                // Sans le site : la dernière lecture de cette période, si le téléphone l'a ; sinon, le problème.
                val garde = if (x.passagere()) CopieAgendaTelephone.lecture(ctx, de, a)?.let { g ->
                    runCatching { Triple(ClientAgenda.lisAgenda(g.calendriers), ClientAgenda.lisOccurrences(g.evenements), g.lu) }.getOrNull()
                } else null
                e = if (garde != null) e.copy(agenda = garde.first, occurrences = garde.second, probleme = null, horsLigne = garde.third)
                    else e.copy(probleme = x.enMots(), horsLigne = null)
            })
        }
    }
    fun geste(fait: String, bloc: suspend (ClientAgenda) -> Unit) {
        e = e.copy(occupe = true)
        scope.launch {
            appelCoeur(ctx) { bloc(ClientAgenda(it.porte())) }.fold({
                e = e.copy(occupe = false, feuille = null, dit = fait); relis()
                // Le widget de l'agenda suit ce qui vient de changer.
                work.igor.telephone.AgendaWidget.rafraichit(ctx.applicationContext)
            }, { e = e.copy(occupe = false, dit = it.enMots()) })
        }
    }
    /** Va au jour [d] dans la vue [v] ; relit si la période change. */
    fun va(d: LocalDate, v: VueAgenda = e.vue) {
        val avant = e.periode()
        e = e.copy(jour = d, vue = v)
        if (e.periode() != avant || e.occurrences == null) relis()
    }
    LaunchedEffect(cible) {
        val c = cible?.ouverture
        when {
            c == null -> relis()
            c.ouvre is Ouvre.Agenda -> {
                cherche = c.ouvre; elargi = false
                e = e.copy(feuille = null, vue = VueAgenda.JOUR, jour = CibleAgenda.jour(c.ouvre, e.zone()) ?: LocalDate.now(e.zone()))
                relis()
            }
            c.nouveau -> { nouveauDemande = e.agenda == null; if (e.agenda != null) ouvreNouveau(); relis() }
            else -> relis()
        }
    }
    BackHandler(enabled = visible && e.feuille != null) { e = e.copy(feuille = null) }
    // La maison revenue (application sans la maison) : l'agenda se relit.
    LaunchedEffect(Unit) { work.igor.telephone.House.retours.collect { relis() } }

    val gestes = AgendaActions(
        onRetour = onRetour,
        onVue = { v ->
            PrefsAgenda.garde(ctx, v, e.masques)
            va(if (v == VueAgenda.LISTE) LocalDate.now(e.zone()) else e.jour, v)
        },
        onJour = { d -> va(d) },
        onAvance = { sens -> va(GrilleAgenda.avance(e.vue, e.jour, sens)) },
        onAujourdhui = { va(LocalDate.now(e.zone())) },
        onJourOuvert = { d -> va(d, VueAgenda.JOUR) },
        onCalendrier = { id -> e = e.bascule(id); PrefsAgenda.garde(ctx, e.vue, e.masques) },
        onFeuille = { e = e.copy(feuille = it) },
        onNouveau = { ouvreNouveau() },
        onActualiser = { relis() },
        onSynchroniser = { geste("Synchronisé.") { c -> c.synchronise()?.takeIf { it.etat == "erreur" }?.let { throw work.igor.commun.SiteException(0, "Nextcloud : ${it.erreur ?: "erreur"}") } } },
        onEnregistrer = {
            val f = e.feuille as? FeuilleAgenda.Edition ?: return@AgendaActions
            val id = f.id
            if (id == null) {
                val n = f.nouvel() ?: return@AgendaActions
                geste("Ajouté.") { it.ajoute(n) }
            } else {
                val c = f.changement() ?: return@AgendaActions
                geste("Enregistré.") { it.modifie(id, c, if (f.recurrent) f.portee else Portee.SERIE) }
            }
        },
        onSupprimer = {
            val f = e.feuille as? FeuilleAgenda.Supprimer ?: return@AgendaActions
            val serie = e.occurrence(f.id)?.recurrent == true
            geste("Supprimé.") { it.supprime(f.id, if (serie) f.portee else Portee.SERIE) }
        },
    )
    // Le téléphone (croquis 205), sinon la vue d'avant.
    if (work.igor.telephone.page205.dansLeSocle) {
        work.igor.telephone.page205.PageAgenda(e, gestes, LocalDate.now(e.zone()))
        e.feuille?.let { FeuilleDeLAgenda(it, e, gestes, e.zone()) }
    } else AgendaVue(e, gestes, LocalDate.now(e.zone()), onglets)
}

private const val INTROUVABLE = "Cet événement n'est plus dans l'agenda."

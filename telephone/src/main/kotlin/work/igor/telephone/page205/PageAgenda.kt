package work.igor.telephone.page205

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.AgendaActions
import work.igor.telephone.coeur.AgendaEtat
import work.igor.telephone.coeur.FeuilleAgenda
import work.igor.telephone.coeur.GrilleAgenda
import work.igor.telephone.coeur.Heures
import work.igor.telephone.coeur.HeuresAgenda
import work.igor.telephone.coeur.VueAgenda
import work.igor.telephone.coeur.VueMois
import work.igor.telephone.coeur.VueSemaine
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * ===== Agenda (croquis 205) =====
 * Le jour en grand et sa semaine ; à côté, ce jour-là, le lendemain, et les quatre vues. La semaine se glisse d'un côté ou de
 * l'autre, ou par les deux flèches. Les calendriers masqués, Nextcloud et la lecture hors ligne se disent petit, en bas.
 */

private val FR = Locale.FRENCH
private val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")

/** Ce que dit un rendez-vous sous son titre : jusqu'à quand, où, et ce qui le distingue (la couleur dit le calendrier). */
internal fun detailRendezVous(o: OccurrenceAgenda, zone: ZoneId): String = buildList {
    val plage = HeuresAgenda.plage(o, zone)
    if (o.journee) add(if (plage == "journée") "toute la journée" else plage) else add("jusqu'à " + plage.substringAfter(" – "))
    o.lieu?.let { add(it) }
    if (o.recurrent) add("répété")
    if (o.enAttente) add("en attente d'envoi")
}.joinToString(" · ")

/** « 09:00 », ou « jour » pour une journée entière. */
internal fun debutRendezVous(o: OccurrenceAgenda, zone: ZoneId) = if (o.journee) "jour" else HeuresAgenda.plage(o, zone).substringBefore(" – ")

/** Le nom d'un jour vu d'[aujourdhui] : « Aujourd'hui », « Demain », « Hier », sinon le jour en toutes lettres. */
internal fun nomDuJour(d: LocalDate, aujourdhui: LocalDate) = when (d) {
    aujourdhui -> "Aujourd'hui"
    aujourdhui.plusDays(1) -> "Demain"
    aujourdhui.minusDays(1) -> "Hier"
    else -> HeuresAgenda.jour(d).replaceFirstChar { it.uppercase() }
}

@Composable
fun PageAgenda(e: AgendaEtat, a: AgendaActions, aujourdhui: LocalDate, maintenant: Long = System.currentTimeMillis()) {
    val zone = e.zone()
    PageObjet(objet = { Entete(e, a, aujourdhui, zone) }) {
        e.dit?.let { Text(it, style = mots(24, Tons.ambre)) }
        when {
            e.occurrences == null && e.probleme != null -> Souci(e.probleme, a.onActualiser)
            e.occurrences == null -> Carte { Text("Lecture de l'agenda…", style = mots(26, Tons.pale)) }
            e.vue == VueAgenda.JOUR -> DuJour(e, a, aujourdhui, zone)
            e.vue == VueAgenda.SEMAINE -> Carte(titrePeriode(e)) { Box(Modifier.height(920.u).clipToBounds()) { VueSemaine(e, aujourdhui, zone, a) } }
            e.vue == VueAgenda.MOIS -> Carte(titrePeriode(e)) { Box(Modifier.debord(17.dp).height(700.u)) { VueMois(e, aujourdhui, zone, a) } }
            else -> EnListe(e, a, aujourdhui, zone)
        }
        Carte { Segments(VueAgenda.entries.map { it.titre }, e.vue.ordinal) { a.onVue(VueAgenda.entries[it]) } }
        Autour(e, a, maintenant, zone)
    }
}

internal fun titrePeriode(e: AgendaEtat): String = when (e.vue) {
    VueAgenda.SEMAINE -> e.semaine().let { s -> "Du ${s.first().format(DateTimeFormatter.ofPattern(if (s.first().month == s.last().month) "d" else "d MMMM", FR))} au ${s.last().format(DateTimeFormatter.ofPattern("d MMMM", FR))}" }
    VueAgenda.MOIS -> e.jour.format(DateTimeFormatter.ofPattern("MMMM yyyy", FR))
    else -> "À partir du " + e.jour.format(DateTimeFormatter.ofPattern("d MMMM", FR))
}

/** Le numéro du jour, « Ajouter », et la semaine à toucher. */
@Composable
private fun Entete(e: AgendaEtat, a: AgendaActions, aujourdhui: LocalDate, zone: ZoneId) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        GrosChiffre("${e.jour.dayOfMonth}", modifier = Modifier.weight(1f), contenuSous = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(e.jour.format(DateTimeFormatter.ofPattern("EEEE · MMMM", FR)), style = mots(28, Tons.clair), maxLines = 1)
                // Une autre période que celle d'aujourd'hui : le chemin du retour.
                val (de, au) = GrilleAgenda.periode(e.vue, e.jour)
                if (e.jour != aujourdhui && (e.vue == VueAgenda.JOUR || e.vue == VueAgenda.LISTE || aujourdhui !in de..au)) Text("aujourd'hui", style = mots(24, Tons.ambre), maxLines = 1,
                    modifier = Modifier.padding(start = 18.u).clip(CircleShape).clickable(role = Role.Button, onClick = a.onAujourdhui).padding(horizontal = 10.u))
            }
        })
        Pilule("Ajouter", Modifier.padding(bottom = 4.u), TonPilule.FORT, Traits205.plus, onClick = a.onNouveau)
    }
    val semaine by rememberUpdatedState(e.jour); val change by rememberUpdatedState(a.onJour)
    Row(
        Modifier.fillMaxWidth().padding(top = 26.u).pointerInput(Unit) {
            var pas = 0f
            detectHorizontalDragGestures(onDragStart = { pas = 0f }, onDragEnd = { if (kotlin.math.abs(pas) > size.width / 8) change(semaine.plusDays(if (pas < 0) 7 else -7)) }) { c, dx -> c.consume(); pas += dx }
        }, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        e.semaine().forEachIndexed { i, d -> JourSemaine205(LETTRES[i], d, d == e.jour, d == aujourdhui, e.duJour(d, zone).isNotEmpty()) { if (e.vue == VueAgenda.JOUR) a.onJour(d) else a.onJourOuvert(d) } }
    }
}

@Composable
private fun JourSemaine205(lettre: String, d: LocalDate, choisi: Boolean, aujourdhui: Boolean, occupe: Boolean, onClick: () -> Unit) = Box(
    Modifier.width(76.u).height(128.u).then(if (choisi) Modifier.relief(30.u) else Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(30.u)))
        .semantics { contentDescription = HeuresAgenda.jour(d) + if (occupe) ", occupé" else ""; selected = choisi }.clickable(role = Role.Tab, onClick = onClick),
    contentAlignment = Alignment.Center,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.u)) {
        Text(lettre, style = mots(21, Tons.pale))
        Text("${d.dayOfMonth}", style = chiffres(33, if (choisi) Tons.clair else if (aujourdhui) Tons.ambre else Tons.chiffre))
    }
    // Un jour qui a quelque chose de prévu : un point, au pied.
    if (occupe) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.u).size(6.u).clip(CircleShape).background(Tons.pale))
}

@Composable
private fun DuJour(e: AgendaEtat, a: AgendaActions, aujourdhui: LocalDate, zone: ZoneId) {
    val l = e.duJour(e.jour, zone)
    Carte(nomDuJour(e.jour, aujourdhui)) {
        if (l.isEmpty()) {
            Text("Rien de prévu", style = mots(27, Tons.clair), modifier = Modifier.padding(top = 6.u))
            Text("Ajoutez-le ici, ou dites à Igor : « ajoute dentiste jeudi à 15 h ».", style = mots(21, Tons.pale, ligne = 1.42f), modifier = Modifier.padding(top = 3.u))
        }
        l.forEach { o -> Tranche(o, e, zone) { a.onFeuille(FeuilleAgenda.Ouvert(o.id)) } }
    }
    val apres = e.jour.plusDays(1)
    // (Ce qui a commencé la veille est déjà dans la carte du dessus.)
    val lendemain = e.duJour(apres, zone).filter { it !in l }
    if (lendemain.isNotEmpty()) Carte(nomDuJour(apres, aujourdhui), Modifier) {
        lendemain.forEachIndexed { i, o ->
            LigneTouche(Traits205.agenda, o.titre, detailRendezVous(o, zone), if (o.journee) null else debutRendezVous(o, zone), Color(e.couleur(o)), i == 0) { a.onFeuille(FeuilleAgenda.Ouvert(o.id)) }
        }
    }
}

/** L'heure à gauche, le rendez-vous dans la couleur de son calendrier. */
@Composable
private fun Tranche(o: OccurrenceAgenda, e: AgendaEtat, zone: ZoneId, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 9.u), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.u),
) {
    Text(debutRendezVous(o, zone), style = chiffres(24, Tons.pale), maxLines = 1, softWrap = false, modifier = Modifier.width(74.u))
    BlocTeinte(o.titre, detailRendezVous(o, zone), Color(e.couleur(o)), Modifier.weight(1f), onClick)
}

@Composable
private fun EnListe(e: AgendaEtat, a: AgendaActions, aujourdhui: LocalDate, zone: ZoneId) {
    val g = e.parJour(zone)
    if (g.isEmpty()) Carte("Les quatre semaines à venir") { Text("Rien de prévu", style = mots(27, Tons.clair)) }
    g.forEach { (d, l) -> Carte(nomDuJour(d, aujourdhui)) { l.forEach { o -> Tranche(o, e, zone) { a.onFeuille(FeuilleAgenda.Ouvert(o.id)) } } } }
}

/** Ce que le croquis ne montre pas : la période d'avant et d'après, les calendriers, Nextcloud, la dernière lecture. */
@Composable
private fun Autour(e: AgendaEtat, a: AgendaActions, maintenant: Long, zone: ZoneId) = Column {
    val pas = when (e.vue) { VueAgenda.JOUR, VueAgenda.SEMAINE -> "semaine"; VueAgenda.MOIS -> "mois"; VueAgenda.LISTE -> "période" }
    Discrets {
        FlecheVoisin(true, "$pas d'avant") { if (e.vue == VueAgenda.JOUR) a.onJour(e.jour.minusDays(7)) else a.onAvance(-1) }
        if ((e.agenda?.calendriers?.size ?: 0) > 1) {
            val n = e.agenda?.calendriers?.count { !e.montre(it.id) } ?: 0
            Discret(if (n == 0) "Calendriers" else "Calendriers · $n masqué" + if (n > 1) "s" else "") { a.onFeuille(FeuilleAgenda.Filtre) }
        }
        e.agenda?.synchro?.let { s ->
            val erreur = s.etat == "erreur"
            Discret(if (erreur) "Nextcloud : ${s.erreur ?: "erreur"}" else "Nextcloud", Modifier.semantics { contentDescription = "Synchroniser avec Nextcloud" }, if (erreur) Tons.ambre else Tons.pale, a.onSynchroniser)
        }
        FlecheVoisin(false, "$pas d'après") { if (e.vue == VueAgenda.JOUR) a.onJour(e.jour.plusDays(7)) else a.onAvance(1) }
    }
    e.horsLigne?.let { lu -> Discrets { Discret("Hors ligne · dernière lecture : " + Heures.court(lu, maintenant, zone), couleur = Tons.eteint) } }
}

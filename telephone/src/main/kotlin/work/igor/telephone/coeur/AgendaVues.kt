package work.igor.telephone.coeur

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.telephone.IgorColors
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Les vues Semaine et Mois de l'agenda (chantier « agenda et notes », § 2), et le filtre des calendriers. Le calcul
 * des grilles est dans GrilleAgenda (pur, essayé) ; ici, seulement le dessin.
 */

private val FR = Locale.FRENCH
private val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")
/** La hauteur d'une heure dans la vue Semaine. */
private val HEURE = 44.dp

/** « ‹  décembre 2026  › » et « Aujourd'hui » : le titre de la période et ses flèches. */
@Composable
internal fun NavigationPeriode(e: AgendaEtat, aujourdhui: LocalDate, a: AgendaActions) {
    val titre = when (e.vue) {
        VueAgenda.MOIS -> e.jour.format(DateTimeFormatter.ofPattern("MMMM yyyy", FR))
        VueAgenda.SEMAINE -> e.semaine().let { s ->
            if (s.first().month == s.last().month) "${s.first().dayOfMonth} – ${s.last().dayOfMonth} ${s.last().format(DateTimeFormatter.ofPattern("MMMM yyyy", FR))}"
            else "${s.first().format(DateTimeFormatter.ofPattern("d MMM", FR))} – ${s.last().format(DateTimeFormatter.ofPattern("d MMM yyyy", FR))}"
        }
        else -> "à partir du " + e.jour.format(DateTimeFormatter.ofPattern("d MMMM", FR))
    }.replaceFirstChar { it.uppercase() }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("‹", style = txt.copy(fontSize = 24.sp, color = IgorColors.pale),
            modifier = Modifier.semantics { contentDescription = "Période d'avant" }.clickable(role = Role.Button) { a.onAvance(-1) }.padding(horizontal = 10.dp))
        Text(titre, style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium), textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
        Text("›", style = txt.copy(fontSize = 24.sp, color = IgorColors.pale),
            modifier = Modifier.semantics { contentDescription = "Période d'après" }.clickable(role = Role.Button) { a.onAvance(1) }.padding(horizontal = 10.dp))
        val ici = aujourdhui in GrilleAgenda.periode(e.vue, e.jour).let { it.first..it.second }
        if (!ici || e.vue == VueAgenda.LISTE && e.jour != aujourdhui) Pastille("Aujourd'hui", false, IgorColors.texte, a.onAujourdhui)
    }
}

/** La semaine : les journées entières en bandeau, puis sept colonnes d'heures. */
@Composable
internal fun VueSemaine(e: AgendaEtat, aujourdhui: LocalDate, zone: ZoneId, a: AgendaActions) {
    val jours = e.semaine()
    val visibles = e.visibles()
    val blocs = GrilleAgenda.blocs(visibles, jours, zone)
    val journees = GrilleAgenda.journees(visibles, jours, zone)
    val heures = GrilleAgenda.heures(blocs)
    val marge = 34.dp
    Column(Modifier.fillMaxSize()) {
        // Les lettres et numéros des jours ; toucher un jour ouvre la vue Jour.
        Row(Modifier.fillMaxWidth().padding(start = marge, end = 8.dp, top = 6.dp)) {
            jours.forEachIndexed { i, d ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { a.onJourOuvert(d) }.padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(LETTRES[i], style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
                    Text("${d.dayOfMonth}", style = txt.copy(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (d == aujourdhui) IgorColors.rouge else IgorColors.texte))
                }
            }
        }
        if (journees.isNotEmpty()) BoxWithConstraints(Modifier.fillMaxWidth().padding(start = marge, end = 8.dp, top = 4.dp)) {
            val col = maxWidth / 7
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                journees.take(3).forEach { (o, r) ->
                    Box(Modifier.fillMaxWidth().height(20.dp)) {
                        Text(o.titre, style = txt.copy(fontSize = 11.sp, color = IgorColors.fond), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.offset(x = col * r.first).width(col * (r.last - r.first + 1) - 2.dp).fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp)).background(Color(e.couleur(o))).clickable { a.onFeuille(FeuilleAgenda.Ouvert(o.id)) }
                                .padding(horizontal = 5.dp, vertical = 2.dp))
                    }
                }
                if (journees.size > 3) Text("+ ${journees.size - 3}", style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd))
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(1.dp).background(IgorColors.trait))
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            val hauteur = HEURE * (heures.last - heures.first)
            Box(Modifier.fillMaxWidth().height(hauteur + 16.dp).padding(top = 8.dp)) {
                // Les heures et leurs traits.
                for (h in heures) {
                    val y = HEURE * (h - heures.first)
                    Text("%02d".format(h % 24), style = txt.copy(fontSize = 10.sp, color = IgorColors.sourd), modifier = Modifier.offset(x = 8.dp, y = y - 6.dp))
                    Box(Modifier.offset(x = marge, y = y).padding(end = 8.dp).fillMaxWidth().height(1.dp).background(IgorColors.trait))
                }
                BoxWithConstraints(Modifier.padding(start = marge, end = 8.dp).fillMaxSize()) {
                    val col = maxWidth / 7
                    // Aujourd'hui, en fond.
                    jours.indexOf(aujourdhui).takeIf { it >= 0 }?.let { i ->
                        Box(Modifier.offset(x = col * i).width(col).fillMaxHeight().background(IgorColors.carte.copy(alpha = 0.6f)))
                    }
                    blocs.forEach { b ->
                        val large = col / b.colonnes
                        val y = HEURE * ((b.debutMin - heures.first * 60) / 60f)
                        val h = HEURE * ((b.finMin - b.debutMin) / 60f)
                        val c = Color(e.couleur(b.o))
                        Box(Modifier.offset(x = col * b.jour + large * b.colonne, y = y).width(large - 2.dp).height(h - 1.dp)
                            .clip(RoundedCornerShape(5.dp)).background(c.copy(alpha = 0.28f))
                            .border(1.dp, if (b.o.enAttente) IgorColors.ambre else c.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
                            .semantics { contentDescription = b.o.titre }
                            .clickable(role = Role.Button) { a.onFeuille(FeuilleAgenda.Ouvert(b.o.id)) }.padding(horizontal = 3.dp, vertical = 2.dp)) {
                            Text(b.o.titre, style = txt.copy(fontSize = 10.sp, lineHeight = 12.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Le mois : la grille de ses semaines, des pastilles par jour ; toucher un jour ouvre la vue Jour. */
@Composable
internal fun VueMois(e: AgendaEtat, aujourdhui: LocalDate, zone: ZoneId, a: AgendaActions) {
    val semaines = GrilleAgenda.mois(e.jour)
    Column(Modifier.fillMaxSize().padding(horizontal = 10.dp).padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            LETTRES.forEach { Text(it, style = txt.copy(fontSize = 11.sp, color = IgorColors.sourd), textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        semaines.forEach { s ->
            Row(Modifier.fillMaxWidth().weight(1f)) {
                s.forEach { d ->
                    val dans = d.month == e.jour.month
                    val l = e.duJour(d, zone)
                    Column(Modifier.weight(1f).fillMaxHeight().padding(1.dp).clip(RoundedCornerShape(8.dp))
                        .background(if (d == aujourdhui) IgorColors.carte2 else IgorColors.carte.copy(alpha = if (dans) 1f else 0.35f))
                        .semantics { contentDescription = HeuresAgenda.jour(d) + " : " + l.size + " événement" + if (l.size > 1) "s" else "" }
                        .clickable(role = Role.Button) { a.onJourOuvert(d) }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${d.dayOfMonth}", style = txt.copy(fontSize = 13.sp, fontWeight = if (d == aujourdhui) FontWeight.Medium else FontWeight.Normal,
                            color = when { d == aujourdhui -> IgorColors.rouge; dans -> IgorColors.texte; else -> IgorColors.sourd }))
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                            l.take(3).forEach { o -> Box(Modifier.size(6.dp).clip(CircleShape).background(Color(e.couleur(o)))) }
                        }
                        if (l.size > 3) Text("+${l.size - 3}", style = txt.copy(fontSize = 10.sp, color = IgorColors.sourd))
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** Les calendriers à montrer : une case par calendrier, sa couleur devant. */
@Composable
internal fun FiltreCalendriers(e: AgendaEtat, a: AgendaActions) {
    TitreFeuille("Calendriers montrés", "Le choix reste sur ce téléphone.")
    Spacer(Modifier.height(6.dp))
    val cals = e.agenda?.calendriers ?: emptyList()
    if (cals.isEmpty()) Text("Aucun calendrier.", style = txt.copy(color = IgorColors.sourd))
    cals.forEach { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(c.couleur)))
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                Case(c.nom, e.montre(c.id), if (c.ecriture) null else "lecture seule") { a.onCalendrier(c.id) }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

package work.igor.telephone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.ChoixAgenda
import work.igor.telephone.coeur.GrilleAgenda
import work.igor.telephone.coeur.HeuresAgenda
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Le widget de l'agenda pour l'écran d'accueil (chantier « agenda et notes », § 3), étirable autant qu'on veut : le
 * contenu suit la taille (WidgetAgendaChoix, pur). Lu par le client signé du site (aucune clé dans le widget), au plus
 * toutes les 30 min, à l'ouverture de l'application et quand l'agenda change dans l'application ; la dernière lecture
 * est gardée (ce qu'il affiche seulement) pour les fois où le site ne répond pas. Pas d'écran verrouillé
 * (`widgetCategory="home_screen"`). Réservé au téléphone ; avec le verrou d'Igor, les heures sans les titres.
 */

/** Ce que le widget sait montrer. */
sealed interface EtatWidgetAgenda {
    /** Pas appairé, pas un téléphone, ou sans droit à l'agenda : « Ouvrez Igor ». */
    data object OuvrezIgor : EtatWidgetAgenda
    /** [masque] : le verrou d'Igor est choisi ; [occurrences] ne portent alors que leurs heures (WidgetAgendaChoix.masque). */
    data class Pret(val agenda: Agenda, val occurrences: List<OccurrenceAgenda>, val masques: Set<String> = emptySet(), val masque: Boolean = false) : EtatWidgetAgenda {
        fun zone(): ZoneId = agenda.fuseau?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        fun visibles() = occurrences.filter { it.calendrier !in masques }
        fun couleur(o: OccurrenceAgenda): Long = agenda.calendriers.firstOrNull { it.id == o.calendrier }?.couleur ?: ClientAgenda.SOURD
    }
}

internal object DonneesAgendaWidget {
    const val PREFS = "igor-widget-agenda"
    /** Une lecture de moins de 5 min suffit (choisir un jour dans la grille ne relit pas le site). */
    private const val FRAIS_MS = 5 * 60_000L

    suspend fun charge(ctx: Context, force: Boolean = false): EtatWidgetAgenda {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val masques = ChoixAgenda.masques(ctx.getSharedPreferences("igor-agenda", Context.MODE_PRIVATE).getString("masques", null))
        val store = Store(ctx)
        val acces = WidgetAgendaChoix.acces(store.role, AppLock.mode(ctx))
        if (store.saved == null || acces == AccesWidgetAgenda.RIEN) { p.edit().clear().apply(); return EtatWidgetAgenda.OuvrezIgor }
        val lu = p.getLong("lu", 0)
        val frais = !force && System.currentTimeMillis() - lu in 0..FRAIS_MS
        if (!frais) {
            val r = withTimeoutOrNull(12_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull null
                    try {
                        val cl = ClientAgenda(c.porte())
                        val cal = cl.calendriersBruts()
                        val ag = ClientAgenda.lisAgenda(cal)
                        val zone = ag.fuseau?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
                        val (de, a) = WidgetAgendaChoix.periode(LocalDate.now(zone))
                        cal to cl.evenementsBruts(de, a)
                    } finally { Site.keep(ctx, c) }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                    // Plus de droit à l'agenda (403), ou plus reconnu (401) : rien n'est gardé, « Ouvrez Igor ».
                    if (e.status == 401 || e.status == 403) { p.edit().clear().apply(); return@withTimeoutOrNull "refus" to "" }
                    null
                } catch (_: Exception) { null }
            }
            if (r?.first == "refus") return EtatWidgetAgenda.OuvrezIgor
            // Gardé : seulement ce que le widget affiche (ni lieu, ni notes, ni l'état de Nextcloud).
            if (r != null) p.edit().putString("cal", WidgetAgendaChoix.cacheCalendriers(r.first)).putString("ev", WidgetAgendaChoix.cacheOccurrences(r.second))
                .putLong("lu", System.currentTimeMillis()).apply()
        }
        val cal = p.getString("cal", null) ?: return EtatWidgetAgenda.OuvrezIgor
        val ev = p.getString("ev", null) ?: return EtatWidgetAgenda.OuvrezIgor
        val masque = acces == AccesWidgetAgenda.MASQUE
        return runCatching {
            val l = ClientAgenda.lisOccurrences(ev)
            EtatWidgetAgenda.Pret(ClientAgenda.lisAgenda(cal), if (masque) WidgetAgendaChoix.masque(l) else l, masques, masque)
        }.getOrElse { EtatWidgetAgenda.OuvrezIgor }
    }
}

/** Le jour choisi dans la grille du mois (très grand widget), gardé par widget. */
private val JOUR_CHOISI = longPreferencesKey("jour")
private val JOUR = ActionParameters.Key<Long>("jour")
private val OUVRE = ActionParameters.Key<String>(Ouverture.EXTRA_OUVRE)
private val AGENDA = ActionParameters.Key<Boolean>(Ouverture.EXTRA_AGENDA)
private val NOUVEAU = ActionParameters.Key<Boolean>(Ouverture.EXTRA_NOUVEAU)

/** Un jour touché dans la grille du mois : sa liste dessous (sans relire le site). */
class ChoisirJourAgenda : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val j = parameters[JOUR] ?: return
        updateAppWidgetState(context, glanceId) { it[JOUR_CHOISI] = j }
        AgendaWidget().update(context, glanceId)
    }
}

class AgendaWidget(private val donnees: EtatWidgetAgenda? = null, private val maintenant: Long? = null) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = donnees ?: DonneesAgendaWidget.charge(context)
        provideContent {
            val choisi = currentState<Preferences>()[JOUR_CHOISI]?.let(LocalDate::ofEpochDay)
            ContenuAgendaWidget(d, LocalSize.current, maintenant ?: System.currentTimeMillis(), choisi)
        }
    }

    companion object {
        /** L'agenda a changé dans l'application : chaque widget relit le site. */
        suspend fun rafraichit(ctx: Context) {
            runCatching { DonneesAgendaWidget.charge(ctx, force = true); AgendaWidget().updateAll(ctx) }
        }
    }
}

class AgendaReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = AgendaWidget() }

private object A {
    val fond = ColorProvider(IgorColors.fond)
    val carte = ColorProvider(IgorColors.carte)
    val carte2 = ColorProvider(IgorColors.carte2)
    val texte = ColorProvider(IgorColors.texte)
    val pale = ColorProvider(IgorColors.pale)
    val sourd = ColorProvider(IgorColors.sourd)
    val rouge = ColorProvider(IgorColors.rouge)
    fun t(size: Int, color: ColorProvider = texte, weight: FontWeight = FontWeight.Normal) = TextStyle(color = color, fontSize = size.sp, fontWeight = weight)
}

private val FR = Locale.FRENCH
private val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")

private fun ouvreAgenda(o: OccurrenceAgenda? = null, nouveau: Boolean = false) = actionStartActivity<MainActivity>(
    if (o == null) actionParametersOf(AGENDA to true, NOUVEAU to nouveau)
    else WidgetAgendaChoix.ouvre(o)?.let { actionParametersOf(OUVRE to it, AGENDA to true) } ?: actionParametersOf(AGENDA to true),
)

private fun heure(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
fun ContenuAgendaWidget(d: EtatWidgetAgenda, taille: DpSize, maintenant: Long, choisi: LocalDate? = null) {
    val forme = WidgetAgendaChoix.forme(taille.width.value, taille.height.value)
    Box(GlanceModifier.fillMaxSize().background(A.fond).cornerRadius(22.dp).padding(12.dp)) {
        if (d !is EtatWidgetAgenda.Pret) {
            Column(GlanceModifier.fillMaxSize().clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
                Text("Agenda", style = A.t(12, A.pale))
                Text("Ouvrez Igor", style = A.t(16))
            }
            return@Box
        }
        val zone = d.zone()
        val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val l = d.visibles()
        // Jamais plus de 10 enfants par colonne (WidgetAgendaChoix.ENFANTS_MAX) : l'en-tête, puis un seul bloc.
        Column(GlanceModifier.fillMaxSize()) {
            if (forme != FormeWidget.PETIT) Entete(HeuresAgenda.jour(aujourdhui).replaceFirstChar { it.uppercase() })
            when (forme) {
                FormeWidget.PETIT -> Petit(d, l, maintenant, zone)
                FormeWidget.MOYEN -> {
                    val jour = WidgetAgendaChoix.duJour(l, aujourdhui, zone).filter { it.fin > maintenant }
                    val n = WidgetAgendaChoix.lignes(taille.height.value)
                    val elements = mutableListOf<@Composable () -> Unit>()
                    if (jour.isEmpty()) elements += { Text("Plus rien aujourd'hui.", style = A.t(13, A.pale)) }
                    jour.take(n).forEach { o -> elements += { Ligne(d, o, zone) } }
                    if (jour.size > n) elements += { Text("et ${jour.size - n} autre" + if (jour.size - n > 1) "s" else "", style = A.t(11, A.sourd)) }
                    Pile(elements)
                }
                FormeWidget.SEMAINE -> Column(GlanceModifier.fillMaxWidth()) {
                    Semaine(l, aujourdhui, zone)
                    val o = WidgetAgendaChoix.prochain(l, maintenant, zone)
                    if (taille.height.value >= 160f && o != null) { Spacer(GlanceModifier.height(4.dp)); Ligne(d, o, zone) }
                }
                FormeWidget.GRAND -> {
                    val jours = WidgetAgendaChoix.aVenir(l, aujourdhui, zone, WidgetAgendaChoix.lignes(taille.height.value), maintenant = maintenant)
                    val elements = mutableListOf<@Composable () -> Unit>()
                    if (jours.isEmpty()) elements += { Text("Rien de prévu ces deux semaines.", style = A.t(13, A.pale)) }
                    jours.forEach { (jour, evs) ->
                        elements += { Text(jourCourt(jour, aujourdhui), style = A.t(11, if (jour == aujourdhui) A.rouge else A.sourd, FontWeight.Medium), modifier = GlanceModifier.padding(top = 4.dp)) }
                        evs.forEach { o -> elements += { Ligne(d, o, zone) } }
                    }
                    Pile(elements)
                }
                FormeWidget.TRES_GRAND -> Column(GlanceModifier.fillMaxWidth()) {
                    val jour = choisi?.takeIf { it.month == aujourdhui.month && it.year == aujourdhui.year } ?: aujourdhui
                    Mois(d, l, aujourdhui, jour, zone, taille)
                    Spacer(GlanceModifier.height(6.dp))
                    val ev = WidgetAgendaChoix.duJour(l, jour, zone)
                    val place = WidgetAgendaChoix.lignes(taille.height.value - 7 * 30f - 30f)
                    val elements = mutableListOf<@Composable () -> Unit>()
                    elements += { Text(jourCourt(jour, aujourdhui), style = A.t(11, A.sourd, FontWeight.Medium)) }
                    if (ev.isEmpty()) elements += { Text("Rien de prévu.", style = A.t(13, A.pale)) }
                    ev.take(place).forEach { o -> elements += { Ligne(d, o, zone) } }
                    Pile(elements)
                }
            }
        }
    }
}

/** Une liste d'éléments rangée en paquets de 10 au plus (WidgetAgendaChoix.paquets) : Glance jetterait le reste. */
@Composable
private fun Pile(elements: List<@Composable () -> Unit>) {
    Column(GlanceModifier.fillMaxWidth()) {
        WidgetAgendaChoix.paquets(elements.size).forEach { r ->
            Column(GlanceModifier.fillMaxWidth()) { r.forEach { elements[it]() } }
        }
    }
}

private fun jourCourt(j: LocalDate, aujourdhui: LocalDate) = when (j) {
    aujourdhui -> "AUJOURD'HUI"
    aujourdhui.plusDays(1) -> "DEMAIN"
    else -> j.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR)).uppercase(FR)
}

@Composable
private fun Entete(titre: String) {
    Row(GlanceModifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(titre, style = A.t(14, weight = FontWeight.Medium), maxLines = 1, modifier = GlanceModifier.defaultWeight().clickable(ouvreAgenda()))
        Box(GlanceModifier.size(30.dp).background(A.carte2).cornerRadius(15.dp).clickable(ouvreAgenda(nouveau = true)), contentAlignment = Alignment.Center) {
            Text("+", style = A.t(18, weight = FontWeight.Medium))
        }
    }
}

/** Une ligne d'événement : sa couleur, son heure, son titre ; le toucher l'ouvre dans l'agenda. */
@Composable
private fun Ligne(d: EtatWidgetAgenda.Pret, o: OccurrenceAgenda, zone: ZoneId) {
    Row(GlanceModifier.fillMaxWidth().height(28.dp).clickable(ouvreAgenda(o)), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.width(3.dp).height(18.dp).background(ColorProvider(Color(d.couleur(o)))).cornerRadius(2.dp)) {}
        Spacer(GlanceModifier.width(8.dp))
        Text(if (o.journee) "journée" else heure(o.debut, zone), style = A.t(12, A.pale), modifier = GlanceModifier.width(52.dp))
        Text(o.titre, style = A.t(13), maxLines = 1)
    }
}

@Composable
private fun Petit(d: EtatWidgetAgenda.Pret, l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId) {
    val o = WidgetAgendaChoix.prochain(l, maintenant, zone)
    Column(GlanceModifier.fillMaxSize().clickable(ouvreAgenda(o))) {
        Text("Prochain rendez-vous", style = A.t(11, A.pale), maxLines = 1)
        if (o == null) { Text("Rien de prévu", style = A.t(16)); return@Column }
        val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
        val jour = WidgetAgendaChoix.jour(o.debut, zone)
        Text((if (jour != aujourdhui && !o.journee) jourCourt(jour, aujourdhui).lowercase(FR) + " " else "") + if (o.journee) "Journée" else heure(o.debut, zone),
            style = A.t(22, weight = FontWeight.Medium), maxLines = 1)
        // Verrou d'Igor choisi : le nombre de rendez-vous du jour, pas le titre.
        if (d.masque) {
            val n = WidgetAgendaChoix.duJour(l, aujourdhui, zone).count { it.fin > maintenant }
            Text(if (n > 0) "$n rendez-vous aujourd'hui" else "Verrouillé", style = A.t(13, A.pale), maxLines = 2)
        } else Text(o.titre, style = A.t(13), maxLines = 2)
    }
}

/** La grille du mois : chaque jour touché montre sa liste dessous ; un point sous les jours occupés. */
@Composable
private fun Mois(d: EtatWidgetAgenda.Pret, l: List<OccurrenceAgenda>, aujourdhui: LocalDate, choisi: LocalDate, zone: ZoneId, taille: DpSize) = Column(GlanceModifier.fillMaxWidth()) {
    // Une colonne à elle (titre, lettres, 6 semaines au plus : 8 enfants) : la liste du jour ne tombe plus au-delà de 10.
    Text(aujourdhui.format(DateTimeFormatter.ofPattern("MMMM yyyy", FR)).replaceFirstChar { it.uppercase() }, style = A.t(12, A.pale))
    Row(GlanceModifier.fillMaxWidth()) {
        LETTRES.forEach { Text(it, style = A.t(10, A.sourd).copy(textAlign = TextAlign.Center), modifier = GlanceModifier.defaultWeight()) }
    }
    GrilleAgenda.mois(aujourdhui).forEach { s ->
        Row(GlanceModifier.fillMaxWidth().height(30.dp)) {
            s.forEach { j ->
                val dans = j.month == aujourdhui.month
                val occupe = dans && WidgetAgendaChoix.duJour(l, j, zone).isNotEmpty()
                val fond = when { j == choisi -> A.texte; j == aujourdhui -> A.carte2; else -> A.fond }
                val couleur = when { j == choisi -> A.fond; j == aujourdhui -> A.rouge; dans -> A.texte; else -> A.sourd }
                Column(GlanceModifier.defaultWeight().height(28.dp).background(fond).cornerRadius(8.dp)
                    .let { m -> if (dans) m.clickable(actionRunCallback<ChoisirJourAgenda>(actionParametersOf(JOUR to j.toEpochDay()))) else m },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                    Text("${j.dayOfMonth}", style = A.t(12, couleur))
                    if (occupe) Box(GlanceModifier.size(4.dp).background(if (j == choisi) A.fond else A.pale).cornerRadius(2.dp)) {}
                }
            }
        }
    }
}

/** La semaine en cours (croquis 98) : les lettres, les numéros, aujourd'hui en rouge, un point sous les jours occupés. */
@Composable
private fun Semaine(l: List<OccurrenceAgenda>, aujourdhui: LocalDate, zone: ZoneId) {
    Row(GlanceModifier.fillMaxWidth().clickable(ouvreAgenda())) {
        WidgetAgendaChoix.semaine(l, aujourdhui, zone).forEachIndexed { i, (j, occupe) ->
            val auj = j == aujourdhui
            Column(GlanceModifier.defaultWeight().height(52.dp).background(if (auj) A.carte2 else A.fond).cornerRadius(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                Text(LETTRES[i], style = A.t(10, A.sourd))
                Text("${j.dayOfMonth}", style = A.t(14, if (auj) A.rouge else A.texte, if (auj) FontWeight.Medium else FontWeight.Normal))
                Box(GlanceModifier.size(4.dp).background(if (occupe) A.pale else A.fond).cornerRadius(2.dp)) {}
            }
        }
    }
}

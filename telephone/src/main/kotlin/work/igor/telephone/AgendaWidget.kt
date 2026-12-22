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
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.ChoixAgenda
import work.igor.telephone.coeur.GrilleAgenda
import work.igor.telephone.widgets.BarreAvancement
import work.igor.telephone.widgets.CarteWidget
import work.igor.telephone.widgets.Dessin
import work.igor.telephone.widgets.EnTeteB
import work.igor.telephone.widgets.OuvrezIgorWidget
import work.igor.telephone.widgets.S
import androidx.glance.ColorFilter
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.ContentScale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Le widget de l'agenda pour l'écran d'accueil (chantier « agenda et notes », § 3), étirable autant qu'on veut : le
 * contenu suit la taille (WidgetAgendaChoix, pur). Lu par le client signé du site (aucune clé dans le widget), au plus
 * toutes les 30 min, à l'ouverture de l'application et quand l'agenda change dans l'application ; la dernière lecture
 * est gardée (ce qu'il affiche seulement) pour les fois où le site ne répond pas. Habillé comme le widget vivant B
 * (croquis 100) : la forme qui compte est la grande forme mois (la date en tête, la grille, les rendez-vous du jour). Pas d'écran verrouillé
 * (`widgetCategory="home_screen"`). Réservé au téléphone ; avec le verrou d'Igor, les heures sans les titres.
 */

/** Ce que le widget sait montrer. */
sealed interface EtatWidgetAgenda {
    /** Pas appairé, pas un téléphone, ou sans droit à l'agenda : « Ouvrez Igor ». */
    data object OuvrezIgor : EtatWidgetAgenda
    /** [masque] : le verrou d'Igor est choisi ; [occurrences] ne portent alors que leurs heures (WidgetAgendaChoix.masque). */
    /** [nouveaux] : les rendez-vous apparus depuis moins de 10 min (id → vu la première fois), pour leur bord dessiné. */
    data class Pret(
        val agenda: Agenda, val occurrences: List<OccurrenceAgenda>, val masques: Set<String> = emptySet(), val masque: Boolean = false,
        val nouveaux: Map<String, Long> = emptyMap(),
    ) : EtatWidgetAgenda {
        fun zone(): ZoneId = agenda.fuseau?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()
        fun visibles() = occurrences.filter { it.calendrier !in masques }
        fun couleur(o: OccurrenceAgenda): Long = agenda.calendriers.firstOrNull { it.id == o.calendrier }?.couleur ?: ClientAgenda.SOURD
        /** Le nom du calendrier (« Perso ») ; rien avec le verrou d'Igor (les heures seulement). */
        fun nomCalendrier(o: OccurrenceAgenda): String = if (masque) "" else agenda.calendriers.firstOrNull { it.id == o.calendrier }?.nom ?: ""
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
            // Gardé : seulement ce que le widget affiche (ni lieu, ni notes, ni l'état de Nextcloud) ; et, pour le bord
            // dessiné des ajouts récents, les identifiants de la lecture et ceux apparus depuis moins de 10 min.
            if (r != null) {
                val ev = WidgetAgendaChoix.cacheOccurrences(r.second)
                val ids = runCatching { ClientAgenda.lisOccurrences(ev).map { it.id }.toSet() }.getOrDefault(emptySet())
                val maintenant = System.currentTimeMillis()
                val nouveaux = AgendaB.nouveaux(lisNouveaux(p.getString("nouveaux", null)), p.getString("ids", null)?.let(::lisIds), ids, maintenant)
                p.edit().putString("cal", WidgetAgendaChoix.cacheCalendriers(r.first)).putString("ev", ev)
                    .putString("ids", ids.joinToString("\n")).putString("nouveaux", ecrisNouveaux(nouveaux))
                    .putLong("lu", maintenant).apply()
            }
        }
        val cal = p.getString("cal", null) ?: return EtatWidgetAgenda.OuvrezIgor
        val ev = p.getString("ev", null) ?: return EtatWidgetAgenda.OuvrezIgor
        val masque = acces == AccesWidgetAgenda.MASQUE
        return runCatching {
            val l = ClientAgenda.lisOccurrences(ev)
            EtatWidgetAgenda.Pret(ClientAgenda.lisAgenda(cal), if (masque) WidgetAgendaChoix.masque(l) else l, masques, masque,
                lisNouveaux(p.getString("nouveaux", null)))
        }.getOrElse { EtatWidgetAgenda.OuvrezIgor }
    }

    private fun lisIds(s: String): Set<String> = s.split('\n').filter { it.isNotEmpty() }.toSet()
    private fun lisNouveaux(s: String?): Map<String, Long> = s.orEmpty().split('\n').mapNotNull { l ->
        val i = l.lastIndexOf(' ').takeIf { it > 0 } ?: return@mapNotNull null
        l.substring(i + 1).toLongOrNull()?.let { l.substring(0, i) to it }
    }.toMap()
    private fun ecrisNouveaux(m: Map<String, Long>) = m.entries.joinToString("\n") { "${it.key} ${it.value}" }
}

/** Le jour choisi dans la grille du mois (très grand widget), gardé par widget, et quand il a été touché. */
private val JOUR_CHOISI = longPreferencesKey("jour")
private val JOUR_CHOISI_A = longPreferencesKey("jour_a")
private val JOUR = ActionParameters.Key<Long>("jour")
private val OUVRE = ActionParameters.Key<String>(Ouverture.EXTRA_OUVRE)
private val AGENDA = ActionParameters.Key<Boolean>(Ouverture.EXTRA_AGENDA)
private val NOUVEAU = ActionParameters.Key<Boolean>(Ouverture.EXTRA_NOUVEAU)

/**
 * Un jour touché dans la grille du mois : sa liste dessous (sans relire le site), pendant 5 min ; un réveil non
 * réveillant ([RetourAgenda]) ramène ensuite le widget à aujourd'hui.
 */
class ChoisirJourAgenda : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val j = parameters[JOUR] ?: return
        updateAppWidgetState(context, glanceId) { it[JOUR_CHOISI] = j; it[JOUR_CHOISI_A] = System.currentTimeMillis() }
        AgendaWidget().update(context, glanceId)
        RetourAgenda.programme(context)
    }
}

/**
 * Le retour à aujourd'hui, 5 min après le dernier jour touché : AlarmManager en ELAPSED_REALTIME (ne réveille pas le
 * téléphone ; il passe au réveil suivant). Chaque widget au choix périmé l'oublie et se redessine. Non exporté.
 */
class RetourAgenda : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: android.content.Intent) {
        val fin = goAsync()
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            try { oublie(ctx) } finally { fin.finish() }
        }
    }

    companion object {
        fun programme(ctx: Context) {
            val am = ctx.getSystemService(android.app.AlarmManager::class.java) ?: return
            val pi = android.app.PendingIntent.getBroadcast(ctx, 7_100, android.content.Intent(ctx, RetourAgenda::class.java),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
            runCatching { am.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + WidgetAgendaChoix.CHOIX_MS + 5_000L, pi) }
        }

        suspend fun oublie(ctx: Context) {
            val maintenant = System.currentTimeMillis()
            val ids = runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(ctx).getGlanceIds(AgendaWidget::class.java) }.getOrDefault(emptyList())
            for (id in ids) runCatching {
                var change = false
                updateAppWidgetState(ctx, id) { p ->
                    if (p[JOUR_CHOISI] != null && !WidgetAgendaChoix.choixValide(p[JOUR_CHOISI_A], maintenant)) { p.remove(JOUR_CHOISI); p.remove(JOUR_CHOISI_A); change = true }
                }
                if (change) AgendaWidget().update(ctx, id)
            }
        }
    }
}

class AgendaWidget(private val donnees: EtatWidgetAgenda? = null, private val maintenant: Long? = null) : GlanceAppWidget() {

    /** Une erreur en se dessinant : le widget la dit (ErreurWidget) au lieu du message muet d'Android. */
    override fun onCompositionError(context: android.content.Context, glanceId: androidx.glance.GlanceId, appWidgetId: Int, throwable: Throwable) {
        android.util.Log.e("IgorWidget", "Agenda", throwable)
        work.igor.telephone.widgets.ErreurWidget.montre(context, appWidgetId, "Agenda", throwable)
    }
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = donnees ?: DonneesAgendaWidget.charge(context)
        val idAndroid = runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(context).getAppWidgetId(id) }.getOrNull()
        val dessin = Dessin(context, imposee = work.igor.telephone.widgets.BudgetImages.pour(context, idAndroid, bourse = false))
        provideContent {
            val etat = currentState<Preferences>()
            // Le jour touché vaut 5 min ; au-delà (ou sans heure de choix), aujourd'hui.
            val choisi = etat[JOUR_CHOISI]?.takeIf { WidgetAgendaChoix.choixValide(etat[JOUR_CHOISI_A], System.currentTimeMillis()) }?.let(LocalDate::ofEpochDay)
            ContenuAgendaWidget(d, LocalSize.current, maintenant ?: System.currentTimeMillis(), choisi, dessin)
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


/*
 * Le dessin, dans l'habit du vivant B (croquis 100) : la carte, l'en-tête œil + « Agenda · heure » + « + », la ligne de
 * titre (le jour et ce qui compte), des cases arrondies au trait de la couleur du calendrier, la barre d'avancement du
 * rendez-vous en cours, le bord dessiné d'un ajout récent (10 min).
 */

private val FR = Locale.FRENCH
private val LETTRES = listOf("L", "M", "M", "J", "V", "S", "D")

private fun ouvreAgenda(o: OccurrenceAgenda? = null, nouveau: Boolean = false) = actionStartActivity<MainActivity>(
    if (o == null) actionParametersOf(AGENDA to true, NOUVEAU to nouveau)
    else WidgetAgendaChoix.ouvre(o)?.let { actionParametersOf(OUVRE to it, AGENDA to true) } ?: actionParametersOf(AGENDA to true),
)

private fun heure(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }
private fun cp(argb: Long) = ColorProvider(Color(argb))
private fun teinte(argb: Long, part: Float) = ColorProvider(Color(Dessin.melange(argb.toInt(), Dessin.CARTE2, part)))

/** La hauteur d'une case (dp), et l'écart entre deux. */
private const val CASE = 52f
private const val CASE_PETITE = 44f
private const val ECART = 6f

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
fun ContenuAgendaWidget(d: EtatWidgetAgenda, taille: DpSize, maintenant: Long, choisi: LocalDate? = null, dessin: Dessin? = null) {
    val forme = WidgetAgendaChoix.forme(taille.width.value, taille.height.value)
    if (d !is EtatWidgetAgenda.Pret) {
        CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Agenda") }
        return
    }
    val zone = d.zone()
    val aujourdhui = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val l = d.visibles()
    val oeil = AgendaB.oeil(l, maintenant, zone, d::couleur)
    // Croquis 176, § 4 : 18 de marge autour de ce qui se voit. [largeur] est celle d'une boîte en relief (ses marges de 8
    // et 10 comprises) ; ce qui n'est pas en relief se pose dedans, aligné sur les blocs visibles.
    val largeur = taille.width.value - 18f
    val ctx = Contexte(d, l, maintenant, zone, aujourdhui, largeur, dessin)
    CarteWidget(GlanceModifier.fillMaxSize()) {
        // Jamais plus de 10 enfants par colonne (WidgetAgendaChoix.ENFANTS_MAX) : l'en-tête, la ligne de titre, puis des blocs.
        Column(GlanceModifier.fillMaxSize()) {
            if (forme == FormeWidget.PETIT) { Petit(ctx, oeil, taille); return@Column }
            EnTeteB(cp(oeil), "Agenda · ${heure(maintenant, zone)}", ouvreAgenda()) {
                Box(GlanceModifier.size(31.dp).background(S.bosseRond).padding(start = 2.dp, top = 2.dp, end = 3.dp, bottom = 3.dp).clickable(ouvreAgenda(nouveau = true)), contentAlignment = Alignment.Center) {
                    Text("+", style = S.t(16, weight = FontWeight.Medium))
                }
            }
            // (La plaque prend 26 en hauteur, l'en-tête 24 ; le bloc du prochain rendez-vous en grand en prend jusqu'à 33 de plus.)
            val reste = taille.height.value - 30f - 24f - (if (largeur >= 336f) 33f else 0f)
            when (forme) {
                FormeWidget.PETIT -> {}
                FormeWidget.MOYEN -> {
                    Titre(ctx, oeil)
                    Jour(ctx, reste - 34f)
                }
                FormeWidget.SEMAINE -> Column(GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
                    Column(S.dedans(GlanceModifier.fillMaxWidth())) { Semaine(ctx.dedans) }
                    val o = WidgetAgendaChoix.prochain(l, maintenant, zone)
                    if (taille.height.value >= 160f && o != null) CaseRdv(ctx, o, CASE, top = 8f)
                }
                FormeWidget.GRAND -> {
                    Titre(ctx, oeil)
                    AVenir(ctx, reste - 34f)
                }
                FormeWidget.TRES_GRAND -> {
                    Titre(ctx, oeil)
                    val jour = choisi?.takeIf { it.month == aujourdhui.month && it.year == aujourdhui.year } ?: aujourdhui
                    val semaines = GrilleAgenda.mois(aujourdhui).size
                    Column(S.dedans(GlanceModifier.fillMaxWidth())) { Mois(ctx.dedans, jour) }
                    val ev = WidgetAgendaChoix.duJour(l, jour, zone).filter { jour != aujourdhui || it.fin > maintenant }
                    val place = ((reste - 34f - 16f - semaines * 34f - 22f) / (CASE + ECART)).toInt().coerceAtLeast(1)
                    val elements = mutableListOf<@Composable () -> Unit>()
                    elements += { Text(etiquetteJour(jour, aujourdhui), style = S.t(11, S.sourd, FontWeight.Medium), modifier = S.dedans().padding(top = 8.dp)) }
                    val libre = jour == aujourdhui && WidgetAgendaChoix.duJour(l, jour, zone).isEmpty()
                    if (libre) elements += { Libre(ctx) }
                    else if (ev.isEmpty()) elements += { Text(if (jour == aujourdhui) "Plus rien aujourd'hui." else "Rien de prévu.", style = S.t(13, S.pale), modifier = S.dedans().padding(top = 4.dp)) }
                    ev.take(place).forEach { o -> elements += { CaseRdv(ctx, o, CASE, top = ECART) } }
                    Pile(elements)
                }
            }
        }
    }
}

/** Ce que chaque morceau du dessin lit. */
private class Contexte(
    val d: EtatWidgetAgenda.Pret, val l: List<OccurrenceAgenda>, val maintenant: Long, val zone: ZoneId,
    val aujourdhui: LocalDate, val largeur: Float, val dessin: Dessin?,
) {
    /** Le rendez-vous en cours ou le prochain : le seul en relief (croquis 175). */
    val prochain: OccurrenceAgenda? = WidgetAgendaChoix.prochain(l, maintenant, zone)
    /** Le même, à la largeur de ce qui se voit (pour ce qui n'est pas en relief). */
    val dedans: Contexte get() = Contexte(d, l, maintenant, zone, aujourdhui, largeur - S.MARGES, dessin)
    /** La largeur de ce qui se voit dans une boîte. */
    val vue: Float get() = largeur - S.MARGES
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

private fun etiquetteJour(j: LocalDate, aujourdhui: LocalDate): String {
    val nom = j.format(DateTimeFormatter.ofPattern("EEEE d", FR)).uppercase(FR)
    return when (j) {
        aujourdhui -> "AUJOURD'HUI · $nom"
        aujourdhui.plusDays(1) -> "DEMAIN · $nom"
        else -> j.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR)).uppercase(FR)
    }
}

/** La ligne de titre : le jour, et ce qui compte à la couleur de l'œil. */
@Composable
private fun Titre(c: Contexte, oeil: Long) {
    val t = AgendaB.titre(c.l, c.maintenant, c.zone)
    Row(S.dedans(GlanceModifier.fillMaxWidth()).padding(top = 4.dp, bottom = 2.dp).clickable(ouvreAgenda()), verticalAlignment = Alignment.CenterVertically) {
        Text(t.debut, style = S.t(17), maxLines = 1)
        Text(t.accent, style = S.t(17, cp(oeil)), maxLines = 1)
        if (t.fin.isNotEmpty()) Text(t.fin, style = S.t(17), maxLines = 1)
    }
}

/**
 * Une case de rendez-vous : le trait de la couleur du calendrier, l'heure et la fin, le titre (ou « Rendez-vous » avec
 * le verrou), le calendrier et ce qui compte (« dans 2 h 48 », « encore 40 min », « ajouté à l'instant ») ; en cours,
 * fond teinté et barre d'avancement ; ajouté il y a moins de 10 min, bord dessiné. [jour] : l'étiquette du jour à la place de l'heure.
 */
@Composable
private fun CaseRdv(c: Contexte, o: OccurrenceAgenda, hauteur: Float, top: Float = 0f, jour: String? = null) {
    val couleur = c.d.couleur(o)
    val nouveau = AgendaB.recent(c.d.nouveaux, o.id, c.maintenant)
    val avance = AgendaB.avancement(o, c.maintenant)
    val fond = when {
        nouveau && c.dessin != null -> GlanceModifier
        avance != null -> GlanceModifier.background(teinte(couleur, 0.16f)).cornerRadius(14.dp)
        // Croquis 175 : le prochain rendez-vous sort en relief, la suite de la journée est en creux.
        else -> if (c.prochain?.let { it.id == o.id && it.debut == o.debut } == true) S.relief(GlanceModifier) else GlanceModifier.background(S.creux).cornerRadius(14.dp)
    }
    val relief = !(nouveau && c.dessin != null) && avance == null && c.prochain?.let { it.id == o.id && it.debut == o.debut } == true
    val enGrand = jour == null && relief && c.largeur >= 336f
    // En relief, la boîte prend toute la largeur et porte ses marges (8 et 10) : 18 de plus en hauteur, dont ce que
    // l'écart du dessus peut rendre ; en grand, le bloc du croquis 176 : 63 de haut, un trait de 38, le titre de 18, les heures dessous.
    val haut = if (relief) (top - S.DEBUT).coerceAtLeast(0f) else top
    val h = if (enGrand) 63f + S.MARGES else if (relief) hauteur + S.DEBUT else hauteur
    Box(if (relief) GlanceModifier.padding(top = haut.dp) else S.dedans().padding(top = haut.dp)) {
        Box(fond.width((if (relief) c.largeur else c.vue).dp).height(h.dp).clickable(ouvreAgenda(o))) {
            if (nouveau && c.dessin != null) Image(ImageProvider(c.dessin.fondPointille(c.vue, hauteur, couleur.toInt())), null,
                GlanceModifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
            Row(GlanceModifier.fillMaxSize().padding(horizontal = (if (enGrand) 14 else 10).dp), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.width(3.dp).height((if (enGrand) 38f else hauteur * 0.62f).dp).background(cp(couleur)).cornerRadius(2.dp)) {}
                Spacer(GlanceModifier.width((if (enGrand) 12 else 8).dp))
                if (enGrand) {
                    // Croquis 176, § 4 : le titre, les heures dessous (« 09:30 · jusqu'à 11:00 »), le délai en grand, ambre, à droite.
                    Column(GlanceModifier.defaultWeight()) {
                        Text(o.titre, style = S.t(18, weight = FontWeight.Medium), maxLines = 1)
                        Text(if (o.journee) "journée" else heure(o.debut, c.zone) + " · jusqu'à " + heure(o.fin, c.zone), style = S.t(12, S.pale), maxLines = 1)
                    }
                    Text(AgendaB.relatif(o, c.maintenant, nouveau, c.zone), style = S.t(22, S.ambre), maxLines = 1, modifier = GlanceModifier.padding(start = 8.dp))
                    return@Row
                }
                Column(GlanceModifier.width(56.dp)) {
                    Text(jour ?: if (o.journee) "Jour." else heure(o.debut, c.zone), style = S.t(17, weight = FontWeight.Medium), maxLines = 1)
                    if (hauteur >= CASE) Text(if (o.journee) "journée" else heure(o.fin, c.zone), style = S.t(11, S.sourd), maxLines = 1)
                }
                Spacer(GlanceModifier.width(6.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text(o.titre, style = S.t(15, weight = FontWeight.Medium), maxLines = 1)
                    Row {
                        val cal = c.d.nomCalendrier(o)
                        if (cal.isNotEmpty()) Text("$cal · ", style = S.t(12, S.pale), maxLines = 1)
                        Text(AgendaB.relatif(o, c.maintenant, nouveau, c.zone), style = S.t(12, cp(couleur)), maxLines = 1)
                    }
                    if (avance != null) BarreAvancement(c.vue - 20f - 3f - 8f - 56f - 6f, avance, cp(couleur))
                }
            }
        }
    }
}

/** Le pied : demain, ou le rappel du verrou d'Igor. */
@Composable
private fun Pied(c: Contexte) {
    val texte = if (c.d.masque) "Verrou d'Igor : les titres restent dans l'application" else {
        val (o, autres) = AgendaB.demain(c.l, c.aujourdhui, c.zone)
        if (o == null) "Demain · rien de prévu"
        else "Demain · " + (if (o.journee) "journée " else heure(o.debut, c.zone) + " ") + o.titre + if (autres > 0) " · et $autres autre" + (if (autres > 1) "s" else "") else ""
    }
    Text(texte, style = S.t(12, S.pale), maxLines = 1, modifier = S.dedans().padding(top = 8.dp).clickable(ouvreAgenda()))
}

/** La forme « jour » (B1) : une case par rendez-vous du jour, le pied ; un jour libre, ce qui vient ensuite. */
@Composable
private fun Jour(c: Contexte, hauteur: Float) {
    val jour = WidgetAgendaChoix.duJour(c.l, c.aujourdhui, c.zone).filter { it.fin > c.maintenant }
    val n = ((hauteur - 24f) / (CASE + ECART)).toInt().coerceAtLeast(1)
    val elements = mutableListOf<@Composable () -> Unit>()
    if (jour.isEmpty()) {
        elements += { Libre(c) }
        val suite = WidgetAgendaChoix.aVenir(c.l, c.aujourdhui.plusDays(1), c.zone, 99, jours = 7).flatMap { it.second }.take((n - 1).coerceAtLeast(0))
        suite.forEach { o -> elements += { CaseRdv(c, o, CASE, top = ECART, jour = jourCourt(o, c)) } }
    } else {
        jour.take(n).forEach { o -> elements += { CaseRdv(c, o, CASE, top = ECART) } }
        if (jour.size > n) elements += { Text("et ${jour.size - n} autre" + if (jour.size - n > 1) "s" else "", style = S.t(11, S.sourd), modifier = S.dedans().padding(top = 4.dp)) }
    }
    elements += { Pied(c) }
    Pile(elements)
}

/** « Dim. », « Lun. » : le jour d'un rendez-vous à venir, dans la colonne de l'heure. */
private fun jourCourt(o: OccurrenceAgenda, c: Contexte): String {
    val j = WidgetAgendaChoix.jour(o.debut, c.zone)
    return j.format(DateTimeFormatter.ofPattern("EEE", FR)).replaceFirstChar { it.uppercase() }.let { if (it.endsWith(".")) it else "$it." }
}

/** La case d'un jour libre. */
@Composable
private fun Libre(c: Contexte) {
    Box(S.dedans().padding(top = ECART.dp)) {
        Row(GlanceModifier.width(c.vue.dp).height(CASE.dp).background(S.creux).cornerRadius(14.dp).padding(horizontal = 12.dp).clickable(ouvreAgenda()),
            verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.ic_case_rdv), null, GlanceModifier.size(22.dp), colorFilter = ColorFilter.tint(S.cyan))
            Spacer(GlanceModifier.width(12.dp))
            Column {
                val fini = WidgetAgendaChoix.duJour(c.l, c.aujourdhui, c.zone).isNotEmpty()
                Text(if (fini) "Plus rien aujourd'hui" else "Rien de prévu aujourd'hui", style = S.t(15, weight = FontWeight.Medium), maxLines = 1)
                val (o, _) = AgendaB.demain(c.l, c.aujourdhui, c.zone)
                Text(if (o != null) "Rien avant demain" else "Profitez-en", style = S.t(12, S.pale), maxLines = 1)
            }
        }
    }
}

/** La forme « jours à venir » : chaque jour et ses cases, plus petites. */
@Composable
private fun AVenir(c: Contexte, hauteur: Float) {
    val lignes = (hauteur / (CASE_PETITE + ECART)).toInt().coerceAtLeast(2)
    val jours = WidgetAgendaChoix.aVenir(c.l, c.aujourdhui, c.zone, lignes, maintenant = c.maintenant)
    val elements = mutableListOf<@Composable () -> Unit>()
    // Un jour libre (ou fini) : la case « Rien de prévu aujourd'hui » d'abord, puis ce qui vient (croquis 100, B1).
    if (jours.firstOrNull()?.first != c.aujourdhui) elements += { Libre(c) }
    jours.forEach { (jour, evs) ->
        elements += { Text(etiquetteJour(jour, c.aujourdhui), style = S.t(11, if (jour == c.aujourdhui) S.rouge else S.sourd, FontWeight.Medium), modifier = S.dedans().padding(top = 8.dp)) }
        evs.forEach { o -> elements += { CaseRdv(c, o, CASE_PETITE, top = 4f) } }
    }
    if (c.d.masque) elements += { Pied(c) }
    Pile(elements)
}

/** La petite forme : l'œil, le prochain rendez-vous et son heure ; avec le verrou, le nombre de rendez-vous du jour. */
@Composable
private fun Petit(c: Contexte, oeil: Long, taille: DpSize) {
    val o = WidgetAgendaChoix.prochain(c.l, c.maintenant, c.zone)
    // Croquis 176, § 4, le petit agenda quand il a la place : le jour en capitales, son grand chiffre, puis le prochain
    // rendez-vous dans un bloc en relief (titre, heure en ambre). Plus bas que 150, il garde sa forme serrée.
    if (taille.height.value >= 150f) {
        Column(GlanceModifier.fillMaxSize().clickable(ouvreAgenda(o))) {
            Text(c.aujourdhui.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, FR).uppercase(FR), style = S.t(11, S.pale, FontWeight.Medium), maxLines = 1, modifier = S.dedans())
            Text("${c.aujourdhui.dayOfMonth}", style = S.t(58), maxLines = 1, modifier = S.dedans())
            Spacer(GlanceModifier.defaultWeight())
            Column(S.relief(GlanceModifier.fillMaxWidth()).padding(horizontal = 14.dp)) {
                if (o == null) Text("Rien de prévu", style = S.t(14, S.pale), maxLines = 1)
                else {
                    val jour = WidgetAgendaChoix.jour(o.debut, c.zone)
                    val n = if (c.d.masque) WidgetAgendaChoix.duJour(c.l, c.aujourdhui, c.zone).count { it.fin > c.maintenant } else 0
                    Text(if (!c.d.masque) o.titre else if (n > 0) "$n rendez-vous" else "Verrouillé", style = S.t(15, weight = FontWeight.Medium), maxLines = 1)
                    Text((if (jour != c.aujourdhui && !o.journee) etiquetteJour(jour, c.aujourdhui).substringBefore(" ·").lowercase(FR) + " " else "") +
                        if (o.journee) "Journée" else heure(o.debut, c.zone), style = S.t(12, S.ambre), maxLines = 1)
                }
            }
        }
        return
    }
    Column(S.dedans(GlanceModifier.fillMaxSize()).clickable(ouvreAgenda(o))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.drawable.oeil), "Igor", GlanceModifier.size(12.dp), colorFilter = ColorFilter.tint(cp(oeil)))
            Spacer(GlanceModifier.width(6.dp))
            Text("Prochain rendez-vous", style = S.t(11, S.pale), maxLines = 1)
        }
        if (o == null) { Text("Rien de prévu", style = S.t(16)); return@Column }
        val jour = WidgetAgendaChoix.jour(o.debut, c.zone)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(GlanceModifier.width(3.dp).height(18.dp).background(cp(c.d.couleur(o))).cornerRadius(2.dp)) {}
            Spacer(GlanceModifier.width(6.dp))
            Text((if (jour != c.aujourdhui && !o.journee) etiquetteJour(jour, c.aujourdhui).substringBefore(" ·").lowercase(FR) + " " else "") +
                if (o.journee) "Journée" else heure(o.debut, c.zone), style = S.t(20, weight = FontWeight.Medium), maxLines = 1)
        }
        if (taille.height.value < 80f) return@Column
        // Verrou d'Igor choisi : le nombre de rendez-vous du jour, pas le titre.
        if (c.d.masque) {
            val n = WidgetAgendaChoix.duJour(c.l, c.aujourdhui, c.zone).count { it.fin > c.maintenant }
            Text(if (n > 0) "$n rendez-vous aujourd'hui" else "Verrouillé", style = S.t(13, S.pale), maxLines = 2)
        } else Text(o.titre, style = S.t(13), maxLines = 2)
    }
}

/** Les points d'un jour : une couleur par calendrier occupé (trois au plus). */
@Composable
private fun Points(c: Contexte, j: LocalDate) {
    val couleurs = AgendaB.couleursDuJour(c.l, j, c.zone, c.d::couleur)
    Row(GlanceModifier.height(5.dp)) {
        couleurs.forEachIndexed { i, k ->
            if (i > 0) Spacer(GlanceModifier.width(2.dp))
            Box(GlanceModifier.size(4.dp).background(cp(k)).cornerRadius(2.dp)) {}
        }
    }
}

/** La grille du mois en petites cases : aujourd'hui en rouge, le jour choisi éclairé, des points par calendrier. */
@Composable
private fun Mois(c: Contexte, choisi: LocalDate) = Column(GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
    Row(GlanceModifier.fillMaxWidth()) {
        LETTRES.forEach { Text(it, style = S.t(10, S.sourd).copy(textAlign = TextAlign.Center), modifier = GlanceModifier.defaultWeight()) }
    }
    GrilleAgenda.mois(c.aujourdhui).forEach { s ->
        Row(GlanceModifier.fillMaxWidth().height(34.dp).padding(top = 4.dp)) {
            s.forEachIndexed { i, j ->
                val dans = j.month == c.aujourdhui.month
                val fond = when {
                    j == c.aujourdhui -> teinte(AgendaB.ROUGE, 0.18f)
                    j == choisi -> ColorProvider(Color(Dessin.melange(Dessin.TEXTE, Dessin.CARTE2, 0.22f)))
                    else -> null
                }
                val couleur = when { j == c.aujourdhui -> S.rouge; dans -> S.texte; else -> S.sourd }
                // Sept cases sans espaceur (Glance garde 10 enfants au plus par rangée) : l'écart est une marge de la case.
                Box(GlanceModifier.defaultWeight().padding(horizontal = 2.dp)) {
                    Column(GlanceModifier.fillMaxWidth().height(30.dp).let { m -> if (fond != null) m.background(fond) else if (dans) m.background(S.creuxPetit) else m }.cornerRadius(9.dp)
                        .let { m -> if (dans) m.clickable(actionRunCallback<ChoisirJourAgenda>(actionParametersOf(JOUR to j.toEpochDay()))) else m },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                        Text("${j.dayOfMonth}", style = S.t(13, couleur, if (j == c.aujourdhui) FontWeight.Medium else FontWeight.Normal))
                        if (dans) Points(c, j)
                    }
                }
            }
        }
    }
}

/** La semaine en cours : sept cases, aujourd'hui en rouge, des points par calendrier occupé. */
@Composable
private fun Semaine(c: Contexte) {
    Row(GlanceModifier.fillMaxWidth().clickable(ouvreAgenda())) {
        WidgetAgendaChoix.semaine(c.l, c.aujourdhui, c.zone).forEachIndexed { i, (j, _) ->
            val auj = j == c.aujourdhui
            Box(GlanceModifier.defaultWeight().padding(horizontal = 2.5.dp)) {
                Column(GlanceModifier.fillMaxWidth().height(56.dp).let { m -> if (auj) m.background(teinte(AgendaB.ROUGE, 0.18f)) else m.background(S.creux) }.cornerRadius(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
                    Text(LETTRES[i], style = S.t(10, S.sourd))
                    Text("${j.dayOfMonth}", style = S.t(16, if (auj) S.rouge else S.texte, FontWeight.Medium))
                    Points(c, j)
                }
            }
        }
    }
}

package work.igor.telephone

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.currentState
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.ChoixAgenda
import work.igor.telephone.widgets.CarteWidget
import work.igor.telephone.widgets.OuvrezIgorWidget
import work.igor.telephone.widgets.PlaqueWidget
import work.igor.telephone.widgets.PeintureAgenda
import work.igor.telephone.widgets.Toile
import work.igor.telephone.widgets.ToileWidget
import work.igor.telephone.widgets.TouchersAgenda
import java.time.LocalDate
import java.time.ZoneId

/*
 * Le widget de l'agenda pour l'écran d'accueil (chantier « agenda et notes », § 3), étirable autant qu'on veut : le
 * contenu suit la taille (WidgetAgendaChoix, pur). Lu par le client signé du site (aucune clé dans le widget), au plus
 * toutes les 30 min, à l'ouverture de l'application et quand l'agenda change dans l'application ; la dernière lecture
 * est gardée (ce qu'il affiche seulement) pour les fois où le site ne répond pas. Dessiné en une
 * image nette, comme le widget Igor (croquis 186, planche B ; PeintureAgenda). Pas d'écran verrouillé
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
        provideContent {
            val etat = currentState<Preferences>()
            // Le jour touché vaut 5 min ; au-delà (ou sans heure de choix), aujourd'hui.
            val choisi = etat[JOUR_CHOISI]?.takeIf { WidgetAgendaChoix.choixValide(etat[JOUR_CHOISI_A], System.currentTimeMillis()) }?.let(LocalDate::ofEpochDay)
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


private fun ouvreAgenda(o: OccurrenceAgenda? = null, nouveau: Boolean = false) = actionStartActivity<MainActivity>(
    if (o == null) actionParametersOf(AGENDA to true, NOUVEAU to nouveau)
    else WidgetAgendaChoix.ouvre(o)?.let { actionParametersOf(OUVRE to it, AGENDA to true) } ?: actionParametersOf(AGENDA to true),
)

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
fun ContenuAgendaWidget(d: EtatWidgetAgenda, taille: DpSize, maintenant: Long, choisi: LocalDate? = null) {
    if (d !is EtatWidgetAgenda.Pret) {
        CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Agenda") }
        return
    }
    val toile = Toile(androidx.glance.LocalContext.current, taille.width.value, taille.height.value)
    PeintureAgenda(toile, d, maintenant, choisi, object : TouchersAgenda {
        override fun agenda() = ouvreAgenda()
        override fun nouveau() = ouvreAgenda(nouveau = true)
        override fun rendezVous(o: OccurrenceAgenda) = ouvreAgenda(o)
        override fun jour(j: LocalDate) = actionRunCallback<ChoisirJourAgenda>(actionParametersOf(JOUR to j.toEpochDay()))
    }).peins()
    PlaqueWidget { ToileWidget(toile) }
}

package work.igor.telephone.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.width
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.LockMode
import work.igor.commun.SiteException
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.Moments
import work.igor.commun.meteo.TypeCase
import work.igor.telephone.AppLock
import work.igor.telephone.Site
import work.igor.telephone.Store
import java.time.Instant
import java.time.ZoneId

/*
 * Le widget vivant d'Igor (croquis 186 et 187) : en tête l'œil (couleur du ton), « Igor · heure » et le casque s'il est
 * branché ; puis ce qu'Igor dit et ce qui compte à ce moment-là (CompositionVivant), dessiné en une image nette (Toile). Les moments arrivent par la connexion permanente
 * (`event: moment` → [DonneesMoments.recu]) ; sans elle, le widget lit `GET /site/app/moment` quand Android le redessine
 * (30 min). Hors ligne : la dernière lecture, et « dernier relevé ». Rien n'agit sur la maison depuis ici : toucher
 * ouvre seulement des pages de l'application.
 */

/** Ce que le widget vivant sait : rien (« Ouvrez Igor ») ou la liste des moments, son relevé, et s'il est hors ligne. */
sealed interface EtatVivantWidget {
    data object OuvrezIgor : EtatVivantWidget
    data class Pret(val liste: MomentListe?, val releve: Long? = null, val horsLigne: Boolean = false) : EtatVivantWidget
}

object DonneesMoments {
    const val PREFS = "igor-moments"
    /** Une lecture de moins de 5 min suffit : le flux pousse les changements. */
    private const val FRAIS_MS = 5 * 60_000L

    suspend fun charge(ctx: Context): EtatVivantWidget {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { p.edit().clear().apply(); enMemoire = null; return EtatVivantWidget.OuvrezIgor }
        var horsLigne = false
        if (System.currentTimeMillis() - p.getLong("lu", 0) !in 0..FRAIS_MS) {
            val r = withTimeoutOrNull(12_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull null
                    try { ClientMeteo(c.porte()).moment() } finally { Site.keep(ctx, c) }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                    // Plus de droit (401, 403) : rien n'est gardé.
                    if (e.status == 401 || e.status == 403) { p.edit().clear().apply(); enMemoire = null; return@withTimeoutOrNull MomentListe(-1, emptyList()) }
                    null
                } catch (_: Exception) { null }
            }
            if (r?.a == -1L) return EtatVivantWidget.OuvrezIgor
            if (r != null) garde(ctx, r) else horsLigne = true
        }
        val lu = p.getLong("lu", 0).takeIf { it > 0 }
        // La liste du disque (sans prénoms), ou la même gardée en mémoire avec ses prénoms.
        val disque = p.getString("liste", null)?.let(Moments::lis)
        val liste = enMemoire?.takeIf { disque != null && it.a == disque.a } ?: disque
        return EtatVivantWidget.Pret(liste, lu, horsLigne && lu != null)
    }

    /** L'instant d'une liste, ramené à maintenant s'il est à plus de 5 min devant (une horloge du site en avance ne bloque rien). */
    fun borne(a: Long, maintenant: Long): Long = if (a > maintenant + 5 * 60_000L) maintenant else a

    /**
     * Ce qui s'écrit sur le disque : jamais un prénom (la case « messages » y devient « N messages »), pour que la
     * promesse de l'interrupteur (« en mémoire seulement ») reste vraie. Les prénoms ne vivent qu'en mémoire ([enMemoire]).
     */
    fun pourDisque(l: MomentListe, maintenant: Long): String = Moments.ecris(CasesVivant.sansPrenoms(l.copy(a = borne(l.a, maintenant))))

    /** La dernière liste reçue, avec ses prénoms, le temps du processus seulement. */
    @Volatile private var enMemoire: MomentListe? = null

    /** Gardé seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture). */
    private fun garde(ctx: Context, l: MomentListe) {
        if (Store(ctx).saved == null) return
        val maintenant = System.currentTimeMillis()
        enMemoire = l.copy(a = borne(l.a, maintenant))
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("liste", pourDisque(l, maintenant)).putLong("lu", maintenant).apply()
    }

    /** Un moment poussé par le flux : gardé (jamais plus vieux que le précédent), puis le widget se redessine. */
    suspend fun recu(ctx: Context, l: MomentListe) {
        val avant = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("liste", null)?.let(Moments::lis)
        if (avant != null && avant.a > borne(l.a, System.currentTimeMillis())) return
        garde(ctx, l)
        runCatching { VivantWidget.relis(ctx) }
    }
}

class VivantWidget internal constructor(
    private val donnees: EtatVivantWidget? = null,
    private val maintenant: Long? = null,
    private val verrou: Boolean? = null,
    private val telephone: TelephoneLocal? = null,
    private val agendaPose: Boolean? = null,
    private val bourse: List<PageBande>? = null,
    private val transports: work.igor.commun.explorer.BandeFavoris.Bande? = null,
    private val comptes: ComptesAffiches? = null,
) : GlanceAppWidget() {
    constructor() : this(null)
    override val sizeMode = SizeMode.Exact

    /** Une erreur en se dessinant : le widget la dit (ErreurWidget) au lieu du message muet d'Android. */
    override fun onCompositionError(context: android.content.Context, glanceId: androidx.glance.GlanceId, appWidgetId: Int, throwable: Throwable) {
        android.util.Log.e("IgorWidget", "Igor", throwable)
        work.igor.telephone.widgets.ErreurWidget.montre(context, appWidgetId, "Igor", throwable)
    }

    /** Ce que le widget lit avant de se dessiner. */
    private class Entrees(val d: EtatVivantWidget, val verrou: Boolean, val jeton: String, val tel: TelephoneLocal, val agenda: Boolean, val valeurs: List<PageBande>,
        val proches: work.igor.commun.explorer.BandeFavoris.Bande?, val demain: CaseMoment?, val soldes: ComptesAffiches?, val revision: Int)

    private suspend fun lis(context: Context): Entrees {
        val r = revision.value
        val d = donnees ?: DonneesMoments.charge(context)
        val v = verrou ?: (AppLock.mode(context) != LockMode.None)
        val jeton = JetonWidget.de(context)
        val tel = telephone ?: EtatTelephone.lis(context)
        val agenda = agendaPose ?: EtatTelephone.agendaPose(context)
        // La bande Bourse : vos valeurs (relues au plus toutes les 15 min), seulement quand le widget sait quelque chose.
        val valeurs = bourse ?: if (d is EtatVivantWidget.Pret) DonneesBourse.pages(context) else emptyList()
        // Les transports favoris (croquis 161) : seulement près d'un arrêt favori ; jamais une erreur.
        val proches = transports ?: if (d is EtatVivantWidget.Pret) runCatching { ProchesFavoris.bande(context) }.getOrNull() else null
        // Les comptes courants (croquis 189) : seulement au propriétaire ; jamais une erreur.
        val soldes = comptes ?: if (d is EtatVivantWidget.Pret && donnees == null) try { DonneesComptes.lis(context) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) { null } else null
        // Le soir, le premier rendez-vous de demain (croquis 187) : lu comme le widget Agenda, mêmes droits, même verrou.
        val instant = maintenant ?: System.currentTimeMillis()
        val demain = if (d is EtatVivantWidget.Pret && !agenda && donnees == null && Instant.ofEpochMilli(instant).atZone(ZoneId.systemDefault()).hour >= 20)
            runCatching { RdvDemain.lis(context, instant) }.getOrNull() else null
        return Entrees(d, v, jeton, tel, agenda, valeurs, proches, demain, soldes, r)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        // Redessiné pour la musique seule : le reste, lu il y a peu, n'est pas redemandé au réseau.
        val gardees = dernieres?.takeIf { donnees == null && it.second.revision == revision.value && android.os.SystemClock.elapsedRealtime() - it.first < GARDE_MS }?.second
        val depart = gardees ?: lis(context).also { garde(it) }
        if (donnees == null) MusiqueAccueil.prepare(context)
        val gestes = MusiqueAccueil.intentions(context)
        provideContent {
            // Une session de Glance encore ouverte ne rappelle pas provideGlance : ce qui change est suivi ici.
            val r by revision.collectAsState()
            val e by produceState(depart, r) { if (r != value.revision) value = lis(context).also { garde(it) } }
            val musique by MusiqueAccueil.etat.collectAsState()
            val images by MusiqueAccueil.images.collectAsState()
            val pouls by MusiqueAccueil.pouls.collectAsState()
            val instant = maintenant ?: maxOf(pouls, System.currentTimeMillis())
            ContenuVivantWidget(e.d, e.verrou, LocalSize.current, instant, ZoneId.systemDefault(), e.jeton, e.tel, e.agenda, e.valeurs, e.proches, e.demain, e.soldes,
                if (donnees == null) ReglesMusiqueWidget.dansIgor(musique.musique, instant) else null, images, gestes)
        }
    }

    private fun garde(e: Entrees) { if (donnees == null) dernieres = android.os.SystemClock.elapsedRealtime() to e }

    companion object {
        /** Ce qui n'est pas la musique a changé : à relire. */
        private val revision = kotlinx.coroutines.flow.MutableStateFlow(0)
        private const val GARDE_MS = 25 * 60_000L
        @Volatile private var dernieres: Pair<Long, Entrees>? = null

        fun oublie() { dernieres = null; aRelire() }
        internal fun aRelire() { revision.update { it + 1 } }
        /** Le widget se redessine en relisant tout. */
        suspend fun relis(ctx: Context) { aRelire(); VivantWidget().updateAll(ctx) }
    }
}

class VivantReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = VivantWidget()
    override fun onUpdate(context: Context, appWidgetManager: android.appwidget.AppWidgetManager, appWidgetIds: IntArray) { VivantWidget.aRelire(); super.onUpdate(context, appWidgetManager, appWidgetIds) }
}

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
internal fun ContenuVivantWidget(
    d: EtatVivantWidget, verrou: Boolean, taille: DpSize, maintenant: Long, zone: ZoneId, jeton: String,
    tel: TelephoneLocal, agendaPose: Boolean, bourse: List<PageBande> = emptyList(),
    transports: work.igor.commun.explorer.BandeFavoris.Bande? = null, rdvDemain: CaseMoment? = null,
    comptes: ComptesAffiches? = null, musique: MusiqueAffichee? = null, images: Map<String, android.graphics.Bitmap> = emptyMap(), gestes: IntentionsMusique = IntentionsMusique.AUCUNE,
) {
    if (d !is EtatVivantWidget.Pret) { CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Igor") }; return }
    val ctx = androidx.glance.LocalContext.current
    val a = VivantAffiche.de(d.liste, verrou)
    val quand = Instant.ofEpochMilli(maintenant).atZone(zone)
    val l = taille.width.value
    val h = taille.height.value
    // Avec le verrou d'Igor, la case « messages » ne montre aucun prénom.
    val site = CasesVivant.visibles(CasesVivant.affichees(d.liste, verrou)?.cases.orEmpty(), agendaPose)
    val e = EntreeVivant(a.tete, a.tete?.phrase ?: a.vide, a.aussi, d.liste?.meteo,
        if (rdvDemain != null && !agendaPose && site.none { it.type == TypeCase.RDV }) listOf(rdvDemain) + site else site,
        bourse, transports, quand.hour, quand.dayOfWeek.value <= 5, comptes, musique)
    val decor = DecorVivant(ctx, PeintureVivant.argb(TonVivant.oeil(a.tete?.niveau, quand.hour)), EnTeteVivant.texte(maintenant, d.horsLigne, d.releve, zone),
        a.tete?.mot, tel.casque, maintenant, zone, jeton, ouvreExplorer(ctx), OuvreWidget.bourse(ctx), images, gestes)
    val toile = Toile(ctx, l, h)
    val plan = CompositionVivant.de(e, l, h) { t, w, s -> toile.lignes(t, w, s, if (TonVivant.alerte(a.tete?.niveau)) Toile.Graisse.MOYENNE else Toile.Graisse.NORMALE) }
    PeintureVivant(toile, e, decor).peins(plan)
    PlaqueWidget { ToileWidget(toile) }
}

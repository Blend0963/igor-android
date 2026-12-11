package work.igor.telephone.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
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
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.LockMode
import work.igor.commun.SiteException
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.Moments
import work.igor.telephone.AppLock
import work.igor.telephone.Site
import work.igor.telephone.Store
import java.time.LocalTime

/*
 * Le widget vivant d'Igor (croquis 98 ; conception « météo et widgets », § 4.3 et 5) : Igor dit en une phrase ce qui
 * se passe. Les moments arrivent par la connexion permanente (`event: moment` → [DonneesMoments.recu]) ; sans elle, le
 * widget lit `GET /site/app/moment` quand Android le redessine (30 min). Rien n'agit sur la maison depuis ici : les
 * boutons ouvrent seulement des pages.
 */

/** Ce que les widgets vivants savent : rien (« Ouvrez Igor ») ou la liste des moments. */
sealed interface EtatVivantWidget {
    data object OuvrezIgor : EtatVivantWidget
    data class Pret(val liste: MomentListe?) : EtatVivantWidget
}

object DonneesMoments {
    const val PREFS = "igor-moments"
    /** Une lecture de moins de 5 min suffit : le flux pousse les changements. */
    private const val FRAIS_MS = 5 * 60_000L

    suspend fun charge(ctx: Context): EtatVivantWidget {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (Store(ctx).saved == null) { p.edit().clear().apply(); return EtatVivantWidget.OuvrezIgor }
        if (System.currentTimeMillis() - p.getLong("lu", 0) !in 0..FRAIS_MS) {
            val r = withTimeoutOrNull(12_000) {
                try {
                    val c = Site.client(ctx) ?: return@withTimeoutOrNull null
                    try { ClientMeteo(c.porte()).moment() } finally { Site.keep(ctx, c) }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                    // Plus de droit (401, 403) : rien n'est gardé.
                    if (e.status == 401 || e.status == 403) { p.edit().clear().apply(); return@withTimeoutOrNull MomentListe(-1, emptyList()) }
                    null
                } catch (_: Exception) { null }
            }
            if (r?.a == -1L) return EtatVivantWidget.OuvrezIgor
            if (r != null) garde(ctx, r)
        }
        return EtatVivantWidget.Pret(p.getString("liste", null)?.let(Moments::lis))
    }

    /** L'instant d'une liste, ramené à maintenant s'il est à plus de 5 min devant (une horloge du site en avance ne bloque rien). */
    fun borne(a: Long, maintenant: Long): Long = if (a > maintenant + 5 * 60_000L) maintenant else a

    /** Gardé seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture). */
    private fun garde(ctx: Context, l: MomentListe) {
        if (Store(ctx).saved == null) return
        val maintenant = System.currentTimeMillis()
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("liste", Moments.ecris(l.copy(a = borne(l.a, maintenant)))).putLong("lu", maintenant).apply()
    }

    /** Un moment poussé par le flux : gardé (jamais plus vieux que le précédent), puis les deux widgets se redessinent. */
    suspend fun recu(ctx: Context, l: MomentListe) {
        val avant = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("liste", null)?.let(Moments::lis)
        if (avant != null && avant.a > borne(l.a, System.currentTimeMillis())) return
        garde(ctx, l)
        runCatching { VivantWidget().updateAll(ctx) }
        runCatching { VivantLoisirsWidget().updateAll(ctx) }
    }
}

open class VivantWidget internal constructor(
    private val loisirs: Boolean,
    private val donnees: EtatVivantWidget? = null,
    private val heure: Int? = null,
    private val verrou: Boolean? = null,
) : GlanceAppWidget() {
    constructor() : this(false)
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = donnees ?: DonneesMoments.charge(context)
        val v = verrou ?: (AppLock.mode(context) != LockMode.None)
        val jeton = JetonWidget.de(context)
        provideContent { ContenuVivantWidget(d, loisirs, v, LocalSize.current, heure ?: LocalTime.now().hour, jeton) }
    }
}

class VivantLoisirsWidget internal constructor(donnees: EtatVivantWidget? = null, heure: Int? = null, verrou: Boolean? = null) :
    VivantWidget(true, donnees, heure, verrou) {
    constructor() : this(null)
}

class VivantReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = VivantWidget() }
class VivantLoisirsReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = VivantLoisirsWidget() }

@Composable
fun ContenuVivantWidget(d: EtatVivantWidget, loisirs: Boolean, verrou: Boolean, taille: DpSize, heure: Int, jeton: String) {
    val titre = if (loisirs) "Igor · loisirs et homelab" else "Igor"
    if (d !is EtatVivantWidget.Pret) { CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget(titre) }; return }
    val a = VivantAffiche.de(d.liste, loisirs, verrou)
    val m = a.tete
    val ton = TonVivant.oeil(m?.niveau, heure)
    CarteWidget(GlanceModifier.fillMaxSize(), bord = if (TonVivant.alerte(m?.niveau)) S.bord(ton) else null) {
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OeilWidget(ton, 24, GlanceModifier.clickable(OuvreWidget.demander(null)))
                Spacer(GlanceModifier.width(8.dp))
                Text(titre, style = S.t(12, S.pale), maxLines = 1, modifier = GlanceModifier.defaultWeight())
            }
            Spacer(GlanceModifier.height(8.dp))
            if (m == null) {
                Text(a.vide, style = S.t(17), maxLines = 2, modifier = GlanceModifier.clickable(OuvreWidget.conversation()))
                return@Column
            }
            // La phrase : toucher ouvre la conversation (Glance ne colore pas un mot dans un texte : le mot n'est pas coloré).
            Text(m.phrase, style = S.t(17), maxLines = 3, modifier = GlanceModifier.fillMaxWidth().clickable(OuvreWidget.conversation()))
            if (m.source.isNotEmpty()) Text(m.source, style = S.t(11, S.sourd), maxLines = 1, modifier = GlanceModifier.padding(top = 3.dp))
            Spacer(GlanceModifier.defaultWeight())
            if (m.actions.isNotEmpty()) Row(GlanceModifier.fillMaxWidth()) {
                m.actions.forEachIndexed { i, act ->
                    if (i > 0) Spacer(GlanceModifier.width(6.dp))
                    Box(GlanceModifier.background(if (i == 0) S.fondClair else S.carte2).cornerRadius(15.dp).padding(horizontal = 12.dp, vertical = 6.dp)
                        .clickable(OuvreWidget.de(act.ouvre, m.phrase, jeton))) {
                        Text(act.label, style = S.t(12, if (i == 0) S.texteSombre else S.texte, FontWeight.Medium), maxLines = 1)
                    }
                }
            }
            if (FormesWidgets.vivantComplet(taille.width.value, taille.height.value) && a.aussi.isNotEmpty()) {
                Spacer(GlanceModifier.height(8.dp))
                Text("Aussi :", style = S.t(11, S.sourd))
                a.aussi.forEach { o ->
                    Row(GlanceModifier.fillMaxWidth().padding(top = 3.dp).clickable(OuvreWidget.conversation()), verticalAlignment = Alignment.CenterVertically) {
                        Box(GlanceModifier.size(7.dp).background(S.point(o.niveau)).cornerRadius(4.dp)) {}
                        Spacer(GlanceModifier.width(7.dp))
                        Text(o.phrase, style = S.t(12, S.pale), maxLines = 1)
                    }
                }
            }
        }
    }
}

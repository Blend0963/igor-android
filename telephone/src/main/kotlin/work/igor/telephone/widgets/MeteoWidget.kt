package work.igor.telephone.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.getAppWidgetState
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
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.SiteException
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.LectureMeteo
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.MeteoComplete
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.meteo.Ciel
import work.igor.telephone.meteo.DernierePosition
import work.igor.telephone.meteo.PhraseMeteo
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Le widget Météo (croquis 97 ; conception « météo et widgets », § 5) : le lieu choisi à la pose (Maison par défaut,
 * Ici — ce choix vaut accord pour la position arrondie —, ou un lieu enregistré : MeteoWidgetConfig), qui grandit en ajoutant des lignes (2×1, 2×2, 4×2, 4×3). Lu par
 * la porte signée du site, gardé 10 min par lieu (le corps du site, qui n'a jamais de coordonnées). Toucher : l'écran
 * Météo sur ce lieu.
 */

/** Le lieu choisi pour ce widget (son état Glance) ; absent : Maison (Ici ne part jamais sans choix explicite). */
internal val LIEU_WIDGET = stringPreferencesKey("lieu")

sealed interface EtatMeteoWidget {
    data object OuvrezIgor : EtatMeteoWidget
    data object SansPosition : EtatMeteoWidget
    data class Indisponible(val raison: String) : EtatMeteoWidget
    /** [maison] : la maison en petit, sous « Ici » (si elle est déjà lue). */
    data class Pret(val m: MeteoComplete, val maison: MeteoComplete? = null) : EtatMeteoWidget
}

object DonneesMeteoWidget {
    const val PREFS = "igor-widget-meteo"
    private const val FRAIS_MS = 10 * 60_000L

    suspend fun charge(ctx: Context, lieu: String): EtatMeteoWidget {
        if (Store(ctx).saved == null) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply(); return EtatMeteoWidget.OuvrezIgor }
        val e = lis(ctx, lieu)
        if (e is EtatMeteoWidget.Pret && lieu == LieuMeteo.ICI && !e.m.procheMaison) {
            val maison = lis(ctx, LieuMeteo.MAISON) as? EtatMeteoWidget.Pret
            return e.copy(maison = maison?.m)
        }
        return e
    }

    private suspend fun lis(ctx: Context, lieu: String): EtatMeteoWidget {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val garde = p.getString("m:$lieu", null)?.let(LectureMeteo::lis)
        if (garde != null && System.currentTimeMillis() - p.getLong("lu:$lieu", 0) in 0..FRAIS_MS) return EtatMeteoWidget.Pret(garde)
        // Ici sans accord (oublié avec l'appairage) : rien ne part, le widget demande de rechoisir son lieu.
        if (lieu == LieuMeteo.ICI && !work.igor.telephone.meteo.ConsentementIci.accepte(ctx)) return EtatMeteoWidget.Indisponible("Touchez longuement le widget pour rechoisir son lieu.")
        val pos = if (lieu == LieuMeteo.ICI) DernierePosition.lis(ctx) ?: return garde?.let { EtatMeteoWidget.Pret(it) } ?: EtatMeteoWidget.SansPosition else null
        val r = withTimeoutOrNull(12_000) {
            try {
                val c = Site.client(ctx) ?: return@withTimeoutOrNull EtatMeteoWidget.OuvrezIgor
                try {
                    val (m, corps) = ClientMeteo(c.porte()).meteoEtCorps(lieu, pos?.lat, pos?.lon)
                    // Gardé seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture).
                    if (Store(ctx).saved != null) p.edit().putString("m:$lieu", corps).putLong("lu:$lieu", System.currentTimeMillis()).apply()
                    EtatMeteoWidget.Pret(m)
                } finally { Site.keep(ctx, c) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: SiteException) {
                when (e.status) {
                    401, 403 -> { p.edit().clear().apply(); EtatMeteoWidget.OuvrezIgor }
                    else -> EtatMeteoWidget.Indisponible(e.message ?: "La météo est indisponible.")
                }
            } catch (_: Exception) { null }
        }
        if (r is EtatMeteoWidget.Pret || r is EtatMeteoWidget.OuvrezIgor) return r
        return garde?.let { EtatMeteoWidget.Pret(it) } ?: r ?: EtatMeteoWidget.Indisponible("Le site ne répond pas.")
    }

    /** Le nom montré : « Maison », « Ici · Levallois-Perret », « Ici · à la maison », ou le nom du lieu enregistré. */
    fun nom(lieu: String, m: MeteoComplete): String = when (lieu) {
        LieuMeteo.MAISON -> "Maison"
        LieuMeteo.ICI -> when {
            m.procheMaison -> "Ici · à la maison"
            m.lieu.nom != "Ici" -> "Ici · ${m.lieu.nom}"
            else -> "Ici"
        }
        else -> m.lieu.nom
    }
}

class MeteoWidget(private val donnees: EtatMeteoWidget? = null, private val lieuEssai: String? = null, private val maintenant: Long? = null) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val lieu = lieuEssai ?: getAppWidgetState(context, PreferencesGlanceStateDefinition, id)[LIEU_WIDGET]?.takeIf { LieuMeteo.idValide(it) } ?: LieuMeteo.MAISON
        val d = donnees ?: DonneesMeteoWidget.charge(context, lieu)
        val jeton = JetonWidget.de(context)
        provideContent {
            val choisi = lieuEssai ?: currentState<Preferences>()[LIEU_WIDGET]?.takeIf { LieuMeteo.idValide(it) } ?: lieu
            ContenuMeteoWidget(d, choisi, LocalSize.current, maintenant ?: System.currentTimeMillis(), ZoneId.systemDefault(), jeton)
        }
    }
}

class MeteoReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MeteoWidget() }

private fun deg(v: Double?) = v?.let { "${it.roundToInt()}°" } ?: "—"

@Composable
fun ContenuMeteoWidget(d: EtatMeteoWidget, lieu: String, taille: DpSize, maintenant: Long, zone: ZoneId, jeton: String) {
    val forme = FormesWidgets.meteo(taille.width.value, taille.height.value)
    CarteWidget(GlanceModifier.fillMaxSize().clickable(OuvreWidget.meteo(lieu, jeton))) {
        when (d) {
            EtatMeteoWidget.OuvrezIgor -> OuvrezIgorWidget("Météo")
            EtatMeteoWidget.SansPosition -> OuvrezIgorWidget("Météo · Ici", "Position inconnue : ouvrez Igor.")
            is EtatMeteoWidget.Indisponible -> OuvrezIgorWidget("Météo", d.raison)
            is EtatMeteoWidget.Pret -> PretMeteo(d, lieu, forme, maintenant, zone)
        }
    }
}

@Composable
private fun PretMeteo(d: EtatMeteoWidget.Pret, lieu: String, forme: FormeMeteo, maintenant: Long, zone: ZoneId) {
    val m = d.m
    val auj = Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
    val jour = m.jours.firstOrNull { it.date == auj }
    val ciel = Ciel.texte(m.maintenant.code, m.maintenant.jour)
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EtiquetteWidget(DonneesMeteoWidget.nom(lieu, m), GlanceModifier.defaultWeight())
            m.vigilance?.takeIf { it.couleur.rang >= CouleurVigilance.JAUNE.rang && forme != FormeMeteo.BANDE }?.let { v ->
                Box(GlanceModifier.background(if (v.couleur == CouleurVigilance.JAUNE) S.ambre else S.orange).cornerRadius(9.dp).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text("Vigilance ${v.couleur.cle}", style = S.t(10, S.texteSombre, FontWeight.Medium), maxLines = 1)
                }
            }
        }
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(deg(m.maintenant.temp), style = S.t(if (forme == FormeMeteo.BANDE) 28 else 38))
            Spacer(GlanceModifier.width(8.dp))
            Text(listOfNotNull(ciel, jour?.let { "${deg(it.max)} / ${deg(it.min)}" }).joinToString(" · "), style = S.t(12, S.pale), maxLines = 2,
                modifier = GlanceModifier.padding(bottom = 6.dp))
        }
        if (forme == FormeMeteo.BANDE) return@Column
        Text(PhraseMeteo.de(m, maintenant, zone), style = S.t(12), maxLines = 2)
        if (forme == FormeMeteo.LARGE || forme == FormeMeteo.GRAND) {
            Spacer(GlanceModifier.height(6.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                m.heures.filter { it.t > maintenant - 3_600_000L }.take(5).forEach { h ->
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${Instant.ofEpochMilli(h.t).atZone(zone).hour}h", style = S.t(10, S.pale))
                        Text(deg(h.temp), style = S.t(13))
                        Text(h.pluieProba?.takeIf { it >= 20 }?.let { "$it %" } ?: " ", style = S.t(10, S.cyan))
                    }
                }
            }
        }
        if (forme == FormeMeteo.GRAND) {
            Spacer(GlanceModifier.height(4.dp))
            // Dans une colonne à elle : Glance garde 10 enfants par colonne au plus.
            Column(GlanceModifier.fillMaxWidth()) { m.jours.filter { it.date.isAfter(auj) }.take(3).forEach { j ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 1.dp)) {
                    Text(j.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.FRENCH).replaceFirstChar { it.uppercase() }, style = S.t(12, S.pale), modifier = GlanceModifier.width(44.dp))
                    Text(Ciel.texte(j.code, true) ?: "", style = S.t(12, S.pale), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Text("${deg(j.min)}  ${deg(j.max)}", style = S.t(12).copy(textAlign = TextAlign.End))
                }
            } }
        }
        Spacer(GlanceModifier.defaultWeight())
        val bas = listOfNotNull(
            m.air?.let { "Air : ${Ciel.air(it.indice).lowercase()}" },
            d.maison?.let { "Maison ${deg(it.maintenant.temp)}" },
        )
        if (bas.isNotEmpty()) Text(bas.joinToString(" · "), style = S.t(11, S.pale), maxLines = 1)
    }
}

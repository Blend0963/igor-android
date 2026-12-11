package work.igor.telephone.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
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
import work.igor.telephone.AppLock
import work.igor.telephone.MainActivity
import work.igor.telephone.Site
import work.igor.telephone.WidgetData
import java.time.LocalDateTime

/*
 * Le widget Maison (conception « météo et widgets », § 5 ; remplace « Maison », « État », « Lampes », « Grand » et
 * « Page ») : la température intérieure, l'état, quatre tuiles. Un appui bascule une lampe, un volet ou un ventilateur
 * (ToggleAction et ses gardes) ; le portail, la serrure et l'alarme ouvrent l'application ; écran verrouillé : rien.
 */

private val ENTITY = ActionParameters.Key<String>("entite")
private val SERVICE = ActionParameters.Key<String>("service")

/** Une tuile touchée sur un widget : le site la bascule, puis chaque widget relit. */
class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        // Lecture seule quand le téléphone est verrouillé, quoi que montre le widget.
        if ((context.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked) return
        // Le verrou d'Igor, s'il est choisi : le widget ne fait rien, il ouvre Igor pour le lever.
        if (AppLock.mustAsk(context)) {
            context.startActivity(android.content.Intent(context, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val entity = parameters[ENTITY] ?: return
        val service = parameters[SERVICE] ?: return
        // L'état gardé fait foi, pas les paramètres : jamais une serrure, une alarme ou un portail depuis l'écran
        // d'accueil (ils ouvrent l'application), et seulement le service du domaine de l'entité.
        val etat = WidgetData.gardes(context)?.firstOrNull { it.entityId == entity }
        if (etat != null && EtatMaisonWidget.ouvreAppli(etat)) {
            context.startActivity(android.content.Intent(context, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        if (!EtatMaisonWidget.gestePermis(etat, service)) return
        Site.client(context)?.let { c -> runCatching { c.service(service, listOf(entity)) }; Site.keep(context, c) }
        WidgetData.refreshAll(context)
    }
}

class MaisonWidget(private val donnees: EtatMaisonWidget? = null, private val essai: Boolean = false) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = if (essai) donnees else WidgetData.states(context)?.let { EtatMaisonWidget.de(it, LocalDateTime.now()) }
        provideContent { ContenuMaisonWidget(d, LocalSize.current) }
    }
}

class MaisonReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MaisonWidget() }

@Composable
fun ContenuMaisonWidget(d: EtatMaisonWidget?, taille: DpSize) {
    CarteWidget(GlanceModifier.fillMaxSize()) {
        if (d == null) { OuvrezIgorWidget("Maison"); return@CarteWidget }
        Column(GlanceModifier.fillMaxSize()) {
            Row(GlanceModifier.fillMaxWidth().clickable(OuvreWidget.application()), verticalAlignment = Alignment.CenterVertically) {
                EtiquetteWidget("Maison")
                Spacer(GlanceModifier.width(8.dp))
                Text(listOfNotNull(d.dashboard.inside, d.dashboard.status.removeSuffix(".").lowercase()).joinToString(" · "), style = S.t(12, S.texte), maxLines = 1)
            }
            Spacer(GlanceModifier.height(8.dp))
            val rangees = FormesWidgets.rangeesMaison(taille.height.value)
            if (d.tuiles.isEmpty()) Text("Aucune lampe ni volet sur le site.", style = S.t(12, S.pale))
            else if (rangees == 1) Rangee(d.tuiles, GlanceModifier.defaultWeight())
            else d.tuiles.chunked(2).forEachIndexed { i, r ->
                if (i > 0) Spacer(GlanceModifier.height(6.dp))
                Rangee(r, GlanceModifier.defaultWeight())
            }
        }
    }
}

@Composable
private fun Rangee(tuiles: List<TuileWidget>, modifier: GlanceModifier) {
    Row(modifier.fillMaxWidth()) {
        tuiles.forEachIndexed { i, t ->
            if (i > 0) Spacer(GlanceModifier.width(6.dp))
            Tuile(t, GlanceModifier.defaultWeight().fillMaxSize())
        }
    }
}

@Composable
private fun Tuile(w: TuileWidget, modifier: GlanceModifier) {
    val t = w.tile
    val on = t.on
    val action = when {
        w.ouvreAppli -> OuvreWidget.application()
        t.enabled -> actionRunCallback<ToggleAction>(actionParametersOf(ENTITY to t.entityId, SERVICE to t.service))
        else -> null
    }
    Column(modifier.background(if (on) S.fondClair else S.carte2).cornerRadius(14.dp).padding(9.dp).let { if (action != null) it.clickable(action) else it }) {
        Box(GlanceModifier.size(7.dp).background(if (on) S.ambre else S.sourd).cornerRadius(4.dp)) {}
        Spacer(GlanceModifier.defaultWeight())
        Text(t.name, style = S.t(12, if (on) S.texteSombre else S.texte, FontWeight.Medium), maxLines = 1)
        Text(t.detail, style = S.t(11, if (on) S.texteSombre else S.pale), maxLines = 1)
    }
}

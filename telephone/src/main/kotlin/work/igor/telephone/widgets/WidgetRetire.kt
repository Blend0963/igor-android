package work.igor.telephone.widgets

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize

/*
 * Les widgets retirés par le widget vivant v2 (« Igor · loisirs et homelab », « Météo », « Maison ») : leurs récepteurs
 * restent, cachés de la liste des widgets (`widgetFeatures="hide_from_picker"`, Android 9 et plus), pour qu'un widget
 * déjà posé dise ce qu'il faut faire au lieu de disparaître sans un mot. Ils ne lisent rien et ne gardent rien.
 */
class WidgetRetire : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent { CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Igor", MESSAGE) } }
    }

    companion object {
        const val MESSAGE = "Ce widget a été retiré : posez le widget Igor"
    }
}

class VivantLoisirsReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WidgetRetire() }
class MeteoReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WidgetRetire() }
class MaisonReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WidgetRetire() }

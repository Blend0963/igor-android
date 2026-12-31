package work.igor.telephone.widgets

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.fillMaxSize
import work.igor.telephone.R

/**
 * Le widget Musique (croquis 243, B) : ce qui joue et ses boutons, en 4 × 1, 2 × 2, 4 × 2 et 4 × 4 ; sans musique, les
 * playlists et les dernières écoutes. Il ne lit rien lui-même : [MusiqueAccueil] lui pousse ce qui change.
 */
class MusiqueWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override fun onCompositionError(context: Context, glanceId: GlanceId, appWidgetId: Int, throwable: Throwable) {
        android.util.Log.e("IgorWidget", "Musique", throwable)
        ErreurWidget.montre(context, appWidgetId, "Musique", throwable)
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        MusiqueAccueil.prepare(context)
        val intentions = MusiqueAccueil.intentions(context)
        provideContent {
            // Suivi ici : une session de Glance encore ouverte ne rappelle pas provideGlance.
            val e by MusiqueAccueil.etat.collectAsState()
            val images by MusiqueAccueil.images.collectAsState()
            val pouls by MusiqueAccueil.pouls.collectAsState()
            ContenuMusiqueWidget(e, images, LocalSize.current, maxOf(pouls, System.currentTimeMillis()), intentions)
        }
    }
}

class MusiqueReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = MusiqueWidget() }

/** Le contenu du widget pour une taille : une fonction de ses données seules (les captures la dessinent telle quelle). */
@Composable
internal fun ContenuMusiqueWidget(e: EtatMusiqueWidget, images: Map<String, Bitmap>, taille: DpSize, maintenant: Long, intentions: IntentionsMusique) {
    if (!e.permis) { CarteWidget(GlanceModifier.fillMaxSize()) { OuvrezIgorWidget("Musique") }; return }
    val t = Toile(androidx.glance.LocalContext.current, taille.width.value, taille.height.value)
    PeintureMusique(t, images, maintenant, intentions).widget(e)
    PlaqueWidget(if (e.musique == null) R.drawable.widget_fond_verre else R.drawable.widget_fond_musique) { ToileWidget(t) }
}

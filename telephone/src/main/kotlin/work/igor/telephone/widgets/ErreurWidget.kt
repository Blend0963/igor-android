package work.igor.telephone.widgets

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.RemoteViews
import work.igor.telephone.R

/**
 * Un widget qui plante en se dessinant : au lieu du « Impossible d'afficher le contenu » d'Android, qui ne dit rien,
 * le widget écrit l'erreur (son nom et son message, retour du 20 décembre 2026). Elle reste sur le téléphone :
 * rien n'est envoyé ; elle est aussi gardée pour le prochain diagnostic.
 */
object ErreurWidget {
    const val LONGUEUR_MAX = 220
    private const val PREFS = "igor-widget-erreur"

    fun texte(widget: String, t: Throwable): String {
        val message = t.message?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }
        val brut = "$widget ne peut pas s'afficher : ${t.javaClass.simpleName}" + (message?.let { ", $it" } ?: "")
        return if (brut.length <= LONGUEUR_MAX) brut else brut.take(LONGUEUR_MAX - 1) + "…"
    }

    /** Montre l'erreur dans le widget et la garde (la dernière seulement). */
    fun montre(ctx: Context, appWidgetId: Int, widget: String, t: Throwable) {
        val txt = texte(widget, t)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("derniere", txt).putLong("a", System.currentTimeMillis()).apply()
        val rv = RemoteViews(ctx.packageName, R.layout.widget_erreur)
        rv.setTextViewText(R.id.widget_erreur_texte, txt)
        AppWidgetManager.getInstance(ctx).updateAppWidget(appWidgetId, rv)
    }

    /** La dernière erreur gardée, ou null. */
    fun derniere(ctx: Context): String? = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("derniere", null)
}

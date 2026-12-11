package work.igor.telephone.coeur

import android.content.Context
import work.igor.commun.horsligne.CopieAgenda
import java.time.LocalDate

/**
 * Les dernières lectures de l'agenda gardées par le téléphone (préférences privées, exclues des sauvegardes), pour
 * l'afficher sans le site (application sans la maison). Effacées à l'oubli de l'appairage.
 */
internal object CopieAgendaTelephone {
    private const val PREFS = "igor-agenda-copie"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized fun lecture(ctx: Context, de: LocalDate, a: LocalDate): CopieAgenda.Lecture? =
        CopieAgenda.lis(p(ctx).getString("copie", null)).lecture(de, a)

    /** Toute la copie (le mode dégradé lit l'agenda des prochains jours). */
    @Synchronized fun copie(ctx: Context): CopieAgenda = CopieAgenda.lis(p(ctx).getString("copie", null))

    @Synchronized fun garde(ctx: Context, de: LocalDate, a: LocalDate, calendriers: String, evenements: String) {
        // Gardée seulement si le téléphone est toujours appairé (l'oubli a pu passer pendant la lecture).
        if (work.igor.telephone.Store(ctx).saved == null) return
        val c = CopieAgenda.lis(p(ctx).getString("copie", null)).garde(de, a, calendriers, evenements, System.currentTimeMillis())
        p(ctx).edit().putString("copie", c.texte()).apply()
    }

    fun oublie(ctx: Context) { p(ctx).edit().clear().apply() }
}

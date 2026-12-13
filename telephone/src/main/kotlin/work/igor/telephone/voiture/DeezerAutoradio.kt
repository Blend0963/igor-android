package work.igor.telephone.voiture

import android.content.Context
import android.content.Intent
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.provider.MediaStore
import work.igor.commun.DeviceOrder
import work.igor.commun.musique.CommandeDeezer
import work.igor.commun.musique.PiloteDeezer
import work.igor.telephone.actions.IgorNotificationListener

/**
 * L'essai de pilotage de Deezer (réglage « Piloter Deezer (à essayer) », éteint au départ) : la session multimédia de
 * Deezer, lue avec l'accès aux notifications d'Igor (comme [MusiqueLocale]), reçoit lecture, pause, suivant, précédent
 * et la recherche (`playFromSearch`). Sans session (Deezer fermé), la recherche passe par `MEDIA_PLAY_FROM_SEARCH`
 * adressé au paquet de Deezer ; les autres commandes ne font rien. Jamais essayé sur le vrai autoradio : Android 10 peut
 * refuser d'ouvrir une activité depuis l'arrière-plan, et rien ne dit que Deezer suit `playFromSearch`.
 * Rend ce qui s'est passé, en mots, pour le journal de la voiture.
 */
internal object DeezerAutoradio {
    fun fait(ctx: Context, o: DeviceOrder.Deezer): String {
        val session = runCatching { session(ctx) }.getOrNull()
        if (session == null) {
            val recherche = o.recherche
            if (o.commande != CommandeDeezer.CHERCHER || recherche == null) return "Deezer n'a pas de session ouverte (ou l'accès aux notifications manque)."
            return if (ouvreRecherche(ctx, recherche)) "Recherche envoyée à Deezer." else "Deezer n'a pas pu être ouvert."
        }
        val t = session.transportControls
        when (o.commande) {
            CommandeDeezer.LECTURE -> t.play()
            CommandeDeezer.PAUSE -> t.pause()
            CommandeDeezer.SUIVANT -> t.skipToNext()
            CommandeDeezer.PRECEDENT -> t.skipToPrevious()
            CommandeDeezer.CHERCHER -> t.playFromSearch(o.recherche.orEmpty(), extras(o.recherche.orEmpty()))
        }
        return "Deezer : ${o.commande.mot} fait."
    }

    private fun session(ctx: Context): MediaController? {
        val m = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        val l = try { m.getActiveSessions(IgorNotificationListener.component(ctx)) } catch (_: SecurityException) { return null }
        return PiloteDeezer.choisit(l.map { it.packageName })?.let { l[it] }
    }

    private fun extras(texte: String) = Bundle().apply { PiloteDeezer.extrasRecherche(texte).forEach { (k, v) -> putString(k, v) } }

    private fun ouvreRecherche(ctx: Context, texte: String): Boolean = runCatching {
        val i = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(PiloteDeezer.PAQUET)
            .putExtras(extras(texte)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }.isSuccess
}

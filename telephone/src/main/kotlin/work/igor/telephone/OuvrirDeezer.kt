package work.igor.telephone

import android.content.Context
import android.content.Intent
import android.net.Uri
import work.igor.commun.musique.MusiqueParIgor

/**
 * « Ouvrir dans Deezer » (après une reconnaissance réussie) : l'adresse du morceau, par une intention ACTION_VIEW ;
 * l'application Deezer l'intercepte si elle est installée, sinon le navigateur l'ouvre. Seulement sur un appui, et le
 * numéro revalidé ([MusiqueParIgor.lienDeezer]) : un numéro mal formé n'ouvre rien.
 *
 * Non essayé sur un vrai appareil (autoradio, téléphone avec ou sans l'application Deezer).
 */
internal object OuvrirDeezer {
    fun ouvre(ctx: Context, numero: String): Boolean {
        val lien = MusiqueParIgor.lienDeezer(numero) ?: return false
        return runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(lien)).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }
}

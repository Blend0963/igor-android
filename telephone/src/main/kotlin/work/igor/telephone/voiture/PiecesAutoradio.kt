package work.igor.telephone.voiture

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.coeur.ClientPieces
import work.igor.commun.coeur.ResultatAgir
import work.igor.telephone.House
import work.igor.voiture.ecrans.parler.EtatParler
import work.igor.voiture.ecrans.parler.GesteRoulant

/**
 * Un grand bouton de pièce touché sur « Parler à Igor » (en roulant). « Dire » : la phrase part à Igor comme si la
 * personne l'avait dite ; ⚡ : `POST /site/app/pieces/agir` par la porte signée du site (jamais Home Assistant).
 * Choix : un ⚡ qui demande confirmation n'est PAS confirmé d'un toucher en roulant ; l'écran le dit et rien n'est fait
 * (le bouton reste dans le fil, à confirmer à l'arrêt).
 */
internal object PiecesAutoradio {
    suspend fun deroule(ctx: Context, g: GesteRoulant): EtatParler = when (g) {
        is GesteRoulant.Dire -> {
            val avant = House.talk.lines.value.size
            House.talk.say(g.texte, voix = true)
            val r = House.talk.lines.value.drop(avant).lastOrNull { !it.fromMe }
            when {
                r == null -> EtatParler.Echec("Igor n'a pas répondu.")
                r.failed -> EtatParler.Echec(r.text)
                else -> EtatParler.Repond(r.text, degrade = r.degrade)
            }
        }
        is GesteRoulant.Agir -> {
            val app = ctx.applicationContext
            val res = withContext(Dispatchers.IO) {
                val c = House.client(app) ?: return@withContext ResultatAgir.Refus("Cet autoradio n'est pas appairé à Igor.")
                ClientPieces(c.porte()).agir(g.jeton, false)
            }
            when (res) {
                is ResultatAgir.Fait -> EtatParler.Repond(res.message ?: "C'est fait.")
                is ResultatAgir.AConfirmer -> EtatParler.Echec("${res.question} À confirmer dans le fil, à l'arrêt.")
                is ResultatAgir.Refus -> EtatParler.Echec(res.texte)
            }
        }
    }
}

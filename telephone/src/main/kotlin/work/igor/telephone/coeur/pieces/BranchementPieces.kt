package work.igor.telephone.coeur.pieces

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import work.igor.commun.coeur.ClientPieces
import work.igor.commun.coeur.ResultatAgir
import work.igor.telephone.Explorer
import work.igor.telephone.House
import work.igor.telephone.musique.OuvrirAvecIgor

/**
 * Les boutons des pièces sur le téléphone et la tablette (le même code) : ⚡ et la météo par la porte signée du site
 * (`/site/app/pieces/…`), jamais Home Assistant ; « ouvrir » vers une vue de l'application.
 */
object PiecesTelephone {
    fun actions(ctx: Context, envoyer: ((String) -> Unit)?): ActionsPieces {
        val app = ctx.applicationContext
        return ActionsPieces(
            envoyer = envoyer,
            agir = { jeton, confirme ->
                withContext(Dispatchers.IO) {
                    val c = House.client(app) ?: return@withContext ResultatAgir.Refus("Cet appareil n'est pas appairé.")
                    ClientPieces(c.porte()).agir(jeton, confirme)
                }
            },
            meteo = { lieu -> withContext(Dispatchers.IO) { House.client(app)?.let { ClientPieces(it.porte()).meteo(lieu) } } },
            ouvrir = { cible, _ -> ouvre(app, cible) },
        )
    }

    /**
     * `cible.ecran` : `explorer` (la carte, si elle est dans l'application ; elle s'ouvre sur sa vue habituelle, sans
     * lieu : Explorer ne reçoit pas encore de lieu de dehors) ; `deezer` (le morceau, dans la page Musique d'Igor).
     */
    fun ouvre(ctx: Context, cible: Map<String, String>): Boolean = when (cible["ecran"]) {
        "explorer" -> Explorer.present(ctx).also { if (it) Explorer.ouvre(ctx) }
        "deezer" -> cible["deezer"]?.let { OuvrirAvecIgor.ouvre(ctx, it) } ?: false
        else -> false
    }
}

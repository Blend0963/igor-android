package work.igor.voiture.android

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Démarrer ou arrêter la lecture sans montrer l'écran, depuis une autre application de l'autoradio (Tasker,
 * MacroDroid). Deux actions, aucune donnée lue ; rien ne se passe hors du rôle « autoradio ».
 *
 * Une annonce n'atteint pas une application qu'Android a arrêtée de force (certains autoradios le font au contact
 * coupé) : [OrdreActivity] sert alors.
 */
class OrdreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Ordres.suit(context.applicationContext, intent.action)
}

/** Commun au récepteur et à l'activité invisible. Seule l'action est lue : jamais les données ni les extras de l'intention. */
internal object Ordres {
    fun suit(c: Context, action: String?) {
        when (val d = Demarrage.demande(action)) {
            is Demarrage.Demande.Demarrer -> Voiture.lance(c, d.cause)
            Demarrage.Demande.Arreter -> Voiture.arrete(c, parLUtilisateur = true)
            Demarrage.Demande.Inconnue -> Unit
        }
    }
}

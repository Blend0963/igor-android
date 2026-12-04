package work.igor.voiture.android

import android.app.Activity
import android.os.Bundle

/**
 * L'entrée invisible, mêmes ordres que [OrdreReceiver], plus le récepteur GPS branché en USB. Lancer une activité
 * marche encore quand l'autoradio a arrêté l'application de force. Rien n'est dessiné (`Theme.NoDisplay`) : elle doit
 * finir avant d'être montrée.
 */
class OrdreActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ordres.suit(applicationContext, intent?.action)
        finish()
    }
}

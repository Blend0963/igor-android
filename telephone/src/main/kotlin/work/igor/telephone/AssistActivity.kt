package work.igor.telephone

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import work.igor.commun.DeviceRules

/**
 * La porte d'entrée « assistant » pour les autres applications (plan 7, lot A8) : Android et les applications
 * d'automatisation cherchent une activité qui répond à ASSIST ou à VOICE_COMMAND pour lister et lancer un assistant.
 * Celle-ci est invisible : elle ouvre le volet d'Igor (qui, lui, reste fermé aux autres applications) et se ferme.
 *
 * Rien de ce qui est reçu n'est lu ni transmis : le volet s'ouvre toujours vide, comme par le geste de l'assistant.
 * Le verrou d'Android et celui d'Igor sont demandés par le volet lui-même, comme pour ses autres entrées.
 */
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Une activité sans affichage doit se fermer avant la fin de onResume : tout se fait ici.
        try {
            val store = Store(applicationContext)
            if (ouvre(appaire = store.saved != null, role = store.role))
                startActivity(Intent(this, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            // Le magasin illisible, le volet introuvable : rien ne s'ouvre, rien ne plante.
        }
        finish()
    }

    companion object {
        /**
         * Un appareil appairé seulement (sans appairage, une autre application n'ouvre rien d'Igor), et jamais la tablette,
         * qui ne parle pas à Igor par le volet. Un rôle pas encore connu : comme le geste de l'assistant, le volet s'ouvre.
         */
        fun ouvre(appaire: Boolean, role: String?): Boolean = appaire && role != DeviceRules.TABLET
    }
}

package work.igor.telephone

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import work.igor.commun.DeviceRules

/**
 * La porte d'entrée « assistant » pour les autres applications (plan 7, lot A8) : Android et les applications
 * d'automatisation cherchent une activité qui répond à ASSIST ou à VOICE_COMMAND pour lister et lancer un assistant.
 * Celle-ci est invisible : elle ouvre le volet d'Igor (qui, lui, reste fermé aux autres applications) et se ferme.
 *
 * Rien de ce qui est reçu n'est lu ni transmis : le volet s'ouvre toujours vide, comme par le geste de l'assistant.
 * Le verrou d'Android et celui d'Igor sont demandés par le volet lui-même, comme pour ses autres entrées.
 *
 * Ouvert par une autre application (ni le système, ni un écran d'accueil, ni Igor) : le volet n'écoute pas tout de
 * suite, il attend qu'on le touche (« Touchez pour parler ») ; une application ne peut pas allumer le micro seule.
 */
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Une activité sans affichage doit se fermer avant la fin de onResume : tout se fait ici.
        try {
            val store = Store(applicationContext)
            if (ouvre(appaire = store.saved != null, role = store.role)) {
                if (!ecouteAussitot(referrer?.host, packageName, lanceurs())) AskActivity.attendreToucher = SystemClock.elapsedRealtime()
                startActivity(Intent(this, AskActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        } catch (_: Exception) {
            // Le magasin illisible, le volet introuvable : rien ne s'ouvre, rien ne plante.
        }
        finish()
    }

    /** Les écrans d'accueil installés (voir `<queries>` du manifeste). */
    private fun lanceurs(): Set<String> = runCatching {
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).mapNotNull { it.activityInfo?.packageName }.toSet()
    }.getOrDefault(emptySet())

    companion object {
        /** Le système, un écran d'accueil ou Igor lui-même : le volet écoute aussitôt ; toute autre application (ou inconnue) : non. */
        fun ecouteAussitot(appelant: String?, soi: String, lanceurs: Set<String>): Boolean =
            !appelant.isNullOrEmpty() && (appelant == "android" || appelant == "com.android.systemui" || appelant == soi || appelant in lanceurs)

        /**
         * Un appareil appairé seulement (sans appairage, une autre application n'ouvre rien d'Igor), et jamais la tablette,
         * qui ne parle pas à Igor par le volet. Un rôle pas encore connu : comme le geste de l'assistant, le volet s'ouvre.
         */
        fun ouvre(appaire: Boolean, role: String?): Boolean = appaire && role != DeviceRules.TABLET
    }
}

package work.igor.telephone.montre

import android.content.Context
import work.igor.telephone.ConnectionListener

/**
 * La montre suit la connexion permanente (croquis 145, tâche 7) : chaque fois que le service d'Igor démarre (au
 * démarrage du téléphone compris), la montre se branche à Igor Connect si elle est installée. Sans cela, le lien ne
 * se faisait qu'à l'ouverture de l'application, et les données attendaient chez Connect.
 */
object MontreLien : ConnectionListener {
    override fun onStarted(service: Context) {
        if (Montre.installee(service)) runCatching { Montre.branche(service) }
    }
}

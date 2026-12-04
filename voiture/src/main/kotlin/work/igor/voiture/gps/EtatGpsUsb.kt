package work.igor.voiture.gps

/** Ce que fait le récepteur GPS branché en USB, pour l'écran « GPS » ([texte] : la phrase à montrer). */
sealed interface EtatGpsUsb {
    val texte: String

    data object Arret : EtatGpsUsb { override val texte = "GPS USB arrêté" }
    data object AucunRecepteur : EtatGpsUsb { override val texte = "Aucun récepteur GPS USB branché" }
    data object Debranche : EtatGpsUsb { override val texte = "Récepteur GPS débranché" }
    data object AttenteAcces : EtatGpsUsb { override val texte = "Récepteur GPS : en attente de l'accès…" }
    data object DemandeAcces : EtatGpsUsb { override val texte = "Autoriser l'accès au récepteur GPS (fenêtre Android, une seule fois)" }
    data object AccesRefuse : EtatGpsUsb { override val texte = "Accès au récepteur GPS refusé : rebranchez-le pour autoriser" }
    data object Inouvrable : EtatGpsUsb { override val texte = "Récepteur GPS impossible à ouvrir" }
    data object SansLiaison : EtatGpsUsb { override val texte = "Récepteur GPS sans liaison série" }
    data class EssaiDebit(val bauds: Int) : EtatGpsUsb { override val texte get() = "GPS USB : essai à $bauds bauds…" }

    /** Des phrases arrivent, pas encore de position : ce que le récepteur voit, et depuis combien de minutes il cherche. */
    data class Recherche(val enVue: Int?, val utilises: Int?, val minutes: Long) : EtatGpsUsb {
        override val texte: String
            get() = "GPS USB : recherche du signal" + when {
                enVue == null -> ""
                enVue == 0 && minutes >= 1 -> " · aucun satellite en vue (le récepteur voit-il le ciel ?)"
                else -> " · $enVue satellite${if (enVue > 1) "s" else ""} en vue" +
                    (utilises?.let { " ($it utilisé${if (it > 1) "s" else ""})" } ?: "")
            } + (if (minutes >= 1) " · depuis $minutes min" else "")
    }

    /** Une position lue ; [refus] : pourquoi Android ne l'a pas prise (null : il l'a prise, ou une autre source a la main). */
    data class Position(val satellites: Int?, val precisionM: Int, val refus: RefusFictif?) : EtatGpsUsb {
        override val texte: String
            get() = when (refus) {
                null, RefusFictif.Disparu -> "GPS USB : ${satellites ?: "?"} satellites · ±$precisionM m"
                RefusFictif.PasChoisie -> "GPS USB : position reçue, mais Igor n'est pas l'application de position fictive"
                is RefusFictif.Refusee -> "GPS USB : position reçue, mais pas transmise à Android"
            }
    }
}

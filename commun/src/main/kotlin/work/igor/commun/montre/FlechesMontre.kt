package work.igor.commun.montre

import work.igor.commun.guidage.Pictos
import work.igor.commun.guidage.ResumeGuidage

/**
 * Les flèches du guidage d'Explorer sur la montre (M2) : une notification (id fixe [ID]) par manœuvre, remplacée à
 * la suivante, retirée à l'arrivée ou à l'arrêt du guidage. La distance qui change à chaque mètre ne renvoie rien :
 * seulement une nouvelle manœuvre. Pur.
 */
object FlechesMontre {
    const val ID = "guidage"
    const val APP = "Igor"

    sealed interface Ordre {
        data class Montrer(val titre: String, val texte: String) : Ordre
        data object Retirer : Ordre
        data object Rien : Ordre
    }

    /** La flèche en mots (le nom d'un pictogramme de `Pictos`, un ancien nom est traduit). */
    fun mots(picto: String, rang: Int?): String = when (Pictos.normalise(picto)) {
        Pictos.TOUT_DROIT -> "Tout droit"
        Pictos.LEGER_GAUCHE -> "Légèrement à gauche"
        Pictos.LEGER_DROITE -> "Légèrement à droite"
        Pictos.TOURNER_GAUCHE -> "Tournez à gauche"
        Pictos.TOURNER_DROITE -> "Tournez à droite"
        Pictos.FORT_GAUCHE -> "Tournez fort à gauche"
        Pictos.FORT_DROITE -> "Tournez fort à droite"
        Pictos.DEMI_TOUR -> "Demi-tour"
        Pictos.SORTIE_GAUCHE -> "Sortie à gauche"
        Pictos.SORTIE_DROITE -> "Sortie à droite"
        Pictos.INSERTION_GAUCHE, Pictos.INSERTION_DROITE -> "Insérez-vous"
        Pictos.FOURCHE_GAUCHE -> "Restez à gauche"
        Pictos.FOURCHE_DROITE -> "Restez à droite"
        Pictos.FIN_DE_VOIE -> "Fin de voie"
        Pictos.DEPART -> "Départ"
        Pictos.ARRIVEE -> "Arrivée"
        Pictos.ARRIVEE_GAUCHE -> "Arrivée à gauche"
        Pictos.ARRIVEE_DROITE -> "Arrivée à droite"
        Pictos.ETAPE -> "Étape"
        Pictos.PEAGE -> "Péage"
        Pictos.FERRY -> "Ferry"
        Pictos.ROND_POINT -> if (rang != null && rang in 1..20) "Rond-point, ${if (rang == 1) "1re" else "${rang}e"} sortie" else "Rond-point"
        else -> "Tout droit"
    }

    /** Le suivi d'un guidage : ce qu'il faut dire à la montre à chaque résumé publié. */
    class Suivi {
        private var derniere: String? = null
        private var arrive = false

        fun suit(r: ResumeGuidage?): Ordre {
            if (r == null) {
                val montree = derniere != null && !arrive
                derniere = null; arrive = false
                return if (montree) Ordre.Retirer else Ordre.Rien
            }
            val f = r.fleche ?: return Ordre.Rien
            if (f.arrivee) {
                if (arrive) return Ordre.Rien
                arrive = true
                return if (derniere != null) { derniere = ARRIVE; Ordre.Retirer } else Ordre.Rien
            }
            arrive = false
            val cle = f.cle.ifEmpty { "${f.picto}|${f.rang}|${f.rue}" }
            if (cle == derniere) return Ordre.Rien
            derniere = cle
            return Ordre.Montrer(mots(f.picto, f.rang), listOf(f.distance, f.rue).filter { it.isNotBlank() }.joinToString(" · "))
        }

        /** Oublie tout (le réglage éteint, la notification retirée). */
        fun remet() { derniere = null; arrive = false }

        private companion object { const val ARRIVE = "\u0000arrivee" }
    }
}

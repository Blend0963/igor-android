package work.igor.telephone

import work.igor.commun.DeviceRules
import work.igor.commun.Ouvre

/*
 * Agenda et Notes, pages glissables du tableau du téléphone, juste après Santé et Sport (chantier « agenda et notes »,
 * § 1). Mêmes droits que les onglets du cœur : l'agenda au propriétaire (administrateur), les notes à chacun. Le
 * téléphone seulement : ni la tablette, ni le mur, ni l'autoradio.
 */

const val ONGLET_AGENDA = "igor:agenda"
const val ONGLET_NOTES = "igor:notes"
/** Bourse et Actualités (16 décembre : deux onglets distincts, visibles sans passer par le widget). */
const val ONGLET_BOURSE = "igor:bourse"
const val ONGLET_ACTUALITES = "igor:actualites"
/** La voiture (croquis 246) : trajets, dépenses, santé, sans passer par les réglages. */
const val ONGLET_VOITURE = "igor:voiture"

object PagesTableau {
    /** [igorSport] : l'application Igor Sport est là ; l'onglet Sport s'y est fondu (demande du 20 décembre 2026). */
    fun chemins(role: String?, admin: Boolean, wall: Boolean, igorSport: Boolean = false): List<String> {
        if (!DeviceRules.healthTab(role, wall)) return emptyList()
        return listOfNotNull(ONGLET_SANTE, ONGLET_SPORT.takeIf { !igorSport }, ONGLET_AGENDA.takeIf { admin }, ONGLET_NOTES, ONGLET_BOURSE, ONGLET_ACTUALITES, ONGLET_VOITURE)
    }
}

/**
 * Ce qu'une intention demande d'ouvrir (une notification d'Igor, le widget de l'agenda), relu ici : une intention peut
 * venir d'ailleurs. [agenda] : ouvrir l'agenda, même sans événement lisible ; [nouveau] : la création d'un événement.
 */
data class Ouverture(val ouvre: Ouvre?, val nouveau: Boolean, val agenda: Boolean = ouvre is Ouvre.Agenda || nouveau) {
    companion object {
        const val EXTRA_OUVRE = "igor.ouvre"
        const val EXTRA_AGENDA = "igor.agenda"
        const val EXTRA_NOUVEAU = "igor.agenda.nouveau"

        fun de(ouvre: String?, agenda: Boolean, nouveau: Boolean): Ouverture? {
            val o = Ouvre.lis(ouvre)
            return when {
                o != null -> Ouverture(o, nouveau && o is Ouvre.Agenda)
                agenda || nouveau -> Ouverture(null, nouveau, true)
                else -> null
            }
        }
    }
}

/** Une ouverture demandée, numérotée : la même note touchée deux fois s'ouvre deux fois. */
data class OuvertureDemandee(val ouverture: Ouverture, val n: Long = System.nanoTime())

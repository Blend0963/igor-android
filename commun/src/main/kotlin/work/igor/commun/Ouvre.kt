package work.igor.commun

/*
 * Ce qu'ouvre une notification d'Igor (chantier « agenda et notes », 11 décembre 2026, § 5) : le champ facultatif `ouvre`
 * du message d'appareil (`event: message` du flux `/site/app/evenements`). Une destination fermée, trois formes et rien
 * d'autre : `note/<uuid>`, `agenda/<uuid>` et `agenda/<uuid>_<début en ms>`, et depuis le site 0.95.0 un panneau de la
 * liste fermée `panneau/maj|appareils|meteo|reveil|bourse`. Toute autre valeur est ignorée (la
 * notification s'affiche, et son toucher ouvre seulement l'application). Relu là où il sert : une intention d'Android
 * peut venir d'ailleurs.
 */
sealed interface Ouvre {
    /** Le texte tel que le site l'écrit (`note/…`, `agenda/…`). */
    val texte: String

    data class Note(val id: String) : Ouvre {
        override val texte get() = "note/$id"
    }

    /** [evenement] : l'identifiant de l'événement ; [debut] : le début de l'occurrence (une série), en ms. */
    data class Agenda(val evenement: String, val debut: Long?) : Ouvre {
        /** L'identifiant d'occurrence que le site rend dans `/agenda/evenements` (« <uuid>_<début> » dans une série). */
        val occurrence get() = if (debut == null) evenement else "${evenement}_$debut"
        override val texte get() = "agenda/$occurrence"
    }

    /** Un panneau de l'application (site 0.95.0, `PANNEAUX`) : l'annonce d'une mise à jour ouvre « Mises à jour ». */
    data class Panneau(val nom: String) : Ouvre {
        override val texte get() = "panneau/$nom"
    }

    companion object {
        /** Les panneaux du contrat, liste fermée. */
        val PANNEAUX = setOf("maj", "appareils", "meteo", "reveil", "bourse")

        /** Le motif du contrat (site 0.78.0, `OUVRE`) : un uuid en minuscules 8-4-4-4-12, le suffixe seulement après `agenda/`. */
        val MOTIF = Regex("^(note|agenda)/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(_[0-9]{1,15})?$")

        fun lis(v: String?): Ouvre? {
            if (v == null) return null
            if (v.startsWith("panneau/")) return v.removePrefix("panneau/").takeIf { it in PANNEAUX }?.let(::Panneau)
            val m = MOTIF.matchEntire(v) ?: return null
            val corps = v.substringAfter('/')
            val id = corps.take(36)
            val debut = corps.drop(36).removePrefix("_").takeIf { it.isNotEmpty() }?.toLongOrNull()
            return when (m.groupValues[1]) {
                "note" -> if (debut != null || corps.length != 36) null else Note(id)
                else -> Agenda(id, debut)
            }
        }
    }
}

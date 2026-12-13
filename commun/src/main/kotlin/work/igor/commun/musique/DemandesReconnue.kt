package work.igor.commun.musique

/**
 * « Ajouter à mes favoris » et « Mettre dans la file » sur une musique reconnue (conception du 12 décembre, § 6.6).
 * Le cœur n'a pas encore les actions ⚡ de la pièce `morceau` (contrat v1 : « déclarée, pas encore construite ») : en
 * attendant, l'application le demande à Igor par un message ordinaire, avec le numéro Deezer quand il est connu (Igor
 * passe par Music Assistant, côté serveur). « Jouer à la maison » garde sa route (`POST /musique/reconnues/:id/jouer`).
 * Pur.
 */
enum class DemandeReconnue { FAVORI, FILE }

object DemandesReconnue {
    /** Le message envoyé à Igor (titre et artiste coupés, numéro Deezer seulement s'il a la bonne forme). */
    fun phrase(r: Reconnue, d: DemandeReconnue): String {
        val quoi = "« ${r.titre.take(120)} »" + (r.artiste.takeIf { it.isNotBlank() }?.let { " de ${it.take(120)}" } ?: "")
        val numero = r.deezer?.takeIf { Regex("^\\d{1,15}$").matches(it) }?.let { " (Deezer $it)" } ?: ""
        return when (d) {
            DemandeReconnue.FAVORI -> "Ajoute $quoi$numero à mes favoris."
            DemandeReconnue.FILE -> "Mets $quoi$numero dans la file d'attente de la musique de la maison."
        }
    }

    /** Ce que dit le bandeau en attendant la réponse d'Igor. */
    fun enCours(d: DemandeReconnue): String = when (d) {
        DemandeReconnue.FAVORI -> "Je demande à Igor de l'ajouter à vos favoris…"
        DemandeReconnue.FILE -> "Je demande à Igor de le mettre dans la file…"
    }
}

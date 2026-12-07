package work.igor.commun.montre

/**
 * Le cache des pages Santé et Sport : les dernières réponses du site (résumé, liste des séances, séances ouvertes),
 * pour les lire sans réseau. Chacune est gardée avec sa date (celle de la séance, ou de la lecture) et oubliée après
 * [JOURS] jours. Rien d'autre n'est gardé sur le téléphone : le site est la référence.
 */
class CacheMontre(private val rangement: RangementFile) {
    fun garde(cle: String, texte: String, quand: Long) {
        if (!CLE.matches(cle)) return
        rangement.ecrire("$cle.txt", "$quand\n$texte".toByteArray())
    }

    fun lit(cle: String): String? {
        if (!CLE.matches(cle)) return null
        return rangement.lire("$cle.txt")?.let { String(it) }?.substringAfter('\n', "")?.takeIf { it.isNotEmpty() }
    }

    /** Oublie ce qui a plus de [JOURS] jours. */
    fun purge(maintenant: Long) {
        for (nom in rangement.noms()) {
            if (!nom.endsWith(".txt")) continue
            val quand = rangement.lire(nom)?.let { String(it).substringBefore('\n').toLongOrNull() }
            if (quand == null || maintenant - quand > JOURS * 24 * 3_600_000L) rangement.effacer(nom)
        }
    }

    /** Oublie une réponse gardée (une séance effacée sur le site). */
    fun efface(cle: String) {
        if (CLE.matches(cle)) rangement.effacer("$cle.txt")
    }

    fun vide() = rangement.noms().forEach(rangement::effacer)

    companion object {
        const val JOURS = 30
        private val CLE = Regex("^[a-z][a-z0-9_-]{0,99}$")
    }
}

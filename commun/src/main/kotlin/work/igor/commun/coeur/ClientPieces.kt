package work.igor.commun.coeur

import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/** Ce qu'un bouton ⚡ a donné. */
sealed interface ResultatAgir {
    /** Fait ; [etats] : les états relus après l'action (`entite → etat`), ceux que l'appareil lit. */
    data class Fait(val message: String?, val etats: Map<String, String>) : ResultatAgir
    /**
     * Une action lourde : la question à poser ; le même jeton repart avec `confirme: true` et le `nonce` de la question
     * (30 s, gardé par [ClientPieces] pour ce jeton ; sans lui, le cœur repose la question).
     */
    data class AConfirmer(val question: String) : ResultatAgir
    data class Refus(val texte: String) : ResultatAgir
}

/**
 * Les boutons des pièces d'Igor par la porte signée (contrat v1, § 6) : `POST /site/app/pieces/agir {jeton, confirme?}`
 * et `GET /site/app/pieces/meteo?lieu=` (« Réessayer », un autre lieu). Le bouton ne porte jamais de commande : le
 * jeton seul part, le cœur revérifie tout à chaque toucher.
 */
class ClientPieces(private val porte: Porte) {
    suspend fun agir(jeton: String, confirme: Boolean = false): ResultatAgir {
        if (!PiecesIgor.JETON.matches(jeton)) return ResultatAgir.Refus(PERIME)
        val nonce = if (confirme) prendreNonce(jeton) else null
        val corps = CoeurWire.corps("jeton" to JsonPrimitive(jeton), "confirme" to if (confirme) JsonPrimitive(true) else null, "nonce" to nonce?.let { JsonPrimitive(it) })
        val a = try { porte.appel("POST", AGIR, corps) } catch (e: SiteException) { return ResultatAgir.Refus(e.message ?: INJOIGNABLE) }
        val o = runCatching { CoeurWire.objet(a.body) }.getOrNull()
        if (a.status == 200 && o != null) {
            if (o.oui("ok")) {
                val etats = o.objets("etats").mapNotNull { e ->
                    val id = e.texte("entite", 120)?.takeIf { PiecesIgor.ENTITE.matches(it) } ?: return@mapNotNull null
                    id to (e.texte("etat", 40) ?: return@mapNotNull null)
                }.toMap()
                return ResultatAgir.Fait(o.texte("message", 120)?.let { PiecesIgor.propre(it, 120) }?.ifEmpty { null }, etats)
            }
            o.texte("confirmer", 160)?.let { PiecesIgor.propre(it, 160) }?.ifEmpty { null }?.let {
                o.texte("nonce", 22)?.takeIf { n -> PiecesIgor.JETON.matches(n) }?.let { n -> garderNonce(jeton, n) }
                return ResultatAgir.AConfirmer(it)
            }
        }
        return ResultatAgir.Refus(refus(a.status, o?.texte("error", 40)))
    }

    /** La météo d'un lieu (`maison` ou `zone.<id>`), le corps tel quel (relu par [PiecesIgor.avecMeteo]) ; null : refusé. */
    suspend fun meteo(lieu: String): String? {
        if (!LIEU.matches(lieu)) return null
        val a = runCatching { porte.appel("GET", "$METEO?lieu=$lieu", null) }.getOrNull() ?: return null
        return a.body.takeIf { a.status == 200 }
    }

    companion object {
        /** Le nonce de la dernière question de chaque jeton (quelques-uns, en mémoire seulement). */
        private val nonces = LinkedHashMap<String, String>()
        private fun garderNonce(jeton: String, nonce: String) = synchronized(nonces) {
            nonces.remove(jeton); nonces[jeton] = nonce
            while (nonces.size > 16) nonces.remove(nonces.keys.first())
        }
        private fun prendreNonce(jeton: String): String? = synchronized(nonces) { nonces.remove(jeton) }

        const val AGIR = "/site/app/pieces/agir"
        const val METEO = "/site/app/pieces/meteo"
        const val PERIME = "Ce bouton n'est plus valable."
        const val INJOIGNABLE = "Le site ne répond pas."
        private val LIEU = Regex("^(maison|zone\\.[a-z0-9_]{1,60})$")

        /** Les refus en mots, comme la rangée de boutons du mur (`pieces-boutons.js`). */
        fun refus(status: Int, mot: String?): String = when {
            status == 403 && mot == "clé absente" -> "La clé n'est pas là."
            status == 404 -> PERIME
            status == 403 -> "Ce n'est pas permis ici."
            status == 429 -> "Trop de touches : attendez un peu."
            status == 502 -> "La maison ne répond pas."
            status == 400 -> "Demande refusée."
            status == 401 -> "Ce téléphone n'est pas (ou plus) reconnu par le site."
            status == 0 -> INJOIGNABLE
            else -> "L'action n'a pas abouti."
        }
    }
}

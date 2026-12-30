package work.igor.commun.homelab

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.coeur.CoeurWire
import work.igor.commun.coeur.long
import work.igor.commun.coeur.texte
import work.igor.commun.coeur.textes

/** Ce que le cœur répond à une commande. */
sealed interface ReponseLab {
    /** Faite. Une mise à jour dit combien sont [lancees] (leur fin n'est pas attendue), les [instantanes] créés, ceux demandés sans preuve ([nonVerifies]) et les mises à jour [refusees]. */
    data class Faite(val instantanes: List<String> = emptyList(), val refusees: List<String> = emptyList(), val lancees: Int? = null, val nonVerifies: List<String> = emptyList()) : ReponseLab
    /** Le cœur demande d'abord : la question vient de lui ; [jeton] accompagne la même commande, confirmée. */
    data class Question(val question: String, val jeton: String) : ReponseLab
    data class Refus(val dit: String) : ReponseLab
}

/** Une commande prête à partir, et à repartir telle quelle avec le jeton de la question. */
data class DemandeLab(val chemin: String, val corps: Map<String, kotlinx.serialization.json.JsonElement>, val nom: String) {
    companion object {
        /** [allumer] : le sens d'une bascule ; un bouton n'en a pas. */
        fun action(a: ActionLab, allumer: Boolean? = null) = DemandeLab("action", buildMap { put("ref", JsonPrimitive(a.ref)); if (a.bascule) put("sens", JsonPrimitive(if (allumer == true) "on" else "off")) }, a.nom)
        fun activer(id: String) = DemandeLab("activer", mapOf("id" to JsonPrimitive(id)), "Activer")
        fun pause(minutes: Int) = DemandeLab("pause", mapOf("minutes" to JsonPrimitive(minutes)), if (minutes == 0) "Reprendre" else "Suspendre")
        fun domaine(domaine: String, autoriser: Boolean) = DemandeLab("domaine", mapOf("domaine" to JsonPrimitive(domaine), "autoriser" to JsonPrimitive(autoriser)), if (autoriser) "Autoriser" else "Bloquer")
        // Le cœur prend soixante mises à jour et deux cents éléments par demande.
        fun maj(ids: List<String>) = DemandeLab("maj", mapOf("ids" to JsonArray(ids.take(60).map(::JsonPrimitive))), "Mettre à jour")
        fun enregistrer(ids: List<String>) = DemandeLab("enregistrer", mapOf("ids" to JsonArray(ids.take(200).map(::JsonPrimitive))), "Enregistrer")
    }
}

/** Le homelab par la porte signée du site. Un cœur d'avant ne connaît pas ces pages (404) : [lis] rend null. */
class ClientHomelab(private val porte: Porte) {
    /** null : le cœur n'a pas (encore) cette page, ou ne l'ouvre pas à cet appareil ; la page d'avant reste. */
    suspend fun lis(): Homelab? {
        val a = porte.appel("GET", RACINE, null)
        return if (a.status == 404 || a.status == 403) null else Homelab.lis(ok(a))
    }
    suspend fun trafic() = TraficLab.lis(ok(porte.appel("GET", "$RACINE/trafic", null)))
    suspend fun regles() = ReglesLab.lis(ok(porte.appel("GET", "$RACINE/regles", null)))
    suspend fun reseau() = ReseauDetail.lis(ok(porte.appel("GET", "$RACINE/reseau", null)))
    suspend fun dns(q: String = "", bloquees: Boolean = false): DnsLab {
        val r = listOfNotNull(q.trim().take(100).takeIf { it.isNotEmpty() }?.let { "q=" + CoeurWire.q(it) }, if (bloquees) "bloquees=1" else null)
        return DnsLab.lis(ok(porte.appel("GET", "$RACINE/dns" + if (r.isEmpty()) "" else "?" + r.joinToString("&"), null)))
    }

    /** Envoie [d] ; avec [jeton] : la même, que la personne vient de confirmer. */
    suspend fun envoie(d: DemandeLab, jeton: String? = null): ReponseLab {
        val a = porte.appel("POST", "$RACINE/${d.chemin}", JsonObject(d.corps + listOfNotNull(jeton?.let { "confirme" to JsonPrimitive(it) })).toString().toByteArray())
        val o = runCatching { CoeurWire.objet(a.body) }.getOrNull()
        if (a.status in 200..299) return ReponseLab.Faite(o?.textes("instantanes", 80).orEmpty(), o?.textes("refusees", 80).orEmpty(), o?.long("faites")?.toInt()?.takeIf { it >= 0 }, o?.textes("nonVerifies", 80).orEmpty())
        if (a.status == 409) {
            val q = o?.texte("question", 400)?.trim(); val j = o?.texte("confirme", 200)
            if (!q.isNullOrEmpty() && !j.isNullOrEmpty()) return ReponseLab.Question(q, j)
            return ReponseLab.Refus("Commande refusée par Igor.")
        }
        return ReponseLab.Refus(when {
            // Le même numéro pour deux choses : une mise à jour qui tourne, ou trop de demandes.
            a.status == 429 && o?.texte("error", 40) == "en_cours" -> "Une mise à jour est déjà en cours."
            a.status == 504 && d.chemin == "maj" -> PEUT_ETRE
            else -> refus(a.status)
        })
    }

    private fun ok(a: Answer): String = if (a.status in 200..299) a.body else throw SiteException(a.status, refus(a.status), CoeurWire.mot(a.body))

    companion object {
        const val RACINE = "/site/app/homelab"
        /** La réponse n'est pas arrivée à temps : le cœur, lui, a pu continuer. */
        const val PEUT_ETRE = "La mise à jour se poursuit peut-être, à vérifier dans Conteneurs."
        /** Un refus, en mots. */
        fun refus(status: Int): String = when (status) {
            0 -> "Igor est hors ligne."
            400 -> "Commande refusée par Igor."
            401 -> "Igor ne reconnaît pas ce téléphone."
            403 -> "Commande non autorisée."
            404 -> "Commande absente de Home Assistant."
            429 -> "Trop de demandes en une minute."
            502, 503, 504 -> "Home Assistant est hors ligne."
            else -> "Igor a répondu $status."
        }
    }
}

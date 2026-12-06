package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * Les réglages du cœur (contrat K2, `/site/app/reglages/coeur`, appareil administrateur ; le verrou de l'application,
 * s'il est mis, est redemandé à chaque écriture par l'écran). Les secrets sont écrits seulement : le site ne rend que
 * « reglee » ou « vide » ; la valeur envoyée ne figure dans aucun message, aucune exception, aucun toString.
 */

enum class TypeReglage(val cle: String) {
    TEXTE("texte"), LONG("long"), CHOIX("choix"), NOMBRE("nombre"), INTERRUPTEUR("interrupteur"), HEURE("heure"), LISTE("liste"),
}

data class ChampReglage(
    val cle: String, val famille: String, val titre: String, val aide: String, val type: TypeReglage,
    val choix: List<String>, val defaut: JsonElement?, val redemarrage: Boolean,
)

/** Un état passé (10 au plus) : quand, par qui, quelles clés ; jamais de secret. */
data class EtatPasse(val a: Long, val par: String, val cles: List<String>)

data class ReglagesCoeur(
    val valeurs: Map<String, JsonElement>,
    /** Clé → réglé (vrai) ou vide. */
    val secrets: Map<String, Boolean>,
    val schema: List<ChampReglage>,
    val historique: List<EtatPasse>,
    val redemarrageAttendu: Boolean,
) {
    /** Les champs par famille, dans l'ordre du contrat K2 (une famille inconnue vient après, dans l'ordre reçu). */
    fun familles(): List<Pair<String, List<ChampReglage>>> {
        val g = schema.groupBy { it.famille }
        val ordre = ReglagesCoeurWire.FAMILLES.filter { it in g } + g.keys.filter { it !in ReglagesCoeurWire.FAMILLES }
        return ordre.map { it to g.getValue(it) }
    }
}

sealed interface Enregistrement {
    data class Fait(val valeurs: Map<String, JsonElement>, val redemarrageAttendu: Boolean) : Enregistrement
    /** Refusé : rien n'est écrit ; la raison, clé par clé. */
    data class Refuse(val erreurs: Map<String, String>) : Enregistrement
}

object ReglagesCoeurWire {
    val FAMILLES = listOf("Igor", "Modèles", "Voix", "Maison", "Résumé du matin", "Coûts", "Igor Code", "Secrets", "Journal")
    val CLE = Regex("^[a-z][a-z0-9_]{0,59}$")
    private val HEURE = Regex("^([01][0-9]|2[0-3]):[0-5][0-9]$")
    const val VALEUR_MAX = 20_000
    const val SECRET_MAX = 4096

    fun lecture(body: String): ReglagesCoeur {
        val o = CoeurWire.objet(body)
        val valeurs = o["valeurs"] as? JsonObject ?: CoeurWire.illisible()
        val schema = o["schema"] as? JsonArray ?: CoeurWire.illisible()
        return ReglagesCoeur(
            valeurs = valeurs.filterKeys(CLE::matches),
            secrets = (o["secrets"] as? JsonObject)?.entries?.filter { CLE.matches(it.key) }
                ?.associate { (k, v) -> k to ((v as? JsonPrimitive)?.takeIf { it.isString }?.content == "reglee") } ?: emptyMap(),
            schema = schema.mapNotNull { (it as? JsonObject)?.let(::champ) }.distinctBy { it.cle },
            historique = o.objets("historique").take(10).mapNotNull { h ->
                EtatPasse(h.long("a") ?: return@mapNotNull null, h.texte("par", 80) ?: "", h.textes("cles", 60).filter(CLE::matches))
            },
            redemarrageAttendu = o.oui("redemarrageAttendu"),
        )
    }

    private fun champ(o: JsonObject): ChampReglage? {
        val cle = o.texte("cle", 60)?.takeIf(CLE::matches) ?: return null
        val type = TypeReglage.entries.firstOrNull { it.cle == o.texte("type") } ?: return null
        return ChampReglage(
            cle = cle, famille = o.texte("famille", 60)?.ifBlank { null } ?: "Autres", titre = o.texte("titre", 120)?.ifBlank { null } ?: cle,
            aide = o.texte("aide", 600) ?: "", type = type, choix = o.textes("choix", 120), defaut = o["defaut"], redemarrage = o.oui("redemarrage"),
        )
    }

    /** Ce qui ne va pas dans une valeur, d'après son type, avant tout envoi ; null si elle peut partir. */
    fun probleme(c: ChampReglage, v: JsonElement): String? {
        val p = v as? JsonPrimitive
        return when (c.type) {
            TypeReglage.TEXTE -> when {
                p == null || !p.isString -> "Du texte."
                p.content.contains('\n') || p.content.any { it.isISOControl() } -> "Une seule ligne."
                p.content.length > 2000 -> "Trop long."
                else -> null
            }
            TypeReglage.LONG -> if (p == null || !p.isString) "Du texte." else if (p.content.length > VALEUR_MAX) "Trop long." else null
            TypeReglage.CHOIX -> if (p == null || !p.isString || p.content !in c.choix) "Un des choix proposés." else null
            TypeReglage.NOMBRE -> if (p == null || p.isString || p.doubleOrNull?.isFinite() != true) "Un nombre." else null
            TypeReglage.INTERRUPTEUR -> if (p == null || p.isString || p.booleanOrNull == null) "Oui ou non." else null
            TypeReglage.HEURE -> if (p == null || !p.isString || !HEURE.matches(p.content)) "Une heure, comme 07:30." else null
            TypeReglage.LISTE -> when (v) {
                is JsonArray -> if (v.all { it is JsonPrimitive && it.isString }) null else "Une liste de textes."
                is JsonObject -> if (v.values.all { it is JsonPrimitive && it.isString }) null else "Une liste de textes."
                else -> "Une liste de textes."
            }
        }
    }
}

class ClientReglagesCoeur(private val porte: Porte) {
    suspend fun lit(): ReglagesCoeur = ReglagesCoeurWire.lecture(porte.demande("GET", BASE))

    /** `PUT` : tout passe, ou rien (400 : la raison clé par clé). */
    suspend fun enregistre(changes: Map<String, JsonElement>): Enregistrement {
        if (changes.isEmpty() || changes.keys.any { !ReglagesCoeurWire.CLE.matches(it) }) throw SiteException(0, "Rien à enregistrer.")
        val a = porte.appel("PUT", BASE, JsonObject(changes).toString().toByteArray())
        if (a.status == 400) {
            val e = runCatching { CoeurWire.objet(a.body)["erreurs"] as? JsonObject }.getOrNull()
            if (e != null) return Enregistrement.Refuse(e.entries.mapNotNull { (k, v) ->
                (v as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { k.take(60) to CoeurWire.propre(it, 200) }
            }.toMap())
        }
        if (a.status !in 200..299) throw SiteException(a.status, CoeurWire.refus(a.status), CoeurWire.mot(a.body))
        val o = CoeurWire.objet(a.body)
        val v = o["valeurs"] as? JsonObject ?: CoeurWire.illisible()
        return Enregistrement.Fait(v.filterKeys(ReglagesCoeurWire.CLE::matches), o.oui("redemarrageAttendu"))
    }

    /** `PUT /secrets/:cle` `{ valeur }`. La valeur ne revient jamais, même dans un refus. */
    suspend fun secret(cle: String, valeur: String) {
        if (!ReglagesCoeurWire.CLE.matches(cle)) throw SiteException(0, "Clé inconnue.")
        if (valeur.isBlank()) throw SiteException(0, "Saisissez la nouvelle valeur (ou « Effacer » pour la retirer).")
        if (valeur.length > ReglagesCoeurWire.SECRET_MAX || valeur.any { it.isISOControl() }) throw SiteException(0, "Une seule ligne, 4096 caractères au plus.")
        val a = porte.appel("PUT", "$BASE/secrets/${adresse(cle)}", CoeurWire.corps("valeur" to JsonPrimitive(valeur)))
        // Le mot du site n'est pas gardé : un site fautif pourrait y répéter la valeur.
        if (a.status !in 200..299) throw SiteException(a.status, if (a.status == 400) "Valeur refusée par le site." else CoeurWire.refus(a.status))
    }

    suspend fun effaceSecret(cle: String) {
        if (!ReglagesCoeurWire.CLE.matches(cle)) throw SiteException(0, "Clé inconnue.")
        porte.demande("DELETE", "$BASE/secrets/${adresse(cle)}")
    }

    /** `POST /redemarrer` (202) : Igor s'arrête proprement, Docker le relance. */
    suspend fun redemarre() { porte.demande("POST", "$BASE/redemarrer", "{}".toByteArray()) }

    /** `POST /revenir` `{ index }` : l'état n° [index] de l'historique revient (secrets non touchés). */
    suspend fun revient(index: Int): Enregistrement.Fait {
        if (index !in 0..9) throw SiteException(0, "État inconnu.")
        val o = CoeurWire.objet(porte.demande("POST", "$BASE/revenir", CoeurWire.corps("index" to JsonPrimitive(index))))
        val v = o["valeurs"] as? JsonObject ?: CoeurWire.illisible()
        return Enregistrement.Fait(v.filterKeys(ReglagesCoeurWire.CLE::matches), o.oui("redemarrageAttendu"))
    }

    companion object {
        const val BASE = "/site/app/reglages/coeur"

        /** La porte des applications refuse « _ » dans l'adresse : « cle_modele » s'y écrit « cle-modele » (le site lit les deux). */
        internal fun adresse(cle: String) = cle.replace('_', '-')
    }
}

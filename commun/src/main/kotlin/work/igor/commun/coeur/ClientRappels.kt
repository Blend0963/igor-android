package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * Les rappels (contrat K5, `/site/app/rappels`) : chacun voit les siens et les rappels communs (créés par le
 * propriétaire). Où il sonne se choisit rappel par rappel : le téléphone par défaut, l'autoradio et la maison en plus.
 * Les passés restent 30 jours.
 */

enum class Frequence(val cle: String) { JOUR("jour"), SEMAINE("semaine"), MOIS("mois") }

/** [jours] : 1 (lundi) à 7 (dimanche), pour « certains jours ». */
data class Repete(val tous: Frequence, val jours: List<Int> = emptyList())

enum class Ou(val cle: String, val nom: String) { TELEPHONE("telephone", "Téléphone"), AUTORADIO("autoradio", "Autoradio"), MAISON("maison", "Maison") }

enum class EtatRappel(val cle: String) { ACTIF("actif"), SUSPENDU("suspendu"), PASSE("passe") }

data class Rappel(
    val id: String, val texte: String, val quand: Long, val repete: Repete?, val ou: List<Ou>,
    val etat: EtatRappel, val passeA: Long?, val commun: Boolean,
)

data class NouveauRappel(val texte: String, val quand: Long, val repete: Repete? = null, val ou: List<Ou> = listOf(Ou.TELEPHONE), val commun: Boolean = false)

class ClientRappels(private val porte: Porte) {
    suspend fun liste(): List<Rappel> {
        val o = CoeurWire.objet(porte.demande("GET", BASE))
        val l = o["rappels"] as? JsonArray ?: CoeurWire.illisible()
        return l.mapNotNull { (it as? JsonObject)?.let(::rappel) }
    }

    suspend fun cree(n: NouveauRappel): String {
        val texte = verifie(n.texte, n.ou)
        val corps = CoeurWire.corps(
            "texte" to JsonPrimitive(texte), "quand" to JsonPrimitive(n.quand),
            "repete" to n.repete?.let(::repete), "ou" to ou(n.ou), "commun" to JsonPrimitive(n.commun),
        )
        val o = CoeurWire.objet(porte.demande("POST", BASE, corps))
        return o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: CoeurWire.illisible()
    }

    /** `PATCH /rappels/:id` : seul ce qui est donné part. [sansRepete] retire la répétition. */
    suspend fun modifie(id: String, texte: String? = null, quand: Long? = null, repete: Repete? = null, sansRepete: Boolean = false, ou: List<Ou>? = null) {
        val t = texte?.let { verifie(it, ou ?: listOf(Ou.TELEPHONE)) }
        if (ou != null && ou.isEmpty()) throw SiteException(0, SANS_ENDROIT)
        val corps = CoeurWire.corps(
            "texte" to CoeurWire.s(t), "quand" to quand?.let(::JsonPrimitive),
            "repete" to (if (sansRepete) kotlinx.serialization.json.JsonNull else repete?.let(::repete)),
            "ou" to ou?.let(::ou),
        )
        porte.demande("PATCH", "$BASE/${CoeurWire.id(id)}", corps, PARTI)
    }

    /** Suspendre ou reprendre ; un rappel ne devient jamais « passé » à la main. */
    suspend fun etat(id: String, etat: EtatRappel) {
        if (etat == EtatRappel.PASSE) throw SiteException(0, "Un rappel ne passe pas à la main : supprimez-le plutôt.")
        porte.demande("PATCH", "$BASE/${CoeurWire.id(id)}", CoeurWire.corps("etat" to JsonPrimitive(etat.cle)), PARTI)
    }

    suspend fun supprime(id: String) { porte.demande("DELETE", "$BASE/${CoeurWire.id(id)}", introuvable = PARTI) }

    /** `POST /rappels/:id/essai` : sonne tout de suite là où il est réglé. */
    suspend fun essai(id: String) { porte.demande("POST", "$BASE/${CoeurWire.id(id)}/essai", "{}".toByteArray(), PARTI) }

    private fun verifie(texte: String, ou: List<Ou>): String {
        val t = texte.trim()
        if (t.isEmpty()) throw SiteException(0, "Écrivez le rappel.")
        if (ou.isEmpty()) throw SiteException(0, SANS_ENDROIT)
        return t.take(TEXTE_MAX)
    }

    private fun repete(r: Repete): JsonElement = JsonObject(buildMap {
        put("tous", JsonPrimitive(r.tous.cle))
        val j = r.jours.filter { it in 1..7 }.distinct().sorted()
        if (j.isNotEmpty()) put("jours", JsonArray(j.map(::JsonPrimitive)))
    })

    private fun ou(l: List<Ou>): JsonElement = JsonArray(l.distinct().map { JsonPrimitive(it.cle) })

    private fun rappel(o: JsonObject): Rappel? {
        val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: return null
        val texte = o.texte("texte", TEXTE_MAX)?.takeIf { it.isNotBlank() } ?: return null
        val quand = o.long("quand") ?: return null
        val repete = (o["repete"] as? JsonObject)?.let { r ->
            val f = Frequence.entries.firstOrNull { it.cle == r.texte("tous") } ?: return@let null
            val jours = (r["jours"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> !p.isString }?.content?.toIntOrNull() }
                ?.filter { it in 1..7 }?.distinct() ?: emptyList()
            Repete(f, jours)
        }
        val ou = o.textes("ou", 20).mapNotNull { m -> Ou.entries.firstOrNull { it.cle == m } }.distinct().ifEmpty { listOf(Ou.TELEPHONE) }
        val etat = EtatRappel.entries.firstOrNull { it.cle == o.texte("etat") } ?: EtatRappel.ACTIF
        return Rappel(id, texte, quand, repete, ou, etat, o.long("passeA"), o.oui("commun"))
    }

    companion object {
        const val BASE = "/site/app/rappels"
        const val TEXTE_MAX = 500
        private const val PARTI = "Ce rappel n'existe plus."
        private const val SANS_ENDROIT = "Choisissez au moins un endroit où il sonne."
    }
}

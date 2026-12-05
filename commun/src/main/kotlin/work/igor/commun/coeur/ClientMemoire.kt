package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException

/*
 * La mémoire d'Igor (contrat K4, `/site/app/memoire`, propriétaire seulement : 403 pour tout autre). Chaque fait garde
 * son origine (porte, fil, date, phrase) ; les oubliés des 30 derniers jours se rendent ; tout effacer se fait en deux
 * temps (un jeton de 60 s, puis le mot EFFACER tapé).
 */

/** D'où vient un fait. [porte] : un mot de [Portes] (un mot inconnu est gardé, montré « Ailleurs »). */
data class OrigineFait(val porte: String, val filId: String?, val a: Long, val phrase: String?)

data class Fait(
    val id: String, val texte: String, val categorie: String, val confiance: Double,
    val cree: Long, val vu: Long?, val origine: OrigineFait?,
)

enum class RaisonOubli { NETTOYAGE, VOUS }

data class Oublie(val id: String, val texte: String, val oublieA: Long, val raison: RaisonOubli)

data class MemoireVue(val faits: List<Fait>, val filsSeuls: Int, val oublies: List<Oublie>)

/** La première étape de « tout effacer » : le jeton (jamais montré) et le nombre de faits qui partiraient. */
class Effacement(val jeton: String, val nombre: Int) {
    override fun toString() = "Effacement($nombre faits, jeton masqué)"
}

/** Les six catégories de la mémoire et leurs noms (ceux du panneau d'origine). */
object Categories {
    val TOUTES = listOf("identity", "preference", "baseline", "device", "pattern", "correction")
    private val NOMS = mapOf(
        "identity" to "Identité", "preference" to "Préférence", "baseline" to "Repère",
        "device" to "Appareil", "pattern" to "Habitude", "correction" to "Correction",
    )
    fun nom(cle: String): String = NOMS[cle] ?: "Autre"
}

/** Les portes d'entrée d'Igor, telles qu'on les montre. */
object Portes {
    private val NOMS = mapOf(
        "assist" to "Assist", "voix" to "Voix de la maison", "site" to "Fil du site",
        "telephone" to "Téléphone", "autoradio" to "Autoradio", "main" to "À la main",
    )
    fun nom(cle: String): String = NOMS[cle] ?: "Ailleurs"
}

class ClientMemoire(private val porte: Porte) {
    /** `GET /memoire?q=&categorie=`. */
    suspend fun vue(q: String? = null, categorie: String? = null): MemoireVue {
        val params = listOfNotNull(
            q?.trim()?.takeIf { it.isNotEmpty() }?.let { "q=${CoeurWire.q(it.take(200))}" },
            categorie?.takeIf { it in Categories.TOUTES }?.let { "categorie=$it" },
        )
        val o = CoeurWire.objet(porte.demande("GET", BASE + if (params.isEmpty()) "" else "?" + params.joinToString("&")))
        val faits = o["faits"] as? JsonArray ?: CoeurWire.illisible()
        return MemoireVue(
            faits = faits.mapNotNull { (it as? JsonObject)?.let(::fait) },
            filsSeuls = o.long("filsSeuls")?.toInt()?.coerceAtLeast(0) ?: 0,
            oublies = o.objets("oublies").mapNotNull(::oublie),
        )
    }

    /** `POST /memoire` : un fait ajouté à la main. */
    suspend fun ajoute(texte: String, categorie: String): String {
        val t = verifie(texte, categorie)
        val o = CoeurWire.objet(porte.demande("POST", BASE, CoeurWire.corps("texte" to JsonPrimitive(t), "categorie" to JsonPrimitive(categorie))))
        return o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: CoeurWire.illisible()
    }

    /**
     * `PATCH /memoire/:id` : corrigé (l'origine suit). Shodh ne sait pas modifier : le site écrit un fait neuf et efface
     * l'ancien, et rend `{ id }` — le **nouvel** identifiant, à prendre (l'ancien répond 404 ensuite). Sans identifiant
     * lisible dans la réponse (rien n'a changé), l'ancien est rendu.
     */
    suspend fun modifie(id: String, texte: String? = null, categorie: String? = null): String {
        val t = texte?.let { verifie(it, categorie ?: "preference") }
        if (categorie != null && categorie !in Categories.TOUTES) throw SiteException(0, "Choisissez une catégorie.")
        val corps = porte.demande("PATCH", "$BASE/${CoeurWire.id(id)}", CoeurWire.corps("texte" to CoeurWire.s(t), "categorie" to CoeurWire.s(categorie)), PARTI)
        val nouvel = runCatching { CoeurWire.objet(corps).texte("id") }.getOrNull()
        return nouvel?.takeIf { CoeurWire.ID.matches(it) && !it.contains("..") } ?: id
    }

    /** `DELETE /memoire/:id?message=1` : [message] efface aussi le message d'origine (coché par défaut à l'écran). */
    suspend fun efface(id: String, message: Boolean) {
        porte.demande("DELETE", "$BASE/${CoeurWire.id(id)}" + if (message) "?message=1" else "", introuvable = PARTI)
    }

    /** `POST /memoire/oublies/:id/rendre` : un fait oublié revient. */
    suspend fun rend(id: String) {
        porte.demande("POST", "$BASE/oublies/${CoeurWire.id(id)}/rendre", "{}".toByteArray(), "Ce fait n'est plus récupérable.")
    }

    /** Tout effacer, étape 1 : `POST /memoire/effacement`. */
    suspend fun prepareEffacement(): Effacement {
        val o = CoeurWire.objet(porte.demande("POST", "$BASE/effacement", "{}".toByteArray()))
        val jeton = o.texte("jeton", 200)?.takeIf { JETON.matches(it) } ?: CoeurWire.illisible()
        return Effacement(jeton, o.long("nombre")?.toInt()?.coerceAtLeast(0) ?: CoeurWire.illisible())
    }

    /** Tout effacer, étape 2 : le mot exact, sinon rien ne part. Rend le nombre de faits effacés. */
    suspend fun confirmeEffacement(e: Effacement, mot: String): Int {
        if (mot != MOT) throw SiteException(0, "Tapez $MOT en capitales.")
        val a = porte.appel("POST", "$BASE/effacement/confirmer", CoeurWire.corps("jeton" to JsonPrimitive(e.jeton), "mot" to JsonPrimitive(mot)))
        if (a.status == 400 || a.status == 403 || a.status == 410) throw SiteException(a.status, "La confirmation a expiré : recommencez.", CoeurWire.mot(a.body))
        if (a.status !in 200..299) throw SiteException(a.status, CoeurWire.refus(a.status), CoeurWire.mot(a.body))
        return CoeurWire.objet(a.body).long("efface")?.toInt() ?: CoeurWire.illisible()
    }

    /** `GET /memoire/export` : le JSON des faits, tel que le site l'écrit (à enregistrer dans un fichier). */
    suspend fun exporte(): String {
        val corps = porte.demande("GET", "$BASE/export")
        CoeurWire.objet(corps)
        return corps
    }

    private fun verifie(texte: String, categorie: String): String {
        val t = texte.trim()
        if (t.isEmpty()) throw SiteException(0, "Écrivez le fait.")
        if (categorie !in Categories.TOUTES) throw SiteException(0, "Choisissez une catégorie.")
        return t.take(TEXTE_MAX)
    }

    private fun fait(o: JsonObject): Fait? {
        val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: return null
        val texte = o.texte("texte", LECTURE_MAX)?.takeIf { it.isNotBlank() } ?: return null
        val origine = (o["origine"] as? JsonObject)?.let { g ->
            OrigineFait(
                porte = g.texte("porte", 40) ?: "", filId = g.texte("filId")?.takeIf { CoeurWire.ID.matches(it) },
                a = g.long("a") ?: 0, phrase = g.texte("phrase", 2000),
            )
        }
        return Fait(id, texte, o.texte("categorie", 40) ?: "", o.nombre("confiance") ?: 0.0, o.long("cree") ?: 0, o.long("vu"), origine)
    }

    private fun oublie(o: JsonObject): Oublie? {
        val id = o.texte("id")?.takeIf { CoeurWire.ID.matches(it) } ?: return null
        val texte = o.texte("texte", LECTURE_MAX) ?: return null
        return Oublie(id, texte, o.long("oublieA") ?: 0, if (o.texte("raison") == "vous") RaisonOubli.VOUS else RaisonOubli.NETTOYAGE)
    }

    companion object {
        const val BASE = "/site/app/memoire"
        const val MOT = "EFFACER"
        /** Le site prend de 2 à 500 caractères. */
        const val TEXTE_MAX = 500
        private const val LECTURE_MAX = 2000
        private const val PARTI = "Ce fait n'existe plus."
        private val JETON = Regex("^[A-Za-z0-9_-]{8,200}$")
    }
}

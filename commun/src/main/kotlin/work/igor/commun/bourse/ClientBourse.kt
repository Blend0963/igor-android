package work.igor.commun.bourse

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.montre.ClientMontre
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * La bourse d'Igor pour l'application et le widget (croquis 138, site 0.95.0), par la porte signée :
 * `GET /site/app/bourse`, `/bourse/serie?nom=&periode=`, `/bourse/chercher?q=`, `/bourse/actus?nom=`,
 * `PUT /site/app/bourse/valeurs {valeurs}`. Une seule liste de favoris, celle du mur. Ce qui est illisible est oublié
 * élément par élément ; un refus du site est dit en français. Des cours indicatifs, jamais un conseil.
 */

data class LigneBourse(
    val nom: String, val symbole: String, val cours: Double, val devise: String,
    val variation: Double?, val ouvert: Boolean, val mini: List<Double>,
    /** Un fonds non coté : le jour de sa dernière valeur (site 0.107.1) ; null pour une valeur cotée. */
    val valeurDu: LocalDate? = null,
) {
    /** « marché ouvert », « marché fermé », ou « valeur du 30 juin 2026 ». */
    val etat: String get() = valeurDu?.let { "valeur du " + it.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)) } ?: if (ouvert) "marché ouvert" else "marché fermé"
    /** Cette ligne est-elle la valeur gardée [valeur] (son nom, son symbole ou son code) ? */
    fun est(valeur: String): Boolean = valeur == nom || (symbole.isNotEmpty() && valeur == symbole)
}

data class ListeBourse(
    val valeurs: List<LigneBourse>, val favoris: List<String>, val periodes: List<Pair<String, String>>,
    val plusSuivis: List<String>, val note: String, val bougies: Boolean,
)

data class PointBourse(val t: Long, val o: Double, val h: Double, val l: Double, val c: Double)

data class SerieBourse(
    val nom: String, val devise: String, val cours: Double, val variation: Double?, val ouvert: Boolean,
    val periode: String, val points: List<PointBourse>,
)

data class ValeurTrouvee(val valeur: String, val nom: String, val place: String, val type: String)

/** [jour] : AAAA-MM-JJ, quand la source ne donne pas l'heure ; [n] : son numéro sur la courbe (site 0.140.0). */
data class ActuBourse(val titre: String, val source: String, val quand: String?, val lien: String, val jour: String? = null, val n: Int? = null)

object LectureBourse {
    const val FAVORIS_MAX = 8
    const val ACTUS_MAX = 8

    /** Les périodes du site, si sa réponse n'en donne pas. */
    val PERIODES = listOf(
        "jour" to "24 h", "3jours" to "3 jours", "semaine" to "1 semaine", "mois" to "1 mois",
        "6mois" to "6 mois", "an" to "1 an", "5ans" to "5 ans",
    )

    /** Ce que vaut une bougie selon la période : l'intervalle des cours lus chez Yahoo (le même que le site). */
    val UNITE_BOUGIE = mapOf(
        "jour" to "5 min", "3jours" to "15 min", "semaine" to "30 min", "mois" to "1 jour",
        "6mois" to "1 jour", "an" to "1 semaine", "5ans" to "1 semaine",
    )
    private val CLE_PERIODE = Regex("^[a-z0-9]{2,12}$")

    private fun objet(corps: String): JsonObject? = try { Json.parseToJsonElement(corps) as? JsonObject } catch (_: Exception) { null }
    private fun texte(e: JsonElement?, max: Int): String? = (e as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.replace(Regex("[\\u0000-\\u001f\\u007f]"), "")?.trim()?.take(max)
    private fun nombre(e: JsonElement?): Double? = (e as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
    private fun liste(e: JsonElement?): List<JsonElement> = (e as? JsonArray)?.toList() ?: emptyList()

    fun ligne(e: JsonElement): LigneBourse? {
        val o = e as? JsonObject ?: return null
        val nom = texte(o["nom"], 60)?.takeIf { it.isNotEmpty() } ?: return null
        return LigneBourse(
            nom, texte(o["symbole"], 20) ?: "", nombre(o["cours"]) ?: return null, texte(o["devise"], 8) ?: "",
            nombre(o["variation_pct"]), (o["ouvert"] as? JsonPrimitive)?.booleanOrNull == true,
            liste(o["mini"]).mapNotNull { nombre(it) }.take(48),
            texte(o["valeur_du"], 10)?.let { d -> runCatching { LocalDate.parse(d) }.getOrNull() },
        )
    }

    fun liste(corps: String): ListeBourse? {
        val o = objet(corps) ?: return null
        val periodes = liste(o["periodes"]).mapNotNull { p ->
            val a = liste(p)
            val k = texte(a.getOrNull(0), 12)?.takeIf { CLE_PERIODE.matches(it) }
            val l = texte(a.getOrNull(1), 20)?.takeIf { it.isNotEmpty() }
            if (k != null && l != null) k to l else null
        }
        return ListeBourse(
            valeurs = liste(o["valeurs"]).mapNotNull { ligne(it) }.take(FAVORIS_MAX),
            favoris = liste(o["favoris"]).mapNotNull { texte(it, 40)?.takeIf { s -> s.isNotEmpty() } }.take(FAVORIS_MAX),
            periodes = periodes.ifEmpty { PERIODES },
            plusSuivis = liste(o["plus_suivis"]).mapNotNull { texte(it, 40)?.takeIf { s -> s.isNotEmpty() } }.take(20),
            note = texte(o["note"], 200) ?: "",
            bougies = texte(o["graphique"], 10) == "bougies",
        )
    }

    fun serie(corps: String): SerieBourse? {
        val o = objet(corps) ?: return null
        val points = liste(o["points"]).mapNotNull { e ->
            val p = e as? JsonObject ?: return@mapNotNull null
            val t = (p["t"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            val v = listOf("o", "h", "l", "c").map { nombre(p[it]) ?: return@mapNotNull null }
            PointBourse(t, v[0], v[1], v[2], v[3])
        }.take(400)
        return SerieBourse(
            texte(o["nom"], 60) ?: return null, texte(o["devise"], 8) ?: "", nombre(o["cours"]) ?: return null,
            nombre(o["variation_pct"]), (o["ouvert"] as? JsonPrimitive)?.booleanOrNull == true,
            texte(o["periode"], 12) ?: "", points,
        )
    }

    fun trouvees(corps: String): List<ValeurTrouvee>? {
        val o = objet(corps) ?: return null
        return liste(o["resultats"]).mapNotNull { e ->
            val r = e as? JsonObject ?: return@mapNotNull null
            val v = texte(r["valeur"], 40)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            ValeurTrouvee(v, texte(r["nom"], 60)?.ifEmpty { v } ?: v, texte(r["place"], 30) ?: "", texte(r["type"], 30) ?: "")
        }.take(6)
    }

    fun actus(corps: String): List<ActuBourse>? {
        val o = objet(corps) ?: return null
        return liste(o["actus"]).mapNotNull { e ->
            val a = e as? JsonObject ?: return@mapNotNull null
            val lien = texte(a["lien"], 600)?.takeIf { it.startsWith("https://") } ?: return@mapNotNull null
            ActuBourse(texte(a["titre"], 200)?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null, texte(a["source"], 40) ?: "", texte(a["quand"], 30), lien,
                texte(a["jour"], 10), nombre(a["n"])?.toInt()?.takeIf { it in 1..9 })
        }.take(ACTUS_MAX)
    }

    private fun explication(e: JsonElement?): ExplicationBourse? {
        val o = e as? JsonObject ?: return null
        val t = (o["texte"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.split('\n')?.mapNotNull { l -> texte(JsonPrimitive(l), 700)?.takeIf { it.isNotEmpty() } }?.take(4)?.takeIf { it.isNotEmpty() } ?: return null
        return ExplicationBourse(t, texte(o["quand"], 30)?.let(QuandActu::lis)?.toEpochMilli(), nombre(o["articles"])?.toInt()?.takeIf { it in 1..99 } ?: 0,
            liste(o["sources"]).mapNotNull { texte(it, 40)?.takeIf { s -> s.isNotEmpty() } }.take(4))
    }

    fun marches(corps: String): MarchesExpliques? {
        val o = objet(corps) ?: return null
        return MarchesExpliques(explication(o["explication"]), (o["mots"] as? JsonObject).orEmpty().entries.take(FAVORIS_MAX).mapNotNull { (k, v) -> texte(v, 90)?.takeIf { it.isNotEmpty() }?.let { k to it } }.toMap())
    }

    fun valeurExpliquee(corps: String): ValeurExpliquee? = objet(corps)?.let { o -> actus(corps)?.let { ValeurExpliquee(explication(o["explication"]), it) } }

    fun article(corps: String): ArticleExplique? {
        val o = objet(corps) ?: return null
        return ArticleExplique(texte(o["essentiel"], 900)?.takeIf { it.isNotEmpty() } ?: return null, texte(o["comprendre"], 600)?.takeIf { it.isNotEmpty() },
            liste(o["valeurs"]).mapNotNull { texte(it, 60)?.takeIf { s -> s.isNotEmpty() } }.take(FAVORIS_MAX))
    }

    fun favoris(corps: String): List<String>? = objet(corps)?.let { o -> liste(o["favoris"]).mapNotNull { texte(it, 40) } }
}

class ClientBourse(private val porte: Porte) {
    suspend fun liste(): ListeBourse = lis(BASE, LectureBourse::liste)

    /** La liste et le corps lu (le widget garde le corps, relu par [LectureBourse.liste]). */
    suspend fun listeEtCorps(): Pair<ListeBourse, String> {
        val a = porte.appel("GET", BASE, null)
        if (a.status != 200) throw refus(a)
        return (LectureBourse.liste(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")) to a.body
    }

    suspend fun serie(nom: String, periode: String): SerieBourse {
        if (nom.isBlank() || nom.length > 40 || LectureBourse.PERIODES.none { it.first == periode }) throw SiteException(400, "Demande illisible.")
        return lis("$BASE/serie?nom=${ClientMeteo.encode(nom.trim())}&periode=$periode", LectureBourse::serie)
    }

    suspend fun cherche(q: String): List<ValeurTrouvee> {
        val propre = q.trim()
        if (propre.isEmpty() || propre.length > 40) throw SiteException(400, "Tapez de 1 à 40 caractères.")
        return lis("$BASE/chercher?q=${ClientMeteo.encode(propre)}", LectureBourse::trouvees)
    }

    suspend fun actus(nom: String): List<ActuBourse> {
        if (nom.isBlank() || nom.length > 40) throw SiteException(400, "Demande illisible.")
        return lis("$BASE/actus?nom=${ClientMeteo.encode(nom.trim())}", LectureBourse::actus)
    }

    /** Les titres des marchés ; null : site d'avant la 0.140.0. */
    suspend fun marches(): List<ActuBourse>? = lisOuNul("$BASE/marches", LectureBourse::actus)

    /** « Ce qui fait bouger » et un mot par valeur. Igor lit et résume : vingt à trente secondes la première fois. */
    suspend fun marchesExpliques(): MarchesExpliques? = lisOuNul("$BASE/explique", LectureBourse::marches)

    /** La période d'une valeur expliquée, et ses nouvelles ; [valeur] : son symbole, sinon son nom. */
    suspend fun explique(valeur: String, periode: String): ValeurExpliquee? {
        if (valeur.isBlank() || valeur.length > 40 || LectureBourse.PERIODES.none { it.first == periode }) return null
        return lisOuNul("$BASE/explique?nom=${ClientMeteo.encode(valeur.trim())}&periode=$periode", LectureBourse::valeurExpliquee)
    }

    /** L'essentiel d'un article ; null : Igor ne peut pas le résumer. */
    suspend fun article(lien: String): ArticleExplique? = if (lien.length > 600) null else lisOuNul("$BASE/article?lien=${ClientMeteo.encode(lien)}", LectureBourse::article)

    private suspend fun <T> lisOuNul(chemin: String, lecteur: (String) -> T?): T? {
        val a = porte.appel("GET", chemin, null)
        return if (a.status == 200) lecteur(a.body) else null
    }

    /** Écrit la liste (8 au plus) ; rend celle que le site a gardée. */
    suspend fun enregistre(valeurs: List<String>): List<String> {
        if (valeurs.size > LectureBourse.FAVORIS_MAX) throw SiteException(400, "Huit valeurs au plus.")
        val corps = """{"valeurs":${JsonArray(valeurs.map { JsonPrimitive(it) })}}"""
        val a = porte.appel("PUT", "$BASE/valeurs", corps.toByteArray())
        if (a.status != 200) throw refus(a)
        return LectureBourse.favoris(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    /** Le portefeuille (propriétaire d'Igor seulement : 403 sinon). */
    suspend fun portefeuille(): Portefeuille = lis("$BASE/portefeuille", LecturePortefeuille::portefeuille)

    /** Le portefeuille et le corps lu (le widget garde le corps, relu par [LecturePortefeuille.portefeuille]). */
    suspend fun portefeuilleEtCorps(): Pair<Portefeuille, String> {
        val a = porte.appel("GET", "$BASE/portefeuille", null)
        if (a.status != 200) throw refus(a)
        return (LecturePortefeuille.portefeuille(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")) to a.body
    }

    /** Écrit tout le portefeuille (8 lignes au plus, parmi les valeurs suivies) ; rend celui que le site a calculé. */
    suspend fun enregistrePortefeuille(lignes: List<LignePortefeuille>): Portefeuille {
        if (lignes.size > LectureBourse.FAVORIS_MAX) throw SiteException(400, "Huit valeurs au plus.")
        if (!lignes.all(LecturePortefeuille::valide)) throw SiteException(400, "Parts et prix doivent être des nombres positifs.")
        val a = porte.appel("PUT", "$BASE/portefeuille", LecturePortefeuille.corps(lignes).toByteArray())
        if (a.status != 200) throw refus(a)
        return LecturePortefeuille.portefeuille(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    private suspend fun <T> lis(chemin: String, lecteur: (String) -> T?): T {
        val a = porte.appel("GET", chemin, null)
        if (a.status != 200) throw refus(a)
        return lecteur(a.body) ?: throw SiteException(200, "La réponse du site est illisible.")
    }

    companion object {
        const val BASE = "/site/app/bourse"

        fun refus(a: Answer): SiteException {
            val mot = ClientMontre.mot(a.body)
            val phrase = when (a.status) {
                400 -> when (mot) {
                    "liste refusée" -> "Cette liste ne peut pas être gardée."
                    "portefeuille refusé" -> "Ce portefeuille ne peut pas être gardé (valeurs suivies seulement, nombres positifs)."
                    else -> "Demande illisible."
                }
                401 -> "Ce téléphone n'a pas le droit de lire la bourse."
                403 -> if (mot == "réservé au propriétaire d'Igor") "Seul le propriétaire d'Igor change les valeurs suivies." else "Ce téléphone n'a pas le droit de lire la bourse."
                404 -> "Valeur inconnue (ou site trop ancien)."
                429 -> "Trop de demandes, réessayez dans un instant."
                else -> "La bourse ne répond pas pour l'instant."
            }
            return SiteException(a.status, phrase)
        }
    }
}

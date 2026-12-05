package work.igor.commun.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Porte
import work.igor.commun.SiteException
import java.math.BigDecimal
import java.math.RoundingMode

/*
 * Les coûts (contrat K6, `/site/app/couts`, propriétaire seulement), en euros, par mois calendaire : par porte, par
 * sorte (conversation, titres, mémoire, OCR, recherche web, voix), par jour, par modèle. Une alerte (rien n'est coupé).
 *
 * Les tarifs : le contrat dit « euros par million de jetons, par modèle » sans donner la forme ; l'application lit
 * `{ tarifs: [ { modele, entree, sortie } ] }` ou `{ <modèle>: { entree, sortie } }` et envoie la première forme
 * (à caler sur le lot M à l'assemblage).
 */

data class CoutPorte(val porte: String, val eur: Double)
data class CoutSorte(val sorte: String, val eur: Double)
data class CoutJour(val jour: String, val eur: Double)
data class CoutModele(val modele: String, val eur: Double, val jetonsEntree: Long, val jetonsSortie: Long)

data class CoutsMois(
    val mois: String, val total: Double, val alerte: Double?,
    val parPorte: List<CoutPorte>, val parSorte: List<CoutSorte>, val parJour: List<CoutJour>, val parModele: List<CoutModele>,
)

/** Euros par million de jetons. */
data class Tarif(val modele: String, val entree: Double, val sortie: Double)

object Sortes {
    val TOUTES = listOf("conversation", "titres", "memoire", "ocr", "recherche", "voix")
    private val NOMS = mapOf(
        "conversation" to "Conversations", "titres" to "Titres des fils", "memoire" to "Mémoire",
        "ocr" to "Lecture d'images (OCR)", "recherche" to "Recherche web", "voix" to "Voix",
    )
    fun nom(cle: String): String = NOMS[cle] ?: cle
}

/** Les montants à la française : « 2,31 € », « 1 234,50 € » ; sous un centime, « ≈ 0,004 € ». */
object Euros {
    fun texte(eur: Double): String {
        if (eur > 0 && eur < 0.01) return "≈ " + BigDecimal(eur).setScale(3, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " €"
        val b = BigDecimal(eur).setScale(2, RoundingMode.HALF_UP)
        val (ent, dec) = b.abs().toPlainString().split('.')
        val groupes = ent.reversed().chunked(3).joinToString(" ").reversed()
        return (if (b.signum() < 0) "-" else "") + "$groupes,$dec €"
    }
}

class ClientCouts(private val porte: Porte) {
    /** `GET /couts?mois=YYYY-MM` ; null : le mois en cours (le site choisit). */
    suspend fun mois(mois: String?): CoutsMois {
        if (mois != null && !MOIS.matches(mois)) throw SiteException(0, "Mois illisible.")
        val o = CoeurWire.objet(porte.demande("GET", BASE + (mois?.let { "?mois=$it" } ?: "")))
        val m = o.texte("mois")?.takeIf { MOIS.matches(it) } ?: CoeurWire.illisible()
        return CoutsMois(
            mois = m, total = o.nombre("total") ?: CoeurWire.illisible(), alerte = o.nombre("alerte"),
            parPorte = o.objets("parPorte").mapNotNull { p -> val e = p.nombre("eur") ?: return@mapNotNull null; p.texte("porte", 40)?.let { CoutPorte(it, e) } },
            parSorte = o.objets("parSorte").mapNotNull { p -> val e = p.nombre("eur") ?: return@mapNotNull null; p.texte("sorte", 40)?.takeIf { it in Sortes.TOUTES }?.let { CoutSorte(it, e) } },
            parJour = o.objets("parJour").mapNotNull { p -> val e = p.nombre("eur") ?: return@mapNotNull null; p.texte("jour", 10)?.takeIf { JOUR.matches(it) }?.let { CoutJour(it, e) } },
            parModele = o.objets("parModele").mapNotNull { p ->
                val e = p.nombre("eur") ?: return@mapNotNull null
                p.texte("modele", 100)?.takeIf { it.isNotBlank() }?.let { CoutModele(it, e, p.long("jetonsEntree") ?: 0, p.long("jetonsSortie") ?: 0) }
            },
        )
    }

    /** `PUT /couts/alerte` : null retire l'alerte. */
    suspend fun alerte(eur: Double?) {
        if (eur != null && (!eur.isFinite() || eur < 0)) throw SiteException(0, "Un montant positif, en euros.")
        porte.demande("PUT", "$BASE/alerte", CoeurWire.corps("eur" to CoeurWire.n(eur)))
    }

    suspend fun tarifs(): List<Tarif> {
        val o = CoeurWire.objet(porte.demande("GET", "$BASE/tarifs"))
        val liste = o["tarifs"] as? JsonArray
        val lus = liste?.mapNotNull { (it as? JsonObject)?.let { t -> tarif(t.texte("modele", 100), t) } }
            ?: o.entries.mapNotNull { (k, v) -> (v as? JsonObject)?.let { tarif(k, it) } }
        return lus
    }

    suspend fun changeTarifs(tarifs: List<Tarif>) {
        if (tarifs.any { it.modele.isBlank() || !it.entree.isFinite() || !it.sortie.isFinite() || it.entree < 0 || it.sortie < 0 })
            throw SiteException(0, "Un nom de modèle et deux prix positifs, en euros par million de jetons.")
        val corps = JsonObject(mapOf("tarifs" to JsonArray(tarifs.map {
            JsonObject(mapOf("modele" to JsonPrimitive(it.modele.trim().take(100)), "entree" to JsonPrimitive(it.entree), "sortie" to JsonPrimitive(it.sortie)))
        }))).toString().toByteArray()
        porte.demande("PUT", "$BASE/tarifs", corps)
    }

    private fun tarif(modele: String?, o: JsonObject): Tarif? {
        val m = modele?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Tarif(m, o.nombre("entree") ?: return null, o.nombre("sortie") ?: return null)
    }

    companion object {
        const val BASE = "/site/app/couts"
        val MOIS = Regex("^20[0-9]{2}-(0[1-9]|1[0-2])$")
        private val JOUR = Regex("^20[0-9]{2}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$")
    }
}

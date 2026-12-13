package work.igor.commun.explorer

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import work.igor.commun.explorer.guidage.ModeTrajet
import java.security.SecureRandom

/**
 * Un trajet proposé par Igor (l'ordre `destination`, contrat L3 ↔ L6 du « mur complet ») : un lieu nommé et le mode
 * présélectionné. Il ne fait qu'ouvrir le choix du trajet dans Explorer : rien ne part sans la personne.
 */
data class TrajetDemande(val nom: String, val point: PointGeo, val mode: ModeTrajet)

/** La lecture stricte de l'ordre et des extras de l'intention qui ouvre Explorer ; pur, essayé sur la JVM. */
object TrajetsDemandes {
    /** Le cœur nettoie le nom et le borne à 120 caractères : au-delà, l'ordre est mal formé. */
    const val NOM_MAX = 120

    /** Ce que le journal de l'application note d'un ordre mal formé : jamais le nom ni la position. */
    const val MAL_FORME = "ordre « destination » mal formé : ignoré"

    const val EXTRA_JETON = "work.igor.explorer.DESTINATION_JETON"
    const val EXTRA_NOM = "work.igor.explorer.DESTINATION_NOM"
    const val EXTRA_LAT = "work.igor.explorer.DESTINATION_LAT"
    const val EXTRA_LON = "work.igor.explorer.DESTINATION_LON"
    const val EXTRA_MODE = "work.igor.explorer.DESTINATION_MODE"

    /**
     * Le journal de l'application (Android le branche sur son Log ; rien par défaut). Appelé seulement avec [MAL_FORME].
     */
    @Volatile var journal: (String) -> Unit = {}

    /**
     * Un jeton tiré à chaque lancement du processus, joint à l'intention de la notification : Explorer est exporté (son
     * icône), une autre application ne peut donc pas y préparer un trajet. Une notification d'un processus précédent
     * ouvre Explorer sans trajet.
     */
    val jeton: String = ByteArray(16).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    fun titre(t: TrajetDemande): String = "Itinéraire vers ${t.nom}"

    /** L'ordre du flux (`kind` déjà « destination ») ; mal formé : null, et le journal le note. */
    fun lis(o: JsonObject): TrajetDemande? {
        val nom = (o["nom"] as? JsonPrimitive)?.takeIf { it.isString }?.content
        val t = valide(nom, nombre(o, "lat"), nombre(o, "lon"), (o["value"] as? JsonPrimitive)?.takeIf { it.isString }?.content)
        if (t == null) journal(MAL_FORME)
        return t
    }

    /** Les extras de l'intention d'Explorer : le jeton de ce processus, puis les mêmes règles que l'ordre. */
    fun depuisExtras(jetonRecu: String?, nom: String?, lat: Double?, lon: Double?, mode: String?): TrajetDemande? =
        if (jetonRecu == null || jetonRecu != jeton) null else valide(nom, lat, lon, mode)

    private fun nombre(o: JsonObject, k: String): Double? = (o[k] as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

    private fun valide(nom: String?, lat: Double?, lon: Double?, mode: String?): TrajetDemande? {
        val m = ModeTrajet.entries.firstOrNull { it.cle == mode } ?: return null
        if (nom == null || nom.length > NOM_MAX) return null
        val propre = nom.map { if (it.isISOControl() || it.isWhitespace()) ' ' else it }.joinToString("")
            .replace(Regex(" {2,}"), " ").trim()
        if (propre.isEmpty()) return null
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return TrajetDemande(propre, PointGeo(lat, lon), m)
    }
}

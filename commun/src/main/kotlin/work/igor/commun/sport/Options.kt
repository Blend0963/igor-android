package work.igor.commun.sport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Les fonds de la carte Sport : Mapbox seul (réponse du 11 décembre 2026), et seulement le fond Mapbox (Standard) et
 * le satellite (retour du 11 décembre au soir : Outdoors retiré ; un Outdoors gardé redevient Standard).
 */
enum class FondSport(val titre: String, val style: String) {
    Standard("Mapbox", work.igor.commun.explorer.StylesCarte.MAPBOX_STANDARD),
    Satellite("Satellite", "mapbox://styles/mapbox/satellite-streets-v12"),
}

/**
 * Les options de la carte Sport (croquis 95, planche 2, écran 4), gardées sur le téléphone d'une sortie à l'autre :
 * le fond, le relief 3D et son exagération (1 à 3, 1,5 par défaut), les bornes (0, 1, 2 ou 5 km), les portions, les
 * autres passages, et la couleur choisie à la main, retenue par sport.
 */
data class OptionsCarteSport(
    val fond: FondSport = FondSport.Standard,
    val relief3d: Boolean = true,
    val exageration: Double = EXAGERATION_DEFAUT,
    val bornesKm: Int = 2,
    val portions: Boolean = true,
    val passages: Boolean = false,
    val couleurs: Map<String, Mesure> = emptyMap(),
) {
    /** La couleur d'un sport : celle choisie à la main, sinon celle du sport. */
    fun mesurePour(sport: String): Mesure = couleurs[sport] ?: Mesure.defaut(sport)

    fun avecMesure(sport: String, m: Mesure): OptionsCarteSport =
        if (!SPORT.matches(sport)) this else copy(couleurs = couleurs + (sport to m))

    fun texte(): String = buildJsonObject {
        put("fond", fond.name); put("relief3d", relief3d); put("exageration", exageration); put("bornesKm", bornesKm)
        put("portions", portions); put("passages", passages)
        putJsonObject("couleurs") { couleurs.forEach { (s, m) -> put(s, m.name) } }
    }.toString()

    companion object {
        const val EXAGERATION_DEFAUT = 1.5
        const val EXAGERATION_MIN = 1.0
        const val EXAGERATION_MAX = 3.0
        val SPORT = Regex("^[a-z0-9_-]{1,40}$")

        /** Les options gardées ; les défauts pour tout ce qui est illisible. */
        fun lis(texte: String?): OptionsCarteSport {
            val o = texte?.let { runCatching { Json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return OptionsCarteSport()
            fun p(k: String) = o[k] as? JsonPrimitive
            val d = OptionsCarteSport()
            return OptionsCarteSport(
                fond = p("fond")?.content?.let { n -> FondSport.entries.firstOrNull { it.name == n } } ?: d.fond,
                relief3d = p("relief3d")?.booleanOrNull ?: d.relief3d,
                exageration = p("exageration")?.doubleOrNull?.takeIf { it.isFinite() }?.coerceIn(EXAGERATION_MIN, EXAGERATION_MAX) ?: d.exageration,
                bornesKm = p("bornesKm")?.intOrNull?.takeIf { it in Bornes.PAS } ?: d.bornesKm,
                portions = p("portions")?.booleanOrNull ?: d.portions,
                passages = p("passages")?.booleanOrNull ?: d.passages,
                couleurs = (o["couleurs"] as? JsonObject)?.entries?.mapNotNull { (s, v) ->
                    val m = (v as? JsonPrimitive)?.content?.let { n -> Mesure.entries.firstOrNull { it.name == n } }
                    if (m != null && SPORT.matches(s)) s to m else null
                }?.toMap() ?: emptyMap(),
            )
        }
    }
}

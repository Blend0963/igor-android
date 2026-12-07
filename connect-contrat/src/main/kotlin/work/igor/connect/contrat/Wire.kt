package work.igor.connect.contrat

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Le passage en JSON du contrat : `{"v":1,"type":"…",…}`. Les lectures ne lèvent jamais : une version plus récente, un
 * type inconnu ou une forme fausse rendent null. Les textes trop longs sont tronqués ; un flux boiteux (colonnes de
 * longueurs différentes, trop de points) rend la séance illisible (null).
 */
object Wire {
    const val TITRE_MAX = 200
    const val TEXTE_MAX = 1_000
    const val APP_MAX = 100
    const val REPONSES_MAX = 8
    const val REPONSE_MAX = 60

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encode(m: DeConnect): String = avecVersion(json.encodeToJsonElement(DeConnect.serializer(), m).jsonObject)
    fun encode(m: VersConnect): String = avecVersion(json.encodeToJsonElement(VersConnect.serializer(), m).jsonObject)
    fun encode(f: Fichier): String = avecType("fichier", json.encodeToJsonElement(Fichier.serializer(), f).jsonObject)
    fun encode(j: Jour): String = avecType("jour", json.encodeToJsonElement(Jour.serializer(), j).jsonObject)
    fun encode(n: Nuit): String = avecType("nuit", json.encodeToJsonElement(Nuit.serializer(), n).jsonObject)
    fun encode(s: Seance): String = avecType("seance", json.encodeToJsonElement(Seance.serializer(), s).jsonObject)

    fun decodeDeConnect(s: String): DeConnect? = lis(s, null, DeConnect.serializer())
    fun decodeVersConnect(s: String): VersConnect? = lis(s, null, VersConnect.serializer())?.let(::borne)
    fun decodeFichier(s: String): Fichier? = lis(s, "fichier", Fichier.serializer())
    fun decodeJour(s: String): Jour? = lis(s, "jour", Jour.serializer())?.takeIf { it.points.size <= Jour.MAX_POINTS }
    fun decodeNuit(s: String): Nuit? = lis(s, "nuit", Nuit.serializer())
    fun decodeSeance(s: String): Seance? = lis(s, "seance", Seance.serializer())
        ?.takeIf { it.flux.valide() }
        ?.let { if (it.sport in SPORTS) it else it.copy(sport = "autre") }

    private fun avecVersion(o: JsonObject): String = JsonObject(mapOf("v" to JsonPrimitive(VERSION)) + o).toString()

    private fun avecType(type: String, o: JsonObject): String = buildJsonObject {
        put("v", JsonPrimitive(VERSION))
        put("type", JsonPrimitive(type))
        o.forEach { (k, v) -> put(k, v) }
    }.toString()

    /** [type] : le type attendu pour une donnée (sa classe n'est pas polymorphe) ; null pour les messages. */
    private fun <T> lis(s: String, type: String?, serializer: KSerializer<T>): T? = try {
        val o = json.parseToJsonElement(s) as? JsonObject
        val v = (o?.get("v") as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        if (o == null || v != VERSION) null
        else if (type != null) {
            if ((o["type"] as? JsonPrimitive)?.content != type) null
            else json.decodeFromJsonElement(serializer, JsonObject(o - "v" - "type"))
        } else json.decodeFromJsonElement(serializer, JsonObject(o - "v"))
    } catch (_: Exception) {
        null
    }

    private fun borne(m: VersConnect): VersConnect = when (m) {
        is Notifier -> m.copy(
            app = m.app.take(APP_MAX),
            titre = m.titre.take(TITRE_MAX),
            texte = m.texte.take(TEXTE_MAX),
            reponses = m.reponses.take(REPONSES_MAX).map { it.take(REPONSE_MAX) },
        )
        is Meteo -> m.copy(
            lieu = m.lieu.take(TITRE_MAX),
            heures = m.heures.take(Meteo.HEURES_MAX),
            jours = m.jours.take(Meteo.JOURS_MAX),
        )
        is Musique -> m.copy(
            titre = m.titre?.take(TITRE_MAX),
            artiste = m.artiste?.take(TITRE_MAX),
            album = m.album?.take(TITRE_MAX),
            dureeS = m.dureeS?.coerceIn(0, 86_400),
            positionS = m.positionS?.coerceIn(0, 86_400),
            volume = m.volume?.coerceIn(0, 100),
        )
        else -> m
    }
}

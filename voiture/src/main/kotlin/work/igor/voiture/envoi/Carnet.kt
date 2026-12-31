package work.igor.voiture.envoi

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.voiture.Memoire

/** Le carnet de la voiture, tel que le site le rend (`GET /site/app/voiture/carnet`). Tout champ illisible vaut null. */
data class Carnet(
    /** L'heure du site quand il a lu le carnet. */
    val a: Long,
    val km: Double?,
    val echeances: List<Echeance>,
    val carburant: Carburant,
    val dernierTrajet: DernierTrajet?,
    /** Les gestes que le carnet propose (ceux que le site sait faire). */
    val gestes: List<Geste>,
    /** La météo là où est la voiture ; null : le site n'en a pas (ou il est plus ancien). */
    val meteo: Meteo? = null,
    /** Le véhicule réglé sur le site (son nom, ses chiffres d'usine) ; null : rien n'est réglé. */
    val vehicule: Vehicule? = null,
    /** Le site sait recaler le kilométrage de la maison (`recaler_km` dans voiture.json) ; faux pour un site plus ancien. */
    val recalage: Boolean = false,
    /** Le plein se saisit (`plein_script` dans voiture.json, croquis 147) : la tuile « Plein fait » ouvre le pavé. */
    val plein: Boolean = false,
    /** La correction de la consommation apprise des pleins (0,3 à 3) ; null : aucune, ou site plus ancien. */
    val correction: Double? = null,
)
enum class EtatEcheance(val mot: String) { Ok("ok"), Bientot("bientot"), Depasse("depasse") }
data class Echeance(val nom: String, val resteKm: Double?, val resteJours: Double?, val etat: EtatEcheance)
/** Les listes vont du plus récent au plus ancien. */
data class Carburant(val moisEur: Double?, val mois: List<MoisCarburant>, val pleins: List<Plein>)
data class MoisCarburant(val mois: String, val eur: Double?)
data class Plein(val date: String?, val litres: Double?, val eur: Double?)
/** [temp] en °C ; [condition] : le mot de Home Assistant (« cloudy », « snowy-rainy »…) ; l'un des deux au moins. [bientot] : « pluie vers 15 h », ou vide. */
data class Meteo(val temp: Int?, val condition: String?, val bientot: String)
/** Chaque champ est facultatif : null quand le site ne le donne pas. */
data class Vehicule(val nom: String?, val chevaux: Int?, val regimePuissance: Int?, val coupleNm: Int?, val regimeCouple: Int?)
data class DernierTrajet(val fin: Long?, val distanceKm: Double?, val dureeMin: Double?, val litres: Double?, val eur: Double?)

/** Le décodage strict du carnet : listes fermées, bornes du contrat, rien de rendu tel quel. */
object CarnetWire {
    const val ECHEANCES_MAX = 12
    const val MOIS_MAX = 12
    const val PLEINS_MAX = 10
    private const val LIMITE = 1e9
    private val MOIS = Regex("^\\d{4}-\\d{2}$")
    private val JOUR = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val CONDITION = Regex("^[a-z][a-z-]{0,29}$")
    private const val BIENTOT_MAX = 60
    private const val NOM_MAX = 60

    /** null si ce n'est pas un carnet (`ok` absent ou faux, pas d'heure, pas un objet, trop gros). */
    fun lit(corps: String): Carnet? {
        val o = ClientVoiture.objet(corps) ?: return null
        if ((o["ok"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull != true) return null
        return carnet(o)
    }

    internal fun carnet(o: JsonObject): Carnet? {
        val a = heure(o["at"]) ?: return null
        val carburant = o["carburant"] as? JsonObject
        return Carnet(
            a = a,
            km = nombre(o["km"]),
            echeances = liste(o["echeances"]).take(ECHEANCES_MAX).mapNotNull { e ->
                val nom = texte(e["nom"], 60)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val etat = texte(e["etat"], 20).let { mot -> EtatEcheance.entries.firstOrNull { it.mot == mot } } ?: return@mapNotNull null
                Echeance(nom, nombre(e["reste_km"]), nombre(e["reste_jours"]), etat)
            },
            carburant = Carburant(
                moisEur = nombre(carburant?.get("mois_eur")),
                mois = liste(carburant?.get("mois")).take(MOIS_MAX).mapNotNull { m ->
                    texte(m["mois"], 7)?.takeIf { MOIS.matches(it) }?.let { MoisCarburant(it, nombre(m["eur"])) }
                },
                pleins = liste(carburant?.get("pleins")).take(PLEINS_MAX).map { p ->
                    Plein(texte(p["date"], 10)?.takeIf { JOUR.matches(it) }, nombre(p["litres"]), nombre(p["eur"]))
                },
            ),
            dernierTrajet = (o["dernier_trajet"] as? JsonObject)?.let { t ->
                DernierTrajet(heure(t["fin"]), nombre(t["distance_km"]), nombre(t["duree_min"]), nombre(t["litres"]), nombre(t["eur"]))
            },
            gestes = ((o["gestes"] as? JsonArray) ?: JsonArray(emptyList())).take(Geste.entries.size * 2)
                .mapNotNull { Geste.de(texte(it, 20)) }.filter { it != Geste.Reprendre }.distinct(),
            meteo = (o["meteo"] as? JsonObject)?.let(::meteo),
            vehicule = (o["vehicule"] as? JsonObject)?.let(::vehicule),
            recalage = (o["recalage"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
            plein = (o["plein"] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true,
            correction = nombre(o["correction"])?.takeIf { it in work.igor.voiture.conduite.Consommation.CORRECTION },
        )
    }

    /** Les bornes du site (site/voiture-meteo.ts) : sans température ni condition lisible, pas de météo. */
    private fun meteo(o: JsonObject): Meteo? {
        val temp = entier(o["temp"], -90, 70)
        val condition = texteEntier(o["condition"], 30)?.takeIf { CONDITION.matches(it) }
        if (temp == null && condition == null) return null
        return Meteo(temp, condition, texteEntier(o["bientot"], BIENTOT_MAX).orEmpty())
    }

    /** Les bornes du site (voiture.json) : un champ hors bornes est absent ; rien de lisible, pas de véhicule. */
    private fun vehicule(o: JsonObject): Vehicule? {
        val v = Vehicule(
            nom = texteEntier(o["nom"], NOM_MAX)?.trim()?.takeIf { it.isNotEmpty() },
            chevaux = entier(o["chevaux"], 1, 2000), regimePuissance = entier(o["regime_puissance"], 100, 20_000),
            coupleNm = entier(o["couple_nm"], 1, 5000), regimeCouple = entier(o["regime_couple"], 100, 20_000),
        )
        return v.takeIf { it != Vehicule(null, null, null, null, null) }
    }

    /** Le carnet réécrit dans la forme du site : pour le garder sur l'appareil. */
    internal fun ecrit(c: Carnet): JsonObject = buildJsonObject {
        put("ok", JsonPrimitive(true)); put("at", JsonPrimitive(c.a)); put("km", n(c.km))
        put("echeances", buildJsonArray {
            c.echeances.forEach { e -> add(buildJsonObject {
                put("nom", JsonPrimitive(e.nom)); put("reste_km", n(e.resteKm)); put("reste_jours", n(e.resteJours)); put("etat", JsonPrimitive(e.etat.mot))
            }) }
        })
        put("carburant", buildJsonObject {
            put("mois_eur", n(c.carburant.moisEur))
            put("mois", buildJsonArray { c.carburant.mois.forEach { m -> add(buildJsonObject { put("mois", JsonPrimitive(m.mois)); put("eur", n(m.eur)) }) } })
            put("pleins", buildJsonArray {
                c.carburant.pleins.forEach { p -> add(buildJsonObject {
                    put("date", p.date?.let(::JsonPrimitive) ?: JsonNull); put("litres", n(p.litres)); put("eur", n(p.eur))
                }) }
            })
        })
        put("dernier_trajet", c.dernierTrajet?.let { t -> buildJsonObject {
            put("fin", t.fin?.let(::JsonPrimitive) ?: JsonNull); put("distance_km", n(t.distanceKm)); put("duree_min", n(t.dureeMin))
            put("litres", n(t.litres)); put("eur", n(t.eur))
        } } ?: JsonNull)
        put("gestes", buildJsonArray { c.gestes.forEach { add(JsonPrimitive(it.mot)) } })
        put("meteo", c.meteo?.let { m -> buildJsonObject {
            put("temp", m.temp?.let(::JsonPrimitive) ?: JsonNull); put("condition", m.condition?.let(::JsonPrimitive) ?: JsonNull)
            put("bientot", JsonPrimitive(m.bientot))
        } } ?: JsonNull)
        put("recalage", JsonPrimitive(c.recalage))
        put("plein", JsonPrimitive(c.plein))
        put("correction", n(c.correction))
        put("vehicule", c.vehicule?.let { v -> buildJsonObject {
            v.nom?.let { put("nom", JsonPrimitive(it)) }
            v.chevaux?.let { put("chevaux", JsonPrimitive(it)) }; v.regimePuissance?.let { put("regime_puissance", JsonPrimitive(it)) }
            v.coupleNm?.let { put("couple_nm", JsonPrimitive(it)) }; v.regimeCouple?.let { put("regime_couple", JsonPrimitive(it)) }
        } } ?: JsonNull)
    }

    private fun n(v: Double?): JsonElement = v?.let(::JsonPrimitive) ?: JsonNull
    private fun liste(e: JsonElement?): List<JsonObject> = (e as? JsonArray)?.filterIsInstance<JsonObject>() ?: emptyList()
    private fun primitif(e: JsonElement?): JsonPrimitive? = (e as? JsonPrimitive)?.takeIf { it !is JsonNull }
    /** Un vrai nombre JSON, fini et vraisemblable ; un texte n'en est pas un. */
    private fun nombre(e: JsonElement?): Double? =
        primitif(e)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() && kotlin.math.abs(it) <= LIMITE }
    /** Un nombre JSON entier, dans ses bornes ; « 12.5 », « "12" » et le hors bornes n'en sont pas. */
    private fun entier(e: JsonElement?, min: Int, max: Int): Int? =
        nombre(e)?.takeIf { it == Math.rint(it) && it >= min && it <= max }?.toInt()
    /** Un texte pris en entier ou pas du tout : trop long ([max] points de code) ou avec un caractère de commande, il est écarté. */
    private fun texteEntier(e: JsonElement?, max: Int): String? =
        primitif(e)?.takeIf { it.isString }?.content?.takeIf { it.codePointCount(0, it.length) <= max && Charges.coupe(it, max) == it }
    private fun heure(e: JsonElement?): Long? = primitif(e)?.takeIf { !it.isString }?.longOrNull?.takeIf { it in 1..10_000_000_000_000L }
    private fun texte(e: JsonElement?, max: Int): String? =
        primitif(e)?.takeIf { it.isString }?.content?.takeIf { it.length <= 400 }?.let { Charges.coupe(it, max) }
}

/**
 * Le dernier carnet reçu, gardé sur l'appareil pour être montré hors ligne (avec l'heure où il a été reçu).
 * C'est la seule donnée de la maison que l'autoradio garde.
 */
class CarnetGarde(private val memoire: Memoire) {
    fun garde(c: Carnet, a: Long) {
        memoire.ecrit(CLE, buildJsonObject { put("recu", JsonPrimitive(a)); put("carnet", CarnetWire.ecrit(c)) }.toString())
    }

    fun lit(): Pair<Carnet, Long>? {
        val o = memoire.lit(CLE)?.let(ClientVoiture::objet) ?: return null
        val recu = (o["recu"] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull ?: return null
        val carnet = (o["carnet"] as? JsonObject)?.let(CarnetWire::carnet) ?: return null
        return carnet to recu
    }

    fun oublie() = memoire.ecrit(CLE, null)

    private companion object { const val CLE = "carnet.garde" }
}

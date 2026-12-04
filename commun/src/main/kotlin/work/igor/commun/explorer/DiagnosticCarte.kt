package work.igor.commun.explorer

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Une ligne du diagnostic : ce qui a été essayé, si cela marche, et sinon pourquoi (jamais une clé, jamais une adresse). */
data class LigneDiagnostic(val nom: String, val ok: Boolean, val detail: String) {
    /** « Trajets (trips) : OK » — ce que l'utilisateur lit ou partage. */
    val texte: String get() = "$nom : $detail"
}

/**
 * « Diagnostic de la carte » : quelques adresses d'igor-geo appelées l'une après l'autre par la porte des applications,
 * avec pour chacune « OK » ou la raison ([RaisonGeo]). Rien de payant : ni itinéraire, ni recherche de lieu.
 * Le jeton public que « mapbox » renvoie n'est jamais lu ni montré : seulement « ok ».
 */
object DiagnosticCarte {
    const val OK = "OK"

    suspend fun fais(geo: Geo, ici: PointGeo?, suite: (List<LigneDiagnostic>) -> Unit = {}): List<LigneDiagnostic> {
        val lignes = mutableListOf<LigneDiagnostic>()
        suspend fun essai(nom: String, f: suspend () -> String?) {
            val raison = try { f() } catch (x: CancellationException) { throw x } catch (x: Exception) { avecEtat(x) }
            lignes += LigneDiagnostic(nom, raison == null, raison ?: OK)
            suite(lignes.toList())
        }
        essai("Porte de la carte (health)") { geo.get("health").let { if (vrai(it, "ok")) null else "igor-geo a répondu sans « ok »." } }
        essai("Mapbox (mapbox)") { if (vrai(geo.get("mapbox"), "ok")) null else "Jeton public Mapbox absent dans igor-geo : ${RaisonGeo.REGLAGES}." }
        // Un nom avec un tiret bas, sans rien demander dehors : ce que le proxy doit laisser passer.
        essai("Services (call/car_map_status)") { geo.appel("car_map_status").let { r -> RaisonGeo.reponse("car_map_status", r) } }
        if (ici == null) {
            lignes += LigneDiagnostic("Trafic (call/traffic)", false, SANS_POSITION)
            lignes += LigneDiagnostic("Prix des carburants (call/car_fuel)", false, SANS_POSITION)
            suite(lignes.toList())
        } else {
            val ou = buildJsonObject { put("latitude", ici.lat); put("longitude", ici.lon); put("radius_km", 5) }
            essai("Trafic (call/traffic)") { RaisonGeo.reponse("traffic", geo.appel("traffic", ou)) }
            essai("Prix des carburants (call/car_fuel)") { RaisonGeo.reponse("car_fuel", geo.appel("car_fuel", ou)) }
        }
        essai("Lieux (places/status)") { geo.get("places/status").let { if (vrai(it, "ok")) null else "La base des lieux ne répond pas « ok »." } }
        essai("Trajets (trips)") { geo.get("trips", mapOf("limit" to "1")).let { if ((it as? JsonObject)?.get("trips") is JsonArray) null else "Réponse des trajets illisible." } }
        return lignes
    }

    /** Le texte entier, à lire ou à partager. */
    fun texte(lignes: List<LigneDiagnostic>): String = lignes.joinToString("\n") { it.texte }

    const val SANS_POSITION = "non essayé (position inconnue : touchez le bouton de position)"

    /** La raison, avec l'état HTTP quand il y en a un (« 404 · Le proxy refuse… ») : c'est lui qu'on me lira. */
    private fun avecEtat(x: Throwable): String {
        val etat = (x as? GeoException)?.status?.takeIf { it > 0 && it != 200 }
        return (etat?.let { "$it · " } ?: "") + RaisonGeo.de(x)
    }

    private fun vrai(e: JsonElement, k: String) = ((e as? JsonObject)?.get(k) as? JsonPrimitive)?.booleanOrNull == true
}

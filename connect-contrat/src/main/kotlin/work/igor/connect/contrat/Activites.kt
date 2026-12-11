package work.igor.connect.contrat

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale

/*
 * Le catalogue des types d'activité de la montre (Garmin Instinct 2 Solar Tactical), partagé avec le site : le fichier
 * `activites.json` est le même, octet pour octet, ici (ressource) et dans le dépôt du site
 * (`server/src/home-mind-server/public/site/activites.json`) ; l'essai croisé de `commun` le vérifie.
 *
 * - `types` : une clé stable, un nom français, un pictogramme, le sport du contrat ([SPORTS], pour les catégories et
 *   les records) et un groupe (`sport`, ou `sante` pour l'aperçu santé, qui n'est pas un sport) ;
 * - `fit` : les règles du profil FIT (sport, sous-sport, et parfois un mot du nom du profil de la montre), la première
 *   qui convient l'emporte ; aucune : le type de repli (`autre`, « Activité ») ;
 * - `detections` : les activités que la montre détecte seule (Move IQ, `activity_type` FIT) ;
 * - `pictos` : des chemins SVG sur une grille de 24, dessinés au trait pour Igor (aucun n'est repris d'une marque).
 *
 * Une clé inconnue (un site ou une application plus récents) n'est jamais une erreur : elle se lit comme le repli.
 */
object Activites {
    @Serializable
    data class Type(val cle: String, val nom: String, val picto: String, val sport: String, val groupe: String = "sport")

    @Serializable
    data class Regle(val sport: Int? = null, val sousSport: Int? = null, val profil: String? = null, val type: String)

    @Serializable
    data class Catalogue(
        val version: Int,
        val repli: String,
        val types: List<Type>,
        val fit: List<Regle>,
        val detections: Map<String, String>,
        val pictos: Map<String, String>,
    )

    /** Une clé de type : minuscules, chiffres et « _ », 40 au plus (la règle du site). */
    val CLE = Regex("^[a-z0-9_]{1,40}$")

    /** Le catalogue ; s'il ne se lit pas (ressource absente), un catalogue réduit au repli : jamais d'exception. */
    val catalogue: Catalogue by lazy {
        runCatching {
            val texte = Activites::class.java.getResourceAsStream("activites.json")!!.use { it.readBytes().toString(Charsets.UTF_8) }
            Json { ignoreUnknownKeys = true }.decodeFromString(Catalogue.serializer(), texte)
        }.getOrElse { REDUIT }
    }

    private val REDUIT = Catalogue(1, "autre", listOf(Type("autre", "Activité", "activite", "autre")), emptyList(), emptyMap(),
        mapOf("activite" to "M3 12h4l2-5 4 10 2-5h6"))

    private val parCle: Map<String, Type> by lazy { catalogue.types.associateBy { it.cle } }

    /** Le type de repli (« Activité »). */
    val repli: Type get() = parCle[catalogue.repli] ?: REDUIT.types.first()

    /** Le type d'une clé ; une clé inconnue ou absente donne le repli. */
    fun type(cle: String?): Type = cle?.let { parCle[it] } ?: repli

    /** La clé est-elle dans ce catalogue ? */
    fun connu(cle: String?): Boolean = cle != null && cle in parCle

    /** Le chemin SVG d'un pictogramme (celui du repli si le nom est inconnu). */
    fun picto(nom: String): String = catalogue.pictos[nom] ?: catalogue.pictos[repli.picto] ?: REDUIT.pictos.getValue("activite")

    /**
     * Le type d'une séance d'après son profil FIT : [sport] et [sousSport] (numéros du fichier), [profil] le nom du
     * profil affiché par la montre (seulement pour départager, par exemple « Squash » écrit en tennis / match).
     */
    fun deFit(sport: Int?, sousSport: Int?, profil: String? = null): String {
        val nom = profil?.lowercase(Locale.ROOT)
        val r = catalogue.fit.firstOrNull { r ->
            (r.sport == null || r.sport == sport) && (r.sousSport == null || r.sousSport == sousSport) &&
                (r.profil == null || (nom != null && nom.contains(r.profil)))
        }
        return r?.type?.takeIf { it in parCle } ?: repli.cle
    }

    /** Le type d'une activité détectée par la montre (`activity_type` FIT), ou null si on ne la montre pas. */
    fun deDetection(activityType: Int?): String? = activityType?.let { catalogue.detections[it.toString()] }?.takeIf { it in parCle }

    /** Le type d'une séance d'avant le catalogue, d'après son mot du contrat ([SPORTS]) ; le même tableau que le site. */
    fun duSport(sport: String): String = when (sport) {
        "course", "trail", "marche", "randonnee", "velo", "vtt", "natation" -> sport
        "salle" -> "musculation"
        else -> repli.cle
    }

    /** Le sport du contrat ([SPORTS]) d'un type. */
    fun sportDe(cle: String?): String = type(cle).sport.takeIf { it in SPORTS } ?: "autre"
}

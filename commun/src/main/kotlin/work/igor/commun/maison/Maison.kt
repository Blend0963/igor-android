package work.igor.commun.maison

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.longOrNull
import work.igor.commun.Porte
import work.igor.commun.coeur.CoeurWire
import work.igor.commun.coeur.demande

/*
 * La sourdine, le mode invité et l'alarme, vus du téléphone (plan du lot « la maison qui écoute », 21 décembre 2026 ;
 * croquis 167 S5 et 170 G4). Contrats du cœur :
 *   GET  /site/app/igor/maison    → {sourdine: {active, jusqu_a|null, cause}|null, invite: boolean, …}
 *   POST /site/app/igor/sourdine  {active, duree?: "toujours"|"1h"|"demain7h"}  (rôle propriétaire)
 *   POST /site/app/igor/invite    {actif}                                       (rôle propriétaire ; désactiver : le
 *                                                                                téléphone seulement, empreinte demandée)
 * et, par le chemin des messages du site (plan 5), les messages `kind` (ou `type`) « alarme » {titre, heure,
 * photos: [adresses signées]}, « sourdine » {sourdine} et « invite » {actif}. Lu strictement ; pur.
 */

enum class CauseSourdine { Bouton, Voix, Cle, Autre }

/** La sourdine en cours : sa fin prévue (ms, heure du site) ou null (jusqu'au prochain geste), et sa cause. */
data class Sourdine(val jusquA: Long?, val cause: CauseSourdine)

/** Ce que le téléphone montre de la maison. */
data class EtatMaison(val sourdine: Sourdine?, val invite: Boolean)

enum class DureeSourdine(val cle: String) { Toujours("toujours"), UneHeure("1h"), Demain7h("demain7h") }

/** Un message de la maison arrivé par le flux (porté par [work.igor.commun.DeviceMessage.maison]). */
sealed interface MessageMaison {
    data class Alarme(val titre: String, val heure: String?, val photos: List<String>) : MessageMaison
    data class Sourdine(val etat: work.igor.commun.maison.Sourdine?) : MessageMaison
    data class Invite(val actif: Boolean) : MessageMaison
}

object MaisonWire {
    const val ETAT = "/site/app/igor/maison"
    const val SOURDINE = "/site/app/igor/sourdine"
    const val INVITE = "/site/app/igor/invite"
    const val TITRE_ALARME = "Alarme à la maison"
    const val PHOTOS_MAX = 3
    val SORTES = setOf("alarme", "sourdine", "invite")

    /** Un chemin de la porte du site, sa requête éventuelle comprise ; ni `..`, ni fragment, ni espace. */
    private val CHEMIN = Regex("^/site/app/[a-z0-9/_-]{1,200}(\\?[A-Za-z0-9=&._~%-]{0,600})?$")
    private val ORIGINE = Regex("^https://[A-Za-z0-9.-]{1,253}(:[0-9]{1,5})?(?=/)")

    /**
     * L'adresse signée d'un cliché, ramenée à son chemin `/site/app/…` (une adresse complète perd son origine : la
     * porte signée ne parle qu'au site appairé). Null : hors de la porte ou mal formée.
     */
    fun cheminPhoto(s: String): String? {
        val chemin = ORIGINE.find(s)?.let { s.substring(it.range.last + 1) } ?: s
        if (!CHEMIN.matches(chemin) || chemin.contains("..") || chemin.contains("//")) return null
        return chemin
    }

    private fun JsonObject.texte(k: String, max: Int): String? = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?.filter { it == '\n' || !it.isISOControl() }?.trim()?.take(max)?.ifEmpty { null }

    private fun JsonObject.vrai(k: String): Boolean = (this[k] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == true

    fun sourdine(v: Any?): Sourdine? {
        val o = v as? JsonObject ?: return null
        if (!o.vrai("active")) return null
        val fin = (o["jusqu_a"] as? JsonPrimitive)?.takeIf { !it.isString && it !is JsonNull }?.longOrNull
        val cause = when ((o["cause"] as? JsonPrimitive)?.takeIf { it.isString }?.content) {
            "bouton" -> CauseSourdine.Bouton
            "voix" -> CauseSourdine.Voix
            "cle" -> CauseSourdine.Cle
            else -> CauseSourdine.Autre
        }
        return Sourdine(fin, cause)
    }

    /** L'état du cœur (réponse de `/igor/maison`, et des deux routes de réglage). */
    fun etat(o: JsonObject): EtatMaison = EtatMaison(sourdine(o["sourdine"]), o.vrai("invite"))

    fun corpsSourdine(active: Boolean, duree: DureeSourdine?): ByteArray =
        CoeurWire.corps("active" to JsonPrimitive(active), "duree" to duree?.takeIf { active }?.let { JsonPrimitive(it.cle) })

    fun corpsInvite(actif: Boolean): ByteArray = CoeurWire.corps("actif" to JsonPrimitive(actif))

    /** La sorte d'un message de la maison (`kind`, ou `type` quand le cœur met `kind: "notification"`), ou null. */
    fun sorte(o: JsonObject): String? = listOfNotNull(o.texte("kind", 20), o.texte("type", 20)).firstOrNull { it in SORTES }

    /** Un message de la maison, lu strictement ; null si ce n'en est pas un. */
    fun message(o: JsonObject): MessageMaison? = when (sorte(o)) {
        "alarme" -> MessageMaison.Alarme(
            o.texte("titre", 80) ?: o.texte("title", 80) ?: TITRE_ALARME,
            o.texte("heure", 20),
            (o["photos"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content?.let(::cheminPhoto) }.take(PHOTOS_MAX),
        )
        // Le cœur envoie les champs à plat (`active`, `jusqu_a`, `cause`) ; un objet `sourdine` est lu aussi.
        "sourdine" -> MessageMaison.Sourdine(sourdine(if (o.containsKey("sourdine")) o["sourdine"] else o))
        "invite" -> MessageMaison.Invite(o.vrai("actif"))
        else -> null
    }
}

/** Les routes du téléphone ; un refus devient une [work.igor.commun.SiteException] en mots (403 : propriétaire seulement). */
class ClientMaison(private val porte: Porte) {
    suspend fun etat(): EtatMaison = MaisonWire.etat(CoeurWire.objet(porte.demande("GET", MaisonWire.ETAT)))

    suspend fun sourdine(active: Boolean, duree: DureeSourdine? = null): EtatMaison =
        MaisonWire.etat(CoeurWire.objet(porte.demande("POST", MaisonWire.SOURDINE, MaisonWire.corpsSourdine(active, duree))))

    /** Désactiver ne se fait qu'après l'empreinte : c'est l'application qui la demande, avant d'appeler. */
    suspend fun invite(actif: Boolean): EtatMaison =
        MaisonWire.etat(CoeurWire.objet(porte.demande("POST", MaisonWire.INVITE, MaisonWire.corpsInvite(actif))))
}

/** Les mots des notifications et de la carte de l'accueil. */
object Phrases {
    const val titreSourdine = "Igor est en sourdine"
    const val titreInvite = "Mode invité actif"
    const val detailInvite = "Le mur ne montre que les commandes de la maison ; Igor ne répond qu'à son nom."
    const val REVEILLER = "Réveiller"
    const val DESACTIVER = "Désactiver"

    /** [heure] : la fin, déjà mise en forme (« 7:00 »), quand il y en a une. */
    fun detailSourdine(s: Sourdine, heure: String?): String {
        if (s.cause == CauseSourdine.Cle) return "Depuis le retrait de la clé"
        val quand = if (s.jusquA != null && heure != null) "Jusqu'à $heure" else "Jusqu'au prochain réveil"
        return when (s.cause) {
            CauseSourdine.Bouton -> "$quand · mis au bouton"
            CauseSourdine.Voix -> "$quand · dit à la voix"
            else -> quand
        }
    }
}

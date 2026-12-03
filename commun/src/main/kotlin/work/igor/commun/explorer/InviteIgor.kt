package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.time.LocalDateTime

/** La réponse d'Igor sur la carte : ce qu'il dit, et les lieux qu'il nomme (épingles cyan). */
data class ReponseIgor(val dire: String, val lieux: List<Lieu>)

/**
 * Ce qu'on demande à Igor depuis la carte, mot pour mot comme le site (placeVignette et askIgor,
 * gps-layers-igor-warnings.js) : même invite, même lecture de la réponse.
 */
object InviteIgor {
    /** Le site refuse une question de plus de 2000 caractères (/site/app/igor/ask) : on reste en dessous. */
    const val TAILLE_MAX = 2000
    private val JOURS = listOf("lundi", "mardi", "mercredi", "jeudi", "vendredi", "samedi", "dimanche")

    private fun hhmm(t: LocalDateTime) = "%02d:%02d".format(t.hour, t.minute)

    /** La phrase d'Igor sur un lieu (auto_igor) : trois phrases courtes. */
    fun surUnLieu(l: Lieu, f: FicheLieu?, ici: PointGeo?, maintenant: LocalDateTime): String {
        val g = Genres.de(l)
        val nom = l.nom.ifBlank { g.nom.ifBlank { "Lieu" } }.take(60)
        val ou = listOf(l.infos["addr:street"].orEmpty(), l.infos["addr:city"].orEmpty()).filter { it.isNotBlank() }.joinToString(", ")
        val dist = ici?.let { Distance.metres(it, l.position) }
        val horaires = l.infos["opening_hours"]
        return buildString {
            append("Je regarde sur la carte « ").append(nom).append(" » (").append(g.nom)
            if (ou.isNotEmpty()) append(", ").append(ou)
            append(")")
            if (dist != null) append(", à ").append(Formats.distance(dist)).append(" de moi")
            append(". Il est ").append(hhmm(maintenant))
            if (!horaires.isNullOrBlank()) append(", horaires : ").append(horaires)
            f?.note?.let { append(", note Foursquare ").append(it).append("/10") }
            f?.prix?.let { append(", prix ").append(it) }
            f?.ouvert?.let { append(if (it) ", ouvert maintenant" else ", fermé maintenant") }
            val fin = ". En trois phrases courtes : qu'est-ce que c'est, est-ce que ça vaut le coup d'y aller maintenant, et un conseil."
            f?.resume?.let {
                val place = TAILLE_MAX - length - fin.length - 40
                if (place > 80) append(". Ce qu'on en dit sur le web : ").append(if (it.length > place) it.take(place - 1) + "…" else it)
            }
            append(fin)
        }.take(TAILLE_MAX)
    }

    private val FAMILLES_DES_MOTS: List<Pair<Famille, Regex>> = listOf(
        Famille.MANGER to Regex("mang|resto|restau|déje|dîne|dine|bouff|café|boire|bar\\b|bière|pizza|burger|kebab|brasserie|boulang|pain|glace|petit[- ]déj"),
        Famille.COURSES to Regex("course|supermarch|magasin|boutique|acheter|épicerie|achat"),
        Famille.SANTE to Regex("pharma|médec|medec|docteur|hôpital|hopital|urgence|dentist|santé|malade"),
        Famille.VOITURE to Regex("parking|garer|stationn|garage|lavage|recharge|borne|pneu"),
        Famille.TRANSPORT to Regex("gare|train|bus|métro|metro|tram|aéroport|avion|bateau"),
        Famille.TOURISME to Regex("vue|visit|voir|monument|musée|musee|château|chateau|touris|beau|joli|curios|intéress|interess|qu.est.ce|c.est quoi|là|histoire|église|eglise"),
        Famille.NATURE to Regex("balade|promen|parc|nature|plage|jardin|pique|rando|forêt|foret|lac|camping|enfant|jeux"),
        Famille.HEBERGEMENT to Regex("dormir|hôtel|hotel|nuit|chambre|gîte|gite|loger"),
        Famille.SERVICES to Regex("toilet|wc|eau|banque|distrib|retrait|argent|poste|mairie|police"),
    )

    /** Les sous-classes dont parle la question (igorSubs) ; rien de reconnu : null (tous les lieux). */
    fun sousClasses(question: String): List<String>? {
        val t = question.lowercase()
        val fams = FAMILLES_DES_MOTS.filter { it.second.containsMatchIn(t) }.map { it.first }
        if (fams.isEmpty()) return null
        return fams.flatMap(Genres::sousClasses).distinct()
    }

    /** « là », « ici », « qu'est-ce que c'est » : on regarde tout près. */
    fun toutPres(question: String) = Regex("là|ici|qu.est.ce|c.est quoi|devant|droite|gauche", RegexOption.IGNORE_CASE).containsMatchIn(question)

    /** Un lieu en une ligne qu'Igor lit (igorLine) : id | nom | genre | distance | côté | horaires | cuisine | connu. */
    fun ligne(l: Lieu, cote: String = ""): String = listOf(
        l.id.ifBlank { "?" }, l.nom.ifBlank { "(sans nom)" }, Genres.de(l).nom.ifBlank { l.sousClasse },
        Formats.distance((l.distanceM ?: 0).toDouble()), cote,
        l.infos["opening_hours"]?.let { "horaires $it" }.orEmpty(), l.infos["cuisine"]?.let { "cuisine $it" }.orEmpty(),
        if (l.infos["wikipedia"] != null || l.infos["wikidata"] != null) "connu" else "",
    ).filter { it.isNotBlank() }.joinToString(" | ")

    /**
     * La question posée sur la carte (askIgor) : où l'on est, comment on se déplace, les lieux autour ; Igor répond en
     * JSON {"dire", "lieux"}. [cap] : la direction de marche (pour « à droite »…), null à l'arrêt.
     */
    fun question(
        question: String, ici: PointGeo, mode: ModeDeplacement, vitesseMs: Double?, aLaMaison: Boolean, precisionM: Double?,
        candidats: List<Lieu>, maintenant: LocalDateTime, cap: Double? = null,
    ): String {
        val enMouvement = (vitesseMs ?: 0.0) > 1.5
        val modeMot = when (mode) { ModeDeplacement.VOITURE -> "en voiture"; ModeDeplacement.TRANSPORTS -> "en transports"; ModeDeplacement.A_PIED -> "à pied"; ModeDeplacement.VELO -> "à vélo" }
        val contexte = buildString {
            append("Nous sommes ").append(JOURS[maintenant.dayOfWeek.value - 1]).append(" ").append(hhmm(maintenant))
            append(", je me déplace ").append(modeMot)
            append(if (enMouvement) " à ${Formats.vitesse(vitesseMs!!)} km/h" else " (arrêté)").append(".")
            append(" Ma position : ").append("%.5f, %.5f".format(java.util.Locale.ROOT, ici.lat, ici.lon))
            if (precisionM != null) append(" (GPS du téléphone, ±").append(Math.round(precisionM)).append(" m)")
            append(if (aLaMaison) ". Je suis chez moi, à la maison." else ".")
        }
        val debut = "Tu es Igor, mon copilote. Ma question : « ${question.take(300)} ».\n" + contexte + "\nLieux autour (id | nom | type | distance | direction | infos) :\n"
        val fin = "\nRéponds UNIQUEMENT par un objet JSON : {\"dire\": \"ta réponse, 1 à 3 phrases courtes à l'oral, en français\", \"lieux\": [\"id\", …]} — « lieux » : de 0 à 5 id de la liste, ceux que tu recommandes ou dont tu parles, le meilleur d'abord. Tiens compte de l'heure et des horaires."
        // Les lieux, les plus proches d'abord, tant que la question tient dans ce que le site accepte.
        val lignes = mutableListOf<String>()
        var place = TAILLE_MAX - debut.length - fin.length - 30
        for (c in candidats) {
            val l = ligne(c, if (cap != null && enMouvement) Distance.cote(ici, c.position, cap) else "").take(200)
            if (l.length + 1 > place) break
            lignes += l; place -= l.length + 1
        }
        return debut + (if (lignes.isEmpty()) "(aucun lieu connu ici)" else lignes.joinToString("\n")) + fin
    }

    /** La réponse lue comme {"dire", "lieux"} (sinon telle quelle), les lieux retrouvés parmi les candidats (6 au plus). */
    fun lis(dit: String, candidats: List<Lieu>): ReponseIgor {
        val m = Regex("\\{[\\s\\S]*\\}").find(dit)
        val o = m?.let { runCatching { Json.parseToJsonElement(it.value) as? JsonObject }.getOrNull() }
            ?: return ReponseIgor(dit.trim(), emptyList())
        val dire = listOf("dire", "say", "reponse").firstNotNullOfOrNull { (o[it] as? JsonPrimitive)?.contentOrNull }?.trim().orEmpty()
        val ids = (o["lieux"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.take(6)
        return ReponseIgor(dire, ids.mapNotNull { id -> candidats.firstOrNull { it.id == id } })
    }
}

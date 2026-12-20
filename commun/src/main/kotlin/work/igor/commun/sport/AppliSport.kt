package work.igor.commun.sport

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import work.igor.commun.Porte
import work.igor.commun.PorteOctets
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.ClientSport
import work.igor.commun.montre.CollectionSommets
import work.igor.commun.montre.ListeSeances
import work.igor.commun.montre.Materiel
import work.igor.commun.montre.ObjetCasier
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.montre.SommetAtteint
import work.igor.commun.montre.Territoire
import work.igor.connect.contrat.Flux
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max

/*
 * Igor Sport, l'application (croquis 149, validé le 19 décembre 2026) : le sport sort d'Explorer et de l'onglet Sport
 * d'Igor pour devenir une entrée à part, avec son icône, dans la même application (même appairage, même cœur).
 * Ici, la logique pure des cinq onglets ; les écrans sont dans explorer-ecrans (sport/appli), l'activité dans explorer.
 *
 * Règle de la santé : tout ce qui est lu ici ne va qu'à la personne (jamais à Home Assistant, au mur ni à la mémoire).
 */

/** Les cinq onglets du bas (planche B), dans l'ordre du croquis. */
enum class OngletSport(val titre: String, val picto: String) {
    ACCUEIL("Accueil", "home-outline"),
    CARTE("Carte", "terrain"),
    SEANCES("Séances", "history"),
    CASIER("Casier", "tshirt-crew"),
    COLLECTION("Collection", "medaille"),
}

/** Les puces des séances (planche C). « Tout » : les sports seulement (pas la salle, la natation en bassin ni « autre » sans tracé). */
enum class FiltreSeance(val titre: String) {
    TOUT("Tout"), TRAIL("Trail"), RANDO("Rando"), COURSE("Course"), SKI("Ski"), VTT("VTT");

    fun garde(s: SeanceResume): Boolean {
        val ski = (s.activite ?: "").let { it.startsWith("ski") || it.startsWith("snowboard") }
        return when (this) {
            TOUT -> ski || s.sport in SPORTS_DEHORS
            TRAIL -> s.sport == "trail"
            RANDO -> s.sport == "randonnee" || s.sport == "marche"
            COURSE -> s.sport == "course"
            SKI -> ski
            VTT -> s.sport == "vtt"
        }
    }

    fun de(l: List<SeanceResume>): List<SeanceResume> = l.filter(::garde)

    companion object {
        val SPORTS_DEHORS = setOf("course", "trail", "marche", "randonnee", "velo", "vtt")
    }
}

/** Le tracé d'une séance pour la carte : les positions valables et leur altitude (pour le survol et le profil). */
object TraceSeance {
    const val MAX = 1500

    fun de(f: Flux): Pair<List<PointGeo>, List<Double?>> {
        if (f.lat.size != f.t.size || f.lon.size != f.t.size) return emptyList<PointGeo>() to emptyList()
        val idx = f.t.indices.filter { i ->
            val la = f.lat[i]; val lo = f.lon[i]
            la != null && lo != null && work.igor.commun.explorer.Cadrage.valide(PointGeo(la, lo))
        }
        if (idx.isEmpty()) return emptyList<PointGeo>() to emptyList()
        // Pris régulièrement, le dernier toujours compris (l'arrivée).
        val pris = if (idx.size <= MAX) idx else (0 until MAX).map { idx[(it.toLong() * (idx.size - 1) / (MAX - 1)).toInt()] }
        val alt = if (f.alt.size == f.t.size) pris.map { f.alt[it] } else pris.map { null }
        return pris.map { PointGeo(f.lat[it]!!, f.lon[it]!!) } to alt
    }
}

/** La mini-trace d'une ligne de séance (planche C) : les points ramenés dans un carré 0..1, le nord en haut. */
object MiniTrace {
    fun de(p: List<PointGeo>): List<Pair<Float, Float>> {
        if (p.size < 2) return emptyList()
        val k = cos(Math.toRadians(p.sumOf { it.lat } / p.size))
        val xs = p.map { it.lon * k }; val ys = p.map { it.lat }
        val x0 = xs.min(); val y0 = ys.min()
        val c = max(max(xs.max() - x0, ys.max() - y0), 1e-9)
        // Centré dans le carré.
        val dx = (1 - (xs.max() - x0) / c) / 2; val dy = (1 - (ys.max() - y0) / c) / 2
        return p.indices.map { i -> ((xs[i] - x0) / c + dx).toFloat() to (1 - ((ys[i] - y0) / c + dy)).toFloat() }
    }

    /** Une boucle : l'arrivée à moins de 250 m du départ (« départ = arrivée », planche C). */
    fun boucle(p: List<PointGeo>): Boolean =
        p.size >= 3 && work.igor.commun.Geo.distanceM(p.first().lat, p.first().lon, p.last().lat, p.last().lon) < 250.0
}

/** Les textes d'une séance (planches C et D). */
object LigneSeance {
    private val FR = Locale.FRANCE
    private val JOURS = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")

    fun nombre(v: Double, decimales: Int = 1): String = String.format(FR, "%.${decimales}f", v)

    fun milliers(n: Int): String = if (n >= 1000) "${n / 1000}\u202F%03d".format(n % 1000) else "$n"

    fun km(m: Double): String = "${nombre(m / 1000)} km"

    fun duree(s: Int): String = if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)

    /** Le Training Effect de la montre, à une décimale ; null s'il n'est pas dans la séance (jamais estimé). */
    fun te(v: Double?): String? = v?.let { nombre(it) }

    fun jour(debut: Long, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(debut).atZone(zone)
        return "${JOURS[d.dayOfWeek.value - 1]} ${d.dayOfMonth}"
    }

    /** « mar. 17 · 14,2 km · D+ 1 120 m » : seulement ce que la montre a mesuré. */
    fun sous(s: SeanceResume, zone: ZoneId): String = listOfNotNull(
        jour(s.debut, zone),
        s.distanceM?.takeIf { it > 0 }?.let(::km),
        s.dPlus?.takeIf { it >= 1 }?.let { "D+ ${milliers(it.toInt())} m" },
    ).joinToString(" · ")
}

/** Ce qu'une séance a débloqué (planche D) : les sommets atteints pendant elle. */
object Debloque {
    fun sommets(c: CollectionSommets?, seance: String): List<SommetAtteint> = c?.sommets?.filter { it.seance == seance } ?: emptyList()
}

/** Le matériel porté pendant une séance (planche D) : celui de sa catégorie, déjà là, pas retiré. */
object MaterielSeance {
    fun pour(l: List<Materiel>, s: SeanceResume): List<Materiel> = l.filter { !it.retire && it.sport == s.categorie && it.depuis <= s.debut }
}

/* ----- Le casier : marque et modèle trouvés pour vous (planche E) ----- */

data class MarqueProposee(val nom: String, val description: String?)
/** [source] : le nom de la base ouverte qui l'a trouvé, à montrer (« Trouvé · Open Products Facts »). */
data class ProduitTrouve(val nom: String, val marque: String?, val source: String)
/** [origine] : « votre casier » ou « code-barres ». */
data class ModeleTrouve(val nom: String, val origine: String)

object LecturesCasier {
    private val json = Json { ignoreUnknownKeys = true }
    private fun JsonObject.texte(k: String) = (this[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }

    fun marques(corps: String): List<MarqueProposee> = runCatching {
        val l = (json.parseToJsonElement(corps) as JsonObject)["marques"] as? JsonArray ?: return emptyList()
        l.mapNotNull { e -> (e as? JsonObject)?.let { o -> o.texte("nom")?.take(40)?.let { MarqueProposee(it, o.texte("description")?.take(80)) } } }.take(8)
    }.getOrDefault(emptyList())

    fun produit(corps: String): ProduitTrouve? = runCatching {
        val o = json.parseToJsonElement(corps) as JsonObject
        val p = o["produit"] as? JsonObject ?: return null
        val nom = p.texte("nom")?.take(80) ?: return null
        val source = when (o.texte("source")) { "openproductsfacts" -> "Open Products Facts"; "upcitemdb" -> "UPCitemdb"; else -> "une base ouverte" }
        ProduitTrouve(nom, p.texte("marque")?.take(40), source)
    }.getOrNull()
}

object ModelesProposes {
    /** Le nom du produit sans la marque répétée devant (« Salomon Speedcross 6 » → « Speedcross 6 »). */
    fun modele(p: ProduitTrouve): String {
        val m = p.marque ?: return p.nom
        return if (p.nom.startsWith(m, ignoreCase = true) && p.nom.length > m.length + 1) p.nom.substring(m.length).trim() else p.nom
    }

    /** Les modèles de cette marque : ceux du casier d'abord, puis ceux des codes-barres lus ; 6 au plus. */
    fun pour(marque: String, casier: List<Materiel>, produits: List<ProduitTrouve>): List<ModeleTrouve> {
        val m = marque.trim()
        if (m.length < 2) return emptyList()
        val a = casier.filter { it.marque?.equals(m, ignoreCase = true) == true }.map { ModeleTrouve(it.nom, "votre casier") }
        val b = produits.filter { it.marque?.equals(m, ignoreCase = true) == true }.map { ModeleTrouve(modele(it), "code-barres") }
        return (a + b).distinctBy { it.nom.lowercase() }.take(6)
    }
}

/**
 * Ce que l'application Igor Sport lit et écrit au cœur (porte signée de l'appareil) et à igor-geo (marques, codes-barres,
 * par la même porte). Branché par [work.igor.commun.explorer.IgorDuSite.appliSport].
 */
interface SportPourAppli {
    suspend fun seances(avant: Long?, n: Int = 30): ListeSeances
    suspend fun seance(id: String): SeanceDetail
    suspend fun casier(): List<ObjetCasier>
    suspend fun materiel(): List<Materiel>
    suspend fun ecrisMateriel(l: List<Materiel>)
    suspend fun collection(): CollectionSommets
    suspend fun territoire(): Territoire?
    suspend fun ecrisObjectif(n: Int?)
    suspend fun logo(marque: String): ByteArray?
    /** Les marques de la base d'Igor qui commencent comme [debut] (2 lettres au moins). */
    suspend fun marques(debut: String): List<MarqueProposee>
    /** Le produit d'un code-barres lu, ou null (« Pas trouvé ») ; seul le numéro part. */
    suspend fun produit(code: String): ProduitTrouve?
    /** Le mot d'Igor sur une séance ; null : rien à dire (ou un site d'avant). */
    suspend fun mot(seance: String): work.igor.commun.montre.MotIgor? = null
    /** Le territoire que la séance a découvert la première ; null : inconnu. */
    suspend fun gain(seance: String): work.igor.commun.montre.GainTerritoire? = null
    /** Les Sorties (croquis 145 D), par la porte de la carte ; null : pas appairé (captures). */
    val sorties: work.igor.commun.sorties.ClientSorties? get() = null

    /* ----- Ce que faisait l'onglet Sport (demande du 20 décembre 2026) ; sans corps : rien (captures, essais) ----- */

    /** Les activités remarquées seules par la montre ces 14 derniers jours. */
    suspend fun detections(): work.igor.commun.montre.Detections = work.igor.commun.montre.Detections()
    /** Renomme et range une séance ; rend ce que le site a gardé (nom, catégorie). */
    suspend fun renomme(id: String, nom: String?, categorie: work.igor.commun.montre.Categorie): Pair<String?, work.igor.commun.montre.Categorie> =
        throw work.igor.commun.SiteException(503, "Pas de site.")
    /** Efface une séance pour de bon. */
    suspend fun efface(id: String): Unit = throw work.igor.commun.SiteException(503, "Pas de site.")
    /** Le bilan d'une année ; null : un site d'avant. */
    suspend fun bilan(annee: Int): work.igor.commun.montre.BilanMontre? = null
    /** Les photos de la sortie gardées par le site. */
    suspend fun photos(seance: String): List<work.igor.commun.montre.PhotoSite> = emptyList()
    suspend fun photo(seance: String, pid: String): ByteArray? = null
    suspend fun retirePhoto(seance: String, pid: String): Unit = throw work.igor.commun.SiteException(503, "Pas de site.")

    /* ----- Le casier, partie 2 (20 décembre 2026) : sets, équipement d'une séance, set prévu, base de marques ----- */

    suspend fun sets(): List<work.igor.commun.montre.SetMateriel> = emptyList()
    suspend fun ecrisSets(l: List<work.igor.commun.montre.SetMateriel>): Unit = throw work.igor.commun.SiteException(503, "Pas de site.")
    /** L'équipement d'une séance ; null : inconnu, ou un site d'avant. */
    suspend fun equipement(seance: String): work.igor.commun.montre.EquipementSeance? = null
    suspend fun choisisEquipement(seance: String, set: String?, objets: List<String>?): work.igor.commun.montre.EquipementSeance =
        throw work.igor.commun.SiteException(503, "Pas de site.")
    suspend fun setPrevu(jour: java.time.LocalDate, sport: work.igor.commun.montre.Categorie): String? = null
    suspend fun prendsSet(jour: java.time.LocalDate, sport: work.igor.commun.montre.Categorie, set: String?): Unit =
        throw work.igor.commun.SiteException(503, "Pas de site.")
    /** Les marques de la base d'Igor pour une sorte de matériel (`GestesCasier.sorte`) ; sans sorte : toutes. */
    suspend fun marquesDe(debut: String, sorte: String?): List<MarqueProposee> = marques(debut)
}

class SportDuSite(private val porte: Porte) : SportPourAppli {
    private val montre = ClientMontre(porte)
    private val sport = ClientSport(porte)

    override suspend fun seances(avant: Long?, n: Int) = montre.seances(avant, n)
    override suspend fun seance(id: String) = montre.seance(id)
    override suspend fun casier() = sport.casier()
    override suspend fun materiel() = sport.materiel()
    override suspend fun ecrisMateriel(l: List<Materiel>) = sport.ecrisMateriel(l)
    override suspend fun collection() = sport.collection()
    override suspend fun territoire() = sport.territoire()
    override suspend fun ecrisObjectif(n: Int?) = sport.ecrisObjectif(n)
    override suspend fun logo(marque: String) = sport.logo(marque)
    override suspend fun mot(seance: String) = sport.mot("seance", seance)
    override suspend fun gain(seance: String) = sport.gainSeance(seance)
    override val sorties = work.igor.commun.sorties.ClientSorties(porte)
    private val photosSite = work.igor.commun.montre.ClientPhotos(porte)

    override suspend fun detections() = java.time.LocalDate.now().let { montre.detections(it.minusDays(13), it) }
    override suspend fun renomme(id: String, nom: String?, categorie: work.igor.commun.montre.Categorie) = montre.renomme(id, nom, categorie)
    override suspend fun efface(id: String) = montre.efface(id)
    override suspend fun bilan(annee: Int) = sport.bilan(annee)
    override suspend fun photos(seance: String) = photosSite.liste(seance)
    override suspend fun photo(seance: String, pid: String) = photosSite.octets(seance, pid)
    override suspend fun retirePhoto(seance: String, pid: String) = photosSite.retire(seance, pid)

    private val casierSets = work.igor.commun.montre.ClientCasier(porte)
    override suspend fun sets() = casierSets.sets()
    override suspend fun ecrisSets(l: List<work.igor.commun.montre.SetMateriel>) = casierSets.ecrisSets(l)
    override suspend fun equipement(seance: String) = casierSets.equipement(seance)
    override suspend fun choisisEquipement(seance: String, set: String?, objets: List<String>?) = casierSets.choisisEquipement(seance, set, objets)
    override suspend fun setPrevu(jour: java.time.LocalDate, sport: work.igor.commun.montre.Categorie) = casierSets.setPrevu(jour, sport)
    override suspend fun prendsSet(jour: java.time.LocalDate, sport: work.igor.commun.montre.Categorie, set: String?) = casierSets.prendsSet(jour, sport, set)

    override suspend fun marques(debut: String): List<MarqueProposee> = marquesDe(debut, null)

    /** La base de marques d'Igor (igor-geo, 20 décembre 2026) : plus la recherche libre de Wikidata. */
    override suspend fun marquesDe(debut: String, sorte: String?): List<MarqueProposee> {
        val q = debut.trim().take(60).takeIf { it.length >= 2 } ?: return emptyList()
        val filtre = sorte?.takeIf { Regex("^[a-z]{2,20}$").matches(it) }?.let { "&sorte=$it" } ?: ""
        return lis("/site/app/geo/marque/cherche?q=" + java.net.URLEncoder.encode(q, "UTF-8") + filtre)?.let(LecturesCasier::marques) ?: emptyList()
    }

    override suspend fun produit(code: String): ProduitTrouve? {
        val c = code.trim().takeIf { it.length in 8..14 && it.all(Char::isDigit) } ?: return null
        return lis("/site/app/geo/produit?code=$c")?.let(LecturesCasier::produit)
    }

    private suspend fun lis(chemin: String): String? {
        val p = porte as? PorteOctets ?: return null
        val a = p.octets(chemin)
        if (a.status == 503) throw work.igor.commun.SiteException(503, "La recherche ne répond pas pour l'instant.")
        return if (a.status == 200 && a.bytes.size <= 64 * 1024) a.bytes.toString(Charsets.UTF_8) else null
    }
}

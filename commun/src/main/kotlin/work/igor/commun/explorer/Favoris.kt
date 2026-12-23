package work.igor.commun.explorer

import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/*
 * Les transports favoris (croquis 161, 21 décembre 2026) : un favori est une ligne dans un sens, à un arrêt. Ils se
 * choisissent à l'étoile de la fiche des passages d'Explorer ; près de l'arrêt (la distance se règle), le widget montre leurs
 * prochains passages, en direct quand igor-geo l'a. La position reste dans le téléphone ; la liste des favoris part au site
 * d'Igor, pour les « Prochains passages » du mur (demande du 23 décembre 2026).
 */

/** Une ligne dans un sens, à un arrêt ([lat], [lon] : l'arrêt touché dans Explorer). */
data class FavoriTransport(
    val arret: String, val lat: Double, val lon: Double, val mode: String, val ligne: String, val direction: String,
    val couleur: String, val couleurTexte: String = "",
    /** Le mode avec lequel la fiche a demandé les passages (« bus », « subway »… ou vide) : le widget redemande pareil. */
    val demande: String = "",
) {
    val position: PointGeo get() = PointGeo(lat, lon)
    /** L'arrêt, à une dizaine de mètres près : deux favoris du même arrêt ont la même. */
    val cleArret: String get() = "%.4f,%.4f".format(Locale.ROOT, lat, lon)
    val cle: String get() = cleArret + "|" + ligne.trim().uppercase(Locale.ROOT) + "|" + Favoris.norme(direction)
    /** La pastille de la ligne, comme dans la fiche : ronde pour le métro et le RER, carrée pour le tram et le train. */
    fun pastille(): Pastille = Gares.pastille(Depart(mode, ligne, couleur, couleurTexte, direction, "", 0, false, 0, ""))
}

object Favoris {
    /** Jamais plus (croquis 161) : le widget relit les passages d'une seule station, mais la liste reste lisible. */
    const val MAX = 12
    private const val TEXTE_MAX = 80

    enum class Bascule { AJOUTE, RETIRE, PLEIN }
    private val DEMANDE = Regex("[a-z_]{0,20}")

    /** Le mode à redemander pour une station : celui de ses favoris s'ils l'ont tous le même, sinon aucun. */
    fun demande(l: List<FavoriTransport>): String? = l.map { it.demande }.toSet().singleOrNull()?.takeIf { it.isNotEmpty() }

    /** Une direction comparable : sans accents, sans casse, espaces resserrés. */
    fun norme(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    /** L'étoile touchée : ajoute le favori, ou le retire s'il y est ; [Bascule.PLEIN] au-delà de [MAX]. */
    fun bascule(l: List<FavoriTransport>, f: FavoriTransport): Pair<List<FavoriTransport>, Bascule> {
        if (l.any { it.cle == f.cle }) return l.filterNot { it.cle == f.cle } to Bascule.RETIRE
        if (l.size >= MAX) return l to Bascule.PLEIN
        return (l + f) to Bascule.AJOUTE
    }

    fun contient(l: List<FavoriTransport>, arret: PointGeo, ligne: String, direction: String): Boolean {
        val cle = FavoriTransport("", arret.lat, arret.lon, "", ligne, direction, "").cle
        return l.any { it.cle == cle }
    }

    /** Pour les réglages : par station, dans l'ordre où elles ont été choisies. */
    fun parStation(l: List<FavoriTransport>): List<Pair<String, List<FavoriTransport>>> =
        l.groupBy { it.cleArret }.values.map { g -> g.first().arret to g }

    fun ecris(l: List<FavoriTransport>): String = JsonArray(l.take(MAX).map { f ->
        buildJsonObject {
            put("arret", f.arret); put("lat", f.lat); put("lon", f.lon); put("mode", f.mode); put("ligne", f.ligne)
            put("direction", f.direction); put("couleur", f.couleur); put("couleurTexte", f.couleurTexte); put("demande", f.demande)
        }
    }).toString()

    /** Ce qui a été écrit ; une entrée douteuse (position hors du monde, ligne vide) est écartée, jamais une erreur. */
    fun lis(texte: String?): List<FavoriTransport> {
        if (texte.isNullOrBlank()) return emptyList()
        val a = runCatching { Json.parseToJsonElement(texte) }.getOrNull() as? JsonArray ?: return emptyList()
        return a.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            fun t(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull?.trim()?.take(TEXTE_MAX)
            fun r(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() }
            val lat = r("lat")?.takeIf { it in -90.0..90.0 } ?: return@mapNotNull null
            val lon = r("lon")?.takeIf { it in -180.0..180.0 } ?: return@mapNotNull null
            val ligne = t("ligne")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val direction = t("direction")?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            FavoriTransport(t("arret").orEmpty().ifEmpty { "Arrêt" }, lat, lon, t("mode").orEmpty(), ligne, direction,
                t("couleur").orEmpty(), t("couleurTexte").orEmpty(),
                t("demande").orEmpty().takeIf { DEMANDE.matches(it) }.orEmpty())
        }.distinctBy { it.cle }.take(MAX)
    }
}

/** Jusqu'où un arrêt favori compte : à pied, ou [TOUJOURS] (le plus proche, où que vous soyez). Retour du 23 décembre : 400 m, c'était trop peu. */
object ZoneFavoris {
    const val TOUJOURS = 0
    /** La distance d'une station quand la position n'est pas connue. */
    const val INCONNUE = -1
    val RAYONS = listOf(500, 1000, 2000, TOUJOURS)
    const val DEFAUT = 1000

    fun rayon(m: Int): Int = if (m in RAYONS) m else DEFAUT

    /** « 500 m », « 2 km », « Toujours ». */
    fun nom(m: Int): String = if (m == TOUJOURS) "Toujours" else if (m >= 1000) "${m / 1000} km" else "$m m"

    data class StationProche(val arret: String, val position: PointGeo, val distanceM: Int, val favoris: List<FavoriTransport>)

    /**
     * La station de favoris la plus proche de [ici], si elle est à moins de [rayonM] ; sinon null (rien n'est montré). Avec
     * [TOUJOURS], la plus proche quelle que soit la distance, et la première choisie quand la position manque.
     */
    fun proche(ici: PointGeo?, favoris: List<FavoriTransport>, rayonM: Int): StationProche? =
        if (ici == null) favoris.firstOrNull()?.takeIf { rayonM == TOUJOURS }?.let { f -> StationProche(f.arret, f.position, INCONNUE, favoris.filter { it.cleArret == f.cleArret }) }
        else
        favoris.groupBy { it.cleArret }.values.map { g ->
            val p = g.first().position
            StationProche(g.first().arret, p, work.igor.commun.Geo.distanceM(ici.lat, ici.lon, p.lat, p.lon).roundToInt(), g)
        }.filter { rayonM == TOUJOURS || it.distanceM <= rayonM }.minByOrNull { it.distanceM }

    /** « à 180 m » : à vol d'oiseau, à 10 m près ; « à 1,4 km » au-delà ; vide quand elle n'est pas connue. */
    fun distance(m: Int): String = when {
        m < 0 -> ""
        m < 995 -> "à ${((m + 5) / 10) * 10} m"
        m < 9_950 -> "à ${"%.1f".format(Locale.FRENCH, m / 1000.0).removeSuffix(",0")} km"
        else -> "à ${(m / 1000.0).roundToInt()} km"
    }
}

/** Ce que la bande du widget montre (croquis 161, planche B ; le direct, demandé à la validation). */
object BandeFavoris {
    const val MAX_LIGNES = 3
    /** Un départ à ceci ou moins s'écrit en gras. */
    const val PROCHE_MIN = 2

    /** Un passage : son texte (« 4 min », « à quai »), s'il est lu en temps réel, s'il est tout proche. */
    data class Passage(val texte: String, val direct: Boolean, val proche: Boolean, val minutes: Int)
    data class LigneFavori(val favori: FavoriTransport, val pastille: Pastille, val premier: Passage, val suivant: Passage?)
    /** [direct] : au moins une heure montrée est en temps réel ; [autre] : « + 1 autre : … » ou « + N autres ». */
    data class Bande(val station: String, val position: PointGeo, val distance: String, val lignes: List<LigneFavori>, val autres: Int, val autre: String?, val direct: Boolean)

    private fun memeSens(a: String, b: String): Boolean {
        val x = Favoris.norme(a); val y = Favoris.norme(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || x.startsWith("$y ") || y.startsWith("$x ")
    }

    private fun quand(p: Passage, heure: Boolean) = when {
        p.minutes <= 0 -> "à quai"
        heure -> "à ${p.texte}"
        else -> "dans ${p.texte}"
    }

    /** « + 1 autre : 92 · Champerret dans 12 min » ou « + N autres » ; null sans reste. [compte] : le reste en tout. */
    fun resume(reste: List<LigneFavori>, compte: Int = reste.size): String? = when {
        compte <= 0 -> null
        compte == 1 && reste.size == 1 -> reste[0].let { "+ 1 autre : ${it.favori.ligne} · ${it.favori.direction} " + quand(it.premier, it.premier.minutes >= 60) }
        else -> "+ $compte autres"
    }

    private fun passage(d: Depart) = Passage(Gares.attente(d.minutes, d.heure), d.tempsReel, d.minutes <= PROCHE_MIN, d.minutes)

    /**
     * null quand aucun favori de la station n'a de passage : le widget ne montre alors rien (jamais une erreur).
     * [frais] : lus à l'instant ; sinon les heures restent, mais plus rien n'est dit « en direct ».
     */
    fun de(s: ZoneFavoris.StationProche, departs: List<Depart>, maintenant: Long, frais: Boolean = true): Bande? {
        val aJour = Gares.aJour(departs, maintenant).map { if (frais) it else it.copy(tempsReel = false) }
        val lignes = s.favoris.mapNotNull { f ->
            val siens = aJour.filter { it.ligne.trim().equals(f.ligne.trim(), ignoreCase = true) && memeSens(it.direction, f.direction) }
                .sortedBy { it.minutes }
            val a = siens.firstOrNull() ?: return@mapNotNull null
            LigneFavori(f, f.pastille(), passage(a), siens.getOrNull(1)?.let(::passage))
        }.sortedBy { it.premier.minutes }
        if (lignes.isEmpty()) return null
        val vues = lignes.take(MAX_LIGNES)
        val reste = lignes.drop(MAX_LIGNES)
        val autre = resume(reste)
        val direct = vues.any { it.premier.direct || it.suivant?.direct == true }
        return Bande(s.arret, s.position, ZoneFavoris.distance(s.distanceM), vues, reste.size, autre, direct)
    }
}

/** Les favoris, tels que l'application les garde ; branché par elle au démarrage (comme [SourceGeo]). */
interface MagasinFavoris {
    val favoris: StateFlow<List<FavoriTransport>>
    fun bascule(f: FavoriTransport): Favoris.Bascule
}

object SourceFavoris {
    @Volatile var magasin: MagasinFavoris? = null
}

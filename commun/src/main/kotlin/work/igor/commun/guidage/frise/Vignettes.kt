package work.igor.commun.guidage.frise

import work.igor.commun.explorer.guidage.PrixPeages

import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.Geodesie
import work.igor.commun.guidage.GesteTrajet
import work.igor.commun.guidage.GesteTrajetWire
import work.igor.commun.guidage.TrameGuidage
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * Les vignettes de la frise (igor-drive-card, openPop) : un toucher sur un point ouvre sa vignette au-dessus de lui,
 * une seule à la fois ; elle se ferme après 6 s (une barre se vide) ; un toucher dessus la garde 6 s de plus, un
 * toucher ailleurs la ferme, un toucher sur son propre point aussi ; son point disparu, elle se ferme.
 */

enum class Ton { Normal, Bon, Alerte, Mauvais, Discret }

/** Une ligne de la vignette : pictogramme (nom sans « mdi: »), nom, valeur. */
data class LigneVignette(val picto: String, val nom: String, val valeur: String, val ton: Ton = Ton.Normal)

/** Une ligne de la vignette d'un groupe (croquis 79) : son icône, son nom, sa distance ; son toucher ouvre la vignette du point [id]. */
data class MembreGroupe(val id: String, val icone: IconeFrise, val nom: String, val distance: String)

data class VueVignette(
    /** Le point qu'elle décrit ([PointFrise.id]) : elle se pose au-dessus de lui. */
    val id: String,
    val sorte: SorteFrise,
    val icone: IconeFrise,
    val teinte: TeinteFrise,
    val titre: String,
    val sousTitre: String,
    /** « 2,3 km », ou « ici ». */
    val distance: String,
    /** « dans 3 min », « vers 18:05 », ou vide. */
    val quand: String,
    val lignes: List<LigneVignette>,
    /** Station : « prix… » pendant la demande, « prix indisponibles » en cas d'échec ; nul sinon. */
    val attente: String?,
    /** La barre qui se vide : de 1 à 0 en 6 s. */
    val barre: Double,
    /** Un groupe de points proches : ses points, du plus proche au plus loin (vide pour un point seul). */
    val membres: List<MembreGroupe> = emptyList(),
    /** Un point seul, devant : ses mètres et la vitesse (m/s ; null : inconnue), pour que [distance] décompte au mètre sur la fin. */
    val metres: Double? = null,
    val vitesse: Double? = null,
)

/** Une station comme la donne igor-geo (`car_fuel`) : ses prix par carburant (clé de [Vignettes.CARBURANTS]) et ses ruptures. */
data class StationPrix(val lat: Double, val lon: Double, val adresse: String = "", val ville: String = "",
    val prix: Map<String, Double> = emptyMap(), val ruptures: Set<String> = emptySet())

/** Les prix à demander pour la vignette ouverte : `car_fuel` autour de ce point, dans 1 km. */
data class DemandePrix(val id: String, val lat: Double, val lon: Double, val rayonKm: Int = 1)

class Vignettes {
    private var ouverte: String? = null
    private var jusqua = 0L
    private var prix: StationPrix? = null
    private var etatPrix = 0   // 0 : rien à demander ; 1 : demandé ; 2 : reçu ; 3 : échec

    /** Le point dont la vignette est ouverte, ou nul. */
    fun ouverte(maintenant: Long): String? = ouverte?.takeIf { maintenant < jusqua }

    /**
     * Un toucher sur le point [id]. Rend la demande de prix à faire (station avec sa position), ou nul.
     * Le même point touché une seconde fois ferme sa vignette.
     */
    fun touchePoint(id: String, frise: VueFrise?, maintenant: Long): DemandePrix? {
        val encore = ouverte(maintenant)
        ferme()
        val groupe = frise?.groupe(id)?.takeIf { !it.seul }
        if (groupe != null) {
            if (encore != id) { ouverte = id; jusqua = maintenant + DUREE_MS }
            return null
        }
        val p = frise?.points?.firstOrNull { it.id == id } ?: return null
        if (encore == id || p.sorte == SorteFrise.Suite) return null
        ouverte = id; jusqua = maintenant + DUREE_MS
        val s = p.source
        return if (p.sorte == SorteFrise.Station && s?.lat != null && s.lon != null) { etatPrix = 1; DemandePrix(id, s.lat!!, s.lon!!) } else null
    }

    /** Un toucher sur la vignette : 6 s de plus. */
    fun toucheVignette(maintenant: Long) { if (ouverte(maintenant) != null) jusqua = maintenant + DUREE_MS }

    /** Un toucher ailleurs. */
    fun ferme() { ouverte = null; prix = null; etatPrix = 0 }

    /** Les stations rendues par `car_fuel` pour la demande [d] : la plus proche du point, à moins de 400 m ; nul : échec. */
    fun prixRecus(d: DemandePrix, stations: List<StationPrix>?) {
        if (ouverte != d.id) return
        if (stations == null) { etatPrix = 3; return }
        val ici = PointGeo(d.lat, d.lon)
        prix = stations.map { it to Geodesie.distance(PointGeo(it.lat, it.lon), ici) }.filter { it.second < 400 }.minByOrNull { it.second }?.first
        etatPrix = 2
    }

    /** La vignette à montrer, ou nul. Son point sorti de la frise, elle se ferme. */
    fun vue(frise: VueFrise?, trame: TrameGuidage?, vitesseKmh: Double?, maintenant: Long, fuseau: ZoneId = ZoneId.systemDefault()): VueVignette? {
        val id = ouverte(maintenant) ?: run { if (ouverte != null) ferme(); return null }
        frise?.groupe(id)?.takeIf { !it.seul }?.let { g -> if (trame != null) return groupe(g, trame, vitesseKmh, maintenant, fuseau) }
        val p = frise?.points?.firstOrNull { it.id == id }
        if (p == null || trame == null) { ferme(); return null }
        val barre = ((jusqua - maintenant).toDouble() / DUREE_MS).coerceIn(0.0, 1.0)
        val distance = if (p.m > 0) Mots.metres(p.m) else "ici"
        val v = vitesseKmh ?: 0.0
        val e = p.source
        val lignes = mutableListOf<LigneVignette>()
        var titre = ""; var sous = ""; var quand = p.quand; var attente: String? = null
        when (p.sorte) {
            SorteFrise.Station -> {
                titre = e!!.nom.ifBlank { "Station" }
                when (etatPrix) {
                    1 -> attente = "prix…"
                    3 -> attente = "prix indisponibles"
                    2 -> {
                        val st = prix
                        sous = listOfNotNull(st?.adresse, st?.ville).filter { it.isNotBlank() }.joinToString(" · ")
                        CARBURANTS.forEach { (cle, nom) ->
                            val pr = st?.prix?.get(cle); val rupture = st?.ruptures?.contains(cle) == true
                            lignes += LigneVignette("gas-station", nom, when { pr != null -> Mots.virgule(pr, 3) + " €"; rupture -> "rupture"; else -> "n/a" },
                                when { pr != null -> if (cle == "gazole") Ton.Bon else Ton.Normal; rupture -> Ton.Mauvais; else -> Ton.Discret })
                        }
                    }
                }
            }
            SorteFrise.Radar -> {
                titre = e!!.nom.ifBlank { "Radar" }
                val lim = Regex("\\d{2,3}").find(e.nom)?.value
                if (lim != null) lignes += LigneVignette("speedometer", "Limite", "$lim km/h")
                lignes += LigneVignette("car", "Vous", "${v.roundToInt()} km/h", if (lim != null && v > lim.toInt()) Ton.Alerte else Ton.Normal)
            }
            SorteFrise.Bouchon -> {
                titre = if ((e!!.niveau ?: 2) == 2) "Bouchon" else "Ralentissement"; sous = e.nom
                if ((e.long ?: 0) > 0) lignes += LigneVignette("arrow-expand-horizontal", "Longueur", Mots.metres(e.long!!.toDouble()))
                if (Regex("\\+\\d+").containsMatchIn(e.nom)) lignes += LigneVignette("clock-alert-outline", "Retard", e.nom, Ton.Mauvais)
            }
            SorteFrise.Peage -> {
                titre = "Péage"; sous = e?.nom?.takeIf { it.isNotBlank() && it != "péage" } ?: "gare de péage"
                e?.prix?.let { lignes += LigneVignette("cash", if (e.estime == true) "Prix estimé" else "Prix", PrixPeages.etiquette(it, e.estime)) }
            }
            SorteFrise.Meteo -> {
                titre = e!!.nom; sous = "à l'heure où vous y passerez"
                if ((e.long ?: 0) > 0) lignes += LigneVignette("map-marker-distance", "Sur", Mots.metres(e.long!!.toDouble()))
                lignes += LigneVignette("lightbulb-on-outline", "Conseil", e.conseil?.takeIf { it.isNotBlank() } ?: MeteoRoute.de(e.sorte).conseil, Ton.Alerte)
            }
            SorteFrise.Alerte -> {
                titre = e!!.nom; sous = listOfNotNull(e.detail, signale(e.a, maintenant)).joinToString(" · ")
                if ((e.long ?: 0) > 0) lignes += LigneVignette("arrow-expand-horizontal", "Longueur", Mots.metres(e.long!!.toDouble()))
                if ((e.retardMin ?: 0) > 0) lignes += LigneVignette("clock-alert-outline", "Retard", Frise.retard(e.retardMin), Ton.Mauvais)
                e.autreMin?.let { lignes += LigneVignette("directions", "Autre route", "+$it min", Ton.Bon) }
            }
            SorteFrise.Aire -> {
                titre = e!!.nom; sous = if (e.autoroute == true) "sans sortir de l'autoroute" else ""
                e.prix?.let { lignes += LigneVignette("gas-station", "Gazole", Mots.virgule(it, 3) + " €", Ton.Bon) }
                e.restos?.takeIf { it > 0 }?.let { lignes += LigneVignette("silverware-fork-knife", if (it > 1) "Restaurants" else "Restaurant", "$it") }
                e.cafe?.let { lignes += LigneVignette("coffee", "Café", if (it == "h24") "24 h/24" else "sur place") }
                if (e.toilettes == true) lignes += LigneVignette("human-male-female", "Toilettes", "sur place")
            }
            SorteFrise.Etape -> {
                titre = e!!.nom.ifBlank { "Étape" }
                sous = trame.reste?.etape?.takeIf { it.nom == e.nom }?.let { "étape · à " + Mots.heure(it.arrivee, fuseau) } ?: "étape"
            }
            SorteFrise.Arrivee -> {
                titre = "Arrivée"
                val r = trame.reste
                sous = r?.let { "à " + Mots.heure(it.arrivee, fuseau) }.orEmpty()
                quand = r?.let { "${Mots.minutes(it.s.toDouble())} min" }.orEmpty()
                trame.meteoArrivee?.let { m -> lignes += LigneVignette(PICTOS_METEO[m.condition] ?: "weather-partly-cloudy", "Météo", listOf("${m.temp} °C", m.texte).filter { it.isNotEmpty() }.joinToString(" · ")) }
            }
            SorteFrise.Suite -> { ferme(); return null }
        }
        return VueVignette(id, p.sorte, p.icone, p.teinte, titre, sous, distance, quand, lignes, attente, barre, metres = p.m.takeIf { it > 0 }, vitesse = vitesseKmh?.let { it / 3.6 })
    }

    /** La vignette d'un groupe : « 3 radars, 1 station », « entre 2,6 et 3,3 km · vers 17:03 », puis une ligne par point. */
    private fun groupe(g: GroupeFrise, trame: TrameGuidage, vitesseKmh: Double?, maintenant: Long, fuseau: ZoneId): VueVignette {
        val barre = ((jusqua - maintenant).toDouble() / DUREE_MS).coerceIn(0.0, 1.0)
        val loin = g.points.maxOf { it.m }
        val de = max(0.0, g.m)
        val a = Mots.metres(de); val b = Mots.metres(max(0.0, loin))
        val sous = "entre " + (if (a.endsWith(" km") && b.endsWith(" km")) a.removeSuffix(" km") else a) + " et " + b
        val membres = g.points.map { p -> MembreGroupe(p.id, p.icone, nomMembre(p), if (p.m > 0) Mots.metres(p.m) else "ici") }
        val principal = g.points.first { it.icone == g.principal }
        return VueVignette(g.id, principal.sorte, g.principal, g.principal.teinte, g.libelle, sous, if (g.m > 0) Mots.metres(g.m) else "ici",
            Frise.quand(g.m, trame, vitesseKmh, maintenant, fuseau), emptyList(), null, barre, membres)
    }

    private fun nomMembre(p: PointFrise): String {
        val e = p.source
        return when (p.sorte) {
            SorteFrise.Radar -> e?.nom?.ifBlank { null } ?: "Radar"
            SorteFrise.Station -> (e?.nom?.ifBlank { null } ?: "Station") + if (p.etiquette.isNotEmpty()) " · " + p.etiquette else ""
            SorteFrise.Bouchon -> (if (p.icone == IconeFrise.Bouchon) "Bouchon" else "Ralentissement") + (e?.nom?.takeIf { it.startsWith("+") }?.let { " · $it" } ?: "")
            SorteFrise.Peage -> "Péage" + if (p.etiquette.isNotEmpty()) " · " + p.etiquette else ""
            SorteFrise.Etape -> e?.nom?.ifBlank { null } ?: "Étape"
            SorteFrise.Alerte, SorteFrise.Aire -> e?.nom.orEmpty() + if (p.etiquette.isNotEmpty()) " · " + p.etiquette else ""
            SorteFrise.Arrivee -> "Arrivée"
            SorteFrise.Suite -> "La suite"
            SorteFrise.Meteo -> e?.nom ?: "Météo"
        }
    }

    companion object {
        const val DUREE_MS = 6_000L

        /**
         * « Ajouter en étape » (ajout du 5 décembre) : le geste pour la station ou l'aire [id] de la frise, avec sa position et son
         * nom ; nul pour un autre point, une station sans position ou déjà passée (le bouton ne se montre pas).
         */
        fun etape(frise: VueFrise?, id: String): GesteTrajet.Etape? {
            val p = frise?.points?.firstOrNull { it.id == id }?.takeIf { (it.sorte == SorteFrise.Station || it.sorte == SorteFrise.Aire) && !it.passe } ?: return null
            val s = p.source ?: return null
            val lat = s.lat ?: return null
            val lon = s.lon ?: return null
            return GesteTrajet.Etape(lat, lon, s.nom.trim().ifEmpty { "Station" }.take(GesteTrajetWire.MAX_NOM).trim())
        }

        /** « signalé il y a 4 min » ; null sans heure, ou au-delà d'une journée (travaux, fermetures de longue durée). */
        fun signale(a: Long?, maintenant: Long): String? {
            val min = ((maintenant - (a ?: return null)) / 60_000).coerceAtLeast(0)
            return when { min < 1 -> "signalé à l'instant"; min < 60 -> "signalé il y a $min min"; min < 1440 -> "signalé il y a ${min / 60} h"; else -> null }
        }

        /** Les carburants, dans l'ordre de l'original : clé d'igor-geo et nom montré. */
        val CARBURANTS: List<Pair<String, String>> = listOf("gazole" to "Gazole", "e10" to "SP95-E10", "sp95" to "SP95", "sp98" to "SP98", "e85" to "Superéthanol", "gplc" to "GPLc")
        val PICTOS_METEO: Map<String, String> = mapOf("sunny" to "weather-sunny", "clear-night" to "weather-night", "partlycloudy" to "weather-partly-cloudy",
            "cloudy" to "weather-cloudy", "rainy" to "weather-rainy", "pouring" to "weather-pouring", "snowy" to "weather-snowy", "snowy-rainy" to "weather-snowy-rainy",
            "fog" to "weather-fog", "lightning" to "weather-lightning", "lightning-rainy" to "weather-lightning-rainy", "windy" to "weather-windy", "hail" to "weather-hail")
    }
}

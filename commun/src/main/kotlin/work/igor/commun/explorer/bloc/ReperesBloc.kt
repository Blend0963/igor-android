package work.igor.commun.explorer.bloc

import java.util.Locale
import kotlin.math.abs
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.FiltreTransports
import work.igor.commun.explorer.Genres
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeTransport
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ZoneRecherche

/**
 * Les familles du volet : leur nom, leur couleur, les sortes de lieux d'Igor qu'elles éclairent. Les six premières sont
 * celles du croquis 200 ; les suivantes, en faisant défiler la rangée, prennent le reste de leur famille d'Igor ([reste]) :
 * tout ce que les cases de « Lieux » allument se retrouve quelque part.
 */
enum class FamilleBloc(val nom: String, val rouge: Int, val vert: Int, val bleu: Int, val sortes: List<String>, val reste: Famille? = null) {
    A_VOIR("À voir", 176, 144, 232, listOf("museum", "attraction", "theatre", "cinema", "art_gallery", "castle", "zoo", "aquarium", "theme_park", "monument", "viewpoint")),
    TRANSPORTS("Transports", 240, 189, 99, listOf("station", "subway", "tram_stop", "bus_station", "ferry_terminal", "airport")),
    MANGER("Manger", 236, 140, 104, listOf("restaurant", "fast_food", "cafe", "bar", "pub", "bakery", "ice_cream")),
    STATIONS("Stations", 37, 169, 220, listOf("fuel", "charging_station")),
    PARKINGS("Parkings", 110, 170, 235, listOf("parking")),
    PARCS("Parcs", 130, 196, 146, listOf("park", "garden", "playground")),
    COMMERCES("Commerces", 104, 190, 200, emptyList(), Famille.COURSES),
    SANTE("Santé", 120, 200, 160, emptyList(), Famille.SANTE),
    HOTELS("Hôtels", 190, 150, 220, emptyList(), Famille.HEBERGEMENT),
    LOISIRS("Loisirs", 150, 200, 120, emptyList(), Famille.NATURE),
    SERVICES("Services", 150, 176, 196, emptyList(), Famille.SERVICES),
    AUTO("Auto", 110, 160, 225, emptyList(), Famille.VOITURE);

    fun contient(l: Lieu): Boolean = if (reste == null) l.sousClasse in sortes else l.sousClasse !in PRISES && Genres.de(l).famille == reste

    /** Il en reste quelque chose à montrer, ces familles éteintes ? */
    fun allumee(eteintes: Set<Famille>): Boolean = if (reste != null) reste !in eteintes else sortes.any { Genres.de(it).famille !in eteintes }

    companion object {
        private val PRISES: Set<String> by lazy { entries.flatMap { it.sortes }.toSet() }
        fun de(l: Lieu): FamilleBloc? = entries.firstOrNull { it.contient(l) }
    }
}

/** Un nom lu dans la carte (« place_label ») : un quartier, une ville, un pays. */
data class NomCarte(val nom: String, val position: PointGeo, val classe: String, val type: String, val rang: Int, val pays: String) {
    val quartier get() = classe == "settlement_subdivision"
    val ville get() = classe == "settlement"
}

/** Où l'on regarde : l'échelle (0 quartier, 1 ville, 2 pays, 3 la Terre) et son nom ; un nom inconnu reste vide, jamais inventé. */
data class OuRegarde(val echelle: Int, val nom: String) {
    val titre: String get() = listOf("Quartier", "Ville", "Pays", "Tout au fond")[echelle]
}

object ReperesBloc {
    /** Vu de plus haut que ce zoom, des noms de quartiers ou de villes à la place des lieux. */
    const val ZOOM_LIEUX = 13.4
    private const val LIEUX_MAX = 5
    private const val NOMS_MAX = 7
    /** Deux lieux du même nom, plus près que cela : le même (deux sources ne le posent pas au même endroit). */
    private const val MEME_NOM_M = 120.0

    /** Les cases de « Lieux » : les familles éteintes et les modes de transport montrés. */
    fun allume(l: Lieu, eteintes: Set<Famille>, modes: Set<ModeTransport> = FiltreTransports.TOUT): Boolean {
        val f = Genres.de(l).famille
        if (f in eteintes) return false
        if (f != Famille.TRANSPORT || FiltreTransports.toutMontre(modes)) return true
        return when (l.sousClasse) { "subway" -> ModeTransport.METRO; "station", "railway", "halt" -> ModeTransport.RER_TRAIN; "tram_stop" -> ModeTransport.TRAM; "bus_station", "bus_stop", "bus" -> ModeTransport.BUS; else -> ModeTransport.AUTRES } in modes
    }

    /** Les lieux de la carte, puis ceux d'igor-geo qu'elle n'a pas : jamais deux fois le même. */
    fun reunis(carte: List<Lieu>, geo: List<Lieu>): List<Lieu> {
        if (geo.isEmpty()) return carte
        val vus = HashMap<String, MutableList<PointGeo>>(); val ids = HashSet<String>()
        fun note(l: Lieu) { ids += l.id; vus.getOrPut(ZoneRecherche.norme(l.nom.trim())) { ArrayList() } += l.position }
        carte.forEach(::note)
        return carte + geo.filter { l ->
            val neuf = l.nom.isNotBlank() && l.id !in ids && vus[ZoneRecherche.norme(l.nom.trim())]?.any { Distance.metres(it, l.position) < MEME_NOM_M } != true
            if (neuf) note(l); neuf
        }
    }

    /**
     * Les lieux éclairés : [choisi] d'abord, puis ceux de la [famille], les plus connus puis les plus proches du centre,
     * cinq au plus et jamais deux l'un sur l'autre. [montre] : visible sur le bloc, dans la place libre.
     */
    fun lieux(tous: Collection<Lieu>, famille: FamilleBloc, choisi: Lieu?, v: VueBloc, montre: (PointGeo) -> Boolean): List<Lieu> {
        val g = ArrayList<Pair<Lieu, PointEcran>>()
        choisi?.let { l -> if (montre(l.position)) v.ecran(l.position)?.let { g += l to it } }
        val suite = tous.asSequence().filter { famille.contient(it) && it.nom.isNotBlank() && montre(it.position) }
            .map { it to it.rang * 400 + Distance.metres(it.position, v.centre) }.sortedBy { it.second }
        for ((l, _) in suite) {
            if (g.size >= LIEUX_MAX) break
            val e = v.ecran(l.position) ?: continue
            if (g.all { (a, q) -> a.nom != l.nom && (abs(q.y - e.y) > 36 || abs(q.x - e.x) > 178) }) g += l to e
        }
        return g.map { it.first }
    }

    /** Vu de haut : les quartiers d'une ville, puis les villes d'un pays ; sept au plus. */
    fun deHaut(noms: Collection<NomCarte>, v: VueBloc, montre: (PointGeo) -> Boolean): List<NomCarte> {
        if (v.zoom < 2.5) return emptyList()
        val g = ArrayList<Pair<NomCarte, PointEcran>>()
        for (n in noms.filter { if (v.zoom > 10) it.quartier else it.ville }.sortedWith(compareBy({ it.rang }, { it.nom }))) {
            if (g.size >= NOMS_MAX) break
            if (!montre(n.position)) continue
            val e = v.ecran(n.position) ?: continue
            if (g.all { (a, q) -> a.nom != n.nom && (abs(q.y - e.y) > 36 || abs(q.x - e.x) > 168) }) g += n to e
        }
        return g.map { it.first }
    }

    /** Les [n] lieux de la famille les plus proches de [centre], sans [sauf], un seul par nom. */
    fun proches(tous: Collection<Lieu>, famille: FamilleBloc, centre: PointGeo, n: Int, sauf: Lieu? = null): List<Lieu> =
        tous.filter { famille.contient(it) && it.nom.isNotBlank() && it.nom != sauf?.nom }.sortedBy { Distance.metres(it.position, centre) }.distinctBy { it.nom }.take(n)

    fun ou(zoom: Double, centre: PointGeo, noms: Collection<NomCarte>): OuRegarde {
        fun pres(max: Double, garde: (NomCarte) -> Boolean): NomCarte? =
            noms.asSequence().filter(garde).map { it to Distance.metres(it.position, centre) }.filter { it.second < max }.minByOrNull { it.second }?.first
        return when {
            zoom < 2.7 -> OuRegarde(3, "La Terre")
            zoom < 7 -> OuRegarde(2, pres(400_000.0) { it.ville && it.pays.isNotEmpty() }?.let { pays(it.pays) }
                ?: pres(900_000.0) { it.classe == "country" }?.nom ?: "")
            zoom < ZOOM_LIEUX -> OuRegarde(1, (pres(60_000.0) { it.ville && (it.type == "city" || it.type == "town" && zoom > 9.5) } ?: pres(20_000.0) { it.ville })?.nom ?: "")
            else -> OuRegarde(0, (pres(1_500.0) { it.quartier } ?: pres(6_000.0) { it.ville })?.nom ?: "")
        }
    }

    /** « FR » → « France » ; un code inconnu : rien. */
    fun pays(code: String): String? {
        val c = code.substringBefore('-')
        if (!Regex("[A-Z]{2}").matches(c)) return null
        return Locale.Builder().setRegion(c).build().getDisplayCountry(Locale.FRENCH).takeIf { it.isNotBlank() && it != c }
    }

    /** Le nom d'une pastille : 24 lettres au plus. */
    fun court(nom: String): String = if (nom.length > 24) nom.take(23).trim() + "…" else nom
}

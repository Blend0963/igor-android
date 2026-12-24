package work.igor.commun.explorer.bloc

import java.util.Locale
import kotlin.math.abs
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo

/** Les six familles du volet (croquis 200) : leur nom, leur couleur, les sortes de lieux d'Igor qu'elles éclairent. */
enum class FamilleBloc(val nom: String, val rouge: Int, val vert: Int, val bleu: Int, val sortes: List<String>) {
    A_VOIR("À voir", 176, 144, 232, listOf("museum", "attraction", "theatre", "cinema", "art_gallery", "castle", "zoo", "aquarium", "theme_park", "monument", "viewpoint")),
    TRANSPORTS("Transports", 240, 189, 99, listOf("station", "subway", "tram_stop", "bus_station", "ferry_terminal", "airport")),
    MANGER("Manger", 236, 140, 104, listOf("restaurant", "fast_food", "cafe", "bar", "pub", "bakery", "ice_cream")),
    STATIONS("Stations", 37, 169, 220, listOf("fuel", "charging_station")),
    PARKINGS("Parkings", 110, 170, 235, listOf("parking")),
    PARCS("Parcs", 130, 196, 146, listOf("park", "garden", "playground"));

    fun contient(l: Lieu): Boolean = l.sousClasse in sortes

    companion object { fun de(l: Lieu): FamilleBloc? = entries.firstOrNull { it.contient(l) } }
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

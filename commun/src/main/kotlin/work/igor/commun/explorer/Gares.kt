package work.igor.commun.explorer

/** Une pastille de ligne aux couleurs officielles (croquis 59, image 5) : carrée pour « RER », le tram, le train. */
data class Pastille(val texte: String, val couleur: String, val couleurTexte: String, val carree: Boolean)

/** Une rangée « prochains passages » : une ligne, une direction, ses deux prochains passages. */
data class RangeeDepart(val pastille: Pastille, val direction: String, val premier: String, val suivant: String, val tempsReel: Boolean, val retardMin: Int,
                        val mode: String = "", val ligne: String = "")

/** Ce que le calque des transports dessine : les lignes (une par carreau qui la porte) et chaque station une fois. */
data class DessinTransports(val lignes: List<LigneTransport>, val stations: List<Station>)

/**
 * Les gares et arrêts (inventaire § 10 « transitAt » et § 15) : les passages (transit?lat&lon&name, relus toutes les
 * 30 s), les pastilles des lignes, les mots de la fiche, le calque des lignes (transit/lines?t=11/x/y).
 */
object Gares {
    /** Les passages sont relus toutes les 20 s (igor-geo les garde 15 s) ; entre deux, les minutes se recomptent. */
    const val RELECTURE_MS = 20_000L
    /** Un passage parti depuis plus que cela n'est plus montré. */
    const val PARTI_MS = 30_000L
    /** Un carreau « en attente » (igor-geo le télécharge) est redemandé au bout de ce temps. */
    const val REESSAI_MS = 26_000L
    /** Les arrêts de bus ne se montrent que de près (le site : zoom 15). */
    const val ZOOM_BUS = 15.0
    /** Le calque des lignes se demande à partir de ce zoom (le site : 9,5). */
    const val ZOOM_LIGNES = 9.5
    /** Les pastilles des stations, avec les lieux (famille « Transports »), à partir de ce zoom (le site : 12,5). */
    const val ZOOM_STATIONS = 12.5
    /** Toutes les lignes d'une station (la pastille du site [refs]) : de près seulement (le site : 15,2). */
    const val ZOOM_REFS = 15.2
    /** Le numéro d'une ligne écrit le long d'elle : à partir de ce zoom (le site : 13). */
    const val ZOOM_NUMEROS = 13.0
    /** Le liseré clair sous une ligne (le site : blanc à 55 %). */
    const val LISERE = "rgba(255,255,255,0.55)"
    /** Les couleurs claires du site, sur lesquelles l'insigne s'écrit en sombre. */
    private val CLAIRES = setOf("#FFCE00", "#D5C900", "#F3A4BA", "#98D4E2", "#CEADD2", "#E3B32A", "#83C491")

    /** Faut-il demander les carreaux ? Le calque des lignes (dès 9,5), ou les stations avec les lieux (dès 12, les gares). */
    fun voulu(calque: Boolean, stations: Boolean, zoom: Double): Boolean = (calque && zoom >= ZOOM_LIGNES) || (stations && zoom >= ZOOM_GARES)

    /** Jamais plus de stations dessinées à la fois (les plus proches du centre de la vue). */
    const val MAX_STATIONS = 300

    /**
     * Le pictogramme de l'épingle d'une station selon son mode : métro, tram, bus ; le train pour le RER, le
     * Transilien, les trains et tout mode inconnu.
     */
    fun picto(mode: String): String = when (mode) { "subway" -> "subway-variant"; "tram" -> "tram"; "bus" -> "bus"; else -> "train" }

    /**
     * Train, RER, Transilien et TER se montrent dès ce zoom : celui des autres lieux ([CoucheLieux.ZOOM_MIN]). Demande de
     * l'utilisateur du 21 décembre : aucun point des transports ne reste sur la carte quand les autres lieux ont disparu
     * (le croquis 108 les montrait dès 11).
     */
    const val ZOOM_GARES = CoucheLieux.ZOOM_MIN
    /** Le tram dès ce zoom (croquis 108). */
    const val ZOOM_TRAM = 13.5

    /** Le zoom à partir duquel une station se montre (croquis 108, gares au zoom des lieux) : 12 les gares, 12,5 le métro, 13,5 le tram, 15 le bus. */
    fun zoomMin(mode: String): Double = when (mode) {
        "bus" -> ZOOM_BUS
        "tram" -> ZOOM_TRAM
        "subway" -> ZOOM_STATIONS
        else -> ZOOM_GARES
    }

    /**
     * La couleur de l'épingle d'un mode (croquis 108) : une teinte discrète par mode, lisible de jour comme de nuit sous
     * son bord blanc ; les couleurs officielles des lignes restent dans les pastilles dessous.
     */
    fun couleurEpingle(mode: String): String = when (mode) {
        "subway" -> "#3B7FCC"
        "tram" -> "#1C9A88"
        "bus" -> "#727986"
        else -> "#4A586E"
    }

    /**
     * Les stations à dessiner maintenant : celles que ce zoom montre ([zoomMin]), dans la vue élargie d'une fois sa
     * taille de chaque côté (la carte penchée voit plus loin), [max] au plus. Refait à chaque changement de zoom : une
     * liste lue de près ne reste pas dessinée quand on s'éloigne.
     *
     * Au-delà du plafond (13 décembre) : les gares, le RER, le métro et le tram d'abord, quel que soit le nombre de bus
     * (en petite couronne, des centaines d'arrêts de bus remplissaient le plafond et le métro sortait), puis les bus ;
     * dans chaque groupe, les plus proches du centre de la vue.
     */
    fun aMontrer(stations: List<Station>, zoom: Double, vue: Vue?, max: Int = MAX_STATIONS): List<Station> {
        val vues = stations.filter { zoom >= zoomMin(it.mode) }
        if (vue == null) return if (vues.size <= max) vues else vues.sortedBy { it.mode == "bus" }.take(max)
        val dx = vue.est - vue.ouest; val dy = vue.nord - vue.sud
        val large = Vue(vue.ouest - dx, vue.sud - dy, vue.est + dx, vue.nord + dy)
        val cx = (vue.ouest + vue.est) / 2; val cy = (vue.sud + vue.nord) / 2
        val dedans = vues.filter { large.contient(it.position) }
        if (dedans.size <= max) return dedans
        return dedans.sortedWith(compareBy<Station> { it.mode == "bus" }
            .thenBy { (it.position.lon - cx) * (it.position.lon - cx) + (it.position.lat - cy) * (it.position.lat - cy) }).take(max)
    }

    /** La marge autour de la zone vue (15 %) : une épingle au bord de l'écran reste, et la liste ne bat pas en glissant. */
    const val MARGE_ZONE = 0.15

    /**
     * Les stations à dessiner sur une carte penchée ou tournée (13 décembre, relecture) : celles que ce zoom montre,
     * dans le trapèze que l'écran voit vraiment ([zone], ZoneVisible.coins, un peu agrandi : [MARGE_ZONE]), [max] au
     * plus ; au-delà, les gares, le RER, le métro et le tram d'abord, puis les bus, les plus proches de [reference] (le
     * centre de la caméra, ou l'utilisateur s'il est dans la zone) : le premier plan, pas l'horizon.
     */
    fun aMontrer(stations: List<Station>, zoom: Double, zone: List<PointGeo>, reference: PointGeo, max: Int = MAX_STATIONS): List<Station> {
        val dedans = stations.filter { zoom >= zoomMin(it.mode) && ZoneVisible.contient(zone, it.position, MARGE_ZONE) }
        if (dedans.size <= max) return dedans
        return dedans.sortedWith(compareBy<Station> { it.mode == "bus" }.thenBy { Distance.metres(reference, it.position) }).take(max)
    }

    /**
     * L'ordre de dessin d'une station quand les épingles se chevauchent (la plus haute par-dessus) : les gares (train,
     * RER, Transilien), puis le métro, le tram, et les bus dessous.
     */
    fun priorite(mode: String): Double = when (mode) { "bus" -> 0.0; "tram" -> 1.0; "subway" -> 2.0; else -> 3.0 }

    /** L'encre de l'insigne : sombre sur les couleurs claires du site (le jaune du métro 1…), blanche sinon. */
    fun encre(couleur: String): String = if (couleur.uppercase() in CLAIRES) "#1B1F29" else "#FFFFFF"

    /** Toutes les lignes de la station, de près seulement (la pastille du site ; la carte n'écrit rien sous l'épingle). */
    fun refs(s: Station, zoom: Double): String? = s.refs.takeIf { it.isNotBlank() && zoom >= ZOOM_REFS }

    /** Le numéro d'une ligne écrit le long d'elle, à partir du zoom 13. */
    fun numero(l: LigneTransport, zoom: Double): String? = l.ref.takeIf { it.isNotBlank() && zoom >= ZOOM_NUMEROS }

    /** Une station comme un lieu d'Igor (pour « Autour de moi ») : son genre par son mode, son nom s'il est connu. */
    fun lieu(s: Station, nom: String = ""): Lieu {
        val sorte = when (s.mode) { "subway" -> "subway"; "tram" -> "tram_stop"; "bus" -> "bus_stop"; else -> "station" }
        val lignes = s.refs.ifBlank { s.badge }
        return Lieu("arret:" + id(s), s.position, sorte, sorte, nom.ifBlank { (nomMode(s.mode) + " " + lignes).trim().replaceFirstChar { it.uppercase() } }, 3)
    }

    private val FERRE = setOf("rer", "train", "transilien", "rail")

    fun attente(min: Int, heure: String): String = when {
        min <= 0 -> "à quai"
        min < 60 -> "$min min"
        else -> heure.ifBlank { "$min min" }
    }

    /** Texte sombre sur une couleur claire (le jaune du métro 1), blanc sinon. */
    fun texteSur(couleur: String): String {
        val c = Lecture.couleur(couleur)
        val v = c.removePrefix("#").toLong(16)
        fun lin(i: Int) = ((v shr i) and 0xFF) / 255.0
        val l = 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
        return if (l > 0.6) "#111111" else "#FFFFFF"
    }

    private fun carreePour(mode: String) = mode.lowercase().let { it.startsWith("tram") || it in FERRE || it == "ter" || it.startsWith("grandes") || it == "transilien" }

    fun pastille(d: Depart): Pastille {
        val t = d.ligne.ifBlank { d.mode }.take(6)
        return Pastille(t, d.couleur, if (d.couleurTexte.isBlank()) texteSur(d.couleur) else d.couleurTexte, carreePour(d.mode) && d.mode.lowercase() != "rer")
    }

    /**
     * Les passages par ligne et direction (dans l'ordre où ils viennent) : les deux prochains. Toutes les lignes de
     * l'arrêt (chantier 5, 18 décembre) : [max] n'est qu'un garde-fou.
     */
    /**
     * Les passages à l'heure de [maintenant] (21 décembre : « dans 5 min » alors qu'il était passé) : les minutes
     * recomptées depuis l'heure du passage, ceux partis depuis plus de [PARTI_MS] retirés. Un passage sans heure
     * connue (une version d'igor-geo d'avant) reste tel qu'il est venu.
     */
    fun aJour(departs: List<Depart>, maintenant: Long): List<Depart> = departs.mapNotNull { d ->
        val a = d.a ?: return@mapNotNull d
        if (a < maintenant - PARTI_MS) null else d.copy(minutes = ((a - maintenant).coerceAtLeast(0) / 60_000).toInt())
    }

    fun rangees(departs: List<Depart>, max: Int = 40): List<RangeeDepart> =
        departs.groupBy { it.ligne to it.direction }.values.take(max).map { g ->
            val tri = g.sortedBy { it.minutes }
            val a = tri[0]
            RangeeDepart(pastille(a), a.direction, attente(a.minutes, a.heure), tri.getOrNull(1)?.let { attente(it.minutes, it.heure) } ?: "—", a.tempsReel, a.retardMin, a.mode, a.ligne)
        }

    /** Les rangées d'une même ligne ensemble (ses deux sens l'un sous l'autre), dans l'ordre où les lignes viennent (croquis 161, A). */
    fun parLigne(r: List<RangeeDepart>): List<RangeeDepart> =
        r.groupBy { it.ligne.ifBlank { it.pastille.texte }.uppercase(java.util.Locale.ROOT) }.values.flatten()

    /** Les lignes de l'arrêt sans aucun passage dans les deux heures (chacune une fois), en pastilles. */
    fun sansPassage(departs: List<Depart>, lignes: List<LigneArret>): List<Pastille> {
        val passent = departs.map { it.ligne.uppercase() }.toSet()
        return lignes.filter { it.ligne.uppercase() !in passent }.distinctBy { it.mode + "|" + it.ligne.uppercase() }.map {
            pastille(Depart(it.mode, it.ligne, it.couleur, it.couleurTexte, "", "", 0, false, 0, ""))
        }
    }

    /** Le mode de l'arrêt touché, demandé à igor-geo (`mode`) : un bus se lit à son poteau, sans le métro voisin. */
    fun modeDemande(s: Station?): String? = s?.mode?.takeIf { it.isNotBlank() }

    /** Les pastilles d'en-tête d'une gare : « RER » d'abord s'il en passe, puis chaque ligne. */
    fun pastilles(s: Station): List<Pastille> {
        val lignes = s.lignes.ifEmpty { listOf(LigneDeStation(s.mode, s.badge, s.couleur)) }
        val rer = lignes.firstOrNull { it.mode == "rer" }
        return listOfNotNull(rer?.let { Pastille("RER", it.couleur, texteSur(it.couleur), true) }) +
            lignes.map { Pastille(it.ref.take(6), it.couleur, texteSur(it.couleur), it.mode == "tram" || it.mode == "train" || it.mode == "transilien") }
    }

    private fun nomMode(mode: String) = when (mode) {
        "rer" -> "RER"; "subway" -> "métro"; "tram" -> "tram"; "train", "rail" -> "train"; "transilien" -> "Transilien"; "bus" -> "bus"
        else -> mode
    }

    /** « Gare · RER A, métro 1, tram T2 ». */
    fun sousTitre(s: Station): String {
        val lignes = s.lignes.ifEmpty { listOf(LigneDeStation(s.mode, s.badge, s.couleur)) }
        val sorte = when {
            lignes.any { it.mode in FERRE } -> "Gare"
            lignes.any { it.mode == "subway" } -> "Station"
            else -> "Arrêt"
        }
        val parMode = lignes.groupBy { it.mode }.entries.joinToString(", ") { (m, ls) -> (nomMode(m) + " " + ls.joinToString(" ") { it.ref }).trim() }
        return if (parMode.isBlank()) sorte else "$sorte · $parMode"
    }

    /** La famille d'un mode de station (calque des lignes) ou de passage (igor-geo, en français) ; null si inconnu. */
    private fun famille(mode: String): String? = when (java.text.Normalizer.normalize(mode.trim().lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")) {
        "subway", "metro" -> "metro"
        "bus", "noctilien", "navette" -> "bus"
        "tram", "tramway", "light_rail" -> "tram"
        "ferry", "bateau", "navibus" -> "bateau"
        "rer" -> "rer"
        "transilien" -> "transilien"
        "train", "rail", "ter", "grandes lignes" -> "train"
        else -> null
    }

    private fun numero(ref: String): String = ref.uppercase().filter(Char::isLetterOrDigit).let { r ->
        if (r.length > 1 && (r[0] == 'M' || r[0] == 'T') && r[1].isDigit()) r.drop(1) else r
    }

    /**
     * Les passages de la station touchée seulement (12 décembre) : igor-geo lit toute la zone d'arrêt Navitia, où le
     * métro, les bus voisins et le RER portent le même nom. On garde les modes de la station, puis, si l'un des passages
     * porte un de ses numéros de ligne, ceux-là seulement. Sans station connue, ou sans aucun mode reconnu, rien ne part.
     */
    fun pourStation(departs: List<Depart>, s: Station?): List<Depart> {
        if (s == null || departs.none { famille(it.mode) != null }) return departs
        val lignes = s.lignes.ifEmpty { listOf(LigneDeStation(s.mode, s.badge, s.couleur)) }
        val familles = lignes.mapNotNull { famille(it.mode) }.toSet().ifEmpty { setOfNotNull(famille(s.mode)) }
        if (familles.isEmpty()) return departs
        val memeMode = departs.filter { famille(it.mode) in familles }
        return familles.flatMap { f ->
            // Les numéros du même mode seulement : le bus « 4 » voisin n'est pas le métro 4 de la station.
            val numeros = lignes.filter { famille(it.mode) == f }.map { numero(it.ref) }.filter(String::isNotEmpty).toSet()
            val ceux = memeMode.filter { famille(it.mode) == f }
            val siens = ceux.filter { numero(it.ligne) in numeros }
            if (siens.isEmpty() || numeros.isEmpty()) ceux else siens
        }.let { garde -> memeMode.filter { it in garde } }
    }

    /** Les correspondances proposées sous une fiche : 300 m au plus, quatre au plus. */
    const val RAYON_CORRESPONDANCES_M = 300.0
    const val MAX_CORRESPONDANCES = 4

    /**
     * Les correspondances d'une station (croquis 108) : les autres arrêts chargés autour, à [rayon] mètres au plus, les
     * plus proches d'abord, chacun avec sa distance. Un même arrêt (même mode, mêmes lignes) n'est proposé qu'une fois.
     */
    fun correspondances(s: Station, autour: List<Station>, rayon: Double = RAYON_CORRESPONDANCES_M, max: Int = MAX_CORRESPONDANCES): List<Pair<Station, Double>> {
        val vus = HashSet<String>()
        return autour.asSequence().filter { id(it) != id(s) }
            .map { it to Distance.metres(s.position, it.position) }.filter { it.second <= rayon }
            .sortedBy { it.second }
            .filter { (o, _) -> o.refs.isBlank() || (!(o.mode == s.mode && o.refs == s.refs) && vus.add(o.mode + "|" + o.refs)) }
            .take(max).toList()
    }

    fun billet(s: Station): Boolean = s.mode in FERRE || s.lignes.any { it.mode in FERRE }

    private fun nomLigne(d: Depart): String {
        val m = d.mode.trim()
        val l = d.ligne.trim()
        return when {
            m.equals("Tram", true) && l.startsWith("T", true) -> "Tram $l"
            m.isBlank() -> l
            l.isBlank() -> m
            else -> "$m $l"
        }
    }

    /** Le mot d'Igor sur un arrêt (sans réseau d'IA : tiré des passages) ; null si les transports ne sont pas réglés. */
    /**
     * D'où viennent les passages et quand ils ont été lus (croquis 159) : « lu chez Île-de-France Mobilités il y a
     * 20 s ». null sans source connue. [ageMs] : depuis la lecture.
     */
    fun lu(d: Departs, ageMs: Long): String? {
        val chez = when (d.source) { "prim" -> "Île-de-France Mobilités"; "sncf" -> "la SNCF"; else -> return null }
        val s = (ageMs.coerceAtLeast(0) / 1000)
        val quand = when { s < 10 -> "à l'instant"; s < 60 -> "il y a ${s / 10 * 10} s"; else -> "il y a ${s / 60} min" }
        return "lu chez $chez $quand"
    }

    /** [maintenant] : les minutes se recomptent comme dans la liste (un bus parti n'est plus « à quai », 21 décembre). */
    fun conseil(d: Departs, maintenant: Long? = null): String? {
        if (!d.actif) return null
        if (!d.ok) return "Départs indisponibles pour l'instant."
        val premier = (if (maintenant != null) aJour(d.departs, maintenant) else d.departs).minByOrNull { it.minutes }
        val pert = d.perturbations.firstOrNull()?.trim()?.take(160)
        val base = premier?.let {
            val quand = when { it.minutes <= 0 -> "à quai"; it.minutes < 60 -> "dans ${it.minutes} min"; else -> "à ${it.heure}" }
            "${nomLigne(it)} $quand" + (if (it.direction.isNotBlank()) " vers ${it.direction}" else "") + "."
        }
        return when {
            base == null && pert == null -> "Pas de départ dans les deux heures."
            base == null -> "Attention : $pert"
            pert == null -> base
            else -> "$base Attention : $pert"
        }
    }

    /**
     * Lignes et stations de plusieurs carreaux : chaque station une fois, tous les modes. Le zoom ne trie qu'à
     * l'affichage ([aMontrer]) : les correspondances d'une fiche voient les bus et les trams même de loin.
     */
    fun dessin(tuiles: List<LignesTransport>): DessinTransports {
        val vues = HashSet<String>()
        val stations = tuiles.flatMap { it.stations }.filter { s ->
            vues.add("%.4f,%.4f,%s".format(java.util.Locale.ROOT, s.position.lon, s.position.lat, s.badge))
        }
        return DessinTransports(tuiles.flatMap { it.lignes }, stations)
    }

    /**
     * Les carrés de zoom 11 sous lesquels les arrêts de Mapbox laissent la place à ceux d'igor-geo (croquis 159) :
     * ceux qui ont des stations et qu'igor-geo ne relit plus (21 décembre 2026 : un carré gardé par une version
     * d'avant, en attente d'être relu, n'avait que ses bus ; les métros de Mapbox disparaissaient avec lui).
     */
    fun couverts(tuiles: Map<String, LignesTransport?>): Set<String> =
        tuiles.filterValues { it != null && !it.enAttente && it.stations.isNotEmpty() }.keys

    /**
     * Les paliers de zoom où la carte change ce qu'elle dessine (lignes, stations, numéros, bus, noms ; incidents) :
     * le moteur prévient les écrans dès qu'un palier est franchi, sans attendre la fin du geste.
     */
    val PALIERS = listOf(ZOOM_LIGNES, Alertes.ZOOM_INCIDENTS, ZOOM_GARES, ZOOM_STATIONS, ZOOM_TRAM, ZOOM_NUMEROS, Alertes.ZOOM_TOUS_INCIDENTS, ZOOM_BUS, ZOOM_REFS).sorted()

    /** Le palier d'un zoom : combien de seuils il a passés (0 : sous tous). */
    fun palier(zoom: Double): Int = PALIERS.count { zoom >= it }

    /** L'identifiant d'une station sur la carte (pour la retrouver quand on la touche). */
    fun id(s: Station): String = "%.5f,%.5f,%s".format(java.util.Locale.ROOT, s.position.lat, s.position.lon, s.badge)

    /** La largeur d'une ligne selon son mode (le site : métro 1, RER 1,2, train 1, tram 0,85, bus 0,75). */
    fun largeur(mode: String): Float = largeur(mode, 14.5)

    /** La même selon le zoom, comme le site : 1,4 au zoom 9, 3,6 au zoom 14, 6,5 au zoom 18, fois le poids du mode. */
    fun largeur(mode: String, zoom: Double): Float {
        val poids = when (mode) { "subway" -> 1.0; "rer" -> 1.2; "transilien", "train" -> 1.0; "tram" -> 0.85; else -> 0.75 }
        val base = when {
            zoom <= 9 -> 1.4
            zoom <= 14 -> 1.4 + (3.6 - 1.4) * (zoom - 9) / 5
            zoom <= 18 -> 3.6 + (6.5 - 3.6) * (zoom - 14) / 4
            else -> 6.5
        }
        return (base * poids).toFloat()
    }
}

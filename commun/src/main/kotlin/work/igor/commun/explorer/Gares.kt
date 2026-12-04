package work.igor.commun.explorer

/** Une pastille de ligne aux couleurs officielles (croquis 59, image 5) : carrée pour « RER », le tram, le train. */
data class Pastille(val texte: String, val couleur: String, val couleurTexte: String, val carree: Boolean)

/** Une rangée « prochains passages » : une ligne, une direction, ses deux prochains passages. */
data class RangeeDepart(val pastille: Pastille, val direction: String, val premier: String, val suivant: String, val tempsReel: Boolean, val retardMin: Int)

/** Ce que le calque des transports dessine : les lignes (une par carreau qui la porte) et chaque station une fois. */
data class DessinTransports(val lignes: List<LigneTransport>, val stations: List<Station>)

/**
 * Les gares et arrêts (inventaire § 10 « transitAt » et § 15) : les passages (transit?lat&lon&name, relus toutes les
 * 30 s), les pastilles des lignes, les mots de la fiche, le calque des lignes (transit/lines?t=11/x/y).
 */
object Gares {
    const val RELECTURE_MS = 30_000L
    /** Un carreau « en attente » (igor-geo le télécharge) est redemandé au bout de ce temps. */
    const val REESSAI_MS = 26_000L
    /** Les arrêts de bus ne se montrent que de près (le site : zoom 15). */
    const val ZOOM_BUS = 15.0
    /** Le calque des lignes se demande à partir de ce zoom (le site : 9,5). */
    const val ZOOM_LIGNES = 9.5
    /** Les pastilles des stations, avec les lieux (famille « Transports »), à partir de ce zoom (le site : 12,5). */
    const val ZOOM_STATIONS = 12.5
    /** Toutes les lignes d'une station écrites dessous : de près seulement (le site : 15,2). */
    const val ZOOM_REFS = 15.2
    /** Le numéro d'une ligne écrit le long d'elle : à partir de ce zoom (le site : 13). */
    const val ZOOM_NUMEROS = 13.0
    /** Le liseré clair sous une ligne (le site : blanc à 55 %). */
    const val LISERE = "rgba(255,255,255,0.55)"
    /** Les couleurs claires du site, sur lesquelles l'insigne s'écrit en sombre. */
    private val CLAIRES = setOf("#FFCE00", "#D5C900", "#F3A4BA", "#98D4E2", "#CEADD2", "#E3B32A", "#83C491")

    /** Faut-il demander les carreaux ? Le calque des lignes (dès 9,5), ou les stations avec les lieux (dès 12,5). */
    fun voulu(calque: Boolean, stations: Boolean, zoom: Double): Boolean = (calque && zoom >= ZOOM_LIGNES) || (stations && zoom >= ZOOM_STATIONS)

    /**
     * Le rayon de la pastille d'une station selon son insigne et le zoom (le site : 6 + 1,6 par caractère au zoom
     * 12,5 ; 8 + 2,4 par caractère au zoom 16).
     */
    fun rayon(insigne: String, zoom: Double): Float {
        val n = insigne.length
        val t = ((zoom - ZOOM_STATIONS) / (16 - ZOOM_STATIONS)).coerceIn(0.0, 1.0)
        return ((6 + 1.6 * n) * (1 - t) + (8 + 2.4 * n) * t).toFloat()
    }

    /** L'encre de l'insigne : sombre sur les couleurs claires du site (le jaune du métro 1…), blanche sinon. */
    fun encre(couleur: String): String = if (couleur.uppercase() in CLAIRES) "#1B1F29" else "#FFFFFF"

    /** Ce qui s'écrit sous la pastille : toutes les lignes de la station, de près seulement. */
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

    /** Les passages par ligne et direction (dans l'ordre où ils viennent) : les deux prochains ; six rangées au plus. */
    fun rangees(departs: List<Depart>, max: Int = 6): List<RangeeDepart> =
        departs.groupBy { it.ligne to it.direction }.values.take(max).map { g ->
            val tri = g.sortedBy { it.minutes }
            val a = tri[0]
            RangeeDepart(pastille(a), a.direction, attente(a.minutes, a.heure), tri.getOrNull(1)?.let { attente(it.minutes, it.heure) } ?: "—", a.tempsReel, a.retardMin)
        }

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
    fun conseil(d: Departs): String? {
        if (!d.actif) return null
        if (!d.ok) return "Départs indisponibles pour l'instant."
        val premier = d.departs.minByOrNull { it.minutes }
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

    /** Lignes et stations de plusieurs carreaux : chaque station une fois, les bus seulement de près. */
    fun dessin(tuiles: List<LignesTransport>, zoom: Double): DessinTransports {
        val vues = HashSet<String>()
        val stations = tuiles.flatMap { it.stations }.filter { s ->
            (s.mode != "bus" || zoom >= ZOOM_BUS) && vues.add("%.4f,%.4f,%s".format(java.util.Locale.ROOT, s.position.lon, s.position.lat, s.badge))
        }
        return DessinTransports(tuiles.flatMap { it.lignes }, stations)
    }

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

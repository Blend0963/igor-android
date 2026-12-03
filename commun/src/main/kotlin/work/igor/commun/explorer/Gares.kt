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
    fun largeur(mode: String): Float = 4f * when (mode) { "subway" -> 1f; "rer" -> 1.2f; "transilien", "train" -> 1f; "tram" -> 0.85f; else -> 0.75f }
}

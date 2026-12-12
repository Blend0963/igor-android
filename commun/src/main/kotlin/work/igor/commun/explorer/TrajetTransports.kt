package work.igor.commun.explorer

// Un itinéraire en transports en commun, étape par étape (croquis 122), tel qu'igor-geo 0.85 le rend (geo/README.md) :
// le tracé de chaque étape, ses arrêts, la couleur et la direction de la ligne. Un igor-geo plus ancien ne les donne
// pas : Itineraire.transports reste alors null et l'application garde l'affichage d'avant (Itineraire.correspondances).

/**
 * Un arrêt d'un trajet en transports : [position] null si igor-geo ne la connaît pas ; [heure] « 14:06 », vide si
 * inconnue ; [instant] l'heure ISO 8601 de HERE (vide si inconnue) ; [quai] « 1 », « Voie 2 », vide si inconnu ;
 * [retardS] le retard annoncé.
 */
data class ArretTrajet(
    val nom: String,
    val position: PointGeo?,
    val heure: String,
    val instant: String = "",
    val quai: String = "",
    val retardS: Int = 0,
)

/**
 * Une étape : à pied, ou une ligne. [mode] est celui de HERE (`pedestrian`, `subway`, `cityTrain`, `bus`…), [sorte]
 * son nom en français (« métro », « RER », « à pied »), [ligne] le nom court (« 7 », « E », « T3a »), [nom] le nom
 * brut de HERE (« M7 »), [direction] la girouette. [couleur] et [couleurTexte] : « #RRGGBB », vides si inconnues ou
 * étranges. [arretsTraverses] : les arrêts entre le départ et l'arrivée (igor-geo n'en détaille que 80 au plus).
 * [trace] : le tracé propre de l'étape ; [traceApprochee] : la droite entre ses deux arrêts, faute de mieux.
 */
data class EtapeTransport(
    val mode: String,
    val sorte: String,
    val ligne: String,
    val nom: String,
    val direction: String,
    val couleur: String,
    val couleurTexte: String,
    val depart: ArretTrajet,
    val arrivee: ArretTrajet,
    val intermediaires: List<ArretTrajet>,
    val arretsTraverses: Int,
    val dureeS: Double,
    val distanceM: Double,
    val trace: List<PointGeo>,
    val traceApprochee: Boolean = false,
) {
    val aPied: Boolean get() = mode == "pedestrian"
    /** Descendre se fait à ce nombre d'arrêts du départ. */
    val arrets: Int get() = arretsTraverses + 1
}

/** Une ligne de la chaîne d'une option (« lines » d'igor-geo) : son mode, son nom court et ses couleurs. */
data class LigneDuTrajet(val mode: String, val sorte: String, val ligne: String, val couleur: String, val couleurTexte: String)

/**
 * Le détail d'une option en transports : [dep] et [arr] « 14:02 », [depInstant] et [arrInstant] en ISO 8601 (vides si
 * inconnus), [trajetS] porte à porte attentes comprises (null si inconnu), [correspondances], la marche, les lignes
 * dans l'ordre et les étapes.
 */
data class DetailTransports(
    val dep: String,
    val arr: String,
    val depInstant: String,
    val arrInstant: String,
    val trajetS: Double?,
    val correspondances: Int,
    val marcheS: Double,
    val marcheM: Double,
    val marcheMin: Int,
    val lignes: List<LigneDuTrajet>,
    val etapes: List<EtapeTransport>,
)

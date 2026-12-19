package work.igor.commun.explorer

/**
 * Les pistes de ski d'Igor Sport (croquis 148, 19 décembre 2026) : igor-geo les lit dans OpenStreetMap par carré de
 * zoom 10 (`pistes?t=10/x/y`), avec leur difficulté (Mapbox ne l'a pas) ; la carte les dessine en vecteurs, chacune
 * dans la couleur française de son niveau, les remontées en pointillé. La couleur est celle de l'application
 * ([couleur]) : celle du serveur n'est jamais reprise.
 */
data class Piste(
    val id: String,
    val nom: String,
    val sorte: Sorte,
    val niveau: Niveau,
    /** La sorte de remontée (telesiege, telecabine, telepherique, teleski, tapis) ; vide pour une piste. */
    val remontee: String,
    val traces: List<List<PointGeo>>,
) {
    enum class Sorte(val cle: String, val mot: String) { ALPIN("alpin", "ski alpin"), FOND("fond", "ski de fond"), RANDO("rando", "ski de randonnée"), REMONTEE("remontee", "remontée") }
    enum class Niveau(val cle: String, val mot: String) { VERT("vert", "verte"), BLEU("bleu", "bleue"), ROUGE("rouge", "rouge"), NOIR("noir", "noire"), AUCUN("", "") }
}

data class PistesTuile(val enAttente: Boolean, val pistes: List<Piste>)

object Pistes {
    const val ZOOM = 10
    const val MAX_CARREAUX = 9
    /** Vues de plus haut, les pistes s'en vont (un domaine tient en quelques kilomètres). */
    const val ZOOM_MIN = 11.0
    const val ZOOM_NOMS = 13.5
    const val REESSAI_MS = 31_000L
    const val CHARGEMENT = "Pistes de ski : chargement des environs…"

    private val COULEURS = mapOf(
        Piste.Niveau.VERT to "#2E9B4E", Piste.Niveau.BLEU to "#2E6FD8", Piste.Niveau.ROUGE to "#D7372F",
        Piste.Niveau.NOIR to "#1B1B1F", Piste.Niveau.AUCUN to "#8A8F98",
    )
    const val COULEUR_RANDO = "#E8833A"
    const val COULEUR_REMONTEE = "#3A3A40"

    fun couleur(sorte: Piste.Sorte, niveau: Piste.Niveau): String = when {
        sorte == Piste.Sorte.REMONTEE -> COULEUR_REMONTEE
        sorte == Piste.Sorte.RANDO && niveau == Piste.Niveau.AUCUN -> COULEUR_RANDO
        else -> COULEURS.getValue(niveau)
    }
    fun couleur(p: Piste): String = couleur(p.sorte, p.niveau)

    fun sorte(cle: String?): Piste.Sorte? = Piste.Sorte.entries.firstOrNull { it.cle == cle }
    fun niveau(cle: String?): Piste.Niveau = Piste.Niveau.entries.firstOrNull { it.cle == cle && it != Piste.Niveau.AUCUN } ?: Piste.Niveau.AUCUN

    private val REMONTEES = mapOf("telesiege" to "Télésiège", "telecabine" to "Télécabine", "telepherique" to "Téléphérique", "teleski" to "Téléski", "tapis" to "Tapis roulant")

    fun titre(p: Piste): String = p.nom.ifBlank { if (p.sorte == Piste.Sorte.REMONTEE) REMONTEES[p.remontee] ?: "Remontée" else "Piste sans nom" }

    fun sousTitre(p: Piste): String = when {
        p.sorte == Piste.Sorte.REMONTEE -> REMONTEES[p.remontee] ?: "Remontée mécanique"
        p.niveau == Piste.Niveau.AUCUN -> p.sorte.mot.replaceFirstChar(Char::uppercase)
        else -> "Piste ${p.niveau.mot} · ${p.sorte.mot}"
    }

    fun pointillee(p: Piste): Boolean = p.sorte == Piste.Sorte.REMONTEE || p.sorte == Piste.Sorte.RANDO
    /** Un liseré pour qu'une piste noire ou une remontée se voie sur le relief sombre. */
    fun lisere(p: Piste): String = if (p.niveau == Piste.Niveau.NOIR || p.sorte == Piste.Sorte.REMONTEE) "#FFFFFF" else "rgba(7,8,10,0.35)"
    fun largeur(zoom: Double): Float = Sentiers.largeur(zoom) * 1.1f
    fun texte(p: Piste, zoom: Double): String? = if (zoom < ZOOM_NOMS) null else p.nom.takeIf { it.isNotBlank() }

    /** Pour toucher une piste comme un sentier (Sentiers.touche) : même forme. */
    fun commeSentier(p: Piste): Sentier = Sentier(p.id, p.nom, "", "", couleur(p), p.traces)
}

package work.igor.commun.montre

import work.igor.commun.explorer.PointGeo

/**
 * Une séance ouverte dans Explorer (demande 10 du 10 décembre 2026) : le tracé, son dégradé selon l'effort (zones de
 * pouls), sinon selon l'allure, et deux lignes de texte. Le téléphone la prépare ([de]) et la pose ici ([pose]) ;
 * Explorer, ouvert juste après dans le même processus, la prend une fois ([prends]). Rien n'est écrit sur le disque
 * ni envoyé : la séance ne quitte pas le téléphone.
 */
data class TraceSeance(
    val id: String,
    val titre: String,
    val sousTitre: String,
    val points: List<PointGeo>,
    /** Les arrêts du dégradé (fraction de la ligne, « #RRGGBB »), strictement croissants ; vide : couleur unie. */
    val degrade: List<Pair<Double, String>>,
    /** La coloration retenue (Effort, sinon Allure) ; null : aucune mesure, couleur unie. */
    val mode: ModeCouleur?,
)

object SeanceExplorer {
    /** Au-delà, le tracé est éclairci (un point sur k, le dernier gardé) : la carte reste fluide. */
    const val POINTS_MAX = 5_000

    @Volatile private var attente: TraceSeance? = null

    /**
     * La séance pour Explorer ; null sans tracé (salle, piscine). L'effort d'abord (le pouls en zones de [zonesMax], sinon
     * du plus haut pouls de la séance), l'allure quand la montre n'a pas mesuré le pouls.
     */
    fun de(d: SeanceDetail, titre: String, zonesMax: Int?): TraceSeance? {
        val s = d.seance
        val tr = trace(s.flux)
        if (tr.size < 2) return null
        val zones = Zones.de(d.resume.zonesMax ?: zonesMax, s.poulsMax)
        val (mode, arrets) = listOf(ModeCouleur.Effort, ModeCouleur.Allure).asSequence()
            .map { it to couleurs(s.flux, it, zones) }.firstOrNull { it.second.size >= 2 } ?: (null to emptyList())
        val pas = (tr.size + POINTS_MAX - 1) / POINTS_MAX
        val gardes = if (pas <= 1) tr else tr.filterIndexed { i, _ -> i % pas == 0 || i == tr.size - 1 }
        val sous = listOfNotNull(
            s.distanceM?.takeIf { it >= 100 }?.let { "${Formats.km(it)} km" },
            Formats.duree(s.dureeS),
            s.dPlus?.takeIf { it > 0 }?.let { "+" + Formats.entier(it.toInt()) + " m" },
            when (mode) { ModeCouleur.Effort -> "coloré selon l'effort"; ModeCouleur.Allure -> "coloré selon l'allure"; else -> null },
        ).joinToString(" · ")
        return TraceSeance(s.id, titre, sous, gardes.map { PointGeo(it.lat, it.lon) }, arrets.map { it.fraction to Coloration.hex(it.couleur) }, mode)
    }

    /** Pose la séance que la prochaine ouverture d'Explorer montrera. */
    fun pose(t: TraceSeance) = synchronized(this) { attente = t }

    /** La séance posée, une seule fois (puis plus rien). */
    fun prends(): TraceSeance? = synchronized(this) { attente.also { attente = null } }
}

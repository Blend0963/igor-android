package work.igor.commun.explorer

import kotlin.math.abs

/** Un lieu vu d'ici : sa distance, son cap, son écart à la direction regardée (-180 à gauche … 180 à droite). */
data class LieuVu(val lieu: Lieu, val distanceM: Double, val cap: Double, val ecart: Double)

/**
 * « Autour de moi » (gps-around-*.js) : les lieux proches (900 m), orientés par la boussole du téléphone. Comme le
 * site : la bibliothèque d'igor-geo (places/near, souvent vide : elle n'est plus fabriquée), plus les lieux de Mapbox
 * des tuiles chargées autour (aroundMbxPlaces), plus les arrêts. Ce qui est devant (dans le champ) d'abord, puis le
 * reste, chacun avec sa direction.
 */
object Autour {
    const val RAYON_M = 900
    const val NOMBRE = 150
    /** Le champ « devant vous » : ±35° (comme « devant » chez Igor). */
    const val DEMI_CHAMP = 35.0

    fun vus(lieux: List<Lieu>, ici: PointGeo, regard: Double?): List<LieuVu> = lieux.filter { it.nom.isNotBlank() }.map {
        val cap = Distance.cap(ici, it.position)
        LieuVu(it, Distance.metres(ici, it.position), cap, if (regard == null) 0.0 else Distance.ecart(cap, regard))
    }.sortedWith(compareBy({ regard != null && abs(it.ecart) > DEMI_CHAMP }, { it.distanceM }))

    const val POSITION_INCONNUE = "Position inconnue : touchez le bouton de position (et autorisez-la à Igor)."
    const val RIEN = "Rien de connu à 900 m d'ici."
    const val EN_COURS = "Igor regarde autour de vous…"

    /** Ce que l'écran dit quand il n'a rien à montrer : la position manque, ou rien n'a été trouvé (pas la même chose). */
    fun mot(positionConnue: Boolean, enCours: Boolean, filtre: FiltreAutour): String = when {
        !positionConnue -> POSITION_INCONNUE
        enCours -> EN_COURS
        filtre != FiltreAutour.TOUT -> "Rien de connu à 900 m d'ici pour « ${filtre.nom} »."
        else -> RIEN
    }

    /**
     * Les lieux de plusieurs sources réunis ([sources] dans l'ordre de confiance : igor-geo, Mapbox, les arrêts) : nommés,
     * à [rayon] mètres au plus, du filtre choisi (ou, pour « Tout », des familles allumées), chacun une fois (le même
     * nom à moins de 40 m est le même lieu), les plus proches d'abord, [NOMBRE] au plus.
     */
    fun reunis(sources: List<List<Lieu>>, ici: PointGeo, filtre: FiltreAutour, eteintes: Set<Famille>, rayon: Int = RAYON_M): List<Lieu> {
        val voulues = filtre.sousClassesDemandees()?.toSet()
        val gardes = mutableListOf<Lieu>()
        for (l in sources.flatten()) {
            if (l.nom.isBlank() || Distance.metres(ici, l.position) > rayon) continue
            if (voulues != null) { if (l.sousClasse !in voulues && l.classe !in voulues) continue }
            else if (Genres.de(l).famille in eteintes) continue
            val n = l.nom.trim().lowercase()
            if (gardes.any { it.nom.trim().lowercase() == n && Distance.metres(it.position, l.position) < 40 }) continue
            gardes += l
        }
        return gardes.sortedBy { Distance.metres(ici, it.position) }.take(NOMBRE)
    }

    /** « N », « NE »… (la bande de boussole). */
    fun cardinal(cap: Double): String = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")[(((cap % 360) + 360) % 360 / 45 + 0.5).toInt() % 8]

    /** « devant », « à droite »… d'après l'écart. */
    fun direction(ecart: Double): String = when {
        abs(ecart) <= DEMI_CHAMP -> "devant"
        abs(ecart) >= 145 -> "derrière"
        ecart > 0 -> "à droite"
        else -> "à gauche"
    }
}

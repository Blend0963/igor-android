package work.igor.explorer.ecrans.sport.appli

import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.Borne
import work.igor.explorer.ecrans.carte.LigneCarte
import work.igor.explorer.ecrans.carte.PointCarte

/**
 * Ce que la carte d'Igor Sport montre d'une séance ouverte (croquis 164, planche C), sans Compose ni moteur : le tracé
 * orange, ou, une portion choisie, le tracé pâli et la portion vive par-dessus ; les bornes des kilomètres ; le point de
 * la relecture. Tout va dans la couche SEANCE (MoteurAppliSport).
 */
object DessinSeance {
    /** Le tracé quand une portion est allumée : le même orange, éteint. */
    const val PALE = "#7A4A3A"
    /** La portion allumée. */
    const val VIVE = "#FF5A1F"
    /** Le fond des bornes (la nuit d'Igor Sport), bordé de blanc, le numéro en blanc. */
    const val BORNE = "#0E1726"
    const val ID_RELECTURE = "relecture"
    private const val PREFIXE_BORNE = "borne-"

    fun lignes(id: String, points: List<PointGeo>, portion: List<PointGeo>): List<LigneCarte> = when {
        points.size < 2 -> emptyList()
        portion.size < 2 -> listOf(LigneCarte("seance-$id", points, MoteurAppliSport.COULEUR, 5f, halo = true, couleurHalo = MoteurAppliSport.COULEUR))
        else -> listOf(
            LigneCarte("seance-$id", points, PALE, 4f),
            LigneCarte("seance-$id-portion", portion, VIVE, 7f, halo = true, couleurHalo = VIVE),
        )
    }

    /** Mes autres séances passées par là : au moins le tiers des points de leur aperçu à moins de [PRES_M] du tracé. */
    fun passages(id: String, points: List<PointGeo>, seances: List<work.igor.commun.montre.SeanceResume>): List<work.igor.commun.montre.SeanceResume> {
        if (points.size < 2) return emptyList()
        val repere = points.filterIndexed { i, _ -> i % (points.size / 250).coerceAtLeast(1) == 0 }
        return seances.asSequence().filter { it.id != id && it.apercu.size >= 2 }
            .filter { s -> s.apercu.count { p -> repere.any { work.igor.commun.explorer.Sentiers.distanceM(it, p) < PRES_M } } * 3 >= s.apercu.size }.take(PASSAGES_MAX).toList()
    }
    private const val PRES_M = 200.0
    private const val PASSAGES_MAX = 20

    /** Les autres passages, fins et pâles, sous la séance. */
    fun autres(l: List<work.igor.commun.montre.SeanceResume>): List<LigneCarte> = l.map { LigneCarte("passage-${it.id}", it.apercu, PASSAGE, 2.5f) }
    const val PASSAGE = "#8FA3C8"

    /** Les bornes (une pastille numérotée chacune) et, pendant la relecture, son point. */
    fun points(bornes: List<Borne>, relecture: PointGeo?): List<PointCarte> =
        bornes.map { b -> PointCarte("$PREFIXE_BORNE${b.km}", PointGeo(b.lat, b.lon), BORNE, insigne = "${b.km}", rayonDp = 11f) } +
            listOfNotNull(relecture?.let { PointCarte(ID_RELECTURE, it, MoteurAppliSport.COULEUR, rayonDp = 8f, priorite = 1.0) })

    /** Le kilomètre d'une borne touchée (« borne-3 » → 3) ; null pour tout autre point. */
    fun kmDeBorne(id: String): Int? = id.takeIf { it.startsWith(PREFIXE_BORNE) }?.removePrefix(PREFIXE_BORNE)?.toIntOrNull()?.takeIf { it > 0 }
}

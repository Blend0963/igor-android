package work.igor.explorer.ecrans.etat

import work.igor.commun.explorer.ChoisiSport
import work.igor.commun.explorer.CourseFaite
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.FicheCourse
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SeanceCarte
import work.igor.commun.explorer.SportCourse
import work.igor.commun.explorer.TracesSport
import work.igor.commun.sorties.Sortie
import work.igor.commun.sorties.SportSortie

/** Ce qui est choisi sur la carte Igor Sport (croquis 178, planche B) : un seul à la fois, avec sa feuille et son tracé. */
sealed interface ChoixSport {
    /** L'identifiant de son épingle (celui des tuiles, de mes séances, ou « piste:… »). */
    val id: String
    val famille: FamilleSport
    val depart: PointGeo

    /** Un départ : des tuiles d'igor-geo (touché), ou des Sorties. [precis] : son sport exact est connu, pas seulement sa famille. */
    data class Depart(val d: DepartCourse, val precis: Boolean = true) : ChoixSport {
        override val id get() = d.id
        override val famille get() = d.sport.famille
        override val depart get() = d.depart
    }

    /** Une de mes séances, sur un parcours qui n'est dans aucune base. */
    data class Seance(val seance: SeanceCarte) : ChoixSport {
        override val id get() = MoteurIgorSport.PREFIXE_SEANCE + seance.id
        override val famille get() = seance.famille
        override val depart get() = seance.depart
    }

    /** Une piste de ski ou une remontée ; son épingle est en haut ([haut], sinon le début du tracé : OSM trace une piste de haut en bas). */
    data class UnePiste(val piste: Piste, val haut: PointGeo? = null) : ChoixSport {
        override val id get() = "piste:${piste.id}"
        override val famille get() = FamilleSport.SKI
        override val depart get() = haut ?: piste.traces.maxByOrNull { it.size }?.firstOrNull() ?: PointGeo(0.0, 0.0)
    }
}

/** La famille d'un sport des Sorties : sa couleur sur la carte. */
val SportCourse.famille: FamilleSport get() = when (this) {
    SportCourse.TRAIL, SportCourse.COURSE -> FamilleSport.COURSE
    SportCourse.RANDONNEE -> FamilleSport.RANDO
    SportCourse.VTT -> FamilleSport.VELO
    SportCourse.SKI -> FamilleSport.SKI
    SportCourse.KAYAK -> FamilleSport.KAYAK
}

/** Une sortie touchée dans la page Sorties, choisie sur la carte comme un départ touché ; sa fiche y est lue. */
fun choixDeSortie(o: Sortie, s: SportSortie): ChoixSport.Depart {
    val sport = when (s) {
        SportSortie.RANDONNEE, SportSortie.TREKKING -> SportCourse.RANDONNEE
        SportSortie.TRAIL -> SportCourse.TRAIL
        SportSortie.COURSE -> SportCourse.COURSE
        SportSortie.VTT, SportSortie.VELO -> SportCourse.VTT
        SportSortie.KAYAK -> SportCourse.KAYAK
        SportSortie.SKI_RANDO, SportSortie.SKI_FOND, SportSortie.SKI_STATION -> SportCourse.SKI
    }
    return ChoixSport.Depart(
        DepartCourse(o.id, o.nom, sport, o.distanceKm, o.monteeM?.toDouble(), o.boucle, o.complet, o.depart, o.eloignementKm, o.tempsMin, o.reseau, o.source, o.balise),
        // Le vélo de route et le ski de fond ont leur sport à eux dans les Sorties, pas ici : la famille seule est sûre.
        precis = s != SportSortie.VELO && s != SportSortie.SKI_FOND,
    )
}

/** Ce que la carte montre du choix : son épingle tout de suite, son tracé dès qu'il est lu ([fiche] pour un départ). */
fun ChoixSport.surLaCarte(fiche: FicheCourse?, faites: List<CourseFaite>): ChoisiSport = when (this) {
    is ChoixSport.Depart -> {
        val lue = fiche?.takeIf { it.id == id }
        fun trace(pts: List<PointGeo>) = TracesSport.course(famille, pts, vtt = precis && d.sport == SportCourse.VTT, balise = lue?.balise ?: d.balise)
        ChoisiSport(id, famille, faites.any { it.id == id }, depart, d.nom, lue?.points?.takeIf { it.size >= 2 }?.let(::trace), style = trace(emptyList()))
    }
    is ChoixSport.Seance -> ChoisiSport(id, famille, true, depart, "", seance.trace.takeIf { it.size >= 2 }?.let(TracesSport::seance))
    is ChoixSport.UnePiste -> ChoisiSport(id, famille, false, depart, piste.nom, TracesSport.piste(piste))
}

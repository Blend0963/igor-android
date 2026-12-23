package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.Destination
import work.igor.commun.explorer.Distance
import work.igor.commun.explorer.PointGeo

/** Le bout du trajet que l'on choisit : la ligne du départ ou celle de l'arrivée (croquis 180). */
enum class BoutTrajet { DEPART, ARRIVEE }

/** Où l'on est par rapport au départ du trajet. */
enum class PlaceAuDepart {
    /** Le départ est « Votre position » : le GPS, comme toujours. */
    ICI,
    /** Un autre départ, et l'on y est : le GPS peut partir. */
    PRES,
    /** Un autre départ, ailleurs : le trajet se regarde. */
    LOIN,
    /** Un autre départ, et la position n'est pas connue : le trajet se regarde aussi. */
    INCONNUE,
}

/** Un départ et une arrivée ; départ null : « Votre position », suivie. */
data class BoutsTrajet(val depart: Destination?, val arrivee: Destination)

/** Le trajet qui part d'ailleurs (croquis 180) : quand le GPS peut partir, ce qui est écrit, et l'inversion. Tout est pur. */
object DepartTrajet {
    /** En deçà, on est au départ choisi : « Partir » et le guidage. */
    const val PRES_M = 300.0
    /** En deçà, le départ et l'arrivée sont le même endroit. */
    const val MEME_M = 20.0

    const val VOTRE_POSITION = "Votre position"
    /** Le nom de la position devenue l'arrivée, figée, quand on inverse. */
    const val POSITION_FIGEE = "Votre position du moment"
    const val POINT_CARTE = "Point sur la carte"
    const val MEME_ENDROIT = "Le départ et l'arrivée sont au même endroit : changez l'un des deux."

    fun place(depart: PointGeo?, ici: PointGeo?): PlaceAuDepart = when {
        depart == null -> PlaceAuDepart.ICI
        ici == null -> PlaceAuDepart.INCONNUE
        Distance.metres(depart, ici) < PRES_M -> PlaceAuDepart.PRES
        else -> PlaceAuDepart.LOIN
    }

    /** « Partir » (le guidage) ; sinon « Voir le trajet ». */
    fun peutPartir(p: PlaceAuDepart): Boolean = p == PlaceAuDepart.ICI || p == PlaceAuDepart.PRES

    /** Le compte à rebours et le départ tout seul : seulement depuis sa propre position. */
    fun departAuto(p: PlaceAuDepart): Boolean = p == PlaceAuDepart.ICI

    /** Le cap de la voiture ne vaut que si le trajet part d'elle. */
    fun capUtile(p: PlaceAuDepart): Boolean = p == PlaceAuDepart.ICI

    fun phrase(p: PlaceAuDepart): String? = when (p) {
        PlaceAuDepart.ICI -> null
        PlaceAuDepart.PRES -> "Vous êtes à moins de 300 m du départ."
        PlaceAuDepart.LOIN -> "Vous n'êtes pas à ce départ : le trajet se regarde, sans GPS."
        PlaceAuDepart.INCONNUE -> "Votre position n'est pas connue : le trajet se regarde, sans GPS."
    }

    /** Le même endroit aux deux bouts, sans étape entre eux : rien à calculer. */
    fun memeEndroit(de: PointGeo, vers: Destination): Boolean = vers.etapes.isEmpty() && Distance.metres(de, vers.position) < MEME_M

    /**
     * Le trajet dans l'autre sens, ses étapes aussi. Parti de « Votre position », la position du moment devient
     * l'arrivée, figée ; sans position connue, on ne peut pas (null).
     */
    fun inverse(b: BoutsTrajet, ici: PointGeo?): BoutsTrajet? {
        val nouvelle = b.depart ?: ici?.let { Destination(it, POSITION_FIGEE, emptyList(), emptyList()) } ?: return null
        return BoutsTrajet(
            depart = b.arrivee.copy(etapes = emptyList(), eviter = emptyList()),
            arrivee = nouvelle.copy(etapes = b.arrivee.etapes.asReversed().toList(), eviter = b.arrivee.eviter),
        )
    }
}

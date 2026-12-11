package work.igor.commun.sport

import work.igor.commun.Porte
import work.igor.commun.montre.SeanceDetail

/** Une séance ouverte sur la carte Sport, avec le pouls maximum des réglages (pour les zones). */
data class SortieSport(val detail: SeanceDetail, val zonesMax: Int?)

/**
 * La séance que la page Sport du téléphone ouvre sur la carte Sport : posée juste avant l'ouverture, dans le même
 * processus, et prise une fois par la carte. L'Intent ne porte que l'identifiant ; si la carte renaît sans elle (le
 * processus a été tué), elle relit la séance au site par [SourceSport].
 */
object SortieOuverte {
    @Volatile private var attente: SortieSport? = null

    fun pose(d: SeanceDetail, zonesMax: Int?) = synchronized(this) { attente = SortieSport(d, zonesMax) }

    /** La séance posée si c'est bien [id] (puis plus rien) ; null sinon. */
    fun prends(id: String): SortieSport? = synchronized(this) {
        attente?.takeIf { it.detail.seance.id == id }?.also { attente = null }
    }
}

/**
 * Ce que l'application donne à la carte Sport (module `explorer`, qui ne connaît pas le téléphone) : la porte signée
 * du site et les photos des séances. Branché au démarrage de l'application, comme SourceGeo pour Explorer.
 */
object SourceSport {
    @Volatile var porte: (() -> Porte?)? = null
    @Volatile var photos: (() -> PhotosSeance?)? = null
}

/** Les noms partagés par le téléphone et la carte Sport (le module `explorer` n'est pas toujours là). */
object CarteSportNoms {
    const val ACTIVITE = "work.igor.explorer.SportCarteActivity"
    const val EXTRA_SEANCE = "igor.sport.seance"
    const val EXTRA_PASSAGES = "igor.sport.passages"
}

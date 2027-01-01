package work.igor.commun.reprise

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/*
 * L'encart « Reprendre le trajet ? » et le bandeau « Trajet repris » de l'autoradio, prêts à dessiner (conception du
 * 6 décembre 2026, atelier `architecture/2026-12-06-reprise-trajet.md`). Ici parce que deux modules les dessinent :
 * les écrans de l'autoradio (`voiture-ecrans`) et Explorer quand il est ouvert sur l'autoradio (`explorer-ecrans`),
 * qui ne dépendent l'un de l'autre que par `commun`.
 */

/** Un bouton de l'encart : [reprendre] vrai, le trajet continue le précédent ; faux, c'est un nouveau trajet. */
data class BoutonReprise(val texte: String, val reprendre: Boolean, val principal: Boolean)

data class EncartReprise(
    /** Vrai : la question (deux gros boutons) ; faux : le bandeau de quelques secondes (un bouton pour changer d'avis). */
    val question: Boolean,
    val titre: String,
    val detail: String,
    /** Une petite ligne de plus (ce qui se passera sans réponse) ; vide : rien. */
    val pied: String,
    val boutons: List<BoutonReprise>,
)

/**
 * Le pont, dans le processus, entre la route de l'autoradio (qui décide) et Explorer (qui montre la carte) : la route
 * y pose l'encart du moment et la façon de répondre ; Explorer le dessine par-dessus la carte. Rien ne sort du processus.
 */
object PontReprise {
    private val _encart = MutableStateFlow<EncartReprise?>(null)
    val encart: StateFlow<EncartReprise?> = _encart.asStateFlow()
    @Volatile private var reponse: ((Boolean?) -> Unit)? = null

    /** Posé par la route à chaque seconde ; null : rien à montrer. */
    fun pose(e: EncartReprise?, repond: (Boolean?) -> Unit) {
        reponse = repond
        _encart.value = e
    }

    /** Un bouton touché (vrai : reprendre ; faux : nouveau trajet ; null : la croix). */
    fun repond(reprendre: Boolean?) { reponse?.invoke(reprendre) }
}

package work.igor.commun.montre

import work.igor.connect.contrat.CommandeMusique
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.SorteDemande
import kotlin.math.roundToInt

enum class GesteTrouver { Sonner, Arreter }

/**
 * « Trouver le téléphone » lancé de la montre (M2) : le téléphone sonne fort, même en silencieux, et s'arrête sur
 * l'arrêt de la montre, sur « Arrêter », ou après [DUREE_MS] — toujours. Un arrêt passe même réglage éteint.
 */
object TrouverRegles {
    const val DUREE_MS = 120_000L

    fun geste(sorte: SorteDemande, voulu: Boolean): GesteTrouver? = when (sorte) {
        SorteDemande.TrouverTelephone -> if (voulu) GesteTrouver.Sonner else null
        SorteDemande.TrouverTelephoneFin -> GesteTrouver.Arreter
        else -> null
    }
}

/** Ce que le téléphone fait d'une commande de musique de la montre. */
enum class CommandeLecteur { Lecture, Pause, Bascule, Suivant, Precedent, VolumePlus, VolumeMoins }

/** La musique du téléphone vers la montre (M2), et les commandes de la montre vers le lecteur. Pur. */
object MusiqueRegles {
    /** Au plus un envoi par seconde vers la montre. */
    const val INTERVALLE_MS = 1_000L

    fun commande(action: String?): CommandeLecteur? = when (action) {
        CommandeMusique.BASCULE -> CommandeLecteur.Bascule
        CommandeMusique.LECTURE -> CommandeLecteur.Lecture
        CommandeMusique.PAUSE -> CommandeLecteur.Pause
        CommandeMusique.SUIVANT -> CommandeLecteur.Suivant
        CommandeMusique.PRECEDENT -> CommandeLecteur.Precedent
        CommandeMusique.VOLUME_PLUS -> CommandeLecteur.VolumePlus
        CommandeMusique.VOLUME_MOINS -> CommandeLecteur.VolumeMoins
        else -> null
    }

    /** Ce que lit le lecteur (durées en ms, volume du flux musique et son maximum) → [Musique] (secondes, 0 à 100 %). */
    fun musique(lecture: Boolean, titre: String?, artiste: String?, album: String?, dureeMs: Long?, positionMs: Long?, volume: Int?, volumeMax: Int?): Musique =
        Musique(
            lecture = lecture,
            titre = titre?.trim()?.takeIf { it.isNotEmpty() },
            artiste = artiste?.trim()?.takeIf { it.isNotEmpty() },
            album = album?.trim()?.takeIf { it.isNotEmpty() },
            dureeS = dureeMs?.takeIf { it > 0 }?.let { (it / 1000).toInt() },
            positionS = positionMs?.takeIf { it >= 0 }?.let { (it / 1000).toInt() },
            volume = if (volume != null && volumeMax != null && volumeMax > 0) (100.0 * volume / volumeMax).roundToInt().coerceIn(0, 100) else null,
        )
}

package work.igor.commun.guidage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.guidage.Bandeau

/** Le guidage en cours, en deux mots, pour la notification « Guidage en cours » : où l'on va, et la prochaine manœuvre. */
data class ResumeGuidage(val destination: String, val texte: String)

/**
 * Le guidage qui tourne hors de l'écran d'Explorer (décision du 6 décembre 2026) : le moteur d'Explorer
 * (explorer-ecrans, SessionGuidage) le publie ici tant qu'un guidage est actif ; l'application (module telephone)
 * en fait la notification « Guidage en cours », arrête le guidage par [arreter] (bouton « Arrêter », téléphone sorti
 * de la voiture depuis 3 minutes : [VeilleVoiture]) et garde la position du service permanent tant qu'il tourne.
 * Comme [PontGuidage] : sans dépendance de l'un à l'autre, rien d'Android.
 */
object GuidageEnCours {
    /** Un texte de notification tient sur une ligne : au-delà, il est coupé. */
    const val TEXTE_MAX = 80

    private val _resume = MutableStateFlow<ResumeGuidage?>(null)
    /** Le guidage actif, ou null : aucun guidage. */
    val resume: StateFlow<ResumeGuidage?> = _resume.asStateFlow()

    val actif: Boolean get() = _resume.value != null

    /** Branché par le moteur d'Explorer tant qu'il tourne : arrête le guidage (comme « Arrêter » sur la carte). */
    @Volatile var arrete: (() -> Unit)? = null

    fun publie(r: ResumeGuidage?) { _resume.value = r }

    /** Arrête le guidage s'il y a un moteur ; faux sinon (rien à arrêter). */
    fun arreter(): Boolean {
        val a = arrete ?: return false
        a()
        return true
    }

    /** Le résumé d'un guidage : « 300 m · Tournez à droite », le texte seul sans distance, « Vers … » avant le premier bandeau. */
    fun resume(destination: String, bandeau: Bandeau?): ResumeGuidage {
        val texte = when {
            bandeau == null || bandeau.texte.isBlank() -> if (destination.isBlank()) "Vers la destination" else "Vers $destination"
            bandeau.distance.isBlank() -> bandeau.texte
            else -> "${bandeau.distance} · ${bandeau.texte}"
        }
        return ResumeGuidage(destination, if (texte.length <= TEXTE_MAX) texte else texte.take(TEXTE_MAX - 1).trimEnd() + "…")
    }
}

/**
 * « Le téléphone n'est plus dans la voiture depuis 3 minutes » : le guidage s'arrête. La règle ne vaut qu'après avoir
 * été dans la voiture pendant ce guidage (un guidage à pied, ou dans une voiture inconnue, continue jusqu'à l'arrivée ou
 * « Arrêter »). Revenir dans la voiture remet le compte à zéro ; [remet] oublie tout (un nouveau guidage).
 */
class VeilleVoiture(private val delaiMs: Long = DELAI_MS) {
    private var vueEnVoiture = false
    private var sortieA: Long? = null

    /** Vrai quand le guidage doit s'arrêter. */
    fun regarde(enVoiture: Boolean, maintenant: Long): Boolean {
        if (enVoiture) { vueEnVoiture = true; sortieA = null; return false }
        if (!vueEnVoiture) return false
        val depuis = sortieA ?: maintenant.also { sortieA = it }
        return maintenant - depuis >= delaiMs
    }

    fun remet() { vueEnVoiture = false; sortieA = null }

    companion object {
        const val DELAI_MS = 180_000L
    }
}

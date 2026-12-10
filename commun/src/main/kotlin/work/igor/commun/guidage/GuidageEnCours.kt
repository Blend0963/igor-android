package work.igor.commun.guidage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.explorer.guidage.Bandeau

/**
 * Le guidage en cours, en deux mots, pour la notification « Guidage en cours » : où l'on va, et la prochaine manœuvre ;
 * et la distance qui reste (mètres, null : pas encore connue), pour le plafond du guidage à pied ([VeilleVoiture]).
 */
data class ResumeGuidage(val destination: String, val texte: String, val restantM: Double? = null, val fleche: FlecheGuidage? = null)

/**
 * La manœuvre qui vient, pour la montre (M2) : son pictogramme (`Pictos`), sa distance dite (« 300 m »), la rue,
 * [cle] qui change à chaque nouvelle manœuvre, le rang d'une sortie de rond-point, et [arrivee] : on est arrivé.
 */
data class FlecheGuidage(val picto: String, val distance: String, val rue: String, val cle: String, val rang: Int? = null, val arrivee: Boolean = false)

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
    fun resume(destination: String, bandeau: Bandeau?, restantM: Double? = null): ResumeGuidage {
        val texte = when {
            bandeau == null || bandeau.texte.isBlank() -> if (destination.isBlank()) "Vers la destination" else "Vers $destination"
            bandeau.distance.isBlank() -> bandeau.texte
            else -> "${bandeau.distance} · ${bandeau.texte}"
        }
        // En attente d'un calcul (route déviée) : pas de flèche, la montre garde la précédente.
        val fleche = bandeau?.takeIf { it.sorte != "attente" }?.let { FlecheGuidage(it.picto, it.distance, it.rue, it.cle, it.rang, it.sorte == "arrive") }
        return ResumeGuidage(destination, if (texte.length <= TEXTE_MAX) texte else texte.take(TEXTE_MAX - 1).trimEnd() + "…", restantM, fleche)
    }
}

/**
 * Quand le guidage s'arrête de lui-même, deux règles :
 *
 * - « le téléphone n'est plus dans la voiture depuis 3 minutes » : elle ne vaut qu'après avoir été dans la voiture
 *   pendant ce guidage. Revenir dans la voiture remet le compte à zéro ;
 * - le plafond du guidage hors de la voiture (à pied, ou dans une voiture inconnue) : arrêt après [SANS_PROGRES_MS]
 *   (20 minutes) sans s'être rapproché de la destination d'au moins [PROGRES_M], ou après [PLAFOND_MS] (4 heures) au
 *   plus. Un guidage oublié ne garde pas la position du téléphone indéfiniment. Il ne compte pas tant que le téléphone
 *   a été dans la voiture pendant ce guidage (un bouchon, un long trajet : la première règle suffit).
 *
 * [remet] oublie tout (un nouveau guidage).
 */
class VeilleVoiture(private val delaiMs: Long = DELAI_MS) {
    private var vueEnVoiture = false
    private var sortieA: Long? = null
    private var debut: Long? = null
    private var dernierProgres = 0L
    private var meilleurM: Double? = null

    /** Vrai quand le guidage doit s'arrêter. [restantM] : la distance qui reste jusqu'à la destination, si connue. */
    fun regarde(enVoiture: Boolean, maintenant: Long, restantM: Double? = null): Boolean {
        val d = debut ?: maintenant.also { debut = it; dernierProgres = it }
        if (enVoiture) { vueEnVoiture = true; sortieA = null; return false }
        if (vueEnVoiture) {
            val depuis = sortieA ?: maintenant.also { sortieA = it }
            return maintenant - depuis >= delaiMs
        }
        // Hors de la voiture depuis le début : le plafond.
        if (restantM != null) {
            val m = meilleurM
            if (m == null || restantM <= m - PROGRES_M) { meilleurM = restantM; dernierProgres = maintenant }
        }
        return maintenant - d >= PLAFOND_MS || maintenant - dernierProgres >= SANS_PROGRES_MS
    }

    fun remet() { vueEnVoiture = false; sortieA = null; debut = null; dernierProgres = 0L; meilleurM = null }

    companion object {
        const val DELAI_MS = 180_000L
        /** À pied : 20 minutes sans se rapprocher de la destination arrêtent le guidage. */
        const val SANS_PROGRES_MS = 20 * 60_000L
        /** À pied : 4 heures au plus. */
        const val PLAFOND_MS = 4 * 60 * 60_000L
        /** Se rapprocher d'au moins 50 m compte comme avancer (en dessous, le GPS qui tremble). */
        const val PROGRES_M = 50.0
    }
}

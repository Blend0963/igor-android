package work.igor.commun.horsligne

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import work.igor.commun.SiteException
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * L'état de la maison vu par l'application (conception « application sans la maison », 11 décembre 2026) : un seul
 * pour tout le processus. Les pages qui n'ont pas besoin de la maison continuent ; un bandeau fin le dit, une fois.
 */
enum class EtatMaison {
    /** Le site et Home Assistant répondent. */
    DIRECT,
    /** Le site d'Igor ne répond pas (réseau, site arrêté ou qui redémarre). */
    SITE_INJOIGNABLE,
    /** Le site répond, mais Home Assistant non (502). */
    HA_MUETTE,
}

/** Ce qu'une panne dit de la maison ; null : rien (un refus, une limite, une réponse illisible : la maison répond). */
object CauseMaison {
    fun de(e: Throwable): EtatMaison? = when {
        e is IOException -> EtatMaison.SITE_INJOIGNABLE
        e is SiteException && e.status == 502 -> EtatMaison.HA_MUETTE
        e is SiteException && e.status == 503 -> EtatMaison.SITE_INJOIGNABLE
        else -> null
    }
}

/**
 * L'état unique, le bandeau et le retour. Le bandeau se montre au passage dans un état dégradé (une fois : la même
 * panne répétée ne le remontre pas après qu'on l'a touché), et s'efface au retour. [auRetour] : appelé au passage
 * d'un état dégradé à [EtatMaison.DIRECT] (rechargement, files, relectures), hors du verrou.
 */
class SuiviMaison(private val auRetour: () -> Unit = {}) {
    private val verrou = Any()
    private val _etat = MutableStateFlow(EtatMaison.DIRECT)
    val etat: StateFlow<EtatMaison> = _etat.asStateFlow()
    private val _bandeau = MutableStateFlow(false)
    /** Le bandeau est à montrer. */
    val bandeau: StateFlow<Boolean> = _bandeau.asStateFlow()
    /** Le nombre de retours vus (pour les essais et les journaux). */
    @Volatile var retours = 0
        private set

    /** La maison a répondu (une lecture des états, le flux ouvert, le tableau lu). */
    fun reussi() {
        val retour = synchronized(verrou) {
            val avant = _etat.value
            _etat.value = EtatMaison.DIRECT
            _bandeau.value = false
            (avant != EtatMaison.DIRECT).also { if (it) retours++ }
        }
        if (retour) auRetour()
    }

    /** Une panne : l'état change seulement si elle dit quelque chose de la maison ([CauseMaison]). */
    fun echec(e: Throwable) {
        val cause = CauseMaison.de(e) ?: return
        synchronized(verrou) {
            if (_etat.value == cause) return
            _etat.value = cause
            _bandeau.value = true
        }
    }

    /** Le bandeau touché : caché jusqu'au prochain changement d'état. */
    fun masque() { _bandeau.value = false }

    companion object {
        private val HEURE = DateTimeFormatter.ofPattern("H 'h' mm", Locale.FRENCH)
        private val JOUR = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH)

        /** Le texte du bandeau ; [releve] : l'heure des états montrés (null : inconnue). */
        fun texte(etat: EtatMaison, releve: Long?, zone: ZoneId, maintenant: Long = System.currentTimeMillis()): String? {
            val qui = when (etat) {
                EtatMaison.DIRECT -> return null
                EtatMaison.SITE_INJOIGNABLE -> "Le site d'Igor ne répond pas"
                EtatMaison.HA_MUETTE -> "Home Assistant ne répond pas"
            }
            if (releve == null || releve <= 0) return qui
            val r = Instant.ofEpochMilli(releve).atZone(zone)
            val meme = r.toLocalDate() == Instant.ofEpochMilli(maintenant).atZone(zone).toLocalDate()
            return "$qui · dernier relevé " + (if (meme) "" else "le ${JOUR.format(r)} ") + "à ${HEURE.format(r)}"
        }
    }
}

/**
 * Quand réessayer de lire la maison : 5 s, 15 s, 30 s, 1 min, 2 min, puis toutes les 5 min (jamais de boucle serrée) ;
 * un essai « tout de suite » (réseau revenu, lien repassé en direct) au plus toutes les 5 s.
 */
class ReculMaison(private val paliers: List<Long> = listOf(5_000, 15_000, 30_000, 60_000, 120_000, 300_000), private val ecartImmediatMs: Long = 5_000) {
    private var rang = 0
    private var dernierImmediat: Long? = null

    @Synchronized fun prochain(): Long = paliers[rang.coerceAtMost(paliers.size - 1)].also { rang++ }

    @Synchronized fun remet() { rang = 0 }

    @Synchronized fun essaiImmediat(maintenant: Long): Boolean {
        val d = dernierImmediat
        if (d != null && maintenant - d < ecartImmediatMs) return false
        dernierImmediat = maintenant
        return true
    }
}

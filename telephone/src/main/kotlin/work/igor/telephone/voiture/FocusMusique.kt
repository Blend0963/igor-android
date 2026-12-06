package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager

/**
 * La musique de l'autoradio pendant qu'on parle à Igor (« Parler à Igor », le déroulé des messages) :
 * - le micro écoute : focus AUDIOFOCUS_GAIN_TRANSIENT, la musique se met en pause ;
 * - Igor parle : focus AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK, la musique reprend, le volume baissé (Android 8 et plus
 *   baisse lui-même) ;
 * - la fin : le focus est rendu, la musique revient à son volume d'avant.
 * Le volume système n'est jamais touché : seul le focus audio.
 *
 * Les deux demandes partagent un seul écouteur : pour Android, c'est le même demandeur, et la nouvelle demande remplace
 * l'ancienne dans sa pile (c'est aussi pourquoi l'ancienne n'est jamais rendue après coup : ce serait rendre la nouvelle).
 * De l'écoute à la parole, il faut rendre d'abord : Android garde la perte la plus forte tant que la musique n'a pas
 * repris le focus (une pause resterait une pause au lieu de devenir une baisse) ; la musique le reprend un instant,
 * le temps d'un aller-retour, avant d'être baissée.
 *
 * Une instance par usage (l'écran « Parler », un déroulé) ; la transition est pure ([gestes]), l'AudioManager derrière
 * une [Porte].
 */
internal class FocusMusique(private val porte: Porte) {
    enum class Etat { Aucun, Ecoute, Parole }

    sealed interface Geste {
        data class Demande(val etat: Etat) : Geste
        data object Rend : Geste
    }

    /** Ce que le gestionnaire audio sait faire : demander un focus (vrai : accordé), rendre celui qu'on tient. */
    interface Porte {
        fun demande(e: Etat): Boolean
        fun rend()
    }

    @Volatile var etat: Etat = Etat.Aucun
        private set

    fun ecoute() = passe(Etat.Ecoute)
    fun parole() = passe(Etat.Parole)
    fun aucun() = passe(Etat.Aucun)

    @Synchronized fun passe(vers: Etat) {
        for (g in gestes(etat, vers)) when (g) {
            Geste.Rend -> { runCatching { porte.rend() }; etat = Etat.Aucun }
            is Geste.Demande -> {
                val ok = runCatching { porte.demande(g.etat) }.getOrDefault(false)
                // Refusé (un appel en cours…) ou en panne : rien ne doit rester pris.
                if (ok) etat = g.etat else { runCatching { porte.rend() }; etat = Etat.Aucun }
            }
        }
    }

    /** [bloc] avec le focus rendu à la fin, quelle qu'elle soit (fin normale, erreur, annulation). */
    suspend fun <T> pendant(bloc: suspend FocusMusique.() -> T): T = try { bloc() } finally { aucun() }

    companion object {
        fun gestes(de: Etat, vers: Etat): List<Geste> = when {
            de == vers -> emptyList()
            vers == Etat.Aucun -> listOf(Geste.Rend)
            de == Etat.Ecoute && vers == Etat.Parole -> listOf(Geste.Rend, Geste.Demande(Etat.Parole))
            else -> listOf(Geste.Demande(vers))
        }

        /** Pour l'autoradio : le vrai AudioManager, avec les attributs de la voix d'Igor. */
        fun android(ctx: Context): FocusMusique = FocusMusique(PorteAndroid(ctx.applicationContext))
    }
}

private class PorteAndroid(ctx: Context) : FocusMusique.Porte {
    private val audio = ctx.getSystemService(AudioManager::class.java)
    private val attributs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()
    // Un seul écouteur pour les deux demandes (voir FocusMusique) ; les pertes ne demandent rien : la fin rend tout.
    private val ecouteur = AudioManager.OnAudioFocusChangeListener { }
    private val pause = requete(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
    private val baisse = requete(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
    private var tenue: AudioFocusRequest? = null

    private fun requete(gain: Int) = AudioFocusRequest.Builder(gain).setAudioAttributes(attributs).setOnAudioFocusChangeListener(ecouteur).build()

    override fun demande(e: FocusMusique.Etat): Boolean {
        val r = when (e) { FocusMusique.Etat.Ecoute -> pause; FocusMusique.Etat.Parole -> baisse; FocusMusique.Etat.Aucun -> return true }
        val a = audio ?: return false
        tenue = r
        return a.requestAudioFocus(r) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    override fun rend() {
        val r = tenue ?: return
        tenue = null
        audio?.abandonAudioFocusRequest(r)
    }
}

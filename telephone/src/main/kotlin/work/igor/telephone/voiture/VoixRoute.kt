package work.igor.telephone.voiture

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import work.igor.commun.SiteClient
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.Synthese
import work.igor.telephone.VoixLocale
import work.igor.telephone.joueMp3
import work.igor.voiture.voix.SortieVoix
import work.igor.voiture.voix.VoixGuidage

/**
 * La seule voix de l'autoradio pour la route : les consignes du guidage (`Parole`), le mode dégradé, ce qu'Igor dit de
 * lui-même (`SortieIgor.aDire`) et la réponse de « Parler à Igor ». Par défaut la voix d'Igor : la phrase est demandée
 * au site (`POST /site/app/igor/tts`, le même chemin que la lecture des messages, [MessagesAutoradio]) et jouée depuis
 * la mémoire ; si le site tarde plus de 2,5 s, refuse ou ne répond pas, la synthèse d'Android la dit ([VoixGuidage]).
 * Attributs audio du guidage ; la musique est baissée le temps de la phrase (AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK), puis
 * rendue. [fini] reçoit la clé de chaque phrase dite (abandonnée, ou coupée).
 *
 * Non essayé sur le vrai autoradio : le moteur de synthèse, le lecteur MP3 et la façon dont l'autoradio baisse sa
 * musique varient.
 */
class VoixRoute(
    context: Context,
    client: () -> SiteClient?,
    choix: () -> ChoixVoix,
    surRefus: (RefusVoix?) -> Unit,
    fini: (String) -> Unit,
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(ATTRIBUTS).build()
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var locale: VoixLocale? = null
    private var focusPris = false

    private val sortie = object : SortieVoix {
        override suspend fun joue(mp3: ByteArray): Boolean = joueMp3(mp3, ATTRIBUTS)
        override suspend fun ditAndroid(texte: String) { (locale ?: VoixLocale(app, ATTRIBUTS).also { locale = it }).dit(texte) }
        override fun prend() { if (!focusPris) { focusPris = true; runCatching { audio?.requestAudioFocus(focus) } } }
        override fun rend() { if (focusPris) { focusPris = false; runCatching { audio?.abandonAudioFocusRequest(focus) } } }
    }

    private val voix = VoixGuidage(
        portee,
        // Sans appairage, pas de site : Android parle (nouvel essai dans dix minutes, ou au prochain choix d'Igor).
        synthese = { t -> client()?.let { c -> withContext(Dispatchers.IO) { c.tts(t) } } ?: Synthese.Refus(RefusVoix.RESEAU) },
        sortie = sortie, choix = choix, fini = fini, surRefus = surRefus,
    )

    init {
        // La voix d'Android est préparée d'emblée : elle doit pouvoir prendre le relais sans délai.
        runCatching { locale = VoixLocale(app, ATTRIBUTS) }
    }

    /** Une phrase : dite dès que possible, après celles qui attendent ; [cle] revient par [fini]. */
    fun dit(texte: String, cle: String) = voix.dit(texte, cle, perissable = perissable(cle))

    private val son = work.igor.theme.BipDoux(app, work.igor.commun.explorer.guidage.BipRadar.son(), work.igor.commun.explorer.guidage.BipRadar.FREQUENCE)

    /** Le bip discret d'un radar, la voix coupée ; la musique baisse le temps du son. */
    fun bip() = son.joue()

    /** Tout se tait (l'écran se ferme, Parler à Igor s'ouvre). */
    fun coupe() = voix.coupe()

    /** La voix d'Igor choisie de nouveau : on la redemande au site, même après un refus. */
    fun oublie() = voix.oublie()

    companion object {
        val ATTRIBUTS: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        /** Le guidage et le mode dégradé périment (le virage passe) ; Igor et la réponse de « Parler à Igor », non. */
        fun perissable(cle: String): Boolean = cle.startsWith("guidage:") || cle.startsWith("relais:")
    }
}

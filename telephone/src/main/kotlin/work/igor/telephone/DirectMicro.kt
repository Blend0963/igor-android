package work.igor.telephone

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.DicteeDirecte
import work.igor.commun.EtatDictee
import work.igor.commun.SiteClient
import work.igor.commun.SiteException
import work.igor.commun.VoieDirecte
import work.igor.commun.coeur.NonRegle
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.coeur.ClientDicteeDirecte
import work.igor.commun.coeur.ClientFils

/**
 * Le micro en direct (demande 13) branché sur un micro `AudioRecord` ([RobinetPcm]) : la session s'ouvre au site, les
 * tampons y partent par morceaux de 400 ms, le texte entendu arrive dans [etat]. [termine] rend le texte final (celui
 * du direct, sinon l'enregistrement entier transcrit par `/igor/stt`) ; [annule] n'envoie plus rien et ferme la
 * session. Le micro doit être arrêté avant [termine] (son fil de lecture a alors tout donné).
 *
 * Non essayé avec le vrai site ni le vrai micro : la logique est dans [DicteeDirecte] (essayée sur la JVM).
 */
class DirectMicro private constructor(private val ctx: Context) {
    /** Les envois de cette dictée seulement ; fermée à la fin. */
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val verrou = Mutex()
    private var client: SiteClient? = null
    private var clientLu = false

    /** Le client du site, lu une fois hors du fil principal (la clé de l'appareil est dans le KeyStore). */
    private suspend fun client(): SiteClient? = verrou.withLock {
        if (!clientLu) {
            clientLu = true
            client = withContext(Dispatchers.IO) { runCatching { Site.client(ctx, 60_000) }.getOrNull() }
        }
        client
    }

    private suspend fun porte() = (client() ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")).porte()

    private val voie = object : VoieDirecte {
        override suspend fun ouvre(): String? = client()?.let { ClientDicteeDirecte(it.porte()).ouvre() }
        override suspend fun morceau(id: String, n: Int, pcm: ByteArray) = ClientDicteeDirecte(porte()).morceau(id, n, pcm)
        override suspend fun fin(id: String) = ClientDicteeDirecte(porte()).fin(id)
        override suspend fun annule(id: String) = ClientDicteeDirecte(porte()).annule(id)
    }
    private val dictee = DicteeDirecte(voie, secours = { wav, mime -> transcription(wav, mime) })

    /** L'enregistrement entier : le site, ou Mistral en mode dégradé (le site injoignable). */
    private suspend fun transcription(wav: ByteArray, mime: String): String {
        work.igor.telephone.horsligne.ModeDegrade.transcritSiActif(ctx, wav, mime)?.let { return it }
        return try {
            ClientFils(porte()).stt(wav, mime)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            House.panne(e)
            work.igor.telephone.horsligne.ModeDegrade.transcritSiActif(ctx, wav, mime, sonde = false) ?: throw e
        }
    }
    private var micro: RobinetPcm? = null
    private val robinet: (ShortArray, Int) -> Unit = { s, n -> dictee.nourrit(s, n) }
    @Volatile private var acheve = false
    @Volatile private var annulee = false

    val etat: StateFlow<EtatDictee> get() = dictee.etat

    /**
     * Les tampons de [m] vont au direct, la session s'ouvre (hors du fil principal). À poser AVANT d'ouvrir le micro :
     * le début de la parole n'est pas perdu ; si le micro n'est pas `AudioRecord`, [annule] ensuite.
     */
    fun branche(m: RobinetPcm) {
        micro = m
        m.robinet = robinet
        dictee.demarre(portee)
    }

    private fun debranche() {
        micro?.let { if (it.robinet === robinet) it.robinet = null }
        micro = null
    }

    /** Le texte final ; une erreur du secours est levée (à dire). [voixEntendue] : un direct muet passe au secours. */
    suspend fun termine(voixEntendue: Boolean = false): String = try {
        debranche()
        withContext(Dispatchers.IO) { dictee.termine(voixEntendue) }.also { acheve = true }
    } finally {
        portee.cancel()
        client?.let { Site.keep(ctx, it) }
    }

    /** Rien ne part plus, jamais de secours ; la session du site est fermée sans attendre (seule sinon après 10 s). */
    fun annule() {
        debranche()
        // Le texte final est déjà rendu : la session est close, rien à annuler.
        if (acheve || annulee) return
        annulee = true
        FOND.launch {
            try { dictee.annule() } finally { portee.cancel() }
        }
    }

    companion object {
        /** Ce qui doit partir même quand l'écran s'en va (l'annulation d'une session). */
        private val FOND = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Une dictée en direct ; rien n'est lu ici (le client du site l'est hors du fil principal, au besoin). */
        fun ouvre(ctx: Context): DirectMicro = DirectMicro(ctx.applicationContext)

        /** Le site a dit il y a peu qu'il n'a pas de temps réel : les micros gardent l'enregistrement d'avant (AAC). */
        fun nonRegle(): Boolean = NonRegle.APPAREIL.actif()
    }
}

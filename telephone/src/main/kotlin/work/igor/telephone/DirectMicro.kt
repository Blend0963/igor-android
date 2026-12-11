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
class DirectMicro private constructor(private val ctx: Context, private val client: SiteClient?) {
    /** Les envois de cette dictée seulement ; fermée à la fin. */
    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dictee = DicteeDirecte(
        client?.let { ClientDicteeDirecte(it.porte()) },
        secours = { wav, mime ->
            val c = client ?: throw SiteException(0, "Ce téléphone n'est pas appairé.")
            ClientFils(c.porte()).stt(wav, mime)
        },
    )
    private var micro: RobinetPcm? = null
    private val robinet: (ShortArray, Int) -> Unit = { s, n -> dictee.nourrit(s, n) }

    val etat: StateFlow<EtatDictee> get() = dictee.etat

    /** Les tampons de [m] vont au direct ; la session s'ouvre. */
    fun branche(m: RobinetPcm) {
        micro = m
        m.robinet = robinet
        dictee.demarre(portee)
    }

    private fun debranche() {
        micro?.let { if (it.robinet === robinet) it.robinet = null }
        micro = null
    }

    /** Le texte final ; une erreur du secours est levée (à dire). */
    suspend fun termine(): String = try {
        debranche()
        withContext(Dispatchers.IO) { dictee.termine() }
    } finally {
        portee.cancel()
        client?.let { Site.keep(ctx, it) }
    }

    /** Rien ne part plus ; la session du site est fermée sans attendre (elle se ferme seule après 10 s sinon). */
    fun annule() {
        debranche()
        FOND.launch {
            try { dictee.annule() } finally { portee.cancel() }
        }
    }

    companion object {
        /** Ce qui doit partir même quand l'écran s'en va (l'annulation d'une session). */
        private val FOND = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Une dictée en direct, avec le client du site (null : pas appairé, le secours dira pourquoi). */
        fun ouvre(ctx: Context): DirectMicro = DirectMicro(ctx.applicationContext, Site.client(ctx.applicationContext, 60_000))
    }
}

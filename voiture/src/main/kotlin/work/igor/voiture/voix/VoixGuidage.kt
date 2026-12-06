package work.igor.voiture.voix

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.commun.explorer.guidage.CacheVoix
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.RefusVoix
import work.igor.commun.explorer.guidage.RepliVoix
import work.igor.commun.explorer.guidage.Synthese
import work.igor.commun.explorer.guidage.VoixIgor
import java.util.concurrent.atomic.AtomicInteger

/** Ce qui fait entendre la voix sur l'autoradio (Android dans l'application, une liste dans les essais). */
interface SortieVoix {
    /** Joue le MP3 d'Igor jusqu'au bout ; false : il n'a pas pu être joué (la voix d'Android dira la phrase). */
    suspend fun joue(mp3: ByteArray): Boolean
    /** La voix d'Android dit la phrase, et rend la main quand elle a fini (ou renoncé). Annulée : elle se tait. */
    suspend fun ditAndroid(texte: String)
    /** Une phrase va être dite : la musique baissée (focus audio transitoire). Appelé avant chaque phrase. */
    fun prend() {}
    /** Plus rien à dire : la musique rendue. */
    fun rend() {}
}

/**
 * La voix de la route sur l'autoradio : celle d'Igor (le site rend la phrase en MP3 : `POST /site/app/igor/tts`), sinon
 * celle d'Android, pour que le guidage ne soit jamais muet ni en retard. La même logique que celle du téléphone
 * (`ParleurIgor` d'Explorer), avec les clés que la route attend en retour :
 *
 * - une seule phrase à la fois, dans l'ordre ; [fini] reçoit la clé de chaque phrase, dite, abandonnée ou coupée ;
 * - une phrase [dit] « périssable » (le guidage) qui attend son tour depuis plus de [VoixIgor.PERIMEE_MS] est
 *   abandonnée : le virage est passé ;
 * - la voix d'Igor est attendue [VoixIgor.ATTENTE_MS] au plus ; au-delà, ou si le site refuse (404, 503, 403,
 *   réseau…), Android dit la phrase et le site n'est plus sollicité pendant un temps ([RepliVoix]) ; une réponse
 *   arrivée en retard est gardée pour la prochaine fois ;
 * - les phrases déjà rendues sont gardées ([CacheVoix]) : « Tournez à droite » n'est demandée qu'une fois ;
 * - [surRefus] : pourquoi Android parle à la place d'Igor (null : la voix d'Igor est essayée), pour les réglages.
 *
 * Tout se passe dans [portee] (le fil principal dans l'application).
 */
class VoixGuidage(
    portee: CoroutineScope,
    private val synthese: suspend (String) -> Synthese,
    private val sortie: SortieVoix,
    private val choix: () -> ChoixVoix,
    private val fini: (String) -> Unit,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val surRefus: (RefusVoix?) -> Unit = {},
    private val cache: CacheVoix = CacheVoix(),
) {
    private class Phrase(val texte: String, val cle: String, val demandeeA: Long, val perissable: Boolean)

    private val travail = SupervisorJob(portee.coroutineContext[Job])
    private val moi = CoroutineScope(portee.coroutineContext + travail)
    private val file = Channel<Phrase>(Channel.UNLIMITED)
    private val enAttente = AtomicInteger(0)
    private val repli = RepliVoix(horloge)
    @Volatile private var courante: Job? = null

    init {
        moi.launch {
            for (p in file) {
                enAttente.decrementAndGet()
                val j = moi.launch {
                    try { une(p) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
                }
                courante = j
                j.join()
                courante = null
                runCatching { fini(p.cle) }
                if (enAttente.get() <= 0) runCatching { sortie.rend() }
            }
        }
    }

    /** Une phrase, dite après celles qui attendent ; [perissable] : abandonnée si elle attend trop (le guidage). */
    fun dit(texte: String, cle: String, perissable: Boolean = true) {
        if (texte.isBlank()) { runCatching { fini(cle) }; return }
        enAttente.incrementAndGet()
        if (file.trySend(Phrase(texte, cle, horloge(), perissable)).isFailure) { enAttente.decrementAndGet(); runCatching { fini(cle) } }
    }

    /** Tout se tait : la phrase en cours est coupée, celles qui attendent sont abandonnées (leur clé revient par [fini]). */
    fun coupe() {
        while (true) {
            val p = file.tryReceive().getOrNull() ?: break
            enAttente.decrementAndGet()
            runCatching { fini(p.cle) }
        }
        courante?.cancel()
    }

    /** L'utilisateur choisit de nouveau la voix d'Igor : on la redemande au site, même après un refus. */
    fun oublie() { repli.oublie(); publie() }

    fun ferme() { coupe(); travail.cancel(); file.close() }

    private fun perimee(p: Phrase) = p.perissable && horloge() - p.demandeeA > VoixIgor.PERIMEE_MS

    private suspend fun une(p: Phrase) {
        if (perimee(p)) return
        val mp3 = if (choix() == ChoixVoix.IGOR) sonDIgor(p.texte) else null
        if (perimee(p)) return
        sortie.prend()
        if (mp3 != null) {
            if (sortie.joue(mp3)) return
            // Le son d'Igor n'a pas pu être joué : Android dit la phrase.
            note(RefusVoix.PANNE)
        }
        sortie.ditAndroid(p.texte)
    }

    /** Le MP3 de la phrase par la voix d'Igor (du cache, sinon du site), ou null : à Android de la dire. */
    private suspend fun sonDIgor(phrase: String): ByteArray? {
        val texte = VoixIgor.texte(phrase) ?: return null
        cache.lis(texte)?.let { return it }
        if (!repli.igorPossible()) { publie(); return null }
        val demande = moi.async {
            try { synthese(texte) } catch (e: CancellationException) { throw e } catch (_: Exception) { Synthese.Refus(RefusVoix.RESEAU) }
        }
        val recu = withTimeoutOrNull(VoixIgor.ATTENTE_MS) { demande.await() }
        if (recu == null) {
            note(RefusVoix.LENTE)
            // La réponse en retard : le son est gardé pour la prochaine fois, un refus est retenu.
            moi.launch {
                when (val r = demande.await()) {
                    is Synthese.Audio -> cache.garde(texte, r.mp3)
                    is Synthese.Refus -> note(r.raison)
                }
            }
            return null
        }
        return when (recu) {
            is Synthese.Audio -> { cache.garde(texte, recu.mp3); repli.reussi(); publie(); recu.mp3 }
            is Synthese.Refus -> { note(recu.raison); null }
        }
    }

    private fun note(r: RefusVoix) { repli.note(r); publie() }

    private fun publie() { runCatching { surRefus(if (repli.igorPossible()) null else repli.raison) } }
}

/** Qui parle pour la route, en clair, pour les réglages de l'autoradio : la voix choisie, ou Android et pourquoi. */
object QuiParle {
    fun texte(choix: ChoixVoix, refus: RefusVoix?): String = when {
        choix == ChoixVoix.TELEPHONE -> "La voix d'Android parle."
        refus == null || refus == RefusVoix.PHRASE -> "La voix d'Igor parle ; Android prend le relais si elle tarde."
        else -> "La voix d'Android parle : ${pourquoi(refus)}."
    }

    private fun pourquoi(r: RefusVoix): String = when (r) {
        RefusVoix.SANS_VOIX -> "Igor n'a pas de voix réglée"
        RefusVoix.SITE_ANCIEN -> "mettez Igor à jour pour avoir sa voix"
        RefusVoix.INTERDIT -> "cet autoradio n'a pas droit à la voix d'Igor"
        RefusVoix.RESEAU -> "le site d'Igor ne répond pas, nouvel essai dans dix minutes"
        RefusVoix.LENTE -> "la voix d'Igor tarde, nouvel essai dans deux minutes"
        RefusVoix.TROP -> "trop de phrases demandées à Igor, nouvel essai dans une minute"
        RefusVoix.PANNE, RefusVoix.PHRASE -> "la voix d'Igor est en panne, nouvel essai dans une minute"
    }
}

package work.igor.explorer.ecrans.etat

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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

/** Ce qui joue un MP3 (MediaPlayer dans l'application, une liste dans les essais). */
fun interface Lecteur {
    /** Joue le son jusqu'au bout, puis rend la main ; false : il n'a pas pu être joué (le téléphone dira la phrase). */
    suspend fun joue(mp3: ByteArray): Boolean
    /** Le volume du guidage est-il à zéro ? (« Essayer la voix » le dit.) */
    fun muet(): Boolean = false
}

/**
 * La voix du guidage : celle d'Igor (le site rend la phrase en MP3, [synthese]), et celle du téléphone ([telephone])
 * dès que la première manque, pour que le guidage ne reste jamais muet.
 *
 * - Les phrases attendent leur tour dans une file : jamais deux à la fois. Une phrase qui attend depuis plus de
 *   [VoixIgor.PERIMEE_MS] est abandonnée (le virage est passé).
 * - La voix d'Igor est attendue [VoixIgor.ATTENTE_MS] au plus ; au-delà, ou si le site refuse (404, 503, 403, réseau…),
 *   le téléphone dit la phrase, et le site n'est plus sollicité pendant un temps ([RepliVoix]). Une réponse arrivée en
 *   retard est gardée pour la prochaine fois.
 * - Les phrases déjà rendues sont gardées ([CacheVoix]) : « Tournez à droite » n'est demandée qu'une fois.
 * - [surRefus] : pourquoi le téléphone parle à la place d'Igor (null : la voix d'Igor est essayée), pour l'onglet « Voix ».
 *
 * Tout se passe dans [portee] (le fil principal dans l'application).
 */
class ParleurIgor(
    portee: CoroutineScope,
    private val synthese: suspend (String) -> Synthese,
    private val lecteur: Lecteur,
    private val telephone: Parleur,
    private val choix: () -> ChoixVoix,
    private val horloge: () -> Long = System::currentTimeMillis,
    private val surRefus: (RefusVoix?) -> Unit = {},
    private val cache: CacheVoix = CacheVoix(),
) : Parleur {
    override fun bip() = telephone.bip()

    private class Phrase(val texte: String, val demandeeA: Long, val suite: ((EssaiVoix) -> Unit)?)

    private val travail = SupervisorJob(portee.coroutineContext[Job])
    private val moi = CoroutineScope(portee.coroutineContext + travail)
    private val file = Channel<Phrase>(Channel.UNLIMITED)
    private val repli = RepliVoix(horloge)

    init {
        moi.launch {
            for (p in file) {
                try { une(p) } catch (e: CancellationException) { throw e } catch (e: Exception) { p.suite?.invoke(EssaiVoix.Echec(PANNE)) }
            }
        }
    }

    override fun dis(texte: String) { if (texte.isNotBlank()) file.trySend(Phrase(texte, horloge(), null)) }

    override fun essaie(texte: String, suite: (EssaiVoix) -> Unit) {
        suite(EssaiVoix.Prepare)
        file.trySend(Phrase(texte, horloge(), suite))
    }

    /** L'utilisateur choisit de nouveau « Voix d'Igor » : on la redemande au site, même après un refus. */
    fun oublie() { repli.oublie(); publie() }

    fun ferme() { travail.cancel(); file.close() }

    private fun perimee(p: Phrase) = p.suite == null && horloge() - p.demandeeA > VoixIgor.PERIMEE_MS

    private suspend fun une(p: Phrase) {
        if (perimee(p)) return
        val essai = p.suite != null
        val mp3 = if (choix() == ChoixVoix.IGOR) sonDIgor(p.texte, essai) else null
        if (perimee(p)) return
        if (mp3 != null) {
            if (essai && lecteur.muet()) { p.suite?.invoke(EssaiVoix.Echec(SANS_VOLUME)); return }
            p.suite?.invoke(EssaiVoix.Parle)
            if (lecteur.joue(mp3)) { p.suite?.invoke(EssaiVoix.Dit); return }
            // Le son d'Igor n'a pas pu être joué : le téléphone dit la phrase.
            note(RefusVoix.PANNE)
        }
        auTelephone(p)
    }

    /** Le MP3 de la phrase par la voix d'Igor (du cache, sinon du site), ou null : au téléphone de la dire. */
    private suspend fun sonDIgor(phrase: String, essai: Boolean): ByteArray? {
        val texte = VoixIgor.texte(phrase) ?: return null
        cache.lis(texte)?.let { return it }
        // « Essayer la voix » redemande toujours au site : c'est la question que pose l'utilisateur.
        if (essai) repli.oublie()
        if (!repli.igorPossible()) { publie(); return null }
        val demande = moi.async {
            try { synthese(texte) } catch (e: CancellationException) { throw e } catch (e: Exception) { Synthese.Refus(RefusVoix.RESEAU) }
        }
        val recu = withTimeoutOrNull(if (essai) ATTENTE_ESSAI_MS else VoixIgor.ATTENTE_MS) { demande.await() }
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

    private fun publie() { surRefus(if (repli.igorPossible()) null else repli.raison) }

    /** La voix du téléphone dit la phrase ; on attend qu'elle ait fini (ou renoncé) avant la suivante. */
    private suspend fun auTelephone(p: Phrase) {
        val fini = CompletableDeferred<Unit>()
        telephone.essaie(p.texte) { e ->
            p.suite?.invoke(e)
            if (e is EssaiVoix.Dit || e is EssaiVoix.Echec) fini.complete(Unit)
        }
        withTimeoutOrNull(TELEPHONE_MS) { fini.await() }
    }

    companion object {
        /** « Essayer la voix » n'est pas pressé : on laisse au site le temps de répondre. */
        const val ATTENTE_ESSAI_MS = 8_000L
        /** Si la voix du téléphone ne dit jamais qu'elle a fini, la file reprend quand même. */
        const val TELEPHONE_MS = 20_000L
        const val SANS_VOLUME = "Le volume « multimédia » est à zéro : montez-le pour entendre la voix."
        const val PANNE = "La voix n'a pas pu dire la phrase."
    }
}

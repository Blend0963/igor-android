package work.igor.telephone

import android.content.Context
import work.igor.voiture.ecrans.parler.ChoixMicro
import work.igor.voiture.ecrans.parler.Lecteur
import work.igor.voiture.ecrans.parler.MethodeMicro
import work.igor.voiture.ecrans.parler.ReglageMicro

/**
 * La voix sur l'autoradio, selon Réglages → Igor → « Micro de Parler à Igor » : les méthodes dans l'ordre du réglage
 * ([ChoixMicro.lecteurs] : `AudioRecord` d'abord en automatique, `MediaRecorder` s'il ne s'ouvre pas), chacune sur les
 * sources du réglage ([ChoixMicro.sources]), avec le remplacement d'une source muette. [media] sert aussi à l'écoute d'un
 * morceau (AAC), et s'arrête avec le reste.
 */
class EnregistreurAutoradio(context: Context) : EnregistreurVoix, RobinetPcm {
    private val pcm = EnregistreurPcm(context)
    val media = Recorder(context)
    @Volatile private var actif: EnregistreurVoix = pcm
    /** Les refus des méthodes qui ne se sont pas ouvertes. */
    private var refusAvant: List<Pair<Int, String>> = emptyList()
    private var refusTout = false

    /** L'oreille de la musique, posée avant [start] : seul `AudioRecord` la nourrit (pas `MediaRecorder`). */
    var oreille: OreilleMusique?
        get() = pcm.oreille
        set(v) { pcm.oreille = v }

    /** Le micro en direct (demande 13), posé avant ou après [start] : seul `AudioRecord` le nourrit. */
    override var robinet: ((ShortArray, Int) -> Unit)?
        get() = pcm.robinet
        set(v) { pcm.robinet = v }

    /** L'écoute passe par `AudioRecord` : le micro en direct peut suivre (sinon, l'enregistrement entier à la fin). */
    val direct: Boolean get() = actif === pcm && pcm.recording

    /** L'écoute passe par `AudioRecord` : l'oreille entend (sinon, `MediaRecorder` a pris la main : rien à analyser). */
    val analysable: Boolean get() = actif === pcm && pcm.recording

    /** La méthode du réglage, prise par [start]. */
    var methode: MethodeMicro = MethodeMicro.Automatique

    /** L'écoute au réglage [r] de l'autoradio. */
    fun start(r: ReglageMicro, onLimit: () -> Unit) {
        methode = r.methode
        start(ChoixMicro.sources(r.source), onLimit = onLimit)
    }

    @Synchronized override fun start(sources: List<Int>, maxMs: Int, onLimit: () -> Unit) {
        stopQuietly()
        refusAvant = emptyList()
        refusTout = false
        var erreur: Exception? = null
        for (l in ChoixMicro.lecteurs(methode)) {
            val e: EnregistreurVoix = if (l == Lecteur.AudioRecord) pcm else media
            try {
                e.start(sources, maxMs, onLimit)
                actif = e
                return
            } catch (x: Exception) {
                erreur = x
                val court = if (l == Lecteur.AudioRecord) "AR" else "MR"
                refusAvant = refusAvant + e.refusees.map { (s, raison) -> s to "$court : $raison" }
            }
        }
        // Tout a échoué : les raisons sont déjà toutes dans refusAvant (pas en double).
        actif = pcm
        refusTout = true
        throw erreur ?: IllegalStateException("aucun micro")
    }

    override val recording: Boolean get() = actif.recording
    override val source: Int? get() = actif.source
    override val refusees: List<Pair<Int, String>> get() = if (refusTout) refusAvant else refusAvant + actif.refusees
    override val derniere: Int get() = actif.derniere
    override val plusForte: Int get() = actif.plusForte
    override val lecteur: Lecteur get() = actif.lecteur
    override val frequence: Int? get() = actif.frequence
    override val mime: String get() = actif.mime

    @Synchronized override fun amplitude(): Int = actif.amplitude()
    @Synchronized override fun stop(): ByteArray? = actif.stop()
    @Synchronized override fun stopQuietly() {
        pcm.stopQuietly()
        media.stopQuietly()
    }
}

package work.igor.telephone.coeur

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.EtatDictee
import work.igor.commun.Silence
import work.igor.commun.SiteException
import work.igor.voiture.ecrans.parler.MethodeMicro
import work.igor.commun.coeur.ClientFils
import work.igor.telephone.DirectMicro
import work.igor.telephone.EnregistreurAutoradio
import work.igor.telephone.Micro
import work.igor.telephone.Recorder
import work.igor.telephone.mouvementsReduits
import work.igor.telephone.voiture.FocusMusique

/*
 * La dictée du fil et des notes (demande 13) : le micro reste ouvert tant qu'on parle, l'onde suit la voix et le texte
 * s'écrit en direct. Elle s'arrête au toucher de « Fini », après 3 s de calme après la voix, ou au bout de 2 min
 * ([Silence.dictee]) ; rien entendu en 8 s : « Je n'ai rien entendu ». `AudioRecord` d'abord (le direct en a besoin),
 * `MediaRecorder` en secours (l'onde, puis l'enregistrement entier transcrit à la fin). Le texte va dans la saisie :
 * rien n'est envoyé tout seul.
 *
 * Non essayé sur un vrai téléphone : le micro et le site réels ne le sont pas ici.
 */

/** Ce que l'écran montre de la dictée : son état, le niveau du micro, les mouvements réduits. */
data class VueDictee(val etat: EtatDictee, val niveau: Float = 0f, val reduit: Boolean = false) {
    /** Ce qui est compris jusqu'ici (gardé pendant la transcription). */
    val texte: String get() = when (etat) { is EtatDictee.Ecoute -> etat.texte; is EtatDictee.Transcrit -> etat.texte; else -> "" }
    val sur: String get() = (etat as? EtatDictee.Ecoute)?.sur ?: ""
    /** La parole est finie : le texte final arrive (« Fini » ne répond plus). */
    val transcrit: Boolean get() = etat !is EtatDictee.Ecoute
}

/** Comment finit une dictée. */
sealed interface IssueDictee {
    data class Texte(val texte: String) : IssueDictee
    data object Rien : IssueDictee
    /** [passagere] : une panne qui passera (réseau, site pas prêt), pas un refus durable. */
    data class Erreur(val message: String, val passagere: Boolean = false) : IssueDictee
    data object Annulee : IssueDictee
}

/** Une panne qui passera (réseau, 429, site pas prêt), et non un refus durable. */
internal fun Throwable.passagere(): Boolean = this is java.io.IOException || (this is SiteException && (status == 0 || status == 429 || status >= 500))

class DicteeMicro(private val ctx: Context) {
    private val _etat = MutableStateFlow<EtatDictee?>(null)
    /** null : pas de dictée en cours. */
    val etat: StateFlow<EtatDictee?> = _etat.asStateFlow()
    @Volatile private var fini = false
    @Volatile private var annulee = false
    /** Le travail de la dictée en cours : « Annuler » l'arrête net (rien ne part, pas même le secours). */
    @Volatile private var travail: Job? = null

    /** « Fini » : le texte final arrive. */
    fun fini() { fini = true }
    /** « Annuler » (ou le retour, ou l'écran caché) : rien n'est gardé ni envoyé ; la dictée s'arrête aussitôt. */
    fun annule() {
        annulee = true
        travail?.cancel()
    }

    /** La musique du téléphone se tait pendant l'écoute, puis reprend. */
    private val musique by lazy { FocusMusique.android(ctx) }

    /** Écoute jusqu'au bout ; la permission du micro est déjà accordée. Annulée, lève une CancellationException. */
    suspend fun dicte(): IssueDictee {
        fini = false
        annulee = false
        travail = currentCoroutineContext()[Job]
        val micro = EnregistreurAutoradio(ctx.applicationContext)
        // Le site a dit il y a peu qu'il n'a pas de temps réel : l'enregistrement d'avant (AAC, plus léger que le WAV).
        val sansDirect = DirectMicro.nonRegle()
        if (sansDirect) micro.methode = MethodeMicro.MediaRecorder
        var direct = if (sansDirect) null else runCatching { DirectMicro.ouvre(ctx) }.getOrNull()
        try {
            musique.ecoute()
            // Le robinet avant le micro : le début de la parole n'est pas perdu.
            direct?.branche(micro)
            try {
                withContext(Dispatchers.IO) { micro.start(Micro.sources(autoradio = false), DUREE_MAX_MS) { fini = true } }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return IssueDictee.Erreur("Aucun micro disponible.")
            }
            // MediaRecorder a pris la main : pas de direct, l'onde seule puis l'enregistrement entier.
            if (direct != null && !micro.direct) { direct.annule(); direct = null }
            _etat.value = EtatDictee.Ecoute(direct = direct != null)
            return coroutineScope {
                val d = direct
                val suivi = d?.let { launch { it.etat.collect { e -> if (e is EtatDictee.Ecoute) _etat.value = e } } }
                try { ecoute(micro, d) } finally { suivi?.cancel() }
            }
        } finally {
            musique.aucun()
            // Toujours : le micro fermé, la session fermée si elle n'a pas rendu son texte (sans effet sinon).
            withContext(NonCancellable + Dispatchers.IO) { micro.stopQuietly() }
            direct?.annule()
            _etat.value = null
            travail = null
        }
    }

    private suspend fun ecoute(micro: EnregistreurAutoradio, direct: DirectMicro?): IssueDictee {
        val silence = Silence.dictee()
        val t0 = SystemClock.elapsedRealtime()
        while (micro.recording && !fini && !annulee) {
            delay(100)
            val a = withContext(Dispatchers.IO) { micro.amplitude() }
            when (silence.feed(a, SystemClock.elapsedRealtime() - t0)) {
                Silence.Verdict.Go -> {}
                Silence.Verdict.Done -> fini = true
                Silence.Verdict.Nothing -> return IssueDictee.Rien
            }
        }
        if (annulee) return IssueDictee.Annulee
        musique.aucun()
        _etat.value = EtatDictee.Transcrit((_etat.value as? EtatDictee.Ecoute)?.texte ?: "")
        if (direct != null) {
            // Le fil de lecture s'arrête : tout ce qu'il a lu est passé au direct.
            withContext(Dispatchers.IO) { micro.stopQuietly() }
            return try {
                direct.termine(silence.entendu).let { if (annulee) IssueDictee.Annulee else if (it.isBlank()) IssueDictee.Rien else IssueDictee.Texte(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                IssueDictee.Erreur(e.enMots(), e.passagere())
            }
        }
        val audio = withContext(Dispatchers.IO) { micro.stop() } ?: return IssueDictee.Rien
        return appelCoeur(ctx, 60_000) { c -> ClientFils(c.porte(), c.porteFlux()).stt(audio, micro.mime) }
            .fold({ if (annulee) IssueDictee.Annulee else if (it.isBlank()) IssueDictee.Rien else IssueDictee.Texte(it) }, { IssueDictee.Erreur(it.enMots(), it.passagere()) })
    }

    companion object {
        /** 2 min de dictée, et un peu de marge pour la fin de [Silence.dictee]. */
        const val DUREE_MAX_MS = 125_000
    }
}

/** L'écran caché (autre application, veille) : la dictée s'arrête, rien n'est gardé ni envoyé. */
@Composable
fun AnnuleDicteeAuStop(d: DicteeMicro) {
    val cycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(cycle, d) {
        val o = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) d.annule() }
        cycle.addObserver(o)
        onDispose { cycle.removeObserver(o) }
    }
}

/** Ce que l'écran montre de [d] : null hors dictée ; l'onde suit le niveau du micro ([Recorder.level]). */
@Composable
fun rememberVueDictee(d: DicteeMicro): VueDictee? {
    val ctx = LocalContext.current
    val etat by d.etat.collectAsState()
    val niveau by Recorder.level.collectAsState()
    val reduit = remember { mouvementsReduits(ctx) }
    return etat?.let { VueDictee(it, niveau.level, reduit) }
}

/**
 * Le micro de la dictée : accordé, [onAccorde] tout de suite ; sinon la permission est demandée d'abord (la dictée du fil
 * ne la demandait pas : « Aucun micro disponible »). Rend la fonction à appeler au toucher du micro.
 */
@Composable
fun rememberPermissionMicro(onAccorde: () -> Unit, onRefuse: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val demande = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) onAccorde() else onRefuse() }
    return {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onAccorde()
        else demande.launch(Manifest.permission.RECORD_AUDIO)
    }
}

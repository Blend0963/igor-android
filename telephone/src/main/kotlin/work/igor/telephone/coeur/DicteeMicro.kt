package work.igor.telephone.coeur

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import work.igor.commun.EtatDictee
import work.igor.commun.Silence
import work.igor.commun.coeur.ClientFils
import work.igor.telephone.DirectMicro
import work.igor.telephone.EnregistreurAutoradio
import work.igor.telephone.Micro
import work.igor.telephone.Recorder
import work.igor.telephone.mouvementsReduits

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
    data class Erreur(val message: String) : IssueDictee
    data object Annulee : IssueDictee
}

class DicteeMicro(private val ctx: Context) {
    private val _etat = MutableStateFlow<EtatDictee?>(null)
    /** null : pas de dictée en cours. */
    val etat: StateFlow<EtatDictee?> = _etat.asStateFlow()
    @Volatile private var fini = false
    @Volatile private var annulee = false

    /** « Fini » : le texte final arrive. */
    fun fini() { fini = true }
    /** « Annuler » : rien n'est gardé ni envoyé. */
    fun annule() { annulee = true }

    /** Écoute jusqu'au bout ; la permission du micro est déjà accordée. */
    suspend fun dicte(): IssueDictee {
        fini = false
        annulee = false
        val micro = EnregistreurAutoradio(ctx.applicationContext)
        try {
            withContext(Dispatchers.IO) { micro.start(Micro.sources(autoradio = false), DUREE_MAX_MS) { fini = true } }
        } catch (e: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) { micro.stopQuietly() }
            throw e
        } catch (_: Exception) {
            return IssueDictee.Erreur("Aucun micro disponible.")
        }
        val direct = if (micro.direct) DirectMicro.ouvre(ctx).also { it.branche(micro) } else null
        _etat.value = EtatDictee.Ecoute(direct = direct != null)
        var garde = false
        try {
            return coroutineScope {
                val suivi = direct?.let { d -> launch { d.etat.collect { if (it is EtatDictee.Ecoute) _etat.value = it } } }
                try { ecoute(micro, direct).also { garde = true } } finally { suivi?.cancel() }
            }
        } finally {
            if (!garde) {
                withContext(NonCancellable + Dispatchers.IO) { micro.stopQuietly() }
                direct?.annule()
            }
            _etat.value = null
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
                Silence.Verdict.Nothing -> { fermeSansRien(micro, direct); return IssueDictee.Rien }
            }
        }
        if (annulee) { fermeSansRien(micro, direct); return IssueDictee.Annulee }
        _etat.value = EtatDictee.Transcrit((_etat.value as? EtatDictee.Ecoute)?.texte ?: "")
        if (direct != null) {
            // Le fil de lecture s'arrête : tout ce qu'il a lu est passé au direct.
            withContext(Dispatchers.IO) { micro.stopQuietly() }
            return try {
                direct.termine().let { if (annulee) IssueDictee.Annulee else if (it.isBlank()) IssueDictee.Rien else IssueDictee.Texte(it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                IssueDictee.Erreur(e.enMots())
            }
        }
        val audio = withContext(Dispatchers.IO) { micro.stop() } ?: return IssueDictee.Rien
        return appelCoeur(ctx, 60_000) { c -> ClientFils(c.porte(), c.porteFlux()).stt(audio, micro.mime) }
            .fold({ if (annulee) IssueDictee.Annulee else if (it.isBlank()) IssueDictee.Rien else IssueDictee.Texte(it) }, { IssueDictee.Erreur(it.enMots()) })
    }

    private suspend fun fermeSansRien(micro: EnregistreurAutoradio, direct: DirectMicro?) {
        withContext(Dispatchers.IO) { micro.stopQuietly() }
        direct?.annule()
    }

    companion object {
        /** 2 min de dictée, et un peu de marge pour la fin de [Silence.dictee]. */
        const val DUREE_MAX_MS = 125_000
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

package work.igor.commun

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/*
 * Le micro en direct (demande 13, conception du 11 décembre 2026) : pendant qu'on parle, le son part au site par
 * morceaux d'environ 400 ms ; le site les passe à la transcription en temps réel et rend, à chaque morceau, tout le
 * texte entendu jusqu'ici. Si le direct n'est pas réglé, ou échoue en route, tout l'enregistrement part à la fin à la
 * transcription ordinaire (`/igor/stt`) : on ne perd jamais une dictée. Rien d'Android ici.
 */

/** Ce que le site a entendu jusqu'ici : [texte] entier, [sur] la partie déjà confirmée (un préfixe en général). */
data class TexteDirect(val texte: String, val sur: String)

/** Les appels du direct au site ([work.igor.commun.coeur.ClientDicteeDirecte]). */
interface VoieDirecte {
    /** Ouvre une session ; null : pas de temps réel (pas réglé, limite, refus), le secours servira, sans rien dire. */
    suspend fun ouvre(): String?
    /** Le morceau n° [n] (0, 1, 2…) : du PCM brut ; une erreur lève une exception. */
    suspend fun morceau(id: String, n: Int, pcm: ByteArray): TexteDirect
    /** La fin : le texte final ; une erreur lève une exception. */
    suspend fun fin(id: String): String
    suspend fun annule(id: String)
}

/** Ce que montre la dictée. */
sealed interface EtatDictee {
    /** On parle : [texte] tout ce qui est entendu (provisoire), [sur] la partie confirmée ; [direct] faux : l'onde seule. */
    data class Ecoute(val texte: String = "", val sur: String = "", val direct: Boolean = true) : EtatDictee
    /** La parole est finie : le texte final arrive ; [texte] : ce qui était compris jusque-là. */
    data class Transcrit(val texte: String = "") : EtatDictee
    data class Pret(val texte: String) : EtatDictee
    data object Annulee : EtatDictee
}

/**
 * Une dictée : [nourrit] reçoit le PCM 16 kHz mono 16 bits du micro (depuis le fil de lecture), [demarre] ouvre la
 * session et envoie les morceaux un par un, dans l'ordre, jamais deux à la fois ; [termine] rend le texte final (celui
 * du direct, sinon celui du [secours], appelé une seule fois avec tout l'audio en WAV) ; [annule] n'envoie plus rien.
 * [voie] null : pas de direct du tout, l'onde seule puis le secours.
 */
class DicteeDirecte(
    private val voie: VoieDirecte?,
    private val secours: suspend (ByteArray, String) -> String,
    private val morceauOctets: Int = MORCEAU,
) {
    private val _etat = MutableStateFlow<EtatDictee>(EtatDictee.Ecoute(direct = voie != null))
    val etat: StateFlow<EtatDictee> = _etat.asStateFlow()

    /** Tout l'audio (pour le secours) et ce qui attend de faire un morceau ; gardés sous le verrou de l'objet. */
    private val tout = ByteArrayOutputStream()
    private var reste = ByteArray(0)
    private val morceaux = Channel<ByteArray>(Channel.UNLIMITED)
    @Volatile private var repli = voie == null
    /** Le site a dit « trop » (413) : plus rien ne part, mais la fin du direct sert encore. */
    @Volatile private var plein = false
    @Volatile private var finie = false
    @Volatile private var id: String? = null
    private var envoi: Job? = null
    /** Le dernier texte du direct, si sa fin ne rend rien. */
    @Volatile private var dernier = ""

    /** Ouvre la session et envoie les morceaux au fil de l'eau, dans [scope]. */
    fun demarre(scope: CoroutineScope) {
        val v = voie ?: return
        if (envoi != null) return
        envoi = scope.launch {
            val i = try { v.ouvre() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (i == null) { bascule(); return@launch }
            id = i
            var n = 0
            for (m in morceaux) {
                if (repli || plein) continue
                try {
                    // Une réponse perdue en route (réseau) : le même morceau est rejoué une fois ; le site le reconnaît
                    // (même numéro, même taille) et ne le transcrit pas deux fois.
                    val t = try { v.morceau(i, n, m) } catch (_: IOException) { v.morceau(i, n, m) }
                    montre(t)
                    n++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: SiteException) {
                    // Trop long (413, au-delà de 3 min) : la session reste ouverte, plus rien n'y part, la fin rend le
                    // texte déjà entendu. Tout autre refus (502, 400, 404…) : le secours, avec tout l'audio.
                    if (e.status == 413) plein = true else bascule()
                } catch (_: Exception) {
                    bascule()
                }
            }
        }
    }

    /** Des échantillons du micro ([n] premiers de [s]) ; appelé depuis le fil de lecture. */
    fun nourrit(s: ShortArray, n: Int = s.size) {
        val k = n.coerceIn(0, s.size)
        if (k == 0) return
        val b = ByteBuffer.allocate(k * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (j in 0 until k) b.putShort(s[j])
        val octets = b.array()
        synchronized(this) {
            if (finie) return
            tout.write(octets)
            if (repli || plein) return
            var r = reste + octets
            while (r.size >= morceauOctets) {
                morceaux.trySend(r.copyOfRange(0, morceauOctets))
                r = r.copyOfRange(morceauOctets, r.size)
            }
            reste = r
        }
    }

    /**
     * La parole est finie (« Fini », le calme, la durée) : le dernier morceau part, puis le texte final ; le secours si
     * le direct a échoué. Une erreur du secours est levée (le texte n'a pas pu être lu).
     */
    suspend fun termine(): String {
        val fin = synchronized(this) { finie = true; reste.also { reste = ByteArray(0) } }
        if (!repli && !plein && fin.isNotEmpty()) morceaux.trySend(fin)
        morceaux.close()
        (_etat.value as? EtatDictee.Ecoute)?.let { _etat.value = EtatDictee.Transcrit(it.texte) }
        envoi?.join()
        val i = id
        val v = voie
        val direct = if (!repli && i != null && v != null) {
            // La fin perdue en route (réseau) est relancée une fois : le site rend la même réponse.
            try {
                (try { v.fin(i) } catch (_: IOException) { v.fin(i) }).ifBlank { dernier }
            } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        } else null
        val texte = direct ?: run {
            val audio = synchronized(this) { tout.toByteArray() }
            if (audio.isEmpty()) "" else secours(wav(audio), MIME)
        }
        _etat.value = EtatDictee.Pret(texte)
        return texte
    }

    /** « Annuler » (ou rien entendu, ou l'écran quitté) : plus rien ne part ; la session du site est fermée. */
    suspend fun annule() {
        synchronized(this) { finie = true; repli = true; reste = ByteArray(0) }
        morceaux.close()
        envoi?.cancel()
        _etat.value = EtatDictee.Annulee
        val i = id ?: return
        try { voie?.annule(i) } catch (e: CancellationException) { throw e } catch (_: Exception) {}
    }

    /** Le direct est perdu : l'onde seule ; ce qui a été compris reste montré, le secours donnera le texte. */
    private fun bascule() {
        synchronized(this) { repli = true; reste = ByteArray(0) }
        val e = _etat.value as? EtatDictee.Ecoute ?: return
        _etat.value = e.copy(direct = false)
    }

    /** Le texte entendu remplace le précédent (jamais ajouté) ; la partie confirmée ne recule jamais. */
    private fun montre(t: TexteDirect) {
        val e = _etat.value as? EtatDictee.Ecoute ?: return
        val sur = if (t.sur.length >= e.sur.length && t.texte.startsWith(t.sur)) t.sur else e.sur
        val texte = when {
            t.texte.startsWith(sur) -> t.texte
            t.texte.length > sur.length -> sur + t.texte.substring(sur.length)
            else -> sur
        }
        dernier = texte
        _etat.value = e.copy(texte = texte, sur = sur)
    }

    companion object {
        /** 400 ms de PCM 16 kHz mono 16 bits. */
        const val MORCEAU = 12_800
        const val FREQUENCE = 16_000
        const val ENTETE_WAV = 44
        const val MIME = "audio/wav"

        /** Le PCM en WAV 16 kHz mono 16 bits, pour la transcription ordinaire. */
        fun wav(pcm: ByteArray): ByteArray {
            val b = ByteBuffer.allocate(ENTETE_WAV + pcm.size).order(ByteOrder.LITTLE_ENDIAN)
            b.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + pcm.size).put("WAVE".toByteArray(Charsets.US_ASCII))
            b.put("fmt ".toByteArray(Charsets.US_ASCII)).putInt(16).putShort(1).putShort(1).putInt(FREQUENCE).putInt(FREQUENCE * 2)
                .putShort(2).putShort(16)
            b.put("data".toByteArray(Charsets.US_ASCII)).putInt(pcm.size)
            b.put(pcm)
            return b.array()
        }
    }
}

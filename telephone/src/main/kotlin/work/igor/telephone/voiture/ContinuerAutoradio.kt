package work.igor.telephone.voiture

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import work.igor.telephone.musique.EnceinteAppareil
import work.igor.voiture.ecrans.musique.ArriveeMusique
import work.igor.voiture.ecrans.musique.PasArrivee
import work.igor.voiture.ecrans.musique.imageMusique
import work.igor.voiture.musique.ArriveeAutoradio
import work.igor.voiture.musique.ClientPartout
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.GesteArrivee
import work.igor.voiture.musique.ReponseMusique
import work.igor.voiture.musique.SuiteMusique
import work.igor.voiture.musique.aDire

/**
 * La musique retrouvée en montant : l'autoradio regarde, dans les premières minutes d'un trajet, si elle joue ailleurs, et la
 * propose ou la prend (réglage de la maison). Les décisions sont dans [ArriveeAutoradio] ; hors de ce moment, rien n'est lu.
 * [enceinte] ne se crée qu'à l'usage. Fil principal.
 */
internal class ContinuerAutoradio(
    ctx: Context, val partout: ClientPartout, private val portee: CoroutineScope, private val enceinte: () -> EnceinteAppareil,
    /** L'autoradio est en ligne et son enceinte écoute. */
    private val connecte: () -> Boolean,
    /** L'écran est là et rien d'autre n'y pose de question. */
    private val visible: () -> Boolean,
) {
    private val prefs = ctx.getSharedPreferences("musique-arrivee", Context.MODE_PRIVATE)
    // L'heure compte depuis le démarrage de l'appareil : plus grande que maintenant, elle date d'avant un redémarrage.
    private val regles = ArriveeAutoradio(prefs.getLong(CLE, -1).takeIf { it in 0..maintenant() })
    private var garde: Long? = null
    private val _carte = MutableStateFlow<ArriveeMusique?>(null)
    val carte: StateFlow<ArriveeMusique?> = _carte.asStateFlow()
    private var travail: Job? = null
    private var geste: Job? = null

    fun demarre() {
        if (travail?.isActive == true) return
        travail = portee.launch {
            while (true) {
                if (geste?.isActive != true) tour()
                delay(TOUR_MS)
            }
        }
    }

    /** L'appareil est oublié. */
    fun arrete() { travail?.cancel(); travail = null; geste?.cancel(); geste = null; _carte.value = null }

    private suspend fun tour() {
        if (regles.tic(connecte(), maintenant())) {
            val v = if (connecte()) (partout.vue() as? ReponseMusique.Ok)?.valeur else null
            // « Continuer ici » touché pendant la lecture : c'est lui qui compte.
            if (geste?.isActive == true) return
            // La carte attend l'écran et la question « Reprendre le trajet » ; la prise automatique, non.
            if (v?.suite != SuiteMusique.Proposer || _carte.value != null || visible()) when (val g = regles.lu(v, maintenant())) {
                is GesteArrivee.Propose -> propose(g.e)
                is GesteArrivee.Prend -> geste = portee.launch { prend(g.e, geste = false) }
                GesteArrivee.Retire -> _carte.value = null
                GesteArrivee.Attend -> Unit
            }
        }
        val g = regles.gardeA
        if (g != null && (garde == null || g - garde!! > 30_000)) { garde = g; prefs.edit().putLong(CLE, g).apply() }
    }

    private suspend fun propose(e: EnceintePartout) {
        val avant = _carte.value
        val meme = avant?.e?.pochette == e.pochette && avant?.image != null
        _carte.value = ArriveeMusique(e, System.currentTimeMillis(), avant?.image.takeIf { meme })
        if (meme) return
        val i = partout.pochette(e)?.let { imageMusique(it, 400) } ?: return
        _carte.value = _carte.value?.takeIf { it.e == e }?.copy(image = i) ?: _carte.value
    }

    /** « Continuer ici », ou « Plus tard ». */
    fun reponse(ici: Boolean) {
        val c = _carte.value ?: return
        if (c.pas != PasArrivee.Propose || geste?.isActive == true) return
        regles.repondu()
        if (!ici) { _carte.value = null; return }
        _carte.value = c.copy(pas = PasArrivee.EnCours)
        geste = portee.launch { prend(c.e, geste = true) }
    }

    private suspend fun prend(e: EnceintePartout, geste: Boolean) {
        // Relu juste avant : le téléphone a pu l'envoyer ici de son côté.
        val joue = (partout.vue() as? ReponseMusique.Ok)?.valeur?.joue
        val pas = if (joue?.genre == GenreEnceinte.Voiture) PasArrivee.Prise else {
            // Prendre la place d'un autre autoradio : seulement sur un geste.
            if (geste) enceinte().demarre(prendre = true)
            when (val r = partout.deplace(GenreEnceinte.Voiture.mot, (joue ?: e).cle, lecture = true)) {
                is ReponseMusique.Refus -> PasArrivee.Refusee(r.aDire ?: run { _carte.value = null; return })
                is ReponseMusique.Ok -> PasArrivee.Prise
            }
        }
        val carte = _carte.value ?: ArriveeMusique(joue ?: e, System.currentTimeMillis(), partout.pochette(joue ?: e)?.let { imageMusique(it, 400) })
        _carte.value = carte.copy(pas = pas)
        delay(DIT_MS)
        _carte.value = null
    }

    private fun maintenant() = SystemClock.elapsedRealtime()

    private companion object {
        const val CLE = "dit"
        const val TOUR_MS = 4_000L
        const val DIT_MS = 5_000L
    }
}

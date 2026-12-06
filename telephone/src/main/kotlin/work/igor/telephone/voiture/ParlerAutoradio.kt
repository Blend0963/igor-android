package work.igor.telephone.voiture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import work.igor.telephone.House
import work.igor.telephone.Micro
import work.igor.telephone.Recorder
import work.igor.voiture.ecrans.messages.OrdreMessages
import work.igor.voiture.ecrans.parler.EcouteMicro
import work.igor.voiture.ecrans.parler.EcranParler
import work.igor.voiture.ecrans.parler.EtatParler
import work.igor.voiture.ecrans.parler.LectureMicro
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.parler.Verdict
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume

/**
 * « Parler à Igor » sur l'autoradio (croquis 68, écran 7) : l'écran plein de la voix ([EcranParler]) sur le micro de
 * l'autoradio. L'écoute suit [EcouteMicro] (la sensibilité réglée), la phrase part au site (`talk.spoken`), la réponse
 * s'affiche et se dit par la voix de la route ; une question « oui ou non » fait réécouter aussitôt.
 * La musique ([FocusMusique]) : en pause pendant l'écoute et la réflexion, baissée pendant la réponse, rendue une fois
 * la réponse dite, à un échec, et à toute fermeture (bouton Arrêter, écran caché, fin).
 *
 * Non essayé sur le vrai autoradio : le micro, son gain et la durée de la transcription n'y sont pas connus.
 */
internal object ParlerAutoradio {
    private val HEURE = DateTimeFormatter.ofPattern("HH:mm")

    @Composable
    fun Ecran(
        appaire: Boolean, sensibilite: Sensibilite, demande: (List<String>, (Boolean) -> Unit) -> Unit, onFerme: () -> Unit,
        /** « Lis mes messages » : la phrase ne part pas à Igor, le déroulé des messages commence. */
        onLireMessages: () -> Unit = {},
    ) {
        val ctx = LocalContext.current.applicationContext
        val enregistreur = remember { Recorder(ctx) }
        val musique = remember { FocusMusique.android(ctx) }
        var etat by remember { mutableStateOf<EtatParler>(EtatParler.Ecoute(LectureMicro.REPOS)) }
        var heure by remember { mutableStateOf(LocalTime.now().format(HEURE)) }
        // La fin (croquis 74, 2.1) : l'œil file en haut à gauche et cligne une fois, puis l'écran se retire.
        var fin by remember { mutableStateOf(false) }
        // Chaque tour d'écoute (première écoute, ou réécoute après une question « oui ou non »).
        var tour by remember { mutableIntStateOf(0) }
        val reduits = remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }

        DisposableEffect(Unit) {
            RouteAutoradio.tais()
            onDispose { enregistreur.stopQuietly(); musique.aucun() }
        }
        // L'écran caché (autre application, veille) : le micro s'arrête et rien n'est envoyé.
        val cycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(cycle) {
            val o = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) { enregistreur.stopQuietly(); musique.aucun(); onFerme() } }
            cycle.addObserver(o)
            onDispose { cycle.removeObserver(o) }
        }
        LaunchedEffect(Unit) { while (true) { heure = LocalTime.now().format(HEURE); delay(15_000) } }
        // Un échec affiché : la musique revient tout de suite, sans attendre que l'écran se retire.
        LaunchedEffect(etat is EtatParler.Echec) { if (etat is EtatParler.Echec) musique.aucun() }
        LaunchedEffect(tour) {
            if (!appaire) { etat = EtatParler.Echec("Cet autoradio n'est pas appairé à Igor."); delay(4_000); onFerme(); return@LaunchedEffect }
            if (!permis(ctx) && !demandePermis(demande)) {
                etat = EtatParler.Echec("Le micro n'est pas autorisé : accordez « Micro » à Igor.")
                delay(5_000); onFerme(); return@LaunchedEffect
            }
            musique.ecoute()
            etat = ecoute(ctx, enregistreur, sensibilite) { etat = it } ?: run { delay(4_000); onFerme(); return@LaunchedEffect }
            val avant = House.talk.lines.value.size
            val audio = enregistreur.stop()
            if (audio == null) { etat = EtatParler.Echec("C'était trop court."); delay(4_000); onFerme(); return@LaunchedEffect }
            etat = EtatParler.Reflechit()
            val pris = try { House.talk.spoken(audio, Recorder.MIME, OrdreMessages::demande) } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            // Rendu avant le déroulé, qui prend son propre focus : la musique peut alors être baissée et non gardée en pause.
            if (pris) { musique.aucun(); onFerme(); onLireMessages(); return@LaunchedEffect }
            val lignes = House.talk.lines.value
            val reponse = lignes.drop(avant).lastOrNull { !it.fromMe }
            etat = when {
                reponse == null -> EtatParler.Echec("Igor n'a pas répondu.")
                reponse.failed -> EtatParler.Echec(reponse.text)
                else -> EtatParler.Repond(reponse.text, ouiNon = reecoute(attendOuiNon(reponse.text), tour))
            }
            val e = etat
            if (e is EtatParler.Repond) {
                musique.parole()
                RouteAutoradio.dit(e.texte)
                // La réécoute reprend le focus de l'écoute directement (pas de musique à plein volume entre les deux).
                if (e.ouiNon) { delay(attente(e.texte)); tour++; return@LaunchedEffect }
                // Réponse dite (à peu près) : la musique revient à son volume ; la voix de la route garde sa propre
                // baisse si elle parle encore.
                delay(attente(e.texte)); musique.aucun()
                delay(4_000)
            } else delay(5_000)
            // L'écran se retire seul une fois lu : l'œil file à sa place en haut à gauche, puis onFerme.
            fin = true
        }
        EcranParler(
            etat, heure, onArreter = { enregistreur.stopQuietly(); RouteAutoradio.tais(); musique.aucun(); onFerme() },
            mouvementsReduits = reduits, fermeture = fin, onFermeture = onFerme,
        )
    }

    /** L'écoute, jusqu'à la fin de la phrase ; null : rien entendu ou micro muet (l'état d'échec est déjà posé). */
    private suspend fun ecoute(ctx: Context, r: Recorder, s: Sensibilite, montre: (EtatParler) -> Unit): EtatParler? {
        try {
            r.start(Micro.sources(autoradio = true, appel = Autoradio.microAppel(ctx))) {}
        } catch (e: CancellationException) { throw e } catch (_: Exception) {
            montre(EtatParler.Echec("Le micro ne répond pas.")); return null
        }
        val ecoute = EcouteMicro(s)
        val t0 = SystemClock.elapsedRealtime()
        while (r.recording) {
            delay(100)
            val l = ecoute.lit(r.amplitude(), SystemClock.elapsedRealtime() - t0)
            when (l.verdict) {
                Verdict.Continue -> montre(EtatParler.Ecoute(l))
                Verdict.Fini -> return EtatParler.Reflechit()
                Verdict.Rien -> { r.stopQuietly(); montre(EtatParler.Echec("Je n'ai rien entendu.")); return null }
            }
        }
        // L'enregistreur s'est arrêté seul (la durée maximale) : ce qui est pris part.
        return EtatParler.Reflechit()
    }

    private fun permis(ctx: Context) = ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private suspend fun demandePermis(demande: (List<String>, (Boolean) -> Unit) -> Unit): Boolean =
        suspendCancellableCoroutine { c -> demande(listOf(Manifest.permission.RECORD_AUDIO)) { ok -> if (c.isActive) c.resume(ok) } }

    const val REECOUTES_MAX = 2

    /** Réécouter après une question « oui ou non », [deja] réécoutes faites : deux au plus. */
    internal fun reecoute(ouiNon: Boolean, deja: Int): Boolean = ouiNon && deja < REECOUTES_MAX

    /** Une question qui attend « oui » ou « non » (Igor finit par « ? » et propose : « Voulez-vous… ? »). */
    internal fun attendOuiNon(t: String): Boolean {
        val s = t.trim().lowercase()
        if (!s.endsWith("?")) return false
        return listOf("voulez-vous", "souhaitez-vous", "dois-je", "je lance", "on y va", "j'ajoute", "je mets", "oui ou non").any { it in s }
    }

    /** Le temps de dire la réponse, à peu près (15 caractères par seconde), entre 2 et 12 secondes. */
    private fun attente(t: String): Long = (t.length * 1000L / 15).coerceIn(2_000, 12_000)
}

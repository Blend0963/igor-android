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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.suspendCancellableCoroutine
import work.igor.commun.EtatDictee
import work.igor.telephone.DirectMicro
import work.igor.telephone.EnregistreurAutoradio
import work.igor.telephone.OreilleMusique
import work.igor.commun.musique.DetecteurMusique
import work.igor.commun.musique.SonClasse
import work.igor.voiture.ecrans.parler.DetectionMusique
import work.igor.telephone.House
import work.igor.telephone.Micro
import work.igor.telephone.Recorder
import work.igor.telephone.Site
import work.igor.commun.musique.ClientMusique
import work.igor.commun.musique.DemandeMusique
import work.igor.commun.musique.EcouteMusique
import work.igor.commun.musique.ReponseMusique
import work.igor.voiture.ecrans.messages.OrdreMessages
import work.igor.voiture.ecrans.parler.EcouteMicro
import work.igor.voiture.ecrans.parler.FinParTexte
import work.igor.voiture.ecrans.parler.ZoneParler
import work.igor.voiture.ecrans.parler.EtatParler
import work.igor.voiture.ecrans.parler.GainVoixFaible
import work.igor.voiture.ecrans.parler.GesteRoulant
import work.igor.commun.coeur.PiecesIgor
import work.igor.voiture.ecrans.parler.LectureMicro
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.parler.Verdict
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.coroutines.resume

/**
 * « Parler à Igor » sur l'autoradio (croquis 68, écran 7) : la zone de la voix ([ZoneParler], croquis 170 ; avant, l'écran plein [work.igor.voiture.ecrans.parler.EcranParler]) sur le micro de
 * l'autoradio. L'écoute suit [EcouteMicro] (la sensibilité réglée), la phrase part au site (`talk.spoken`), la réponse
 * s'affiche et se dit par la voix de la route ; une question « oui ou non » fait réécouter aussitôt.
 * La musique ([FocusMusique]) : en pause pendant l'écoute et la réflexion, baissée pendant la réponse, rendue une fois
 * la réponse dite, à un échec, et à toute fermeture (bouton Arrêter, écran caché, fin) ; 1,5 s après, la lecture est
 * relancée si le lecteur n'a pas repris seul ([RepriseMusique]). « C'est quoi cette chanson ? » : [MusiqueAutoradio].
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
        /** « Ouvrir avec Igor » : le morceau (son numéro chez Deezer) part sur l'autoradio. */
        onOuvrir: (String) -> Unit = {},
    ) {
        val ctx = LocalContext.current.applicationContext
        // La voix selon le réglage « Micro de Parler à Igor » ; son `media` écoute aussi les morceaux.
        val enregistreur = remember { EnregistreurAutoradio(ctx) }
        val musique = remember { FocusMusique.android(ctx) }
        // Ce qui joue à l'appui sur « Parler », relevé avant la pause (la pause ne change pas les métadonnées).
        val releve = remember { Autoradio.releveMusique() }
        // Le focus rendu, puis la lecture relancée 1,5 s après si le lecteur ne reprend pas seul (RepriseMusique).
        // Faux après « mets en pause » ou un appel fait par Igor : la musique n'est alors pas relancée.
        val relancer = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
        val rends = remember { { musique.aucun(); if (relancer.get()) Autoradio.reprise.apres(releve); Unit } }
        // Faux dès que l'écran est caché ou fermé : le micro ne s'ouvre plus et rien n'est envoyé, même si l'effet en
        // cours n'est pas encore annulé (Compose suspend son horloge à ON_STOP, pas les délais).
        val actif = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
        // Le micro en direct de l'écoute en cours (demande 13) : la phrase s'écrit sous l'œil ; null : l'envoi entier.
        val direct = remember { java.util.concurrent.atomic.AtomicReference<DirectMicro?>(null) }
        val annuleDirect = remember { { direct.getAndSet(null)?.annule(); Unit } }
        // Croquis 158 : « Envoyer » (ce qui est entendu part tout de suite) et « Écouter la musique » (le morceau qui
        // jouait à l'appui sur « Parler »), lus par la boucle d'écoute à sa lecture suivante (100 ms).
        val boutons = remember { BoutonsEcoute() }
        var etat by remember { mutableStateOf<EtatParler>(EtatParler.Ecoute(LectureMicro.REPOS)) }
        var heure by remember { mutableStateOf(LocalTime.now().format(HEURE)) }
        // La fin (croquis 74, 2.1) : l'œil file en haut à gauche et cligne une fois, puis l'écran se retire.
        var fin by remember { mutableStateOf(false) }
        // Chaque tour d'écoute (première écoute, ou réécoute après une question « oui ou non »).
        var tour by remember { mutableIntStateOf(0) }
        // Un grand bouton de pièce touché (question ou musique, en roulant) : son propre déroulé, puis l'écran se retire.
        var geste by remember { mutableStateOf<GesteRoulant?>(null) }
        val reduits = remember { runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }

        DisposableEffect(Unit) {
            RouteAutoradio.tais()
            // Une relance en attente (un « Parler » d'avant) ne doit pas remettre la musique pendant cette écoute.
            Autoradio.reprise.annule()
            onDispose { actif.set(false); enregistreur.stopQuietly(); annuleDirect(); rends() }
        }
        // L'écran caché (autre application, veille) : le micro s'arrête et rien n'est envoyé.
        val cycle = LocalLifecycleOwner.current.lifecycle
        DisposableEffect(cycle) {
            val o = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_STOP) { actif.set(false); enregistreur.stopQuietly(); annuleDirect(); rends(); onFerme() } }
            cycle.addObserver(o)
            onDispose { cycle.removeObserver(o) }
        }
        LaunchedEffect(Unit) { while (true) { heure = LocalTime.now().format(HEURE); delay(15_000) } }
        // Un échec affiché : la musique revient tout de suite, sans attendre que l'écran se retire.
        LaunchedEffect(etat is EtatParler.Echec) { if (etat is EtatParler.Echec) rends() }
        LaunchedEffect(tour) {
            if (!appaire) { etat = EtatParler.Echec("Cet autoradio n'est pas appairé à Igor."); delay(4_000); onFerme(); return@LaunchedEffect }
            if (!permis(ctx) && !demandePermis(demande)) {
                etat = EtatParler.Echec("Le micro n'est pas autorisé : accordez « Micro » à Igor.")
                delay(5_000); onFerme(); return@LaunchedEffect
            }
            if (!actif.get()) return@LaunchedEffect
            Autoradio.reprise.annule()
            musique.ecoute()
            boutons.remet()
            val fini = ecoute(ctx, enregistreur, sensibilite, actif, direct, boutons) { etat = it } ?: run { annuleDirect(); delay(4_000); onFerme(); return@LaunchedEffect }
            // Croquis 83 : 2 s de musique sans voix, Igor cherche le morceau tout seul (rien de la phrase ne part).
            if (fini is EtatParler.Musique) {
                withContext(Dispatchers.IO) { enregistreur.stopQuietly() }
                annuleDirect()
                val deezer = MusiqueAutoradio(pieces(ctx, enregistreur.media, musique, releve, actif) { etat = it }).deroule(releve.vue)
                delay(MusiqueAutoradio.attenteFin(deezer)); fin = true; return@LaunchedEffect
            }
            etat = fini
            val avant = House.talk.lines.value.size
            // Le micro s'arrête d'abord : son fil de lecture a alors tout donné au direct.
            val audio = withContext(Dispatchers.IO) { enregistreur.stop() }
            val d = direct.getAndSet(null)
            if (audio == null) { d?.annule(); etat = EtatParler.Echec("C'était trop court."); delay(4_000); onFerme(); return@LaunchedEffect }
            etat = EtatParler.Reflechit()
            // L'autoradio fait lui-même « lis mes messages » et « c'est quoi cette chanson ? » : rien ne part à Igor.
            var chanson = false
            val prend = { t: String -> OrdreMessages.demande(t) || DemandeMusique.est(t).also { chanson = it } }
            // Le texte du direct ; sans lui (MediaRecorder), l'enregistrement entier transcrit comme avant.
            val pris = try {
                // La fin de phrase de l'autoradio ne vient qu'après une voix : un direct muet passe au secours.
                if (d != null) House.talk.entendu(prend) { d.termine(voixEntendue = true) } else House.talk.spoken(audio, enregistreur.mime, prend)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
            if (pris && chanson) {
                val deezer = MusiqueAutoradio(pieces(ctx, enregistreur.media, musique, releve, actif) { etat = it }).deroule(releve.vue)
                delay(MusiqueAutoradio.attenteFin(deezer)); fin = true; return@LaunchedEffect
            }
            // Rendu avant le déroulé, qui prend son propre focus : la musique peut alors être baissée et non gardée en pause.
            if (pris) { rends(); onFerme(); onLireMessages(); return@LaunchedEffect }
            val lignes = House.talk.lines.value
            val reponse = lignes.drop(avant).lastOrNull { !it.fromMe }
            // Une autre façon de le demander (« écoute cette musique ») : Igor a compris qu'il faut écouter (la puce
            // `musique`) ; le même déroulé que la liste fixe, au lieu de dire « J'écoute. ».
            if (reponse != null && !reponse.failed && reponse.ecouteMusique) {
                val deezer = MusiqueAutoradio(pieces(ctx, enregistreur.media, musique, releve, actif) { etat = it }).deroule(releve.vue)
                delay(MusiqueAutoradio.attenteFin(deezer)); fin = true; return@LaunchedEffect
            }
            val question = lignes.drop(avant).firstOrNull { it.fromMe }?.text
            if (reponse != null && RepriseMusique.retenir(question, reponse.done)) relancer.set(false)
            etat = when {
                reponse == null -> EtatParler.Echec("Igor n'a pas répondu.")
                reponse.failed -> EtatParler.Echec(reponse.text)
                else -> EtatParler.Repond(
                    reponse.text, ouiNon = reecoute(attendOuiNon(reponse.text), tour), degrade = reponse.degrade,
                    // En roulant : seulement `musique` et `question` ; la composition entière reste dans le fil.
                    pieces = reponse.composition?.let { PiecesIgor.enRoulant(it) }.orEmpty(),
                )
            }
            val e = etat
            if (e is EtatParler.Repond) {
                musique.parole()
                RouteAutoradio.dit(e.texte)
                // La réécoute reprend le focus de l'écoute directement (pas de musique à plein volume entre les deux).
                if (e.ouiNon) { delay(attente(e.texte)); tour++; return@LaunchedEffect }
                // Réponse dite (à peu près) : la musique revient à son volume ; la voix de la route garde sa propre
                // baisse si elle parle encore.
                delay(attente(e.texte)); rends()
                // Des grands boutons : le temps de toucher (un coup d'œil, pas plus).
                delay(if (e.pieces.isEmpty()) 4_000 else 12_000)
            } else delay(5_000)
            // Un bouton de pièce touché : son déroulé ferme l'écran lui-même.
            if (geste != null) return@LaunchedEffect
            // L'écran se retire seul une fois lu : l'œil file à sa place en haut à gauche, puis onFerme.
            fin = true
        }
        LaunchedEffect(geste) {
            val g = geste ?: return@LaunchedEffect
            etat = EtatParler.Reflechit()
            etat = PiecesAutoradio.deroule(ctx, g)
            val texte = (etat as? EtatParler.Repond)?.texte
            if (texte != null) { musique.parole(); RouteAutoradio.dit(texte); delay(attente(texte)); rends(); delay(4_000) } else delay(5_000)
            fin = true
        }
        // Croquis 170 : la zone du bas, l'écran derrière sa vitre (posée par l'hôte).
        ZoneParler(
            etat, heure, onArreter = { actif.set(false); enregistreur.stopQuietly(); annuleDirect(); RouteAutoradio.tais(); rends(); onFerme() },
            mouvementsReduits = reduits, fermeture = fin, onFermeture = onFerme,
            // Un appui seulement : le morceau part sur l'autoradio, par Igor.
            onOuvrir = { n -> onOuvrir(n); onFerme() },
            onPiece = { g -> if (geste == null && !fin) geste = g },
            onEnvoyer = { boutons.envoyer.set(true) },
            musiqueJouait = releve.vue?.joue == true,
            onMusique = { boutons.musique.set(true) },
        )
    }

    /**
     * L'écoute, jusqu'à la fin de la phrase ; null : rien entendu ou micro muet (l'état d'échec est déjà posé) ;
     * [EtatParler.Musique] : la musique entendue seule ([DetecteurMusique], réglage « Musique entendue » allumé).
     */
    private suspend fun ecoute(
        ctx: Context, r: EnregistreurAutoradio, s: Sensibilite, actif: java.util.concurrent.atomic.AtomicBoolean,
        direct: java.util.concurrent.atomic.AtomicReference<DirectMicro?>, boutons: BoutonsEcoute, montre: (EtatParler) -> Unit,
    ): EtatParler? {
        if (!actif.get()) return null
        val detection = runCatching { work.igor.telephone.Store(ctx).detectionMusique }.getOrDefault(DetectionMusique.DEPART)
        val sons = java.util.concurrent.ConcurrentLinkedQueue<SonClasse>()
        val oreille = if (detection.analyse) OreilleMusique(ctx) { sons.add(it) } else null
        r.oreille = oreille
        try {
            return ecouteAvecOreille(ctx, r, s, actif, direct, montre, detection, sons, boutons)
        } finally {
            // Seulement la sienne : une réécoute a pu poser la suivante.
            if (r.oreille === oreille) r.oreille = null
            oreille?.ferme()
        }
    }

    private suspend fun ecouteAvecOreille(
        ctx: Context, r: EnregistreurAutoradio, s: Sensibilite, actif: java.util.concurrent.atomic.AtomicBoolean,
        direct: java.util.concurrent.atomic.AtomicReference<DirectMicro?>, montre: (EtatParler) -> Unit,
        detection: DetectionMusique, sons: java.util.Queue<SonClasse>, boutons: BoutonsEcoute,
    ): EtatParler? {
        // Le texte en direct (demande 13) : le robinet avant le micro, pour ne pas perdre le début de la parole ; pas de
        // direct si le site a dit il y a peu qu'il n'en a pas. Rien n'est lu du KeyStore ici (DirectMicro le fait à part).
        val d = if (DirectMicro.nonRegle()) null else runCatching { DirectMicro.ouvre(ctx) }.getOrNull()
        d?.branche(r)
        direct.getAndSet(d)?.annule()
        try {
            // Hors du fil de l'écran : ouvrir le micro peut prendre plusieurs centaines de millisecondes sur l'autoradio,
            // pendant que l'œil s'ouvre (c'était la saccade de l'ouverture).
            val reglage = Autoradio.reglageMicro(ctx)
            withContext(Dispatchers.IO) { r.start(reglage) {} }
            if (!actif.get()) { withContext(Dispatchers.IO) { r.stopQuietly() }; return null }
        } catch (e: CancellationException) {
            // Annulé pendant l'ouverture (Arrêter, écran caché) : le micro a pu s'ouvrir après l'arrêt demandé ; il est
            // refermé ici, sans quoi il resterait pris.
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) { r.stopQuietly() }
            if (d != null && direct.compareAndSet(d, null)) d.annule()
            throw e
        } catch (_: Exception) {
            montre(EtatParler.Echec("Le micro ne répond pas.")); return null
        }
        // MediaRecorder a pris la main : pas de direct, l'œil seul, le texte à la fin.
        if (d != null && !r.direct && direct.compareAndSet(d, null)) d.annule()
        // Croquis 158, C : en voiture, 0,9 s de calme ou le texte du direct immobile 1 s finit la phrase ; 12 s au plus.
        val ecoute = EcouteMicro.voiture(s)
        val finTexte = FinParTexte()
        val t0 = SystemClock.elapsedRealtime()
        // Le gain de la voix faible (retour d'essai du 6 décembre) : pour la jauge et la fin de phrase seulement, le
        // fichier envoyé reste brut. Réappris si la source muette est remplacée.
        var gain = GainVoixFaible()
        var source = r.source
        val detecteur = DetecteurMusique()
        while (r.recording) {
            delay(100)
            if (!actif.get()) { r.stopQuietly(); return null }
            val brut = withContext(Dispatchers.IO) { r.amplitude() }
            val maintenant = SystemClock.elapsedRealtime() - t0
            if (r.source != source) { source = r.source; gain = GainVoixFaible() }
            val l = ecoute.lit(gain.applique(brut, maintenant), maintenant)
            val diagnostic = r.diagnostic(gain.gain)
            var bascule = false
            while (true) { val son = sons.poll() ?: break; if (detecteur.lit(son)) bascule = true }
            if (bascule && detection.bascule && r.analysable) return EtatParler.Musique()
            if (boutons.musique.get()) return EtatParler.Musique()
            val enDirect = (direct.get()?.etat?.value as? EtatDictee.Ecoute)?.texte?.ifBlank { null }
            if (boutons.envoyer.get() && (l.entendu || enDirect != null)) return EtatParler.Reflechit()
            if (l.verdict == Verdict.Continue && finTexte.lit(enDirect, l.entendu, maintenant)) return EtatParler.Reflechit()
            val essai = if (detection == DetectionMusique.Essai) detecteur.dernierSon?.let { DetecteurMusique.essai(it) } else null
            when (l.verdict) {
                Verdict.Continue -> {
                    val phrase = (direct.get()?.etat?.value as? EtatDictee.Ecoute)?.texte?.ifBlank { null }
                    montre(EtatParler.Ecoute(l, phrase = phrase, diagnostic = diagnostic, essai = essai))
                }
                Verdict.Fini -> return EtatParler.Reflechit()
                Verdict.Rien -> { r.stopQuietly(); montre(EtatParler.Echec("Je n'ai rien entendu.")); return null }
            }
        }
        // L'enregistreur s'est arrêté seul (la durée maximale) : ce qui est pris part.
        return EtatParler.Reflechit()
    }

    /** Les pièces du déroulé de la musique ([MusiqueAutoradio]) : le focus, la relance, le micro, le site, la voix. */
    private fun pieces(
        ctx: Context, r: Recorder, musique: FocusMusique, releve: ReleveMusique, actif: java.util.concurrent.atomic.AtomicBoolean,
        montre: (EtatParler) -> Unit,
    ) = object : PiecesMusique {
        // Ni écran caché ou fermé, ni appel (la voix de l'appel ne doit jamais partir chez ACRCloud).
        private fun libre() = actif.get() && !appelEnCours(ctx, work.igor.telephone.actions.RemotePhone.state.value)
        override fun montre(e: EtatParler) = montre(e)
        override fun rend() = musique.aucun()
        override suspend fun relance() = Autoradio.reprise.apres(releve).join()
        override suspend fun ecoute(): Extrait? {
            if (!permis(ctx) || !libre()) return null
            try {
                r.start(Micro.sourcesMusique(autoradio = true), maxMs = EcouteMusique.EXTRAIT_MS + 1_000, debit = EcouteMusique.DEBIT) {}
            } catch (e: CancellationException) { throw e } catch (_: Exception) { return null }
            var max = 0
            val t0 = SystemClock.elapsedRealtime()
            try {
                while (r.recording && SystemClock.elapsedRealtime() - t0 < EcouteMusique.EXTRAIT_MS) {
                    delay(100); max = maxOf(max, r.amplitude())
                    if (!libre()) { r.stopQuietly(); return null }
                    // L'égaliseur suit le niveau du micro (Recorder.level, posé par amplitude()).
                    val l = Recorder.level.value
                    montre(EtatParler.Musique(niveau = l.level, tick = l.tick))
                }
            } catch (e: CancellationException) { r.stopQuietly(); throw e }
            return Extrait(r.stop(), max)
        }
        override suspend fun envoie(audio: ByteArray): ReponseMusique {
            if (!actif.get()) return ReponseMusique(false, "")
            val c = Site.client(ctx, readTimeoutMs = 20_000) ?: return ReponseMusique(false, "Cet autoradio n'est pas appairé à Igor.")
            try { return ClientMusique(c.porte()).identifie(audio, EcouteMusique.FORMAT) } finally { Site.keep(ctx, c) }
        }
        override suspend fun dit(phrase: String) { musique.parole(); RouteAutoradio.dit(phrase); delay(attente(phrase)) }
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

/** Les deux boutons de l'écoute (croquis 158), touchés sur l'écran, lus par la boucle d'écoute. */
internal class BoutonsEcoute {
    val envoyer = java.util.concurrent.atomic.AtomicBoolean(false)
    val musique = java.util.concurrent.atomic.AtomicBoolean(false)
    fun remet() { envoyer.set(false); musique.set(false) }
}

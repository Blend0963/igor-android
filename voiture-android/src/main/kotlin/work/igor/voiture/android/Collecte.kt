package work.igor.voiture.android

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.voiture.Effacement
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.Masque
import work.igor.voiture.Mesure
import java.io.IOException
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.coroutineContext
import work.igor.commun.voiture.CodeVu
import work.igor.voiture.obd.CodesApparus

/** La batterie est sous la tension de charge : le moteur est coupé, on laisse le calculateur tranquille. */
class MoteurCoupe(val tension: Double) : Exception("Moteur arrêté (%.1f V)".format(Locale.FRANCE, tension))

/**
 * La lecture de la voiture, sans rien d'Android : ouvrir la liaison, réveiller le calculateur, lire en boucle, relire
 * les défauts, recommencer quand ça tombe, attendre le moteur. L'adaptateur est tenu pour toujours présent : tant qu'il est
 * injoignable, on insiste de près, sans fin, et s'il le faut en relançant le Bluetooth de l'autoradio. Portée d'`OBDCollectorService`
 * (ancienne application OBD). Elle remplit [etat] et ne dépend ni du réseau ni de l'appairage : sans [envoyeur], ou s'il échoue, la
 * lecture continue.
 *
 * Les états : `Connexion` (le Bluetooth s'ouvre), `Recherche` (le calculateur et son protocole), `Scan` (les mesures
 * connues), `Lecture`, `AttenteMoteur`, `Coupee` (tombée, nouvelle tentative à venir), `Arret`.
 */
class Collecte(
    private val reglages: Reglages,
    /** Ouvre une liaison ; le nombre est celui des échecs de suite (la fabrique varie alors sa façon de se connecter). */
    private val liaisons: suspend (Adaptateur, Int) -> Liaison,
    private val moteurs: FabriqueMoteur,
    private val trajets: SuiviTrajets?,
    private val envoyeur: Envoyeur?,
    private val horloge: Horloge,
    private val journal: Journal,
    private val etat: MutableStateFlow<EtatVoiture>,
    /** Le texte de la notification. */
    private val dit: (String) -> Unit = {},
    /** Le Bluetooth de l'autoradio, relancé en dernier recours ; null : on n'y touche pas. */
    private val secours: Secours? = null,
    /** Ce qui, sur l'appareil, peut tenir l'adaptateur à notre place (l'ancienne application OBD) ; null : rien. */
    private val gene: () -> String? = { null },
    /** Les relevés des trajets ; écrits et envoyés sur [disque], jamais sur le chemin de la lecture. */
    private val releves: Releves? = null,
    private val disque: CoroutineContext = EmptyCoroutineContext,
) {
    private sealed interface Demande { data object Relire : Demande; data class Effacer(val a: Long) : Demande }
    private class Relance : Exception()
    /** L'autoradio s'est réveillé pendant une tentative commencée avant son sommeil : elle ne vaut plus rien. */
    private class Perimee : Exception()

    private val demandes = Channel<Demande>(capacity = 8)
    /** Une demande (effacer, relire) : elle passe la porte « moteur coupé » une fois. */
    private val reveils = Channel<Unit>(Channel.CONFLATED)
    /** L'appareil s'est réveillé (écran, Bluetooth rallumé) : on réessaie tout de suite. */
    private val revoir = Channel<Unit>(Channel.CONFLATED)
    /** Un réglage a changé (adaptateur, mesures, « Rescanner ») : la session en cours repart. */
    private val relances = Channel<Unit>(Channel.CONFLATED)
    private val signalFile = Channel<Unit>(Channel.CONFLATED)
    private val signalReleves = Channel<Unit>(Channel.CONFLATED)
    private val rescan = AtomicBoolean(false)
    private val verrouTrajets = Any()
    @Volatile private var calculateurVu = false
    /** L'adaptateur a répondu dans cette session : ce qui échoue ensuite n'est plus le Bluetooth. */
    @Volatile private var adaptateurVu = false
    private val regle = RegleSecours()
    private var echecsBluetooth = 0
    /** La dernière mesure venue du calculateur (la tension vient de l'adaptateur seul : elle ne prouve rien). */
    @Volatile private var vivantA = 0L
    @Volatile private var enLecture = false
    @Volatile private var effacementEnAttente = false
    private var dernierEffacement: Effacement? = null
    /** Quand le régime a été lu pour la dernière fois (temps écoulé : l'heure d'un autoradio peut être figée). */
    @Volatile private var regimeVuA: Long? = null

    // ── Les demandes, de n'importe quel fil ─────────────────────────────────────────────────────────────────────────

    /** Relit les défauts maintenant, même moteur coupé (il faut le contact). */
    fun relitDefauts() { demandes.trySend(Demande.Relire); reveils.trySend(Unit) }

    /** Efface les défauts (mode 04) ; refusé moteur tournant. */
    fun effaceDefauts() { effacementEnAttente = true; demandes.trySend(Demande.Effacer(horloge.ecoule())); reveils.trySend(Unit) }

    /** Oublie les mesures connues et les cherche de nouveau. */
    fun rescanne() { rescan.set(true); relance() }

    /** Un réglage a changé : la session repart avec lui. */
    fun relance() { relances.trySend(Unit); revoir.trySend(Unit) }

    /** L'autoradio s'est réveillé : nouvelle tentative immédiate. */
    fun reveil() { revoir.trySend(Unit) }

    /** Le réseau est revenu, ou le lien avec le site est « en direct » : la file part. */
    fun reseau() { signalFile.trySend(Unit); signalReleves.trySend(Unit) }

    // ── La boucle ───────────────────────────────────────────────────────────────────────────────────────────────────

    /** Tourne jusqu'à son annulation. */
    suspend fun tourne(): Nothing = coroutineScope {
        publieTrajets()
        envoyeur?.let { e -> essaie { e.file() }?.let { f -> etat.update { it.copy(file = f) } } }
        launch { boucleTrajets() }
        trajets?.let { t ->
            launch { etat.map { it.position }.distinctUntilChanged().collect { p -> if (p != null) { essaie { synchronized(verrouTrajets) { t.position(p) } }; publieTrajets() } } }
        }
        launch { guetteSommeil() }
        if (envoyeur != null) {
            launch { boucleDirect(envoyeur) }
            launch { boucleFile(envoyeur) }
        }
        if (releves != null) {
            launch(disque) { boucleReleve(releves) }
            launch(disque) { boucleEnvoiReleves(releves) }
        }
        boucle()
    }

    private suspend fun boucle(): Nothing {
        val depart = horloge.ecoule()
        var echecs = 0
        var moteurCoupe = false
        var passe = false
        while (true) {
            calculateurVu = false
            adaptateurVu = false
            var tension: Double? = null
            var erreur: String? = null
            try {
                session(passe)
                echecs = 0
            } catch (e: CancellationException) {
                throw e
            } catch (_: Relance) {
                passe = false
                while (revoir.tryReceive().isSuccess) Unit
                continue
            } catch (_: Perimee) {
                journal.note("Réveil : la tentative en cours est reprise à neuf")
                continue
            } catch (e: MoteurCoupe) {
                moteurCoupe = true
                tension = e.tension
            } catch (e: Exception) {
                journal.note("ERREUR ${e.javaClass.simpleName}")
                if (passe) echoueDemandes("Le calculateur ne répond pas : mettez le contact puis réessayez.")
                if (calculateurVu) { moteurCoupe = false; echecs = 0 }
                erreur = Masque.nettoie(e.message ?: e.javaClass.simpleName).take(80)
            }
            if (adaptateurVu) { echecsBluetooth = 0; regle.rejoint() }
            passe = if (!adaptateurVu && reglages.adaptateur != null) {
                insiste(erreur)
            } else if (moteurCoupe && reglages.moteurAllumeSeulement) {
                val ms = Attente.moteur(horloge.ecoule() - depart)
                passeA(EtatLiaison.AttenteMoteur)
                val volts = tension?.let { "%.1f V".format(Locale.FRANCE, it) } ?: "?"
                annonce("Moteur arrêté ($volts) — nouvelle vérification dans ${ms / 1000} s")
                attend(ms)
            } else {
                val ms = Attente.reconnexion(echecs)
                echecs++
                passeA(EtatLiaison.Coupee)
                annonce(if (erreur != null) "$erreur — nouvelle tentative dans ${ms / 1000} s" else "Nouvelle tentative dans ${ms / 1000} s…")
                attend(ms)
            }
        }
    }

    /** L'adaptateur n'a pas répondu : il est pourtant là. Allume ou relance le Bluetooth s'il le faut, puis attend peu. */
    private suspend fun insiste(erreur: String?): Boolean {
        passeA(EtatLiaison.Coupee)
        val s = secours
        val relancer = regle.echoue(horloge.ecoule())
        if (s != null && s.eteint()) {
            annonce("Bluetooth éteint : je le rallume…")
            s.allume()
        } else if (s != null && relancer) {
            annonce("Adaptateur injoignable : je relance le Bluetooth…")
            if (s.relance()) journal.note("Bluetooth relancé")
        }
        val ms = Attente.bluetooth(echecsBluetooth++)
        val suite = "nouvelle tentative dans ${ms / 1000} s"
        val gene = if (echecsBluetooth >= 3) gene() else null
        annonce(listOfNotNull(erreur, gene).joinToString(" — ").ifEmpty { null }?.let { "$it — $suite" } ?: "Nouvelle tentative dans ${ms / 1000} s…")
        return attend(ms)
    }

    /**
     * Un autoradio s'endort sans prévenir, et ses attentes s'arrêtent avec lui : quand le temps a sauté entre deux
     * tours, il vient de se réveiller. Vaut pour ceux qui n'annoncent ni l'écran ni le démarrage.
     */
    private suspend fun guetteSommeil() {
        var avant = horloge.ecoule()
        while (true) {
            delay(SOMMEIL_TOUR_MS)
            val a = horloge.ecoule()
            if (a - avant > SOMMEIL_TOUR_MS + SOMMEIL_MS) {
                journal.note("Réveil après ${(a - avant) / 1000} s de sommeil")
                regle.reveil()
                reveil()
            }
            avant = a
        }
    }

    /**
     * Veille sur la session : une tentative commencée avant un réveil est reprise à neuf ; une lecture où le calculateur se
     * tait est rouverte ([SILENCE_MS] ; [SILENCE_REVEIL_MS] seulement après un réveil), au lieu de rester figée.
     */
    private suspend fun veilleSession() {
        val debut = horloge.ecoule()
        var limite: Long? = null
        while (true) {
            delay(500)
            val reveille = revoir.tryReceive().isSuccess
            val a = horloge.ecoule()
            if (enLecture) {
                if (reveille) limite = a + SILENCE_REVEIL_MS
                val l = limite
                if (l != null) {
                    if (vivantA > l - SILENCE_REVEIL_MS) limite = null
                    else if (a >= l) throw IOException("Plus de réponse depuis le réveil : liaison reprise")
                } else if (a - vivantA > SILENCE_MS) throw IOException("La voiture ne répond plus : liaison reprise")
            } else if (reveille && etat.value.liaison in setOf(EtatLiaison.Connexion, EtatLiaison.Recherche)) {
                if (a - debut >= TENTATIVE_NEUVE_MS) throw Perimee()
            }
        }
    }

    /** Attend [ms] ; vrai si une demande (effacer, relire) veut parler au calculateur maintenant, même moteur coupé. */
    private suspend fun attend(ms: Long): Boolean {
        val passe = withTimeoutOrNull(ms) {
            select {
                reveils.onReceive { true }
                revoir.onReceive { false }
            }
        }
        if (passe == false) journal.note("Réveil : nouvelle tentative immédiate")
        return passe == true
    }

    private fun echoueDemandes(message: String) {
        while (demandes.tryReceive().isSuccess) Unit
        while (reveils.tryReceive().isSuccess) Unit
        if (effacementEnAttente) {
            effacementEnAttente = false
            val e = publieEffacement(Effacement(reussi = false, message = message, a = horloge.maintenant()))
            depose { it.effacement(etat.value.defauts, e) }
        }
    }

    /**
     * Le régime sur lequel juger un effacement : celui de la lecture en boucle s'il a moins de [REGIME_MAX_MS], sinon
     * une lecture faite maintenant (01 0C). Si elle échoue : null, et la règle du contrat s'applique (inconnu = arrêté).
     */
    private suspend fun regimePourEffacer(moteur: MoteurObd): Double? {
        val vu = etat.value.mesures[REGIME]
        val a = regimeVuA
        if (vu != null && a != null && horloge.ecoule() - a <= REGIME_MAX_MS) return vu.valeur
        return try {
            moteur.regime()
        } catch (x: CancellationException) {
            throw x
        } catch (x: Exception) {
            journal.note("Régime non lu avant l'effacement : ${x.javaClass.simpleName}")
            null
        }
    }

    private suspend fun session(passe: Boolean) {
        val a = reglages.adaptateur ?: throw IllegalStateException("Aucun adaptateur Bluetooth choisi")
        while (relances.tryReceive().isSuccess) Unit
        etat.update { it.copy(liaison = EtatLiaison.Connexion, adaptateur = a.nom ?: "Adaptateur") }
        annonce("Connexion Bluetooth…")
        val liaison = liaisons(a, echecsBluetooth)
        try {
            coroutineScope {
                val veille = launch { veilleSession() }
                liaison.ouvre()
                val moteur = moteurs.cree(liaison)
                moteur.reinitialise()
                adaptateurVu = true
                // Seul l'adaptateur est interrogé ici : les calculateurs d'une voiture garée ne sont jamais réveillés
                if (reglages.moteurAllumeSeulement && !passe) {
                    val volts = moteur.tension()
                    if (volts != null && volts < Attente.TENSION_MOTEUR) throw MoteurCoupe(volts)
                }
                passeA(EtatLiaison.Recherche)
                annonce("Connexion au calculateur et recherche du protocole…")
                val protocole = moteur.connecte()
                calculateurVu = true
                journal.note("Calculateur connecté — protocole : ${protocole ?: "inconnu"}")
                while (reveils.tryReceive().isSuccess) Unit  // les demandes sont servies par la boucle des défauts
                etat.update { it.copy(liaison = EtatLiaison.Scan, protocole = protocole) }
                annonce("Recherche des mesures…")
                val connues = moteur.mesuresConnues(rescan.getAndSet(false)) { fait, total -> annonce("Recherche des mesures ($fait/$total)…") }
                vivantA = horloge.ecoule()
                enLecture = true
                passeA(EtatLiaison.Lecture)
                annonce("Lecture en cours — ${connues.size} mesures")
                coroutineScope {
                    launch { relances.receive(); throw Relance() }
                    launch { boucleDefauts(moteur) }
                    val lues = HashMap<Int, Mesure>()
                    moteur.mesures().collect { m ->
                        lues[m.pid] = m
                        if (m.pid != TENSION_ADAPTATEUR) vivantA = horloge.ecoule()
                        if (m.pid == REGIME) regimeVuA = horloge.ecoule()
                        val fini = trajets?.let { t -> essaie { synchronized(verrouTrajets) { t.recoit(m) } } }
                        etat.update { it.copy(mesures = HashMap(lues), cycleMs = moteur.cycleMs()) }
                        publieTrajets()
                        if (fini != null) depose { it.trajet(fini) }
                    }
                    coroutineContext.cancelChildren()
                }
                veille.cancel()
            }
        } finally {
            enLecture = false
            withContext(NonCancellable) { runCatching { liaison.ferme() } }
            regimeVuA = null
            etat.update { it.copy(mesures = emptyMap(), protocole = null, cycleMs = null) }
        }
    }

    /** Relit les défauts toutes les minutes et sert les demandes entre-temps. */
    private suspend fun boucleDefauts(moteur: MoteurObd) {
        suspend fun relit() {
            val apparus: List<CodeVu> = try {
                val lu = moteur.litDefauts()
                // Le compte rendu publié (avec son heure à lui) reste celui que les écrans ont vu
                val d = if (dernierEffacement != null) lu.copy(effacement = dernierEffacement) else lu
                etat.update { it.copy(defauts = d) }
                val empreinte = CodesApparus.empreinte(d)
                val avant = reglages.memoire.lit(Reglages.DEFAUTS)
                if (avant != empreinte) {
                    reglages.memoire.ecrit(Reglages.DEFAUTS, empreinte)
                    depose { it.defauts(d) }
                }
                CodesApparus.depuis(avant, d)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                journal.note("Lecture des défauts ratée : ${e.javaClass.simpleName}")
                emptyList()
            }
            if (releves != null) apparus.forEach { apparait(moteur, it) }
        }
        relit()
        while (true) {
            val demande = withTimeoutOrNull(DEFAUTS_MS) { demandes.receive() }
            // La demande est servie maintenant : son réveil ne doit pas passer plus tard la porte « moteur coupé »
            if (demande != null) while (reveils.tryReceive().isSuccess) Unit
            if (demande is Demande.Effacer) {
                // Jamais une vieille demande (faite contact coupé, par exemple)
                if (horloge.ecoule() - demande.a <= EFFACEMENT_MAX_MS) {
                    annonce("Effacement des défauts…")
                    val e = try {
                        moteur.effaceDefauts(regimePourEffacer(moteur))
                    } catch (x: CancellationException) {
                        throw x
                    } catch (x: Exception) {
                        Effacement(reussi = false, message = "Erreur : ${Masque.nettoie(x.message ?: "liaison")}", a = horloge.maintenant())
                    }
                    annonce(e.message)
                    relit()
                    val publie = publieEffacement(e)
                    depose { it.effacement(etat.value.defauts, publie) }
                    effacementEnAttente = false
                    continue
                }
                effacementEnAttente = false
            }
            // Loin des premières secondes, où tout se lit à la fois
            if (demande == null && releves != null) essaieSuspendu { moteur.litSerie() }
            relit()
        }
    }

    /**
     * Publie le compte rendu d'une tentative d'effacement. Les écrans attendent un compte rendu dont l'heure diffère du
     * précédent : il en porte toujours une nouvelle (même si l'horloge de l'autoradio n'a pas avancé), et il est publié
     * à part (`EtatVoiture.effacement`), même quand les défauts n'ont jamais été lus. Il ne fabrique jamais de relevé :
     * sans lecture, les défauts restent « pas encore lus ».
     */
    private fun publieEffacement(brut: Effacement): Effacement {
        val v = etat.value
        val avant = listOfNotNull(v.effacement?.a, v.defauts?.effacement?.a, dernierEffacement?.a).maxOrNull()
        val e = if (avant != null && brut.a <= avant) brut.copy(a = avant + 1) else brut
        dernierEffacement = e
        etat.update { it.copy(effacement = e, defauts = it.defauts?.copy(effacement = e)) }
        return e
    }

    /** Un code apparu entre au relevé tout de suite (l'autoradio peut s'éteindre), puis encore avec sa trame figée. */
    private suspend fun apparait(moteur: MoteurObd, c: CodeVu) {
        withContext(disque) { essaie { releves?.code(c) } }
        val figee = essaieSuspendu { moteur.trameFigee(c.code) }.orEmpty()
        if (figee.isNotEmpty()) withContext(disque) { essaie { releves?.code(c.copy(figee = figee)) } }
    }

    /** Une ligne par seconde (regardé deux fois : aucune seconde sautée). */
    private suspend fun boucleReleve(r: Releves) {
        try {
            while (true) {
                if (essaie { r.seconde(etat.value) } == true) signalReleves.trySend(Unit)
                delay(RELEVE_MS)
            }
        } finally {
            // L'arrêt demandé : le trajet vient d'être fermé (`termineTrajet`), le relevé se ferme ici, loin de l'affichage.
            essaie { r.seconde(etat.value) }
        }
    }

    /** Les relevés finis partent au démarrage, à la fin d'un trajet, au retour du réseau, puis au rythme que dit l'envoi. */
    private suspend fun boucleEnvoiReleves(r: Releves) {
        while (true) {
            val attente = essaieSuspendu { r.envoie() }
            if (attente == null) signalReleves.receive() else withTimeoutOrNull(attente) { signalReleves.receive() }
        }
    }

    // ── Les trajets et l'envoi : à côté de la lecture, jamais sur son chemin ─────────────────────────────────────────

    private suspend fun boucleTrajets() {
        while (true) {
            delay(TIC_MS)
            val t = trajets ?: continue
            val fini = essaie { synchronized(verrouTrajets) { t.tic() } }
            publieTrajets()
            if (fini != null) depose { it.trajet(fini) }
        }
    }

    /** L'arrêt demandé par l'utilisateur : le trajet en cours se ferme et part dans la file. */
    fun termineTrajet() {
        val t = trajets ?: return
        val fini = essaie { synchronized(verrouTrajets) { t.termine() } }
        publieTrajets()
        if (fini != null) depose { it.trajet(fini) }
    }

    /** « Oublier cet appareil » : le trajet en cours et le dernier trajet s'en vont, sans partir dans la file. */
    fun oublieTrajets() {
        val t = trajets ?: return
        essaie { synchronized(verrouTrajets) { t.oublie() } }
        publieTrajets()
    }

    private fun publieTrajets() {
        val t = trajets ?: return
        essaie { synchronized(verrouTrajets) { t.enCours to t.dernier } }?.let { (c, d) -> etat.update { it.copy(trajet = c, dernierTrajet = d) } }
    }

    /** Le dernier instantané, une fois par seconde au plus, jamais gardé ; un dernier quand la lecture tombe (la voiture n'est plus là). */
    private suspend fun boucleDirect(e: Envoyeur) {
        var dernier: EtatVoiture? = null
        var enLecture = false
        while (true) {
            delay(DIRECT_MS)
            val v = etat.value
            val lecture = v.liaison == EtatLiaison.Lecture
            if ((lecture && v !== dernier && v.mesures.isNotEmpty()) || (!lecture && enLecture)) {
                dernier = v
                essaieSuspendu { e.direct(v) }
            }
            enLecture = lecture
        }
    }

    /** La file part à chaque nouvel élément, au retour du réseau, et toutes les 5 min tant qu'il reste quelque chose (de 5 s à 5 min après un échec). */
    private suspend fun boucleFile(e: Envoyeur) {
        var echecs = 0
        signalFile.trySend(Unit)  // ce qui restait d'avant part au démarrage
        while (true) {
            withTimeoutOrNull(Attente.file(echecs)) { signalFile.receive() }
            val avant = essaie { e.file() } ?: continue
            if (avant.enAttente == 0) { echecs = 0; etat.update { it.copy(file = avant) }; continue }
            val apres = essaieSuspendu { e.envoieFile() }
            echecs = if (apres == null || apres.enAttente > 0) echecs + 1 else 0
            (apres ?: essaie { e.file() })?.let { f -> etat.update { it.copy(file = f) } }
        }
    }

    /** Met un élément dans la file et la fait partir ; une panne de l'envoi ne touche jamais la lecture. */
    private fun depose(quoi: (Envoyeur) -> Unit) {
        val e = envoyeur ?: return
        essaie { quoi(e) }
        essaie { e.file() }?.let { f -> etat.update { it.copy(file = f) } }
        signalFile.trySend(Unit)
    }

    private fun <T> essaie(f: () -> T): T? = try { f() } catch (e: Exception) { journal.note("Envoi : ${e.javaClass.simpleName}"); null }

    private suspend fun <T> essaieSuspendu(f: suspend () -> T): T? =
        try { f() } catch (e: CancellationException) { throw e } catch (e: Exception) { journal.note("Envoi : ${e.javaClass.simpleName}"); null }

    private fun passeA(l: EtatLiaison) = etat.update { it.copy(liaison = l) }

    /** Montre [texte] dans la notification, à l'écran et au journal. */
    private fun annonce(texte: String) {
        if (etat.value.message != texte) journal.note(texte)
        etat.update { it.copy(message = texte) }
        dit(texte)
    }

    companion object {
        const val REGIME = 0x0C
        /** Au-delà, le régime de la lecture en boucle est trop vieux pour juger un effacement. */
        const val REGIME_MAX_MS = 2_000L
        const val DEFAUTS_MS = 60_000L
        const val EFFACEMENT_MAX_MS = 2 * 60_000L
        const val TIC_MS = 10_000L
        /** Le pseudo-numéro de la tension lue par l'adaptateur seul. */
        const val TENSION_ADAPTATEUR = 0x100
        /** Lecture ouverte mais calculateur muet : au-delà, la liaison est rouverte. */
        const val SILENCE_MS = 45_000L
        const val SILENCE_REVEIL_MS = 10_000L
        /** Une tentative plus jeune que cela au moment d'un réveil est encore bonne. */
        const val TENTATIVE_NEUVE_MS = 5_000L
        const val SOMMEIL_TOUR_MS = 5_000L
        const val SOMMEIL_MS = 15_000L
        const val DIRECT_MS = 1_000L
        const val RELEVE_MS = 500L
    }
}

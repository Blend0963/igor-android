// Igor Connect (AGPL-3.0, voir LICENSE) : le pilote de la montre, sans Android (essayable sur la JVM).
package work.igor.connect

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Appairer
import work.igor.connect.contrat.Appel
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EffacerAgps
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.ResultatAgps
import work.igor.connect.contrat.EtapeParcours
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.PointsFichier
import work.igor.connect.contrat.RaisonParcours
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.ImportEtat
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.RaisonImport
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Meteo
import work.igor.connect.contrat.Musique
import work.igor.connect.contrat.Notifier
import work.igor.connect.contrat.Oublier
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Reglages
import work.igor.connect.contrat.Retirer
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.SorteDemande
import work.igor.connect.contrat.Synchroniser
import work.igor.connect.contrat.Annoncer
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire
import work.igor.connect.fit.Lecteur
import work.igor.connect.fit.Lu
import work.igor.connect.fit.ParcoursFit
import work.igor.connect.montre.EtatSession
import work.igor.connect.montre.Notifications
import work.igor.connect.montre.Ouverture
import work.igor.connect.montre.Rangement
import work.igor.connect.montre.Session
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext

/**
 * Le pilote : il reçoit les ordres d'Igor ([recevoir]), tient une Session par connexion à la montre, synchronise à
 * chaque retour de la montre puis toutes les `synchroMin` minutes, lit chaque fichier reçu avec le Lecteur, range la
 * donnée du contrat dans le Dépôt et l'annonce à Igor (Disponible). Il relaie le pouls en direct (seulement pendant un
 * abonnement), les notifications et les réponses de la montre. Depuis M2 : il garde la dernière météo d'Igor (Dépôt)
 * et la sert à la montre, prévient Igor quand elle est absente ou vieille, relaie « trouver le téléphone » et les
 * commandes de musique, et donne à la montre ce qui joue (gardé en mémoire tant que la montre est absente). Rien
 * d'Android ici : le Bluetooth est derrière
 * [Liaison], Igor derrière [Sortie].
 */
class Pilote(
    private val depot: Depot,
    private val liaison: Liaison,
    private val journal: Journal,
    private val horloge: () -> Long,
    private val scope: CoroutineScope,
    private val io: CoroutineContext = Dispatchers.IO,
    private val zone: ZoneId = ZoneId.systemDefault(),
    /** La lecture d'un fichier FIT (remplaçable dans les essais). */
    private val lecteur: (ByteArray, Long?, ZoneId) -> Lu = { o, s, z -> Lecteur.lire(o, s, z) },
    /** La construction et la relecture du FIT d'un parcours (remplaçables dans les essais). */
    private val construire: (String, DoubleArray, DoubleArray, DoubleArray, Boolean, Long) -> ByteArray = ParcoursFit::construis,
    private val relire: (ByteArray, DoubleArray, DoubleArray) -> Boolean = ParcoursFit::relis,
) {
    /** Le seul destinataire (l'application Igor liée) ; null quand personne n'écoute. */
    @Volatile var client: Sortie? = null

    private val _etat = MutableStateFlow(Etat(connectee = false, derniereSynchro = depot.derniereSynchro))
    val etat: StateFlow<Etat> = _etat.asStateFlow()

    private val _pouls = MutableSharedFlow<Pouls>(extraBufferCapacity = 16, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Le pouls en direct, pendant un abonnement seulement ; jamais gardé. */
    val pouls: SharedFlow<Pouls> = _pouls.asSharedFlow()

    private val ordres = Channel<VersConnect>(Channel.UNLIMITED)
    private val versMontre = Channel<VersConnect>(Channel.UNLIMITED) // Notifier, Retirer, Appel, Meteo, Musique
    private val demandeSynchro = Channel<Unit>(Channel.CONFLATED)
    private val aLire = Channel<Unit>(Channel.CONFLATED)
    private val reveil = Channel<Unit>(Channel.CONFLATED)
    private val directVoulu = MutableStateFlow(false)
    @Volatile private var session: Session? = null
    /** Ce qui joue sur le téléphone : donné à la montre à chaque connexion. Jamais écrit sur le disque. */
    @Volatile private var musique: Musique? = null
    /** Les notifications reçues pendant l'absence de la montre (mémoire seulement), données à son retour. */
    private val enAttente = FileNotifications(horloge)
    /** Le dernier diagnostic de la montre (mémoire seulement), redonné à un nouveau client. */
    @Volatile private var diagnostic: Diagnostic? = null
    /** Le diagnostic de la session en cours, une fois la première synchronisation faite ; null sans montre. */
    @Volatile private var diagnosticSession: (() -> Diagnostic)? = null
    /** Les numéros des messages FIT non reconnus par le Lecteur, cumulés sur les fichiers lus (pour le diagnostic). */
    private val inconnus = sortedSetOf<Int>()
    @Volatile private var derniereDemandeMeteo: Long? = null
    @Volatile private var dernierJournalMeteo: Long? = null
    private var boucle: Job? = null
    private var demarre = false

    /** Le rangement donné à la Session : le Dépôt, et le signal de lire ce qui vient d'arriver. */
    private val rangement = object : Rangement {
        override fun garder(nom: String, type: Int, octets: ByteArray): String =
            depot.garder(nom, type, octets).also { aLire.trySend(Unit) }

        override fun dejaRecu(cle: String): Boolean = depot.dejaRecu(cle)
    }

    init {
        // Les données satellites : chaque demande de la montre est dite à Igor (l'écran « Données satellites »).
        depot.agps.quandDemande = { r ->
            if (r == ResultatAgps.SERVI) journal.note(Evenement.AgpsServi)
            envoyer(depot.agps.etat())
            // Un chemin nouveau : le diagnostic de la connexion repart.
            diagnosticSession?.invoke()?.let { d -> if (d.agps != diagnostic?.agps) envoyerDiagnostic(d) }
        }
    }

    @Synchronized
    fun demarrer() {
        if (demarre) return
        demarre = true
        scope.launch(io) {
            runCatching { depot.purger() }
            for (o in ordres) {
                try {
                    traiter(o)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Un ordre qui échoue n'arrête pas les suivants.
                }
            }
        }
        scope.launch(io) { for (s in aLire) lireLesEntrants() }
        aLire.trySend(Unit) // ce qui a été reçu avant un arrêt de l'application
        boucle = lancerLaBoucle()
    }

    /** Un ordre d'Igor (ou de l'écran « Essai ») ; il est traité dans l'ordre d'arrivée, sans attendre ici. */
    fun recevoir(ordre: VersConnect) {
        ordres.trySend(ordre)
    }

    // ---------- Envoyer un parcours à la montre ----------

    private val envoiEnCours = AtomicBoolean(false)

    /** montre-fin § 4 : points, alarmes, trouver la montre, agenda et position (voir FinMontre.kt). */
    private val fin = FinMontre(scope, io, journal, horloge, { session }, envoiEnCours, ::envoyer)

    /**
     * Un parcours d'Igor ([EnvoyerParcours] et ses points, au format de [PointsFichier]) : lu, construit en FIT de
     * parcours, relu, puis envoyé à la montre ; Igor reçoit des [ParcoursEtat] (envoi, puis envoyé ou refusé). Un envoi
     * à la fois. Le journal ne dit que « envoyé » ou « refusé » : ni nom, ni coordonnée.
     */
    fun parcours(m: EnvoyerParcours, octets: ByteArray?) {
        if (!envoiEnCours.compareAndSet(false, true)) {
            envoyer(ParcoursEtat(m.id, EtapeParcours.Refuse, raison = RaisonParcours.OCCUPE))
            return
        }
        scope.launch(io) {
            try {
                val raison = try {
                    envoyerParcours(m, octets)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    RaisonParcours.INVALIDE
                }
                if (raison == null) {
                    journal.note(Evenement.ParcoursEnvoye)
                    envoyer(ParcoursEtat(m.id, EtapeParcours.Envoye, 100))
                } else {
                    journal.note(Evenement.ParcoursRefuse)
                    envoyer(ParcoursEtat(m.id, EtapeParcours.Refuse, raison = raison))
                }
            } finally {
                envoiEnCours.set(false)
            }
        }
    }

    private suspend fun envoyerParcours(m: EnvoyerParcours, octets: ByteArray?): String? {
        val (lat, lon, ele) = octets?.let { PointsFichier.lis(it, m.points) } ?: return RaisonParcours.INVALIDE
        val s = session ?: return RaisonParcours.MONTRE_ABSENTE
        val fit = construire(Wire.nomParcours(m.nom), lat, lon, ele, m.virages, horloge() / 1000)
        // Un fichier que nous ne savons pas relire ne part pas.
        if (!relire(fit, lat, lon)) return RaisonParcours.INVALIDE
        envoyer(ParcoursEtat(m.id, EtapeParcours.Envoi, 0))
        var dit = 0
        return s.envoyerParcours(fit) { p ->
            // À chaque point de plus : un envoi lent (Bluetooth faible) donne quand même signe de vie au téléphone.
            if (p > dit && p < 100) {
                dit = p
                envoyer(ParcoursEtat(m.id, EtapeParcours.Envoi, dit))
            }
        }
    }

    // ---------- Les données satellites (AGPS) ----------

    /**
     * Le fichier de données satellites choisi dans Igor pour un chemin demandé par la montre ([DonneesAgps] et ses
     * octets, ou null s'ils n'ont pas pu être lus) : vérifié et gardé par [DepotAgps], servi à la prochaine demande.
     * Igor reçoit un [work.igor.connect.contrat.AgpsEtat] (avec la raison d'un refus). Les chemins demandés, pour
     * `Diagnostic.agps` : `depot.agps.chemins()`.
     */
    fun agps(m: DonneesAgps, octets: ByteArray?) {
        scope.launch(io) {
            val refus = try {
                depot.agps.garder(m, octets)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                ResultatAgps.FORMAT
            }
            if (refus != null) journal.note(Evenement.AgpsRefuse)
            envoyer(depot.agps.etat())
        }
    }

    // ---------- Importer l'historique de Gadgetbridge ----------

    /**
     * Un fichier FIT d'un export de Gadgetbridge ([ImporterFit] et ses octets, ou null s'ils n'ont pas pu être lus) :
     * vérifié (taille, type, nom, en-tête FIT), puis rangé avec les fichiers reçus de la montre ; la suite est la même
     * (lecture, Disponible). Igor reçoit un [ImportEtat] : rangé ou refusé. Le journal ne dit que « refusé ».
     */
    fun importer(m: ImporterFit, octets: ByteArray?) {
        scope.launch(io) {
            val raison = try {
                importerFichier(m, octets)
            } catch (e: CancellationException) {
                throw e
            } catch (_: IOException) {
                RaisonImport.STOCKAGE
            } catch (_: Exception) {
                RaisonImport.INVALIDE
            }
            if (raison != null) journal.note(Evenement.ImportRefuse)
            envoyer(ImportEtat(m.id, raison == null, raison))
        }
    }

    private fun importerFichier(m: ImporterFit, octets: ByteArray?): String? {
        // L'historique appartient à la montre appairée : sans elle (ou après « Oublier »), rien n'est gardé.
        if (!liaison.appairee.value) return RaisonImport.NON_APPAIREE
        if (m.taille > ImporterFit.TAILLE_MAX || (octets != null && octets.size > ImporterFit.TAILLE_MAX)) return RaisonImport.TROP_GROS
        if (m.typeFit !in ImporterFit.TYPES) return RaisonImport.TYPE
        if (!ImporterFit.nomValide(m.nom) || !Depot.valide(m.nom)) return RaisonImport.NOM
        if (octets == null || octets.size.toLong() != m.taille || !enteteFit(octets)) return RaisonImport.INVALIDE
        depot.garderImporte(m.nom, m.typeFit, octets)
        aLire.trySend(Unit)
        return null
    }

    /** Un en-tête FIT : 12 ou 14 octets, « .FIT » aux octets 8 à 11. */
    private fun enteteFit(o: ByteArray): Boolean =
        o.size >= 14 && (o[0].toInt() == 12 || o[0].toInt() == 14) && String(o, 8, 4, Charsets.US_ASCII) == ".FIT"

    /** Un nouveau client : l'état, puis tout ce qui attend encore son accusé. */
    fun annoncer() {
        val c = client ?: return
        runCatching {
            c.message(_etat.value)
            diagnostic?.let { c.message(it) }
            c.message(depot.agps.etat())
            depot.disponibles().forEach { c.message(it) }
        }
    }

    /** Igor n'écoute plus : le pouls en direct s'arrête (la batterie de la montre d'abord). */
    fun clientParti() {
        client = null
        directVoulu.value = false
    }

    /** La montre est revenue à portée (Android l'a vue) : on n'attend pas la fin de la pause pour s'y connecter. */
    fun montreRevenue() {
        reveil.trySend(Unit)
    }

    // ---------- Les ordres ----------

    private suspend fun traiter(o: VersConnect) {
        when (o) {
            // Montre absente (hors de portée, Bluetooth coupé, mode furtif) : les notifications attendent son retour.
            is Notifier -> if (session != null) versMontre.trySend(o) else {
                enAttente.garder(o)
                journal.note(Evenement.NotificationEnFile)
            }
            is Retirer -> {
                enAttente.retirer(o.id)
                if (session != null) versMontre.trySend(o)
            }
            is Appel -> if (session != null) versMontre.trySend(o)
            is Direct -> directVoulu.value = o.actif
            Synchroniser -> {
                demandeSynchro.trySend(Unit)
                if (session == null) reveil.trySend(Unit)
            }
            is Lire -> {
                val d = depot.stockee(o.id) ?: return
                client?.fichier(Fichier(o.id, d.sorte, d.typeFit), d.fichier)
                journal.note(Evenement.DonneeLue)
            }
            is Accuser -> if (depot.accuser(o.id)) journal.note(Evenement.DonneeAccusee)
            Annoncer -> runCatching { depot.disponibles().forEach { annoncer(it) } }
            is Reglages -> if (o.synchroMin in SYNCHROS) depot.synchroMin = o.synchroMin
            Appairer -> {
                journal.note(Evenement.Appairage)
                liaison.appairer()
            }
            Oublier -> oublier()
            is Meteo -> {
                depot.garderMeteo(o)
                if (session != null) versMontre.trySend(o)
            }
            is Musique -> {
                musique = o
                if (session != null) versMontre.trySend(o)
            }
            // Un parcours (ou un fichier importé) arrive avec ses octets, par un fichier : voir parcours() et importer().
            is EnvoyerParcours, is ImporterFit, is DonneesAgps -> Unit
            is EffacerAgps -> {
                depot.agps.effacer(o.chemin)
                envoyer(depot.agps.etat())
            }
            else -> fin.traiter(o)
        }
    }

    private suspend fun oublier() {
        boucle?.cancelAndJoin()
        session = null
        directVoulu.value = false
        musique = null
        enAttente.vider()
        diagnostic = null
        synchronized(inconnus) { inconnus.clear() }
        derniereDemandeMeteo = null
        fin.oublier()
        runCatching { liaison.oublier() }
        depot.toutEffacer()
        journal.effacer()
        journal.note(Evenement.Oubli)
        publier(Etat(connectee = false))
        boucle = lancerLaBoucle()
    }

    // ---------- La montre ----------

    private fun lancerLaBoucle(): Job = scope.launch {
        liaison.appairee.collectLatest { appairee -> if (appairee) tenirLaMontre() }
    }

    /** Se connecter, tenir la session jusqu'à la coupure, puis recommencer (pauses croissantes après un échec). */
    private suspend fun tenirLaMontre() {
        var echecs = 0
        while (true) {
            val connexion = try {
                liaison.connecter()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (connexion == null) {
                journal.note(Evenement.ConnexionEchouee)
                patienter(PAUSES[minOf(echecs, PAUSES.lastIndex)])
                echecs++
                continue
            }
            echecs = 0
            try {
                tenir(connexion)
            } finally {
                session = null
                runCatching { connexion.fermer() }
                publier(_etat.value.copy(connectee = false, batterie = null, direct = false, enCharge = null))
            }
            patienter(PAUSE_APRES_COUPURE)
        }
    }

    private suspend fun patienter(ms: Long) {
        withTimeoutOrNull(ms) { reveil.receive() }
    }

    private suspend fun tenir(c: Connexion) = coroutineScope {
        val travail = SupervisorJob(coroutineContext[Job])
        val portee = CoroutineScope(coroutineContext + io + travail)
        try {
            val s = Session(c.gatt, horloge, rangement, portee, depot.agps)
            val ouverture = s.ouvrir(c.premiere)
            if (ouverture !is Ouverture.Ok) {
                journal.note(Evenement.OuvertureEchouee)
                return@coroutineScope
            }
            s.etat.value.numeroSerie?.let { depot.numeroSerie = it }
            while (versMontre.tryReceive().isSuccess) Unit // les ordres d'avant la connexion sont périmés
            s.donnerMeteo(runCatching { depot.meteo() }.getOrNull())
            fin.nouvelleSession(s)
            session = s
            // Ce qui a été envoyé pendant l'absence de la montre (20 au plus, de moins de 2 h, sans les retirées).
            enAttente.vider().forEach { versMontre.trySend(it) }
            journal.note(Evenement.MontreConnectee)
            val notifs = Notifications(s)
            portee.launch { s.etat.collect { publier(it) } }
            portee.launch {
                s.pouls.collect { p ->
                    if (!directVoulu.value) return@collect
                    // 255 (ou 0) : la montre n'a pas de mesure (retirée du poignet) ; jamais pris pour un pouls.
                    if (!Pouls.valide(p.bpm)) return@collect
                    val m = Pouls(p.t, p.bpm, p.repos?.takeIf { Pouls.valide(it) })
                    _pouls.tryEmit(m)
                    envoyer(m)
                }
            }
            portee.launch { notifs.demandes.collect { envoyer(it) } }
            portee.launch {
                s.demandes.collect { d ->
                    if (d.sorte == SorteDemande.TrouverTelephone) journal.note(Evenement.TrouverTelephone)
                    envoyer(d)
                }
            }
            portee.launch { s.meteoDemandee.collect { meteoDemandee(it) } }
            portee.launch {
                // Ce qu'Igor a donné pendant l'absence de la montre : la météo gardée et ce qui joue.
                s.pousserMeteo()
                musique?.let { s.musique(it) }
                for (o in versMontre) when (o) {
                    is Notifier -> notifs.notifier(o)
                    is Retirer -> notifs.retirer(o.id)
                    is Appel -> notifs.appel(o)
                    is Meteo -> {
                        s.donnerMeteo(o)
                        s.pousserMeteo()
                    }
                    is Musique -> s.musique(o)
                    else -> Unit
                }
            }
            portee.launch {
                var avant = false
                directVoulu.collect { voulu ->
                    val fait = s.direct(voulu)
                    when {
                        voulu && fait -> journal.note(Evenement.DirectOuvert)
                        voulu -> journal.note(Evenement.DirectRefuse)
                        avant -> journal.note(Evenement.DirectFerme)
                    }
                    avant = voulu && fait
                }
            }
            // Le diagnostic, à chaque connexion : après la première synchronisation (le répertoire est lu), puis à
            // chaque nouveau chemin de données satellites demandé par la montre (voir init).
            portee.launch {
                synchroniserSouvent(s) {
                    diagnosticSession = { diagnosticDe(s, ouverture) }
                    envoyerDiagnostic(diagnosticDe(s, ouverture))
                }
            }

            s.etat.first { !it.connectee }
            journal.note(Evenement.MontrePerdue)
            s.fermer()
        } finally {
            diagnosticSession = null
            travail.cancel()
        }
    }

    /**
     * À chaque connexion (la montre revient), puis toutes les synchroMin minutes ou sur demande. [apresPremiere] : après
     * la première synchronisation de la connexion (le répertoire de la montre est alors lu), le diagnostic.
     */
    private suspend fun synchroniserSouvent(s: Session, apresPremiere: () -> Unit = {}) {
        while (demandeSynchro.tryReceive().isSuccess) Unit
        var premiere = true
        while (true) {
            journal.note(Evenement.SynchroDebut)
            s.synchroniser()
            if (s.etat.value.connectee) {
                depot.derniereSynchro = horloge()
                publier(s.etat.value)
                journal.note(Evenement.SynchroFinie)
                if (premiere) {
                    premiere = false
                    apresPremiere()
                }
            }
            aLire.trySend(Unit)
            withTimeoutOrNull(depot.synchroMin * 60_000L) { demandeSynchro.receive() }
        }
    }

    /**
     * La montre a demandé la météo ([servie] : elle l'a eue). Sans météo gardée, ou gardée depuis plus de 30 min,
     * Igor est prévenu (Demande Meteo), au plus une fois par 10 min. Le journal ne dit que « météo servie », au plus
     * une fois par 5 min (la montre demande l'actuelle, les heures et les jours d'un coup).
     */
    private fun meteoDemandee(servie: Boolean) {
        val t = horloge()
        if (servie && dernierJournalMeteo.let { it == null || t - it >= JOURNAL_METEO_MS }) {
            dernierJournalMeteo = t
            journal.note(Evenement.MeteoServie)
        }
        val recue = depot.meteoRecue
        val aRenouveler = !servie || recue == null || t - recue > METEO_VIEILLE_MS
        if (!aRenouveler) return
        if (derniereDemandeMeteo.let { it != null && t - it < DEMANDE_METEO_MS }) return
        derniereDemandeMeteo = t
        envoyer(Demande(SorteDemande.Meteo))
    }

    // ---------- Les fichiers reçus ----------

    /**
     * Lit chaque fichier reçu : la donnée va au Dépôt et est annoncée ; un fichier abîmé va de côté. Un fichier qui n'est
     * ni une activité, ni un suivi, ni un sommeil ([TYPES_LUS]) est d'abord gardé tel quel (Sorte.Brut, avec son type) :
     * rien n'est jeté, même quand le Lecteur en tire aussi un jour. Plus gros que [BRUT_MAX], ou sans en-tête FIT
     * ([enteteFit]), il va de côté.
     */
    private suspend fun lireLesEntrants() = withContext(io) {
        for (e in depot.entrants()) {
            val brut = e.type !in TYPES_LUS
            if (brut && e.fichier.length() > BRUT_MAX) {
                runCatching { depot.mettreDeCote(e) }
                journal.note(Evenement.FichierTropGros)
                continue
            }
            val octets = try {
                depot.lireEntrant(e)
            } catch (_: IOException) {
                continue
            }
            if (brut && !enteteFit(octets)) {
                // Pas un FIT (un rapport d'erreur, un XML…) : le site le refuserait ; de côté, comme avant les bruts.
                runCatching { depot.mettreDeCote(e) }
                journal.note(Evenement.FichierAbime)
                continue
            }
            try {
                if (brut) {
                    annoncer(depot.ecrire(idBrut(e.cle), Sorte.Brut, octets, e.type))
                    journal.note(Evenement.FichierBrut)
                }
                val lu = lecteur(octets, depot.numeroSerie, zone)
                if (noterInconnus(lu.inconnus)) diagnostic?.let { envoyerDiagnostic(it.copy(inconnus = inconnusVus())) }
                when (lu) {
                    is Lu.UneSeance -> {
                        val s = lu.seance
                        // Le FIT brut d'abord : la séance annoncée peut toujours y renvoyer.
                        s.fitId?.let { annoncer(depot.ecrire(it, Sorte.Fit, octets)) }
                        annoncer(depot.ecrire(s.id, Sorte.Seance, Wire.encode(s).toByteArray()))
                        journal.note(Evenement.SeanceRecue)
                    }
                    is Lu.UnJour -> lu.jours.forEach { j ->
                        // Un fichier de suivi par moment de la journée : l'identifiant porte la clé du fichier, sans sa taille
                        // (le même fichier relu plus gros remplace alors sa première lecture au lieu de s'y ajouter).
                        annoncer(depot.ecrire("j-${j.date}-${sansTaille(e.cle)}", Sorte.Jour, Wire.encode(j).toByteArray()))
                        journal.note(Evenement.JourRecu)
                    }
                    is Lu.UneNuit -> {
                        annoncer(depot.ecrire(lu.nuit.id, Sorte.Nuit, Wire.encode(lu.nuit).toByteArray()))
                        journal.note(Evenement.NuitRecue)
                    }
                    // Un type lu par Igor, sans donnée dedans (un suivi vide…) : rien à garder.
                    is Lu.Autre -> if (!brut) journal.note(Evenement.FichierIgnore)
                    is Lu.Abime -> if (!brut) {
                        depot.mettreDeCote(e)
                        journal.note(Evenement.FichierAbime)
                        continue
                    } // un brut illisible pour le Lecteur est déjà gardé tel quel : rien de plus à faire
                }
                depot.oublierEntrant(e)
            } catch (c: CancellationException) {
                throw c
            } catch (_: IOException) {
                journal.note(Evenement.RangementImpossible) // stockage : on réessaiera à la prochaine lecture
            } catch (_: Throwable) {
                // Un identifiant refusé, une donnée impossible à écrire, ou même une Error (pile, mémoire) : de côté,
                // sinon le même fichier ferait planter Connect à chaque démarrage.
                runCatching { depot.mettreDeCote(e) }
                journal.note(Evenement.FichierAbime)
            }
        }
    }

    // ---------- Le diagnostic ----------

    /**
     * Ce que la montre annonce d'elle-même : protocole, capacités, répertoire (type, sous-type, taille, archivé) et
     * chemins de données satellites demandés (AGPS, ceux de [DepotAgps.chemins]). Rien de personnel : ni nom de fichier, ni date, ni position.
     * `inconnus` : les numéros de messages FIT que le Lecteur n'a pas reconnus, cumulés sur les fichiers lus ; un
     * nouveau numéro fait repartir le diagnostic.
     */
    private fun diagnosticDe(s: Session, o: Ouverture.Ok) = Diagnostic(
        protocole = o.protocole,
        capacites = o.capacites.sorted().take(Diagnostic.MAX),
        fichiers = s.repertoire.value.take(Diagnostic.MAX),
        inconnus = inconnusVus(),
        agps = depot.agps.chemins().take(Diagnostic.MAX),
    )

    /** Vrai si un numéro nouveau est apparu. */
    private fun noterInconnus(n: Set<Int>): Boolean = synchronized(inconnus) {
        if (n.isEmpty()) return false
        val avant = inconnus.size
        n.forEach { if (inconnus.size < Diagnostic.MAX) inconnus += it }
        inconnus.size != avant
    }

    private fun inconnusVus(): List<Int> = synchronized(inconnus) { inconnus.toList() }

    private fun envoyerDiagnostic(d: Diagnostic) {
        diagnostic = d
        envoyer(d)
        journal.note(Evenement.DiagnosticEnvoye)
    }

    // ---------- Vers Igor ----------

    private fun annoncer(m: DeConnect) = envoyer(m)

    private fun envoyer(m: DeConnect) {
        runCatching { client?.message(m) }
    }

    private fun publier(e: EtatSession) = publier(
        Etat(
            connectee = e.connectee,
            batterie = e.batterie,
            derniereSynchro = depot.derniereSynchro,
            nom = e.nom,
            direct = e.direct,
            enCharge = e.enCharge,
            micrologiciel = e.micrologiciel,
            enAttente = runCatching { depot.entrants().size + depot.disponibles().size }.getOrNull(),
        ),
    )

    @Synchronized
    private fun publier(e: Etat) {
        if (_etat.value == e) return
        _etat.value = e
        envoyer(e)
    }

    internal companion object {
        /** Les types FIT que le Lecteur range en données du contrat : activité (4), suivi (32), sommeil (49). */
        val TYPES_LUS = setOf(4, 32, 49)
        /** Un fichier gardé tel quel plus gros que cela va de côté (le site en refuse au-delà). */
        const val BRUT_MAX = 4L * 1024 * 1024
        /** La clé d'un fichier de la montre sans sa taille (type, index, date) : ce qui ne change pas quand il grossit. */
        private val AVEC_TAILLE = Regex("(\\d+-\\d+-\\d+)-\\d+")
        fun sansTaille(cle: String): String = AVEC_TAILLE.matchEntire(cle)?.groupValues?.get(1) ?: cle
        /** L'identifiant d'un fichier gardé tel quel : la clé du fichier de la montre, sans sa taille. */
        fun idBrut(cle: String) = "b-${sansTaille(cle)}"
        val SYNCHROS = setOf(5, 15, 30, 60)
        /** Les pauses après une connexion échouée : 10 s, 30 s, 1 min, 2 min, puis 5 min. */
        val PAUSES = longArrayOf(10_000L, 30_000L, 60_000L, 120_000L, 300_000L)
        const val PAUSE_APRES_COUPURE = 5_000L
        const val METEO_VIEILLE_MS = 30 * 60_000L
        const val DEMANDE_METEO_MS = 10 * 60_000L
        const val JOURNAL_METEO_MS = 5 * 60_000L
    }
}

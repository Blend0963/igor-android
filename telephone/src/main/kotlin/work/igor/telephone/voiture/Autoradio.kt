package work.igor.telephone.voiture

import work.igor.voiture.ecrans.parler.ChoixMicro
import work.igor.voiture.ecrans.parler.ReglageMicro
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import work.igor.commun.ActionOutcome
import work.igor.commun.DeviceOrder
import work.igor.commun.DeviceRules
import work.igor.commun.LinkStatus
import work.igor.commun.PhoneAction
import work.igor.commun.Porte
import work.igor.commun.voiture.ArretStation
import work.igor.commun.voiture.ClientPompe
import work.igor.commun.SiteException
import work.igor.commun.meteo.LieuMeteo
import work.igor.commun.meteo.ClientMeteo
import work.igor.commun.Results
import work.igor.commun.Saved
import work.igor.commun.SiteClient
import work.igor.telephone.Connection
import work.igor.telephone.ConnectionListener
import work.igor.telephone.House
import work.igor.telephone.Kiosk
import work.igor.telephone.Notices
import work.igor.telephone.Site
import work.igor.telephone.Store
import work.igor.telephone.actions.LigneIgor
import work.igor.telephone.actions.RemotePhone
import work.igor.telephone.musique.EnceinteAppareil
import work.igor.telephone.position.LocationAccess
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Memoire
import work.igor.voiture.android.Adaptateur
import work.igor.voiture.android.Branchements
import work.igor.voiture.android.FabriqueMoteur
import work.igor.voiture.android.HorlogeAndroid
import work.igor.voiture.android.Lien
import work.igor.voiture.android.Reglages
import work.igor.voiture.android.ReglagesVoiture
import work.igor.voiture.android.SuiviTrajets
import work.igor.voiture.android.Veille
import work.igor.voiture.android.Voiture
import work.igor.voiture.android.bluetooth.Adaptateurs
import work.igor.voiture.android.bluetooth.RechercheAdaptateurs
import work.igor.voiture.android.gps.GpsUsb
import work.igor.voiture.android.gps.PositionFictive
import work.igor.voiture.android.portail.PortailUsb
import work.igor.voiture.portail.PortailInterphone
import work.igor.voiture.portail.PortailVu
import work.igor.voiture.ecrans.ApplicationVue
import work.igor.voiture.ecrans.CarnetVu
import work.igor.voiture.ecrans.ChampMoteur
import work.igor.voiture.ecrans.ChiffresMoteur
import work.igor.voiture.ecrans.EcranSysteme
import work.igor.voiture.ecrans.EtatLien
import work.igor.voiture.ecrans.GenreApplication
import work.igor.voiture.ecrans.GesteAutoradio
import work.igor.voiture.ecrans.Interrupteur
import work.igor.voiture.ecrans.PortesAutoradio
import work.igor.voiture.ecrans.ReglagesAutoradio
import work.igor.voiture.ecrans.ReglagesVus
import work.igor.voiture.ecrans.RouteVue
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.envoi.Geste
import work.igor.voiture.igor.EcheanceIgor
import work.igor.voiture.ecrans.TelephoneVu
import work.igor.voiture.envoi.Carnet
import work.igor.voiture.envoi.ArretFile
import work.igor.voiture.envoi.CarnetGarde
import work.igor.voiture.envoi.ClientVoiture
import work.igor.voiture.envoi.FileEnvoi
import work.igor.voiture.envoi.OrdresObd
import work.igor.voiture.gps.EtatGpsUsb
import work.igor.voiture.obd.ChoixMesures
import work.igor.voiture.trajet.SuiviTrajet
import work.igor.voiture.trajet.KmVivant
import work.igor.voiture.trajet.KmVu
import work.igor.voiture.trajet.SortRecalage
import work.igor.voiture.envoi.EtatElement
import java.io.File

/**
 * L'autoradio dans l'application (plan 7, § 5) : l'assemblage. Il relie le service de la voiture (lot A3) à l'OBD et
 * aux trajets (lot A1), à l'envoi à Igor (lot A2), au GPS (lot A4), et donne aux écrans (lot A5) leur `PortesAutoradio`.
 *
 * Tout ce qui touche la voiture marche sans le site (ni réseau ni appairage). Ce qui passe par le site passe par sa
 * porte signée ; l'application ne parle jamais à Home Assistant. La logique (conversions, aiguillage des gestes,
 * adaptateurs) est dans Conversions.kt, Aiguillage.kt et Adaptateurs.kt, essayée sans Android ; ici, seulement Android.
 */
// Seul le contexte de l'application est gardé.
@SuppressLint("StaticFieldLeak")
object Autoradio {
    /** Ce que seul l'écran (l'activité) sait faire ; posé par MainActivity tant qu'elle existe. */
    interface Ecran {
        /** Demande des permissions à l'utilisateur ; [suite] : toutes accordées ? */
        fun demande(permissions: List<String>, suite: (Boolean) -> Unit)
        /** Les réglages de l'application (derrière son verrou). */
        fun reglages()
        fun notifications()
        /** « Oublier cet appareil », comme dans les réglages. */
        fun oublie()
        /** Le fichier du tunnel, choisi sur l'appareil ou une clé USB ; [suite] reçoit son texte, null s'il est illisible. */
        fun fichierTunnel(suite: (String?) -> Unit)
        /** La question d'Android pour le tunnel. */
        fun accordTunnel(question: Intent, suite: (Boolean) -> Unit)
    }

    @Volatile var ecran: Ecran? = null

    private const val CLE_TRAJETS = "voiture.trajets"
    private const val CLE_REPRENDRE = "voiture.reprendre"
    private const val CLE_ECRAN = "ecran.allume"
    private const val CLE_IGNORES = "defauts.ignores"
    /** Le dernier prix au litre tapé dans « Plein fait » (prérempli la fois suivante). */
    private const val CLE_NOMS_PORTAILS = "portails.noms"
    private const val CLE_LIEUX_PORTAILS = "portails.lieux"
    private const val CLE_DERNIER_PRIX = "plein.dernier_prix"
    private const val CLE_ARRET = "plein.arret"
    private const val CLE_PLEIN_A_NOTER = "plein.a_noter"
    /** « Lire les messages à leur arrivée » : éteint au départ ("1" : allumé). */
    private const val CLE_LECTURE_MESSAGES = "messages.lecture-auto"
    private const val CLE_PILOTER_DEEZER = "deezer.piloter"
    private const val CLE_SANS_CROQUIS = "route.sans.croquis"
    private const val CLE_VOLANT = "volant.boutons"
    private const val CLE_SON_DEMARRAGE = "demarrage.son"
    private const val CARNET_MS = 5 * 60_000L
    /** Le rythme auquel la position est regardée pour la météo ; la demande au site, elle, suit [MeteoDirecte]. */
    private const val METEO_TOUR_MS = 10_000L
    /** L'autonomie doit rester posée deux secondes pour être crue ([work.igor.voiture.can.JaugeBord]). */
    private const val MESURE_MS = 5_000L
    private const val TRAJETS_MS = 30_000L
    private const val APPLICATIONS_MAX = 40

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: Context
    private val memoire by lazy { ReglagesVoiture(app) }
    private val reglages: Reglages get() = memoire.reglages
    /** La file est dans le stockage lisible avant le déverrouillage, comme les réglages : la lecture démarre avec l'autoradio. */
    private val file by lazy { FileEnvoi(File(app.createDeviceProtectedStorageContext().filesDir, "voiture-file"), HorlogeAndroid) }
    /** Les relevés des trajets, à côté de la file et dans le même stockage. */
    private val releves by lazy { RelevesAutoradio(File(app.createDeviceProtectedStorageContext().filesDir, "voiture-releves"), memoire, HorlogeAndroid) { porte() } }
    private val envoyeur by lazy { EnvoyeurIgor({ porte() }, file, { reglages.nomVoiture }, HorlogeAndroid) }
    private val gps by lazy { GpsUsb(app, memoire, Voiture.journal) }
    private val portail by lazy { PortailUsb(app, Voiture.journal) { gps.priseLibre() } }
    /** Le portail de l'interphone. L'ouverture prend jusqu'à 45 s côté site : elle a son client, plus patient. */
    private val interphone by lazy {
        PortailInterphone({ porte() }, { runCatching { Site.client(app, readTimeoutMs = 55_000)?.porte() }.getOrNull() }, Voiture::signale)
    }
    private val recherche by lazy { RechercheAdaptateurs(app) }
    /**
     * Le kilométrage vivant : celui du carnet, plus la distance que le suivi des trajets a intégrée depuis ; un recalage
     * saisi ici compte tout de suite. Gardé avec les réglages de la voiture (la lecture démarre avant le déverrouillage).
     */
    private val kmVivant by lazy {
        KmVivant(memoire) { id ->
            when (file.etatDe(id)) {
                EtatElement.EnAttente -> SortRecalage.EnAttente
                EtatElement.MisDeCote -> SortRecalage.MisDeCote
                EtatElement.Parti -> SortRecalage.Fait
            }
        }
    }
    /** Le carnet gardé : la seule donnée de la maison sur l'autoradio, dans le stockage protégé par le verrou de l'appareil. */
    private val carnetGarde by lazy { CarnetGarde(MemoirePrefs(app, "voiture-carnet")) }

    /** La musique qui joue sur l'autoradio même (accès aux notifications d'Igor sur l'autoradio). */
    private val musique by lazy { MusiqueLocale(app, enceinte) { v -> _reglages.update { it.copy(musiqueLocale = v) } } }
    /** L'enceinte « Autoradio » de Music Assistant : le son vient du site, sans application de musique. */
    private val enceinte: EnceinteAppareil by lazy { EnceinteAppareil(app, { client() }, portee, contact = true, roule = ::roule) { _reglages.update { it.copy(musiqueIgor = enceinte.vue()) }; musique.relit() } }
    /** La voiture roule, d'après une mesure ou une position de moins de dix secondes. */
    private fun roule(): Boolean {
        val e = Voiture.etat.value
        val gps = e.position?.takeIf { System.currentTimeMillis() - it.a in 0..10_000L }?.vitesse?.let { it * 3.6 }
        return (work.igor.voiture.ecrans.Regles.valeur(e, work.igor.voiture.ecrans.Pids.VITESSE) ?: gps ?: 0.0) > 8.0
    }
    /** La musique retrouvée en montant dans la voiture (croquis 239). */
    private val continuer by lazy {
        ContinuerAutoradio(app, work.igor.voiture.musique.ClientPartout { client()?.porte() }, portee, { enceinte },
            connecte = { reglages.autoradio && appaire() && enceinte.allumee && Connection.status.value == LinkStatus.Connected },
            visible = { ecran != null && MessagesAutoradio.etape.value == null && RouteAutoradio.route.value.encartReprise == null })
    }
    /** Le prix des péages et le coût du trajet (croquis 244). */
    private val peages by lazy { PeagesAutoradio(portee) { kotlinx.coroutines.withContext(Dispatchers.IO) { porte()?.let { work.igor.commun.voiture.ClientDepenses(it).cout() } } } }
    /** Le plein proposé après un arrêt dans une station (croquis 242). */
    private val pleinArret by lazy {
        PleinAutoradio(
            ArretStation({ memoireLieux.lit(CLE_ARRET) }, { memoireLieux.ecrit(CLE_ARRET, it) }), portee,
            pompe = { porte()?.let { ClientPompe(it).lit() } },
            stations = { p -> RouteAutoradio.stationIci(p, _reglages.value.carburant) },
            carburant = { _reglages.value.carburant.nom }, km = { runCatching { kmVivant.vu().km?.toInt() }.getOrNull() }, possible = { reglages.autoradio && appaire() && _carnet.value?.plein == true },
            note = { g -> geste(g) }, mesure = ::mesureCarburant, repond = { jauge.repond(it) }, dernierPrix = { _reglages.value.dernierPrixLitre }, enPoche = { v -> memoire.ecrit(CLE_PLEIN_A_NOTER, v) }, poche = { memoire.lit(CLE_PLEIN_A_NOTER) },
        )
    }
    /** Le tunnel vers la maison ; quitté, l'enceinte se tait (le site est hors ligne). */
    private val tunnel by lazy { TunnelAutoradio(app, portee, Voiture.journal::note) { etat, refait ->
        portee.launch {
            ecouteMusique()
            if (etat != work.igor.voiture.tunnel.EtatTunnel.Connecte) return@launch
            // Igor est de nouveau joignable : le flux, la file de la voiture et la musique n'attendent pas leur délai.
            if (refait) enceinte.rouvre()
            work.igor.telephone.Connection.reprend(refait)
            Voiture.reseau()
        }
    } }

    private fun ecouteMusique() {
        if (reglages.autoradio && appaire() && tunnel.vu.value.etat != work.igor.voiture.tunnel.EtatTunnel.Direct) { enceinte.demarre(); continuer.demarre() } else enceinte.arrete()
    }

    /** Ce qui joue, tel que l'écran le montre, et où irait sa relance : relevé par « Parler » avant la pause. */
    internal fun releveMusique(): ReleveMusique {
        val l = _reglages.value.musiqueLocale
        val t = _telephone.value?.musique
        return ReleveMusique(work.igor.voiture.ecrans.Regles.musique(l, t), Conversions.cibleMusique(l, t, appaire()))
    }

    /** La musique remise en lecture après « Parler » et les messages (RepriseMusique) : jamais pendant un appel. */
    internal val reprise by lazy {
        RepriseMusique(portee, { releveMusique().vue }, { appelEnCours(app, RemotePhone.state.value) }) { cible ->
            when (cible) {
                CibleMusique.Locale -> musique.lecture()
                CibleMusique.Telephone -> kotlinx.coroutines.withContext(Dispatchers.IO) { client()?.remote(PhoneAction.Media(work.igor.commun.MediaCommand.Play)) }
                CibleMusique.Aucune -> Unit
            }
        }
    }
    /** Ce que la voiture affiche (croquis 250) : l'autonomie et les pleins, et les kilomètres faits sans Igor. */
    private val jauge by lazy { work.igor.voiture.can.JaugeBord(memoire) }
    private val rattrapage by lazy { work.igor.voiture.can.RattrapageKm(memoire) }
    private var kmADonner = false
    private var volantDemande = 0L

    private fun recoitBord(v: work.igor.voiture.can.ValeursBord) {
        SondeBoitier.lu(v)
        val compte = kmVivant.compte
        jauge.recoit(v, compte)?.let(pleinArret::vu)
        val manque = rattrapage.recoit(v, compte)
        val change = v.compteurKm?.let(kmVivant::lu) ?: (manque != null && kmVivant.rattrape(manque))
        if (change) { if (manque != null || v.compteurKm != null) kmADonner = true; majKm() }
    }

    /** Arrêté à la pompe : la page de la voiture, quelques secondes, le temps que l'autonomie se pose. */
    private suspend fun mesureCarburant(): work.igor.voiture.can.PleinMesure? {
        if (!volant() || roule() || appelEnCours(app, RemotePhone.state.value)) return null
        val a = System.currentTimeMillis()
        BoutonsVolant.lisUneFois(MESURE_MS)
        return jauge.plein?.takeIf { it.a >= a }
    }

    /** Le kilométrage rattrapé part à la maison dès qu'aucun trajet ne risque d'y être compté deux fois. */
    private fun donneKm() {
        if (!kmADonner || !appaire()) return
        val e = Voiture.etat.value
        val km = work.igor.voiture.can.RattrapageKm.pourLaMaison(
            kmVivant.vu().takeIf { it.recalageEnAttente == null }?.km, e.trajet?.takeIf { it.active }?.distanceKm ?: 0.0, file.etat().enAttente == 0,
            _lien.value == EtatLien.EnDirect, e.dernierTrajet?.endMs, System.currentTimeMillis(),
        ) ?: return
        kmADonner = false
        val su = dernierCarnet?.first?.km
        if ((su == null || kotlin.math.abs(su - km) >= work.igor.voiture.can.RattrapageKm.SEUIL_KM) && envoyeur.kilometrage(km) != null) envoieFile()
    }

    private fun volant(): Boolean = memoire.lit(CLE_VOLANT) == "1"
    /** La page Accessibilité vient d'être ouverte par le réglage : Igor revient devant une fois l'accès donné. */
    internal fun attendVolant(): Boolean = (android.os.SystemClock.elapsedRealtime() - volantDemande < 120_000L && volantDemande > 0).also { volantDemande = 0 }
    internal fun volantChange() { if (suivi) portee.launch { rafraichit() } }

    private val _lien = MutableStateFlow(EtatLien.HorsLigne)
    private val _carnet = MutableStateFlow<CarnetVu?>(null)
    private val _telephone = MutableStateFlow<TelephoneVu?>(null)
    private val _meteo = MutableStateFlow<String?>(null)
    /** Le dernier carnet (reçu ou gardé) et l'heure de l'appareil à son arrivée : la météo et le véhicule en viennent. */
    @Volatile private var dernierCarnet: Pair<Carnet, Long>? = null
    private val _reglages = MutableStateFlow(ReglagesAutoradio())
    /** Une adresse de la maison : dans le stockage protégé, lisible après le premier déverrouillage ; null : pas encore lue. */
    private val lieuxPortails = MutableStateFlow<Map<Int, work.igor.voiture.portail.LieuPortail>?>(null)
    private val memoireLieux by lazy { MemoirePrefs(app, "route-lieux") }
    @Synchronized private fun litLieuxPortails() {
        if (lieuxPortails.value == null) runCatching { lieuxPortails.value = work.igor.voiture.portail.LieuPortail.lit(memoireLieux.lit(CLE_LIEUX_PORTAILS)) }
    }
    private val nomsPortails by lazy { MutableStateFlow(PortailVu.litNoms(memoire.lit(CLE_NOMS_PORTAILS))) }
    private var essai: String? = null
    /** Un « Tester le micro » en cours : un second appui ne lance rien. */
    private val essaiMicro = java.util.concurrent.atomic.AtomicBoolean(false)
    private var applications: List<ApplicationVue> = emptyList()
    private var suivi = false

    // ── Le branchement, dans Application.onCreate ───────────────────────────────────────────────────────────────────

    /**
     * Appelé une fois par processus, par `IgorApp.onCreate` (le service de la voiture peut renaître sans écran). Rien
     * n'est lu ni ouvert ici : seulement de quoi fabriquer les branchements quand la lecture démarre.
     */
    fun branche(application: Context) {
        app = application.applicationContext
        // Appairé ou non : l'autoradio s'écrit au clavier d'Igor, tout autre appareil à celui d'Android.
        work.igor.theme.clavier.Saisie.clavierIgor = etaitAutoradio(app)
        Voiture.porte = { porte() }
        BoutonsVolant.allume = { reglages.autoradio && volant() }
        BoutonsVolant.joignable = { _lien.value == EtatLien.EnDirect }
        BoutonsVolant.recoit = { v -> runCatching { recoitBord(v) } }
        Voiture.branchements = { _ ->
            Branchements(
                moteur = FabriqueMoteur { liaison -> MoteurElm(liaison, Voiture.journal, memoire, reglages, HorlogeAndroid, releves.questions) },
                trajets = TrajetsRegles(Trajets(SuiviTrajet(memoire, HorlogeAndroid, HorlogeAndroid::ecoule), kmVivant)) { memoire.lit(CLE_TRAJETS) != "0" },
                envoyeur = envoyeur, releves = releves,
                // Le portail d'abord : il dit au GPS quels appareils ne sont pas les siens.
                gpsUsb = { actif -> if (reglages.autoradio) portail.demarre(); gps.suit(actif) },
            )
        }
        // Le tunnel et l'enceinte n'attendent pas l'écran : le processus renaît souvent sans lui.
        portee.launch { if (etaitAutoradio(app)) { tunnel.demarre(); ecouteMusique(); if (volant() && !BoutonsVolant.autorise(app)) Voiture.signale("Boutons du volant : accès Accessibilité retiré par l'autoradio") } }
    }

    /** `SuiviTrajet` (lot A1) sous l'interface que le service attend (lot A3), qui donne aussi la distance au kilométrage vivant. */
    private class Trajets(private val s: SuiviTrajet, private val km: KmVivant) : SuiviTrajets {
        override fun recoit(m: work.igor.voiture.Mesure) = s.recoit(m).also { compte() }
        override fun tic() = s.tic().also { compte() }
        override fun termine() = s.termine().also { compte() }
        override fun position(p: work.igor.voiture.PositionVoiture) = s.position(p)
        private fun compte() { runCatching { km.suit(listOfNotNull(s.enCours, s.dernier)) } }
        override fun oublie() = s.oublie()
        override val enCours get() = s.enCours
        override val dernier get() = s.dernier
    }

    // ── La porte signée du site ─────────────────────────────────────────────────────────────────────────────────────

    private var client: SiteClient? = null
    private var appairage: Saved? = null
    private var decalage = 0L

    /** Le client du site, gardé tant que l'appairage ne change pas (il apprend l'heure du site) ; null : non appairé, ou appareil encore verrouillé. */
    @Synchronized private fun client(): SiteClient? = runCatching {
        val saved = Store(app).saved
        if (saved == null) { client = null; appairage = null; return@runCatching null }
        if (saved != appairage || client == null) {
            client = Site.client(app, readTimeoutMs = 10_000)
            appairage = saved
            decalage = client?.clockOffset ?: 0
        }
        client
    }.getOrNull()

    private fun porte(): Porte? = client()?.porte()

    /** Ce que le client a appris de l'heure du site est gardé pour la fois suivante. */
    @Synchronized private fun gardeHeure() {
        val c = client ?: return
        if (c.clockOffset != decalage) { decalage = c.clockOffset; runCatching { Site.keep(app, c) } }
    }

    private fun appaire(): Boolean = runCatching { Store(app).saved != null }.getOrDefault(false)

    // ── Ce que l'application appelle ────────────────────────────────────────────────────────────────────────────────

    /** Le site a dit le rôle (ou l'application le relit à l'ouverture) : hors du rôle « autoradio », rien ne démarre. */
    fun role(ctx: Context, role: String?) {
        if (role == null) return
        val autoradio = DeviceRules.car(role)
        work.igor.theme.clavier.Saisie.clavierIgor = autoradio
        runCatching { Voiture.role(ctx.applicationContext, autoradio) }
        // Le boîtier du portail n'est cherché que sur l'autoradio.
        if (::app.isInitialized) runCatching { if (autoradio) portail.demarre() else portail.arrete() }
        if (::app.isInitialized) runCatching { if (autoradio) tunnel.demarre() else tunnel.arrete(); ecouteMusique() }
        // L'économie de batterie : demandée une seule fois, à l'ouverture sur l'autoradio.
        if (autoradio) runCatching { Veille.demandeUneFois(ctx.applicationContext) }
    }

    /** Cet appareil a-t-il été l'autoradio (gardé hors de l'appairage) : ses écrans marchent alors sans le site. */
    fun etaitAutoradio(ctx: Context): Boolean = runCatching { ReglagesVoiture(ctx).reglages.autoradio }.getOrDefault(false)

    /** L'ordre `obd` du site (« effacer », « relire »), reçu par la connexion permanente. */
    fun ordre(ctx: Context, o: DeviceOrder.Obd) {
        val ordre = OrdresObd.lit("obd", o.value) ?: return
        Voiture.journal.note("Ordre d'Igor : ${o.value}")
        Voiture.ordre(ordre)
    }

    /** L'ordre `moment` du site : seulement montré ; son texte n'entre pas au journal. */
    fun moment(o: DeviceOrder.Moment) {
        Voiture.journal.note("Un moment noté")
        // L'enregistreur peut être en train d'écrire : pas sur le fil principal.
        portee.launch(Dispatchers.IO) { releves.moment(o.texte) }
    }

    /**
     * L'appareil est oublié : le carnet gardé s'en va, et avec lui tout ce qui attendait de partir (la file d'envoi, le
     * trajet en cours gardé, le dernier trajet) : rien de cette voiture n'ira au site auquel l'appareil sera appairé
     * ensuite. La lecture de la voiture continue ; l'adaptateur choisi et les réglages restent (ils sont de la voiture).
     */
    fun oublie() {
        runCatching { carnetGarde.oublie() }
        runCatching { interphone.oublie() }
        runCatching { kmVivant.oublie(); rattrapage.oublie(); jauge.oublie(); kmADonner = false }
        runCatching { pleinArret.oublie() }
        runCatching { peages.oublie() }
        // Un message en train d'être lu s'arrête : il venait du téléphone de l'ancien propriétaire.
        runCatching { MessagesAutoradio.arrete() }
        // L'appel, la musique et les messages du téléphone de l'ancien propriétaire.
        RemotePhone.clear()
        // La route : les derniers lieux, la mémoire d'Igor sur la route et la reprise du trajet.
        runCatching { RouteAutoradio.oublie() }
        // Les adresses des portails sont celles de cette maison.
        runCatching { memoireLieux.ecrit(CLE_LIEUX_PORTAILS, null); lieuxPortails.value = emptyMap() }
        synchronized(this) { client = null; appairage = null }
        // Le tunnel menait à cette maison : sa clé s'en va avec l'appairage.
        runCatching { continuer.arrete(); enceinte.arrete(); tunnel.oublie() }
        runCatching { envoyeur.oublie() }
        runCatching { Voiture.oublieTrajets(app) }
        runCatching { releves.oublie() }
        runCatching { Voiture.file(file.etat()) }
        _carnet.value = null
        _trajets.value = null
        dernierCarnet = null
        refusCarnet = null
        meteoDirecte.oublie()
        _meteo.value = null
        _telephone.value = null
        majLien()
        rafraichit()
    }

    /**
     * « Micro de Parler à Igor » : la source et la méthode (automatiques d'origine ; l'ancien « micro des appels » allumé
     * devient VC). Lu sans les écrans (le volet de la voix) ; une mémoire illisible : automatique.
     */
    fun reglageMicro(ctx: Context): ReglageMicro =
        runCatching { ReglagesVoiture(ctx).let { m -> ChoixMicro.lit(m::lit, m::ecrit) } }.getOrDefault(ReglageMicro())

    private fun micro(): ReglageMicro = runCatching { ChoixMicro.lit(memoire::lit, memoire::ecrit) }.getOrDefault(ReglageMicro())

    /** « Garder l'écran allumé » (allumé d'origine). */
    fun ecranAllume(): Boolean = memoire.lit(CLE_ECRAN) != "0"

    /** L'écran revient devant : ce qui a pu changer dans Android (permissions, applications, batterie) est relu. */
    fun revient() {
        if (!suivi) return
        // L'accès aux notifications a pu être accordé entre-temps (la tuile musique y mène).
        suitMusique()
        applications = litApplications()
        majLien()
        rafraichit()
    }

    /** Les portes des écrans de l'autoradio. */
    fun portes(ctx: Context): PortesAutoradio {
        if (!::app.isInitialized) branche(ctx)
        demarreSuivi()
        return portes
    }

    /** Les derniers trajets du carnet (onglet « Trajets »), en mémoire seulement ; null : jamais lus. */
    private val _trajets = MutableStateFlow<work.igor.voiture.ecrans.TrajetsCarnet?>(null)
    @Volatile private var lectureTrajets = 0L

    /** Relit les trajets sur le site, au plus toutes les 30 s ; s'il ne répond pas, la copie reste et la raison est dite. */
    private fun litTrajets() {
        if (!DeviceRules.car(runCatching { Store(app).role }.getOrNull())) return
        val demande = System.currentTimeMillis()
        synchronized(this) {
            if (demande - lectureTrajets in 0 until TRAJETS_MS) return
            lectureTrajets = demande
        }
        portee.launch(Dispatchers.IO) {
            val raison = try {
                val p = porte() ?: throw work.igor.commun.SiteException(401, "non appairé")
                val page = work.igor.commun.voiture.ClientTrajets(p).page(n = 30)
                _trajets.value = work.igor.voiture.ecrans.TrajetsCarnet(System.currentTimeMillis(), page.trajets)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ArretFile.de(e).phrase
            }
            if (raison != null) _trajets.update { (it ?: work.igor.voiture.ecrans.TrajetsCarnet(System.currentTimeMillis(), emptyList())).copy(raison = raison) }
        }
    }

    private val portes = object : PortesAutoradio {
        override val trajets: StateFlow<work.igor.voiture.ecrans.TrajetsCarnet?> = _trajets.asStateFlow()
        override fun lisTrajets() = litTrajets()
        override val voiture: StateFlow<EtatVoiture> get() = Voiture.etat
        override val lien: StateFlow<EtatLien> = _lien.asStateFlow()
        override val carnet: StateFlow<CarnetVu?> = _carnet.asStateFlow()
        override val telephone: StateFlow<TelephoneVu?> = _telephone.asStateFlow()
        /** La météo du carnet (là où est la voiture) ; rien si le site n'en a pas, ou si la copie gardée a plus de 30 minutes. */
        override val meteo: StateFlow<String?> = _meteo.asStateFlow()
        override val reglages: ReglagesVus = object : ReglagesVus { override val etat: StateFlow<ReglagesAutoradio> = _reglages.asStateFlow() }
        override fun geste(g: GesteAutoradio) = this@Autoradio.geste(g)
        override val message: StateFlow<work.igor.voiture.ecrans.messages.EtapeMessage?> get() = MessagesAutoradio.etape

        /** La voix : l'écran plein « Parler à Igor », sur le micro de l'autoradio ; la réponse se dit par la voix de la route. */
        @Composable override fun Parler(onFerme: () -> Unit) {
            ParlerAutoradio.Ecran(appaire(), _reglages.value.sensibilite, { p, suite -> ecran?.demande(p, suite) ?: suite(false) }, onFerme,
                onLireMessages = { geste(GesteAutoradio.LireMessages) },
                onOuvrir = { n -> work.igor.telephone.musique.OuvrirAvecIgor.ouvreIci(app, enceinte.musique, n) })
        }

        override val route: StateFlow<RouteVue> get() = RouteAutoradio.route
        override val geo: ChercheurLieux get() = RouteAutoradio.chercheur
        override val musique get() = enceinte.musique
        override val partout get() = continuer.partout
        override val arrivee get() = continuer.carte
        override fun reponseArrivee(ici: Boolean) = continuer.reponse(ici)
        override val pleinPropose get() = pleinArret.carte
        override val pleinSeul get() = pleinArret.seul
        override val peage get() = peages.carte
        override val carteNotee get() = releves.carte
        override fun noteeMontree(cle: String) = releves.montree(cle)
        override fun reponsePlein(r: work.igor.voiture.ecrans.ReponsePlein) = pleinArret.reponse(r)
        override val demande get() = BoutonsVolant.demande
        override fun demandeFaite() { BoutonsVolant.demande.value = null }
        override val appels: LigneIgor by lazy { LigneIgor(app, portee) }
    }

    private fun lectureMessages(): Boolean = memoire.lit(CLE_LECTURE_MESSAGES) == "1"

    /** Quand le flux s'est rouvert (horloge écoulée) : le silence du téléphone ne court que flux ouvert ([GraceLien]). */
    private var fluxOuvertA: Long? = null

    private fun vuTelephone(s: work.igor.commun.PhoneState?, lien: LinkStatus, lecture: Boolean): TelephoneVu? {
        val maintenant = android.os.SystemClock.elapsedRealtime()
        if (lien != LinkStatus.Connected) fluxOuvertA = null else if (fluxOuvertA == null) fluxOuvertA = maintenant
        val depuis = GraceLien.silenceTelephone(maintenant, RemotePhone.recuA, fluxOuvertA)
        val present = work.igor.commun.CarReport.present(s, depuis, lien == LinkStatus.Connected)
        return Conversions.telephone(s, lecture, present)
    }

    /** Ce que les messages lus à voix haute demandent au reste de l'autoradio. */
    private val hoteMessages = object : MessagesAutoradio.Hote {
        override fun client(): SiteClient? = this@Autoradio.client()
        override fun sensibilite() = _reglages.value.sensibilite
        override fun micro(): ReglageMicro = this@Autoradio.micro()
        override fun lectureAuto(): Boolean = lectureMessages()
    }

    /** Ce que la route demande au reste de l'autoradio. */
    private val hoteRoute = object : HoteRoute {
        override fun client(): SiteClient? = this@Autoradio.client()
        override fun lien(): EtatLien = _lien.value
        override fun coupeDepuis(): Long? = grace.coupeDepuis
        override fun reglages(): ReglagesAutoradio = _reglages.value
        override fun telephonePresent(): Boolean = _telephone.value?.present == true
        override fun proposeReprise(): Boolean = memoire.lit(CLE_REPRENDRE) != "0"
        override fun echeances(): List<EcheanceIgor> = Conversions.echeancesIgor(_carnet.value)
        override fun prixLitre(): Double? = Conversions.prixLitre(_carnet.value) ?: peages.cout?.prixLitre
        override fun autonomie() = jauge.autonomie(kmVivant.compte)?.let { it to jauge.conso }
        override fun peages(): List<work.igor.commun.voiture.Peage> = this@Autoradio.peages.cout?.peages.orEmpty()
        override fun reprendre() { envoyeur.geste(Geste.Reprendre); envoieFile() }
        override fun appelEnCours(): Boolean = work.igor.telephone.voiture.appelEnCours(app, RemotePhone.state.value)
        override fun signale(texte: String) = Voiture.signale(texte)
        override fun change() = rafraichit()
    }

    // ── Le suivi, tant que le processus vit (démarré avec les écrans) ───────────────────────────────────────────────

    private fun demarreSuivi() {
        if (suivi) return
        suivi = true
        applications = litApplications()
        runCatching { carnetGarde.lit()?.let { (c, recu) -> montreCarnet(c, recu) } }
        runCatching { Voiture.file(file.etat()) }
        majLien()
        RouteAutoradio.demarre(app, memoire, memoireLieux, hoteRoute)
        litLieuxPortails()
        rafraichit()
        suitMusique()
        // La position choisie par l'arbitre (GPS USB, sinon le relais du téléphone), pour l'écran GPS.
        portee.launch { PositionFictive.poste(app).position.collect { Voiture.position(it) } }
        portee.launch { Voiture.journal.lignes.collect { l -> _reglages.update { it.copy(journal = l) } } }
        portee.launch { EssaiCan.vu.collect { e -> _reglages.update { it.copy(essaiCan = e) } } }
        portee.launch { SondeBoitier.vue.collect { e -> _reglages.update { it.copy(sondeCan = e) } } }
        portee.launch { while (true) { runCatching { donneKm() }; delay(30_000) } }
        portee.launch { gps.etat.collect { e -> _reglages.update { it.copy(gpsUsb = texteGps(e)) } } }
        if (reglages.autoradio) runCatching { portail.demarre() }
        portee.launch { kotlinx.coroutines.flow.combine(portail.portails, interphone.vu, nomsPortails, lieuxPortails) { b, i, noms, lieux -> PortailVu.places(PortailVu.nommes(PortailVu.ensemble(b, i), noms), lieux) }.collect { l -> _reglages.update { it.copy(portails = l) } } }
        portee.launch { recherche.trouves.collect { rafraichit() } }
        portee.launch { tunnel.vu.collect { t -> _reglages.update { it.copy(tunnel = t) } } }
        // Le téléphone, relu à chaque état reçu, à chaque changement du flux et toutes les 10 s (pour le dire absent
        // quand il se tait : éteint, application arrêtée, plus de réseau en partant).
        portee.launch {
            val tic = kotlinx.coroutines.flow.flow { while (true) { emit(Unit); kotlinx.coroutines.delay(10_000) } }
            kotlinx.coroutines.flow.combine(RemotePhone.state, Connection.status, tic) { s, l, _ -> s to l }
                .collect { (s, l) -> _telephone.value = vuTelephone(s, l, lectureMessages()) }
        }
        MessagesAutoradio.demarre(app, hoteMessages, portee)
        portee.launch { envoyeur.joint.collect { majLien() } }
        // Le délai de grâce du lien ([GraceLien]) : relu chaque seconde, pour dire « hors ligne » quand il est écoulé.
        portee.launch { while (true) { delay(1_000); majLien() } }
        // Le kilométrage vivant suit la lecture de la voiture (et la file, pour un recalage qui part).
        portee.launch { Voiture.etat.collect { majKm() } }
        pleinArret.reprend()
        portee.launch { while (true) { pleinArret.tic(Voiture.etat.value); delay(1_000) } }
        portee.launch {
            while (true) {
                if (appaire()) RouteAutoradio.route.value.let { r ->
                    val guidee = r.guidage.trame?.takeIf { r.guidage.etat == work.igor.voiture.guidage.EtatColonne.Guide }
                    peages.tic(System.currentTimeMillis(), r.croisiere?.debut, guidee?.devant)
                }
                delay(1_000)
            }
        }
        // Sans lecture de la voiture, un moment noté doit s'effacer aussi.
        portee.launch { while (true) { releves.tic(); delay(1_000) } }
        portee.launch { House.me.collect { rafraichit() } }
        Connection.register(object : ConnectionListener {
            override fun onStatus(status: LinkStatus) {
                majLien()
                // Le lien est repassé « en direct » : la file part, le carnet est relu.
                if (status == LinkStatus.Connected) { Voiture.reseau(); litCarnet() }
            }
        })
        // Le réseau est revenu : la file part sans attendre son prochain tour.
        runCatching {
            app.getSystemService(ConnectivityManager::class.java)?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { Voiture.reseau() }
            })
        }
        portee.launch(Dispatchers.IO) { while (true) { litLieuxPortails(); suitMeteo(); delay(METEO_TOUR_MS) } }
        portee.launch {
            while (true) {
                litCarnet()
                // Le site n'a pas répondu depuis longtemps : la météo gardée finit par ne plus être montrée.
                majMeteo()
                delay(CARNET_MS)
            }
        }
    }

    private fun suitMusique() {
        runCatching { musique.suit() }
    }

    private fun texteGps(e: EtatGpsUsb): String? = if (e is EtatGpsUsb.Arret) null else e.texte

    /** La seule règle du « hors ligne » de l'autoradio : une coupure courte ne se voit pas ([GraceLien]). */
    private val grace = GraceLien()

    @Synchronized private fun majLien() {
        _lien.value = grace.lien(System.currentTimeMillis(), appaire(), Connection.status.value, envoyeur.joint.value, envoyeur.echecs.value)
    }

    /** Pourquoi la dernière lecture du carnet a échoué (montré en clair, jamais d'adresse) ; null : lue. */
    @Volatile private var refusCarnet: ArretFile? = null

    /** Le carnet, relu sur le site ; s'il ne répond pas, la copie gardée reste montrée et la raison est dite. */
    private fun litCarnet() {
        if (!DeviceRules.car(runCatching { Store(app).role }.getOrNull())) return
        // À part : un site lent ne retarde pas le carnet.
        portee.launch(Dispatchers.IO) { interphone.relit() }
        portee.launch(Dispatchers.IO) {
            val p = porte() ?: return@launch
            try {
                val c = ClientVoiture(p).carnet()
                val recu = System.currentTimeMillis()
                carnetGarde.garde(c, recu)
                refusCarnet = null
                montreCarnet(c, recu)
                // Le nom et les chiffres du véhicule, sur le fil des écrans.
                portee.launch { rafraichit() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Hors ligne, non réglé, site trop ancien : la raison est dite en clair (réglages « Envoi à Igor » et Route)
                val raison = ArretFile.de(e)
                if (raison != refusCarnet) Voiture.journal.note("Carnet non lu : ${raison.phrase}")
                refusCarnet = raison
                portee.launch { rafraichit() }
            }
            gardeHeure()
        }
    }

    /** Le carnet aux écrans, et ce qu'il porte pour le bandeau et les réglages (la météo, le véhicule). */
    private fun montreCarnet(c: Carnet, recu: Long) {
        dernierCarnet = c to recu
        RouteAutoradio.carnet(c)
        runCatching { kmVivant.carnet(c.km, c.a) }
        dernierKm = runCatching { kmVivant.vu() }.getOrNull()
        _carnet.value = Conversions.carnet(c, recu, dernierKm)
        majMeteo()
    }

    @Volatile private var dernierKm: KmVu? = null

    /** Le carnet montré, recalculé quand le kilométrage vivant a bougé d'un kilomètre entier ou que le recalage change. */
    private fun majKm() {
        val (c, recu) = dernierCarnet ?: return
        val vu = runCatching { kmVivant.vu() }.getOrNull() ?: return
        val avant = dernierKm
        val pareil = avant != null && avant.recalageEnAttente == vu.recalageEnAttente &&
            avant.km?.toInt() == vu.km?.toInt() && avant.depuisLecture.toInt() == vu.depuisLecture.toInt()
        if (pareil) return
        dernierKm = vu
        _carnet.value = Conversions.carnet(c, recu, vu)
    }

    /** La météo là où est la voiture ; celle du carnet ne sert que sans position (le serveur ne sait pas toujours où elle est). */
    private fun majMeteo() {
        val a = System.currentTimeMillis()
        _meteo.value = if (meteoDirecte.suitLaVoiture(a)) meteoDirecte.texte(a)
        else dernierCarnet?.let { (c, recu) -> Conversions.meteo(c.meteo, recu, a) }
    }

    private val meteoDirecte = MeteoDirecte()

    /** Un tour : la météo d'ici, redemandée quand il le faut. */
    private suspend fun suitMeteo() {
        val p = porte()
        val ou = if (p == null || !DeviceRules.car(runCatching { Store(app).role }.getOrNull())) null
        else meteoDirecte.aDemander(Voiture.etat.value.position, System.currentTimeMillis())
        if (p != null && ou != null) try {
            meteoDirecte.recue(ClientMeteo(p).meteo(LieuMeteo.ICI, ou.lat, ou.lon), System.currentTimeMillis())
        } catch (e: CancellationException) {
            meteoDirecte.echec()
            throw e
        } catch (e: SiteException) {
            if (e.status == 403 || e.status == 404) meteoDirecte.refusee() else meteoDirecte.echec()
        } catch (e: Exception) {
            meteoDirecte.echec()
        }
        majMeteo()
    }

    // ── Les réglages que les écrans lisent ──────────────────────────────────────────────────────────────────────────

    private fun connus(): List<Adaptateur> =
        (runCatching { Adaptateurs.associes(app) }.getOrDefault(emptyList()) + recherche.trouves.value).distinctBy { it.adresse }

    private fun allumes(): Set<Interrupteur> = buildSet {
        val r = reglages
        if (r.demarrageAuto) { add(Interrupteur.DemarrerAvecAutoradio); add(Interrupteur.DemarrerSeul) }
        if (r.moteurAllumeSeulement) add(Interrupteur.MoteurAllumeSeulement)
        if (memoire.lit(CLE_TRAJETS) != "0") add(Interrupteur.Trajets)
        if (memoire.lit(CLE_REPRENDRE) != "0") add(Interrupteur.ProposerReprendre)
        if (r.gpsUsb) add(Interrupteur.GpsUsb)
        if (runCatching { Store(app).connection }.getOrDefault(false)) add(Interrupteur.ConnexionPermanente)
        if (runCatching { Notices.allowed(app) }.getOrDefault(false)) add(Interrupteur.Notifications)
        if (r.filet) add(Interrupteur.FiletDeSecurite)
        if (ecranAllume()) add(Interrupteur.EcranAllume)
        if (lectureMessages()) add(Interrupteur.LectureAutoMessages)
        if (runCatching { Store(app).homeWanted && Kiosk.homeEnabled(app) }.getOrDefault(false)) add(Interrupteur.EcranAccueil)
        if (sonDemarrage()) add(Interrupteur.SonDemarrage)
        if (piloteDeezer()) add(Interrupteur.PiloterDeezer)
        if (memoire.lit(CLE_SANS_CROQUIS) == "1") add(Interrupteur.SansCroquisCarrefours)
        if (volant()) add(Interrupteur.BoutonsVolant)
    }

    /** L'essai de pilotage de Deezer : éteint au départ. */
    private fun piloteDeezer(): Boolean = memoire.lit(CLE_PILOTER_DEEZER) == "1"

    /** Un ordre `deezer` du cœur ; suivi seulement le réglage « Piloter Deezer (à essayer) » allumé. */
    fun deezer(ctx: Context, o: DeviceOrder.Deezer) {
        if (!work.igor.commun.musique.PiloteDeezer.suit(Store(ctx.applicationContext).role, piloteDeezer())) {
            Voiture.journal.note("Ordre d'Igor non suivi (${o.label}) : « Piloter Deezer » est éteint.")
            return
        }
        Voiture.journal.note("Ordre d'Igor : ${o.label}")
        Voiture.journal.note(runCatching { DeezerAutoradio.fait(ctx, o) }.getOrElse { "Deezer : la commande a échoué." })
    }

    /** Le son du démarrage (croquis 74, 1.4) : éteint au départ. */
    fun sonDemarrage(): Boolean = memoire.lit(CLE_SON_DEMARRAGE) == "1"

    /** Le lanceur d'origine, ouvert par son nom : la sortie quand Igor est l'écran d'accueil (un plantage ne bloque jamais l'écran). */
    private fun ancienAccueil() {
        val pm = app.packageManager
        val accueils = runCatching {
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo }.map { it.packageName to it.name }
        }.getOrDefault(emptyList())
        val (paquet, activite) = Conversions.ancienAccueil(accueils, app.packageName)
            ?: run { Voiture.signale("Aucun autre écran d'accueil sur cet autoradio."); return }
        runCatching {
            app.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName(paquet, activite).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { Voiture.signale("L'ancien écran d'accueil ne s'ouvre pas.") }
    }

    private fun rafraichit() {
        if (!suivi) return
        val r = reglages
        val store = runCatching { Store(app) }.getOrNull()
        val vehicule = dernierCarnet?.first?.vehicule
        val locaux = Conversions.chiffresLocaux(memoire::lit)
        val igor = Conversions.chiffresIgor(vehicule)
        _reglages.update { avant ->
            avant.copy(
                vehicule = Conversions.vehicule(vehicule, memoire.lit(Reglages.NOM).orEmpty()),
                adaptateurs = Conversions.adaptateurs(connus(), r.adaptateur),
                essaiLiaison = essai,
                protocole = Conversions.numeroProtocole(r.protocole),
                mesures = Conversions.mesures(ChoixMesures.connues(memoire), ChoixMesures.rapides(memoire)),
                ignores = Conversions.ignores(memoire.lit(CLE_IGNORES)),
                allumes = allumes(),
                volantAutorise = BoutonsVolant.gestes != null,
                positionFictive = runCatching { LocationAccess.mockAppChosen(app) }.getOrDefault(false),
                gpsUsb = texteGps(gps.etat.value),
                batterieIgnoree = runCatching { Veille.dispensee(app) }.getOrDefault(false),
                site = runCatching { store?.saved?.host }.getOrNull(),
                appareil = House.me.value?.name,
                role = runCatching { store?.role }.getOrNull(),
                journal = Voiture.journal.lignes.value,
                applications = applications,
                version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull(),
                // Les chiffres d'usine : ceux réglés ici, sinon ceux du carnet ; sans les quatre, rien n'est estimé.
                chiffresLocaux = locaux,
                micro = micro(),
                musique = runCatching { Store(app).detectionMusique }.getOrDefault(work.igor.voiture.ecrans.parler.DetectionMusique.DEPART),
                chiffresIgor = igor,
                moteur = ChiffresMoteur.fusion(locaux, igor),
                refusCarnet = refusCarnet,
                dernierPrixLitre = memoire.lit(CLE_DERNIER_PRIX)?.toDoubleOrNull()?.takeIf { it in 0.0..4.0 },
            ).let(RouteAutoradio::reglages)
        }
    }

    /** Les applications du lanceur de l'autoradio (celles qu'Android laisse voir, voir `<queries>` du manifeste), sans Igor. */
    private fun litApplications(): List<ApplicationVue> = runCatching {
        val pm = app.packageManager
        val lanceur = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        pm.queryIntentActivities(lanceur, 0).asSequence()
            .mapNotNull { it.activityInfo }
            .filter { it.packageName != app.packageName }
            .distinctBy { it.packageName }
            .map { info ->
                val nom = info.applicationInfo.loadLabel(pm).toString().take(30)
                val genre = Conversions.genre(info.applicationInfo.category, info.packageName, nom)
                val permission = pm.checkPermission(android.Manifest.permission.INTERNET, info.packageName) == PackageManager.PERMISSION_GRANTED
                val systeme = info.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0
                ApplicationVue(info.packageName, nom, genre, raccourci = genre in setOf(GenreApplication.Navigation, GenreApplication.Musique, GenreApplication.Radio),
                    internet = Conversions.internet(permission, systeme, genre))
            }
            .sortedWith(compareByDescending<ApplicationVue> { it.raccourci }.thenBy { it.nom.lowercase() })
            .take(APPLICATIONS_MAX).toList()
    }.getOrDefault(emptyList())

    // ── Les gestes ──────────────────────────────────────────────────────────────────────────────────────────────────

    private fun contexte() = Contexte(
        appaire = appaire(),
        adaptateurs = connus().map { it.adresse }.toSet() + listOfNotNull(reglages.adaptateur?.adresse),
        adaptateurChoisi = reglages.adaptateur != null,
        connues = ChoixMesures.connues(memoire),
        rapides = ChoixMesures.rapides(memoire),
        applications = applications.map { it.id }.toSet(),
    )

    private fun geste(g: GesteAutoradio) {
        when (val s = Aiguillage.suit(g, contexte())) {
            Suite.Demarrer -> avecPermissions(Permissions.lecture(Build.VERSION.SDK_INT), "Bluetooth non autorisé : accordez « Appareils à proximité » à Igor.") { Voiture.demarre(app) }
            Suite.Arreter -> Voiture.arrete(app, parLUtilisateur = true)
            Suite.Effacer -> Voiture.effaceDefauts()
            Suite.Relire -> Voiture.relitDefauts()
            Suite.Rescanner -> { releves.rescanne(); Voiture.rescanne() }
            Suite.Chercher -> avecPermissions(Permissions.recherche(Build.VERSION.SDK_INT), "La recherche Bluetooth n'est pas autorisée.") {
                if (!recherche.disponible) Voiture.signale("Bluetooth indisponible sur cet appareil.")
                else if (!recherche.allume) recherche.demandeAllumage()
                else recherche.cherche()
            }
            Suite.Essayer -> reglages.adaptateur?.let { a ->
                essai = "Essai en cours…"
                portee.launch {
                    essai = try { Adaptateurs.essaie(app, a) } catch (e: CancellationException) { throw e } catch (_: Exception) { "Échec de l'essai." }
                    rafraichit()
                }
            }
            Suite.EssaiMicro -> avecPermissions(listOf(android.Manifest.permission.RECORD_AUDIO), "Le micro n'est pas autorisé : accordez « Micro » à Igor.") {
                if (essaiMicro.compareAndSet(false, true)) portee.launch(Dispatchers.IO) {
                    try {
                        EssaiMicroAutoradio.lance(app) { vu -> _reglages.update { it.copy(essaiMicro = vu) } }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) {
                    } finally {
                        // Quoi qu'il arrive, le bouton revient.
                        _reglages.update { r -> r.copy(essaiMicro = r.essaiMicro?.copy(enCours = false)) }
                        essaiMicro.set(false)
                    }
                }
            }
            is Suite.EssaiCan -> if (!s.marche) EssaiCan.arrete() else EssaiCan.lance(app, Voiture::signale)
            is Suite.Sonde -> if (s.marche) SondeBoitier.lance(app, portee, Voiture::signale) else SondeBoitier.arrete()
            Suite.Bord -> BoutonsVolant.ouvre()
            Suite.Envoyer -> envoieFile()
            Suite.Oublier -> ecran?.oublie() ?: Voiture.signale("Ouvrez Igor pour oublier cet appareil.")
            is Suite.Adaptateur -> connus().firstOrNull { it.adresse == s.id }?.let { a ->
                reglages.adaptateur = a
                // Un adaptateur classique trouvé par la recherche n'est pas encore associé : l'association répond elle-même au code d'usine.
                if (!a.associe && !a.ble && a.lien != Lien.BLE) runCatching { recherche.associe(a.adresse) }
                essai = null
                Voiture.reglagesChanges(app)
            }
            is Suite.Protocole -> { reglages.protocole = s.nom; Voiture.reglagesChanges(app) }
            is Suite.Mesures -> { ChoixMesures.garde(memoire, s.rapides, s.lentes); Voiture.reglagesChanges(app) }
            is Suite.Ignorer -> memoire.ecrit(
                CLE_IGNORES, Conversions.ecritIgnores(Conversions.ignore(Conversions.ignores(memoire.lit(CLE_IGNORES)), s.code, s.ignore, System.currentTimeMillis())),
            )
            is Suite.Regler -> regle(s.interrupteur, s.allume)
            is Suite.Carnet -> { envoyeur.geste(s.geste); envoieFile() }
            is Suite.Kilometrage -> {
                val id = envoyeur.kilometrage(s.km)
                if (id == null) Voiture.signale("La file d'envoi est pleine : le recalage n'a pas été noté.")
                else { runCatching { kmVivant.recale(s.km, id) }; majKm(); envoieFile() }
            }
            is Suite.Plein -> {
                if (envoyeur.plein(s.litres, s.prixLitre, s.km) == null) Voiture.signale("La file d'envoi est pleine : le plein n'a pas été noté.")
                else {
                    RouteAutoradio.plein(s.km)
                    jauge.repond(s.litres)
                    s.prixLitre?.let { p -> memoire.ecrit(CLE_DERNIER_PRIX, p.toString()); _reglages.update { it.copy(dernierPrixLitre = p) } }
                    envoieFile()
                }
            }
            // La tuile de Route commande la musique de la maison, jouée ici.
            is Suite.Musique -> portee.launch { enceinte.demande(s.commande)?.let(Voiture::signale) }
            is Suite.Portail -> portail.ouvre(s.numero)
            Suite.PortailInterphone -> portee.launch(Dispatchers.IO) { interphone.ouvre() }
            // Seulement une application de la liste montrée (l'aiguillage l'a vérifié), par son entrée du lanceur.
            is Suite.Application -> runCatching {
                BoutonsVolant.ouvreApplication(s.id)
                app.packageManager.getLaunchIntentForPackage(s.id)?.let { app.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            is Suite.Systeme -> systeme(s.ecran)
            Suite.AncienAccueil -> ancienAccueil()
            // Gardés sur l'autoradio (avec ses autres réglages) : ils restent quand l'appareil est oublié.
            is Suite.ChiffreMoteur -> memoire.ecrit(Conversions.cleChiffre(s.champ), s.valeur?.toString())
            Suite.ReprendreChiffres -> ChampMoteur.entries.forEach { memoire.ecrit(Conversions.cleChiffre(it), null) }
            is Suite.SansEffet -> Voiture.signale(s.raison)
            is Suite.Tunnel -> tunnel.geste(s.geste, ecran, Voiture::signale, ::geste)
            // La route guidée (bloc p8).
            is Suite.Trajet -> RouteAutoradio.trajet(s.geste)
            is Suite.Route -> {
                RouteAutoradio.route(s.geste)
                if (s.geste is GesteAutoradio.ActionEncart && s.geste.action == work.igor.voiture.igor.ActionIgor.VoirCarnet) litCarnet()
            }
            is Suite.Voix -> RouteAutoradio.voix(s.mode)
            is Suite.VoixGuidage -> RouteAutoradio.voixGuidage(s.choix)
            is Suite.Waze -> RouteAutoradio.waze(s.lien)
            is Suite.Reprise -> RouteAutoradio.reprise(s.oui)
            is Suite.NomPortail -> {
                nomsPortails.update { if (s.nom == null) it - s.numero else it + (s.numero to s.nom) }
                memoire.ecrit(CLE_NOMS_PORTAILS, PortailVu.ecritNoms(nomsPortails.value))
            }
            is Suite.PlacePortail -> {
                litLieuxPortails()
                val m = lieuxPortails.value
                // Non lues, les positions des autres portails seraient effacées par celle-ci.
                if (m == null) Voiture.signale("Position non enregistrée.") else {
                    val l = s.lieu?.let { m + (s.numero to it) } ?: (m - s.numero)
                    lieuxPortails.value = l
                    runCatching { memoireLieux.ecrit(CLE_LIEUX_PORTAILS, work.igor.voiture.portail.LieuPortail.ecrit(l)) }
                }
            }
            is Suite.Lanceurs -> RouteAutoradio.lanceurs(s.barre)
            is Suite.Sensibilite -> RouteAutoradio.sensibilite(s.sensibilite)
            // Lu à chaque écoute (« Parler à Igor », le volet de la voix, les réponses aux messages).
            is Suite.Micro -> { ChoixMicro.garde(s.reglage, memoire::ecrit); _reglages.update { it.copy(micro = s.reglage) } }
            is Suite.ReglesIgor -> RouteAutoradio.reglesIgor(s.reglages)
            is Suite.MusiqueEntendue -> { runCatching { Store(app).detectionMusique = s.detection }; _reglages.update { it.copy(musique = s.detection) } }
            is Suite.Rapports -> RouteAutoradio.rapports(s.k)
            Suite.OublierRapports -> RouteAutoradio.oublieRapports()
            is Suite.Carburant -> RouteAutoradio.carburant(s.carburant)
            Suite.LireMessages -> MessagesAutoradio.lire()
            is Suite.ReponseMessage -> MessagesAutoradio.reponse(s.oui)
            Suite.ArreterMessage -> MessagesAutoradio.arrete()
        }
        rafraichit()
    }

    /** La file part maintenant (elle part aussi seule, par le service) ; son état est recopié même lecture arrêtée. */
    private fun envoieFile() {
        runCatching { Voiture.file(file.etat()) }
        portee.launch(Dispatchers.IO) {
            val f = try { envoyeur.envoieFile() } catch (e: CancellationException) { throw e } catch (_: Exception) { return@launch }
            Voiture.file(f)
            portee.launch { majKm() }
            gardeHeure()
        }
    }

    private fun regle(i: Interrupteur, allume: Boolean) {
        fun garde(cle: String) = memoire.ecrit(cle, if (allume) null else "0")
        when (i) {
            // Le même réglage, montré à deux endroits (« Quand lire » et « Démarrage »).
            Interrupteur.DemarrerAvecAutoradio, Interrupteur.DemarrerSeul -> reglages.demarrageAuto = allume
            Interrupteur.MoteurAllumeSeulement -> { reglages.moteurAllumeSeulement = allume; Voiture.reglagesChanges(app) }
            Interrupteur.Trajets -> garde(CLE_TRAJETS)
            // Lu par la route chaque seconde (`RouteAutoradio`, la question « Reprendre le trajet ? »).
            Interrupteur.ProposerReprendre -> garde(CLE_REPRENDRE)
            Interrupteur.GpsUsb -> { reglages.gpsUsb = allume; Voiture.reglagesChanges(app) }
            Interrupteur.ConnexionPermanente -> runCatching { Connection.setEnabled(app, allume) }
            // Android décide : sa fenêtre ou sa page, ouverte par l'écran.
            Interrupteur.Notifications -> ecran?.notifications()
            // `Voiture.role` le pose ou le retire d'après le réglage.
            Interrupteur.FiletDeSecurite -> { reglages.filet = allume; runCatching { Voiture.role(app, reglages.autoradio) } }
            // L'alias « écran d'accueil » d'Android (le même que la tablette) ; Android demande ensuite lequel garder.
            Interrupteur.EcranAccueil -> {
                runCatching { Kiosk.setWanted(app, allume) }
                if (allume) runCatching { app.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            Interrupteur.EcranAllume -> garde(CLE_ECRAN)
            Interrupteur.LectureAutoMessages -> {
                memoire.ecrit(CLE_LECTURE_MESSAGES, if (allume) "1" else null)
                _telephone.value = vuTelephone(RemotePhone.state.value, Connection.status.value, allume)
            }
            Interrupteur.SonDemarrage -> memoire.ecrit(CLE_SON_DEMARRAGE, if (allume) "1" else null)
            Interrupteur.PiloterDeezer -> memoire.ecrit(CLE_PILOTER_DEEZER, if (allume) "1" else null)
            // Lu par la route chaque seconde (RouteAutoradio : le milieu de Route).
            Interrupteur.BoutonsVolant -> {
                memoire.ecrit(CLE_VOLANT, if (allume) "1" else null)
                if (!allume) EssaiCan.service?.suis()
                else if (EssaiCan.service != null) EssaiCan.service?.suis()
                else { volantDemande = android.os.SystemClock.elapsedRealtime(); EssaiCan.accessibilite(app, Voiture::signale) }
            }
            Interrupteur.SansCroquisCarrefours -> memoire.ecrit(CLE_SANS_CROQUIS, if (allume) "1" else null)
        }
    }

    private fun systeme(e: EcranSysteme) {
        fun ouvre(action: String) = runCatching { app.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Voiture.signale("Cet écran d'Android n'existe pas sur cet appareil.") }
        when (e) {
            EcranSysteme.Bluetooth -> ouvre(Settings.ACTION_BLUETOOTH_SETTINGS)
            EcranSysteme.OptionsDeveloppeurs -> ouvre(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            EcranSysteme.EconomieBatterie -> runCatching { Veille.demande(app) }
            // L'accès aux notifications : la musique de l'autoradio (et ses messages) se lit par lui.
            EcranSysteme.AccesNotifications -> ouvre(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            // Les réglages de l'application, où se choisit son verrou.
            EcranSysteme.VerrouReglages -> ecran?.reglages() ?: Voiture.signale("Ouvrez Igor pour ses réglages.")
        }
    }

    /** Fait [suite] si les permissions sont là ; sinon les demande par l'écran, et dit [refus] si elles sont refusées. */
    private fun avecPermissions(voulues: List<String>, refus: String, suite: () -> Unit) {
        val manquantes = Permissions.manquantes(voulues) { app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
        if (manquantes.isEmpty()) { suite(); return }
        val e = ecran ?: run { Voiture.signale(refus); return }
        e.demande(manquantes) { accorde ->
            if (accorde) suite() else Voiture.signale(refus)
            rafraichit()
        }
    }
}

/** Une [Memoire] dans des préférences ordinaires de l'application (protégées par le verrou de l'appareil). */
internal class MemoirePrefs(c: Context, nom: String) : Memoire {
    private val prefs = c.applicationContext.getSharedPreferences(nom, Context.MODE_PRIVATE)
    override fun lit(cle: String): String? = prefs.getString(cle, null)
    override fun ecrit(cle: String, valeur: String?) {
        prefs.edit().apply { if (valeur == null) remove(cle) else putString(cle, valeur) }.apply()
    }
}

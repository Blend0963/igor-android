package work.igor.telephone.montre

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import work.igor.commun.montre.CacheMontre
import work.igor.commun.montre.ClientMontre
import work.igor.commun.montre.EnvoiEtatMontre
import work.igor.commun.montre.EtatFileMontre
import work.igor.commun.montre.EtatSiteMontre
import work.igor.commun.montre.FileMontre
import work.igor.commun.montre.OubliMontre
import work.igor.commun.montre.RangementDossier
import work.igor.commun.montre.Recolte
import work.igor.commun.montre.RecuMontre
import work.igor.commun.montre.RelanceMontre
import work.igor.commun.montre.ReglagesMontre
import work.igor.commun.montre.TexteDiagnostic
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.Appairer
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.Demande
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.EnvoiMontreEtat
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.ImportEtat
import work.igor.connect.contrat.ImporterFit
import work.igor.connect.contrat.Oublier
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Reglages
import work.igor.connect.contrat.Synchroniser
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire
import work.igor.telephone.Site
import java.io.File
import work.igor.commun.montre.EtapeSynchro
import work.igor.commun.montre.EtatSynchro
import work.igor.commun.montre.etapeSynchro

/** Ce que l'application sait de la montre, pour les pages et les réglages. */
data class EtatMontre(
    /** Igor Connect est installée (et de la même clé). */
    val installee: Boolean = false,
    /** Le service de Connect est lié. */
    val liee: Boolean = false,
    val connectee: Boolean = false,
    val nom: String? = null,
    val batterie: Int? = null,
    val derniereSynchro: Long? = null,
    val direct: Boolean = false,
    val file: EtatFileMontre = EtatFileMontre(0, 0, null, null),
    /** Sur son chargeur ; null : inconnu (ou hors de portée). */
    val enCharge: Boolean? = null,
    /** La version du micrologiciel annoncée par la montre (« 15.20 ») ; null : inconnue. */
    val micrologiciel: String? = null,
    /** Les fichiers que Connect garde encore pour Igor ; null : inconnu (Connect d'avant). */
    val fichiersConnect: Int? = null,
) {
    /** Ce qui part au site (`POST montre/etat`). */
    fun pourSite() = EtatSiteMontre(batterie, enCharge, derniereSynchro, micrologiciel, nom)

    /** L'étape où attendent les données (croquis 145) ; un arrêt de la file compte comme un échec d'envoi récent. */
    fun etape(maintenant: Long): EtapeSynchro = etapeSynchro(maintenant, EtatSynchro(
        installee, liee, nom != null || derniereSynchro != null, derniereSynchro, fichiersConnect,
        file.enAttente, file.dernierEnvoi, if (file.arret != null) maintenant else null,
    ))
}

/**
 * La montre dans l'application (conception, § 4.3) : le lien avec Igor Connect, la récolte de ce qu'elle annonce, la
 * file d'envoi au site, le pouls en direct (seulement page ouverte), les réglages gardés sur le téléphone, le cache des
 * pages. Rangé dans `filesDir/montre/` (stockage privé de l'application). Le journal d'Android ne reçoit que des
 * événements sans valeur (« séance reçue »).
 */
object Montre {
    private const val JOURNAL = "IgorMontre"
    private const val PREFS = "montre"
    private const val CLE_REGLAGES = "reglages"
    private const val CLE_DIAGNOSTIC = "diagnostic"

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _etat = MutableStateFlow(EtatMontre())
    val etat: StateFlow<EtatMontre> = _etat.asStateFlow()

    /** Les pouls en direct des 60 dernières secondes (seulement pendant un abonnement). */
    private val _pouls = MutableStateFlow<List<Pouls>>(emptyList())
    val pouls: StateFlow<List<Pouls>> = _pouls.asStateFlow()

    /** Les réglages de la montre, suivis (M2 : météo, musique, flèches et maison s'allument et s'éteignent avec eux). */
    private val _reglages = MutableStateFlow(ReglagesMontre())
    val reglagesFlux: StateFlow<ReglagesMontre> = _reglages.asStateFlow()

    /** Le dernier diagnostic de la montre (écran « Diagnostic de la montre »), gardé sur le téléphone. */
    private val _diagnostic = MutableStateFlow<Diagnostic?>(null)
    val diagnostic: StateFlow<Diagnostic?> = _diagnostic.asStateFlow()

    /** L'état de la montre vers le site : quand il change, au plus une fois toutes les 15 min. */
    private val envoiEtat = EnvoiEtatMontre(System::currentTimeMillis)

    /** L'envoi de parcours en cours (écran « Envoyer à la montre ») : son dernier état reçu de Connect. */
    private val suiviParcours = SuiviParcours()
    val parcours: StateFlow<ParcoursEtat?> = suiviParcours.etat

    private var appli: Context? = null
    private var lien: LienConnect? = null
    private var file: FileMontre? = null
    private var recolte: Recolte? = null
    private var cache: CacheMontre? = null
    private val envoiEnCours = Mutex()
    /** 429 : l'envoi repart seul après un délai croissant ([RelanceMontre]). */
    private val relance = RelanceMontre()
    private var relanceEnAttente: Job? = null
    private var finDirect: Job? = null

    /**
     * Est-ce qu'Igor Connect est installée, et signée de la même clé qu'Igor (comme LienConnect le vérifie avant de
     * se lier) ? Une application qui porterait son nom sans sa clé compte comme absente.
     */
    fun installee(ctx: Context): Boolean = runCatching {
        val pm = ctx.packageManager
        pm.getPackageInfo(Canal.PAQUET_CONNECT, 0)
        LienRegles.memeCle(pm.checkSignatures(Canal.PAQUET_IGOR, Canal.PAQUET_CONNECT))
    }.getOrDefault(false)

    /** Branche la montre (une fois par processus) ; sans Connect, seulement la file et le cache (lisibles sans montre). */
    @Synchronized fun branche(ctx: Context) {
        if (appli != null) {
            // Connect installée depuis, ou liaison qui avait échoué : on relit et on retente (l'état suit déjà le lien).
            val inst = installee(ctx)
            if (inst != _etat.value.installee) _etat.value = _etat.value.copy(installee = inst)
            if (inst && lien?.lie?.value != true) lien?.ouvre()
            return
        }
        val c = ctx.applicationContext
        appli = c
        val dossier = File(c.filesDir, "montre")
        val f = FileMontre(RangementDossier(File(dossier, "file")), System::currentTimeMillis)
        file = f
        cache = CacheMontre(RangementDossier(File(dossier, "cache"))).also { k -> portee.launch { k.purge(System.currentTimeMillis()) } }
        val l = LienConnect(CanalAndroid(c), ::recu) { entete, octets -> recolte?.fichier(entete, octets) }
        lien = l
        recolte = Recolte(l::envoie, f, System::currentTimeMillis) { r -> recuDonnee(c, r) }
        _etat.value = _etat.value.copy(installee = installee(c), file = f.etat())
        _reglages.value = reglages(c)
        _diagnostic.value = runCatching {
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE_DIAGNOSTIC, null)?.let { Wire.decodeDeConnect(it) as? Diagnostic }?.let(TexteDiagnostic::borne)
        }.getOrNull()
        // La minuterie de la montre : l'alerte « injoignable » (même sans nouvel état de Connect) et l'état vers le site.
        val veille = AlertesMontre.veille(c)
        portee.launch { veille.tourne { envoieEtat() } }
        // M2 : météo, musique, flèches du guidage, la maison au poignet (chacun suit l'état et les réglages).
        PoignetMontre.branche(c, portee)
        // L'état suit le lien dès maintenant, même si la première liaison échoue (elle sera retentée au prochain
        // branchement) : sans cela, une liaison réussie plus tard ne se voyait jamais (« Igor Connect ne répond pas »).
        portee.launch { l.lie.collect { lie -> _etat.value = _etat.value.copy(liee = lie) } }
        l.envoie(Reglages(reglages(c).synchroMin))
        if (_etat.value.installee) l.ouvre()
        envoie()
    }

    fun cache(ctx: Context): CacheMontre { branche(ctx); return cache!! }

    /** Le téléphone garde-t-il déjà des pages de la montre (sans rien brancher) ? */
    fun aDesDonnees(ctx: Context): Boolean = runCatching {
        File(ctx.filesDir, "montre/cache").listFiles()?.any { it.name == "resume.txt" || it.name == "seances.txt" } == true
    }.getOrDefault(false)

    fun reglages(ctx: Context): ReglagesMontre =
        ReglagesMontre.lis(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE_REGLAGES, null))

    fun reglages(ctx: Context, r: ReglagesMontre) {
        val avant = reglages(ctx)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLE_REGLAGES, r.json()).apply()
        _reglages.value = r
        if (avant.synchroMin != r.synchroMin) ordre(Reglages(r.synchroMin))
    }

    fun ordre(m: VersConnect) { lien?.envoie(m) }

    /** Pourquoi Igor n'est pas lié à Connect (pour l'écran), ou null. */
    fun causeLien(): String? = lien?.cause()

    fun synchroniser() = ordre(Synchroniser)

    /** Un parcours vers la montre, par Connect ; faux si Connect n'est pas lié (rien ne part). */
    fun envoieParcours(m: EnvoyerParcours, octets: ByteArray): Boolean {
        suiviParcours.commence(m.id)
        return lien?.envoieParcours(m, octets) == true
    }

    /** Un fichier de l'historique de Gadgetbridge vers Connect ; faux si Connect n'est pas lié (rien ne part). */
    fun envoieImport(m: ImporterFit, octets: ByteArray): Boolean = lien?.envoieImport(m, octets) == true

    /** Un fichier de données satellites vers Connect ([AgpsMontre]) ; faux si Connect n'est pas lié (rien ne part). */
    fun envoieAgps(m: DonneesAgps, octets: ByteArray): Boolean = lien?.envoieAgps(m, octets) == true

    /**
     * La file vers le site a-t-elle de la place pour ce qu'un import va faire naître ? Sinon, son envoi est relancé et
     * l'import attend (rien ne reste coincé chez Connect faute de place dans la file).
     */
    fun placePourImport(): Boolean {
        val n = file?.etat()?.enAttente ?: return true
        if (n < FILE_IMPORT_MAX) return true
        envoie()
        return false
    }

    private const val FILE_IMPORT_MAX = 300

    /**
     * L'appairage : ouvre l'écran de Connect sur le choix de la montre (Android peut refuser à son service de l'ouvrir
     * depuis l'arrière-plan) ; si l'écran ne s'ouvre pas, l'ordre passe par le service.
     */
    fun appairer(ctx: Context) {
        if (!installee(ctx)) return
        val ouvert = runCatching {
            ctx.startActivity(Intent(Canal.ACTION_APPAIRER).setClassName(Canal.PAQUET_CONNECT, Canal.ACTIVITE_ESSAI)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ouvert) ordre(Appairer)
    }

    /** « Oublier la montre » : Connect désappaire et efface ; la file et le cache du téléphone s'en vont aussi. */
    fun oublier() {
        ImportMontre.annule() // avant d'effacer : plus rien ne part à Connect
        appli?.let(ImportMontre::oublie) // la mémoire de l'import : une autre montre (ou la même) réimportera tout
        ordre(Oublier)
        AgpsMontre.oublie()
        file?.vide(); cache?.vide(); recolte?.oublie()
        oublieDiagnostic()
        portee.launch { envoiEtat.oublie() }
        _etat.value = _etat.value.copy(nom = null, batterie = null, derniereSynchro = null, connectee = false, enCharge = null, micrologiciel = null,
            file = file?.etat() ?: _etat.value.file)
    }

    /**
     * « Oublier cet appareil » (le téléphone quitte la maison) : la file d'envoi, le cache et la récolte s'en vont, pour
     * que rien ne parte au carnet d'un prochain propriétaire ; les réglages des fonctions (lieux, alarmes, profil) et le
     * diagnostic aussi. La montre reste appairée à Connect, qui oublie seulement l'agenda et la position du téléphone.
     */
    @Synchronized fun oublieAppareil(ctx: Context) {
        ImportMontre.annule() // avant d'effacer : la mémoire de l'import part avec le dossier
        // Le lien avec Connect, s'il n'est pas encore ouvert dans ce processus : les deux oublis l'attendent (file du lien).
        if (lien == null && installee(ctx)) runCatching { branche(ctx) }
        FinMontreApp.oublieAppareil(ctx) // agenda vide et oubli de la position chez Connect, réglages des fonctions effacés
        PhotosMontre.oublie(ctx) // la file des photos de la sortie (dans le même dossier) ne part pas chez un autre
        OubliMontre.appareil(File(ctx.applicationContext.filesDir, "montre"), file, cache, recolte)
        oublieDiagnostic()
        // Même sans montre branchée dans ce processus (appli nulle) : les clés gardées s'en vont.
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply { OubliMontre.CLES_PREFERENCES.forEach(::remove) }.apply()
        _pouls.value = emptyList()
        _etat.value = _etat.value.copy(derniereSynchro = null, file = file?.etat() ?: EtatFileMontre(0, 0, null, null))
    }

    /**
     * Le pouls en direct : seulement page ouverte (la batterie de la montre), et jamais plus de [DIRECT_MAX_MS] d'affilée.
     */
    fun direct(actif: Boolean) {
        finDirect?.cancel()
        ordre(Direct(actif))
        if (actif) finDirect = portee.launch { delay(DIRECT_MAX_MS); ordre(Direct(false)) }
        else _pouls.value = emptyList()
    }

    const val DIRECT_MAX_MS = 10 * 60_000L

    /**
     * « Tout renvoyer » : ce que la file a mis de côté repart en attente (dans ses bornes), puis l'envoi est relancé.
     * Rien n'est effacé : une donnée accusée à Connect n'existe plus que là.
     */
    fun remetDeCoteEnAttente() {
        val f = file ?: return
        f.remetEnAttente()
        _etat.value = _etat.value.copy(file = f.etat())
        envoie()
    }

    /**
     * Rejoue la file vers le site (une seule fois à la fois). Après l'envoi : sur 429, une relance après un délai
     * croissant (une heure en tout au plus) ; si la file, pleine, avait refusé des données et a retrouvé de la place,
     * Connect les réannonce. Tout appel qui ne vient pas d'une relance ([parRelance]) est un événement (nouvelle donnée,
     * écran ouvert…) : les relances repartent de 30 s.
     */
    fun envoie(parRelance: Boolean = false) {
        val c = appli ?: return
        val f = file ?: return
        if (!parRelance) relance.reprise()
        portee.launch {
            if (!envoiEnCours.tryLock()) return@launch
            try {
                val porte = Site.client(c)?.porte() ?: return@launch
                val e = f.envoie(ClientMontre(porte)::envoie) { id -> recolte?.accuse(id) }
                _etat.value = _etat.value.copy(file = e)
                recolte?.placeRetrouvee()
                val delai = relance.apres(e.arret)
                synchronized(relance) {
                    relanceEnAttente?.cancel()
                    relanceEnAttente = delai?.let { d -> portee.launch { delay(d); envoie(parRelance = true) } }
                }
            } catch (_: Exception) {
            } finally { envoiEnCours.unlock() }
        }
    }

    /** L'état de la montre vers le site, s'il a changé (au plus une fois toutes les 15 min). */
    private suspend fun envoieEtat() {
        val c = appli ?: return
        val e = _etat.value
        if (e.nom == null) return // pas de montre appairée : rien à dire
        val porte = Site.client(c)?.porte() ?: return
        envoiEtat.envoie(e.pourSite()) { ClientMontre(porte).etat(it) }
    }

    /** Borné avant d'être gardé (listes de Diagnostic.MAX, textes courts) : un Connect bavard ne remplit pas les préférences. */
    private fun gardeDiagnostic(recu: Diagnostic) {
        val d = TexteDiagnostic.borne(recu)
        _diagnostic.value = d
        appli?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(CLE_DIAGNOSTIC, Wire.encode(d))?.apply()
    }

    private fun oublieDiagnostic() {
        _diagnostic.value = null
        appli?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.remove(CLE_DIAGNOSTIC)?.apply()
    }

    private fun recu(m: DeConnect) {
        when (m) {
            is Etat -> {
                val avant = _etat.value
                _etat.value = avant.copy(connectee = m.connectee, nom = m.nom ?: avant.nom, batterie = m.batterie, derniereSynchro = m.derniereSynchro ?: avant.derniereSynchro, direct = m.direct,
                    enCharge = m.enCharge, micrologiciel = m.micrologiciel?.take(EtatSiteMontre.TEXTE_MAX) ?: avant.micrologiciel,
                    fichiersConnect = m.enAttente?.coerceIn(0, 100_000))
                appli?.let { AlertesMontre.veille(it).verifie() }
                portee.launch { runCatching { envoieEtat() } }
            }
            is Diagnostic -> gardeDiagnostic(m)
            is Pouls -> {
                val l = (_pouls.value + m).filter { m.t - it.t <= 60_000 }
                _pouls.value = l.takeLast(120)
            }
            is Demande -> appli?.let { NotifsMontre.demande(it, m) }
            is ParcoursEtat -> suiviParcours.recu(m)
            is ImportEtat -> ImportMontre.recu(m)
            is AgpsEtat -> AgpsMontre.recu(m)
            is EnvoiMontreEtat -> FinMontreApp.recu(m)
            else -> recolte?.message(m)
        }
    }

    private fun recuDonnee(c: Context, r: RecuMontre) {
        Log.i(JOURNAL, when (r) { is RecuMontre.UnJour -> "jour reçu"; is RecuMontre.UneNuit -> "nuit reçue"; is RecuMontre.UneSeance -> "séance reçue"; is RecuMontre.UnFit -> "fichier FIT reçu"; is RecuMontre.UnBrut -> "fichier brut reçu" })
        _etat.value = _etat.value.copy(file = file?.etat() ?: _etat.value.file)
        if (r is RecuMontre.UnJour) ImportMontre.jour(r.jour.date)
        if (r is RecuMontre.UneSeance && ImportGadgetbridge.estApercu(r.seance)) ImportMontre.apercu(r.seance.id)
        AlertesMontre.recu(c, r)
        envoie()
    }

    /** La page d'Igor Connect dans le magasin des versions d'Igor (GitHub), quand elle n'est pas installée. */
    fun installer(ctx: Context) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Blend0963/igor-android/releases/latest")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

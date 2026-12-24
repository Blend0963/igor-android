package work.igor.voiture.android

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import work.igor.commun.Porte
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.OrdreObd
import work.igor.voiture.PositionVoiture
import work.igor.voiture.android.bluetooth.Liaisons

/**
 * La voiture, vue du reste de l'application : l'état que les écrans lisent, et les demandes. Tout vit avec le
 * processus ; rien ici ne dépend du site (ni réseau ni appairage).
 */
object Voiture {
    internal val etatVivant = MutableStateFlow(EtatVoiture.ARRET)
    val etat: StateFlow<EtatVoiture> = etatVivant.asStateFlow()

    /** Le journal de la voiture (500 lignes, en mémoire, sans adresse). */
    val journal = JournalBorne(HorlogeAndroid)

    /**
     * Donné par l'application dans `Application.onCreate` : l'OBD pur, les trajets, l'envoi. Appelé une seule fois par
     * processus (les trajets traversent les redémarrages du service). Sans lui, la lecture ne démarre pas et le dit.
     */
    @Volatile var branchements: ((Context) -> Branchements)? = null

    /** Donnée par l'application : la porte signée du site, null tant que l'appareil n'est pas appairé. L'adaptateur d'envoi la lit à chaque envoi. */
    @Volatile var porte: (() -> Porte?)? = null

    /** « Arrêter » a été touché : les démarrages automatiques n'y reviennent pas avant le prochain démarrage de l'appareil ou un « Démarrer ». */
    @Volatile var arreteParLUtilisateur = false
        internal set

    @Volatile internal var enMarche = false
    @Volatile internal var service: ServiceVoiture? = null
    @Volatile internal var collecte: Collecte? = null
    private var branches: Branchements? = null

    @Synchronized internal fun branche(c: Context): Branchements? =
        branches ?: branchements?.invoke(c.applicationContext)?.also { branches = it }

    /** Le site a dit le rôle de cet appareil. Hors du rôle « autoradio », rien ne démarre et la lecture en cours s'arrête. */
    fun role(c: Context, autoradio: Boolean) {
        val r = ReglagesVoiture(c).reglages
        if (r.autoradio != autoradio) r.autoradio = autoradio
        if (autoradio) Filet.pose(c) else { Filet.retire(c); arrete(c, parLUtilisateur = false) }
    }

    /** Le bouton « Démarrer ». */
    fun demarre(c: Context) { lance(c, Cause.Ecran) }

    /** Démarre la lecture si les règles le veulent ([Demarrage.decide]) ; ne lève jamais d'erreur. */
    internal fun lance(c: Context, cause: Cause): Boolean {
        val r = ReglagesVoiture(c).reglages
        val d = Demarrage.decide(cause, r.autoradio, r.demarrageAuto, arreteParLUtilisateur, enMarche)
        // Déjà en marche : un démarrage annoncé (« démarrage rapide ») ou le filet dit quand même que l'appareil s'est réveillé
        if (enMarche && cause != Cause.GpsUsb) collecte?.reveil()
        if (d !is Decision.Demarre) return false
        if (d.leveArret) arreteParLUtilisateur = false
        // Sans le Bluetooth permis, Android 14 refuse le service « appareil connecté » : on le dit au lieu de tomber
        if (!Liaisons.permis(c)) {
            dit("Bluetooth non autorisé : accordez « Appareils à proximité » à Igor.")
            return false
        }
        journal.note("Démarrage : ${cause.mot}")
        enMarche = true
        // Android 12 et plus peut refuser un démarrage en arrière-plan hors des annonces de démarrage
        return runCatching { c.startForegroundService(Intent(c, ServiceVoiture::class.java)) }
            .onFailure { enMarche = false; journal.note("Démarrage refusé : ${it.javaClass.simpleName}") }
            .isSuccess
    }

    fun arrete(c: Context, parLUtilisateur: Boolean) {
        if (!enMarche) return
        if (parLUtilisateur) arreteParLUtilisateur = true
        journal.note(if (parLUtilisateur) "Arrêt demandé" else "Arrêt")
        Handler(Looper.getMainLooper()).post { service?.arrete(parLUtilisateur) }
    }

    fun effaceDefauts() { collecte?.effaceDefauts() ?: dit("La lecture est arrêtée : démarrez-la pour effacer les défauts.") }
    fun relitDefauts() { collecte?.relitDefauts() ?: dit("La lecture est arrêtée : démarrez-la pour relire les défauts.") }
    fun rescanne() { collecte?.rescanne() ?: dit("La lecture est arrêtée : démarrez-la pour chercher les mesures.") }

    /** L'ordre `obd` du site, reçu par la connexion permanente. */
    fun ordre(o: OrdreObd) = when (o) {
        OrdreObd.Effacer -> effaceDefauts()
        OrdreObd.Relire -> relitDefauts()
    }

    /** Un réglage de la lecture a changé (adaptateur, protocole, mesures rapides ou lentes, « moteur allumé seulement ») : elle repart avec lui. */
    fun reglagesChanges(c: Context) {
        collecte?.relance()
        if (enMarche) branche(c)?.gpsUsb?.invoke(ReglagesVoiture(c).reglages.gpsUsb)
    }

    /** Le réseau est revenu, ou le lien avec le site est repassé « en direct » : la file part. */
    fun reseau() { collecte?.reseau() }

    /** La position choisie par l'arbitre du GPS (lot A4), pour les écrans ; null : aucune. */
    fun position(p: PositionVoiture?) = etatVivant.update { it.copy(position = p) }

    /** L'état de la file d'envoi, quand il change hors de la lecture (un geste du carnet noté lecture arrêtée, « Envoyer maintenant »). */
    fun file(f: EtatFile) = etatVivant.update { it.copy(file = f) }

    /**
     * « Oublier cet appareil » : le trajet en cours (et sa copie gardée) et le dernier trajet s'en vont, pour ne pas partir
     * vers le site auquel l'appareil sera appairé ensuite. La lecture continue ; l'adaptateur et les réglages restent.
     */
    fun oublieTrajets(c: Context) {
        val trajets = runCatching { branche(c)?.trajets }.getOrNull()
        collecte?.oublieTrajets() ?: runCatching { trajets?.oublie() }
        etatVivant.update { it.copy(trajet = null, dernierTrajet = null) }
    }

    /** Une phrase à montrer et à noter au journal (un geste qui n'a pas pu se faire) ; jamais de secret ni d'adresse. */
    fun signale(message: String) = dit(message)

    internal fun dit(message: String) {
        journal.note(message)
        etatVivant.update { it.copy(message = message) }
    }

    /** Ce qui reste à l'écran une fois la lecture arrêtée : les défauts, le dernier trajet, la file, la position. */
    internal fun aLArret(message: String?) = etatVivant.update {
        it.copy(liaison = EtatLiaison.Arret, protocole = null, cycleMs = null, mesures = emptyMap(), message = message)
    }
}

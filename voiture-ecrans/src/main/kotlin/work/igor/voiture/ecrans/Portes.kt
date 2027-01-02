package work.igor.voiture.ecrans

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import work.igor.commun.explorer.guidage.ChoixVoix
import work.igor.commun.explorer.guidage.ModeVoix
import work.igor.commun.guidage.GesteTrajet
import work.igor.voiture.EtatVoiture
import work.igor.voiture.ecrans.lanceurs.BarreLanceurs
import work.igor.voiture.ecrans.parler.Sensibilite
import work.igor.voiture.ecrans.route.Carburant
import work.igor.voiture.ecrans.route.ChercheurLieux
import work.igor.voiture.envoi.ArretFile
import work.igor.voiture.igor.ReglagesIgor

/*
 * Ce que les écrans de l'autoradio demandent au reste (plan 7, lot A5). Ils ne voient ni Bluetooth ni réseau : ils
 * lisent des états gardés en mémoire par l'application et rendent des gestes d'une liste fermée. Tout ce qui est ici
 * se remplit hors ligne ; ce qui vient du site (carnet, météo, téléphone) est une copie, absente (null) tant qu'elle
 * n'a jamais été reçue.
 */

/** Le lien avec le site, vu des écrans. */
enum class EtatLien { EnDirect, HorsLigne, NonAppaire }

/** Le carnet tel que le site l'a rendu (`GET /site/app/voiture/carnet`), gardé par l'application : [a] date la copie. */
data class CarnetVu(
    val a: Long,
    val km: Int?,
    val echeances: List<EcheanceVue>,
    /** La dépense de carburant du mois en cours. */
    val moisEur: Double?,
    val mois: List<MoisVu>,
    val pleins: List<PleinVu>,
    val dernierTrajet: DernierTrajetVu?,
    /** Les gestes que le site sait relayer : les autres tuiles ne sont pas montrées. */
    val gestes: List<GesteCarnet>,
    /** Le site sait recaler le kilométrage de la maison : le bouton « Recaler » est montré. */
    val recalage: Boolean = false,
    /** Les km roulés depuis la lecture du carnet, déjà comptés dans [km] et retirés des échéances ; 0 : rien. */
    val roule: Int = 0,
    /** Le kilométrage saisi sur l'autoradio, tant que la maison ne l'a pas ; null : aucun. */
    val recalageEnAttente: Int? = null,
    /** Le site sait noter un plein saisi (litres, prix, compteur) : « Plein fait » ouvre le pavé (croquis 147). */
    val plein: Boolean = false,
    /** Le kilométrage est lu, ou rattrapé, sur la voiture (croquis 250). */
    val kmVoiture: Boolean = false,
)
data class EcheanceVue(val nom: String, val resteKm: Int?, val resteJours: Int?, val etat: EtatEcheance)
enum class EtatEcheance { Ok, Bientot, Depasse }
/** [mois] : « 2026-11 ». */
data class MoisVu(val mois: String, val eur: Double)
/** [date] : « 2026-11-25 ». */
data class PleinVu(val date: String, val litres: Double?, val eur: Double?)
data class DernierTrajetVu(val fin: Long, val distanceKm: Double?, val dureeMin: Int?, val litres: Double?, val eur: Double?)

/** Les gestes du carnet ; [mot] est celui du contrat (`kind: "geste"`). */
enum class GesteCarnet(val mot: String) {
    Plein("plein"), Vidange("vidange"), FiltreGasoil("filtre-gasoil"), FiltreAir("filtre-air"),
    Distribution("distribution"), Controle("controle"), Reprendre("reprendre"),
}

/** Le téléphone du propriétaire, vu de l'autoradio (null : jamais vu). */
data class TelephoneVu(
    /** Posé sur le socle (dans la voiture). */
    val present: Boolean,
    /** Les messages non lus. */
    val messages: Int,
    /** Le plus récent : « Paul · WhatsApp » ; jamais son texte. */
    val dernierMessage: String?,
    /** Annoncés à leur arrivée ([Interrupteur.LectureAutoMessages]). */
    val lectureAuto: Boolean,
    val musique: MusiqueVue?,
    /** Sur le socle (charge sans fil) ; faux : relié en Bluetooth seulement ; null : on ne sait pas (croquis 144). */
    val socle: Boolean? = null,
)
data class MusiqueVue(val source: String?, val titre: String?, val artiste: String?, val joue: Boolean)
enum class CommandeMusique { Precedent, LecturePause, Suivant }

/** Les réglages que les écrans lisent ; ils les changent par [PortesAutoradio.geste]. */
interface ReglagesVus {
    val etat: StateFlow<ReglagesAutoradio>
}

data class ReglagesAutoradio(
    /** Le nom de la voiture, dans le bandeau (celui que le site donne) ; vide : rien. */
    val vehicule: String = "",
    /** Les appareils Bluetooth associés à l'autoradio. */
    val adaptateurs: List<AdaptateurVu> = emptyList(),
    /** Le résultat du dernier « Essayer la liaison », en une phrase ; null : pas d'essai. */
    val essaiLiaison: String? = null,
    /** Le dernier « Tester le micro » (Réglages → Igor) ; null : pas d'essai depuis le démarrage. */
    val essaiMicro: work.igor.voiture.ecrans.parler.EssaiMicroVu? = null,
    /** Le dernier « Tester le boîtier CAN » (Réglages → Voiture · OBD) ; null : pas de test depuis le démarrage. */
    val essaiCan: work.igor.voiture.can.EssaiCanVu? = null,
    /** Le dernier « Test complet du boîtier CAN » ; null : pas de test depuis le démarrage. */
    val sondeCan: work.igor.voiture.can.SondeCanVue? = null,
    /** Android laisse Igor suivre les boutons du volant (page Accessibilité). */
    val volantAutorise: Boolean = false,
    /** Le numéro ELM327 du protocole forcé ; null : automatique. */
    val protocole: Int? = null,
    /** Les mesures trouvées par le scan, et leur cadence. */
    val mesures: List<MesureReglee> = emptyList(),
    /** Les codes défaut connus que le propriétaire a choisi d'ignorer. */
    val ignores: List<CodeIgnore> = emptyList(),
    /** Les interrupteurs allumés. */
    val allumes: Set<Interrupteur> = emptySet(),
    /** Igor est l'application de position fictive d'Android. */
    val positionFictive: Boolean = false,
    /** L'état du récepteur GPS sur USB, en quelques mots ; null : lecture éteinte. */
    val gpsUsb: String? = null,
    /** Les portails du boîtier branché en USB et celui de l'interphone ; vide : pas de bouton dans la barre du bas. */
    val portails: List<work.igor.voiture.portail.PortailVu> = emptyList(),
    /** L'économie de batterie d'Android ignore déjà Igor. */
    val batterieIgnoree: Boolean = false,
    /** Le site d'Igor (saisi à l'appairage) ; null : non appairé. */
    val site: String? = null,
    val appareil: String? = null,
    val role: String? = null,
    /** Les dernières lignes du journal de la voiture (jamais de secret ni d'adresse). */
    val journal: List<String> = emptyList(),
    /** Les applications de l'autoradio que l'écran « Plus » peut ouvrir. */
    val applications: List<ApplicationVue> = emptyList(),
    val version: String? = null,
    /** Les chiffres d'usine du moteur, pour la courbe et les estimations ; null : rien n'est estimé. */
    val moteur: MoteurUsine? = null,
    /** La musique qui joue sur l'autoradio même (Deezer, radio…), lue par l'accès aux notifications ; null : aucune. */
    val musiqueLocale: MusiqueVue? = null,
    /** « Musique entendue » : le petit modèle local, en essai, allumé ou éteint (croquis 83). */
    val musique: work.igor.voiture.ecrans.parler.DetectionMusique = work.igor.voiture.ecrans.parler.DetectionMusique.DEPART,
    /** La musique de la maison jouée sur l'autoradio (Music Assistant), dans la tuile de Route ; null : rien en main. */
    val musiqueIgor: MusiqueVue? = null,
    /** Les chiffres d'usine réglés sur l'autoradio, et ceux du carnet d'Igor (qui ne remplissent que les champs vides). */
    val chiffresLocaux: Map<ChampMoteur, Int> = emptyMap(),
    val chiffresIgor: Map<ChampMoteur, Int> = emptyMap(),
    /** Pourquoi la dernière lecture du carnet a échoué (503, 403, 502, hors ligne…) ; null : lue, ou pas encore essayée. */
    val refusCarnet: ArretFile? = null,
    /** Les lanceurs du bas de Route, gardés par l'hôte ; null : jamais réglés (la barre par défaut). */
    val lanceurs: BarreLanceurs? = null,
    /** La sensibilité du micro de « Parler à Igor ». */
    val sensibilite: Sensibilite = Sensibilite.Automatique,
    /** Le micro de « Parler à Igor » : sa source et sa méthode (automatiques d'origine). */
    val micro: work.igor.voiture.ecrans.parler.ReglageMicro = work.igor.voiture.ecrans.parler.ReglageMicro(),
    /** Igor sur la route : niveau, voix haute ou écrit par sorte, sous-titres, nuit, détour. */
    val igor: ReglagesIgor = ReglagesIgor(),
    /** Les rapports de boîte saisis à la main (km/h pour 1 000 tr/min) ; null : appris en roulant. */
    val rapportsManuels: List<Double>? = null,
    /** Les rapports appris jusqu'ici (pour la page des réglages). */
    val rapportsAppris: List<Double> = emptyList(),
    /** Le cran de la voix du guidage (bouton Voix de la barre du GPS). */
    val voix: ModeVoix = ModeVoix.TOUT,
    /** « Voix du guidage » : celle d'Igor (par défaut, Android en relais) ou celle d'Android. */
    val voixGuidage: ChoixVoix = ChoixVoix.IGOR,
    /** Qui parle en ce moment pour la route, et pourquoi (« La voix d'Android parle : … ») ; null : pas encore su. */
    val quiParleGuidage: String? = null,
    /** Waze est installé sur l'autoradio (« Continuer avec Waze »). */
    val wazeInstalle: Boolean = false,
    /** Le carburant choisi dans Stations. */
    val carburant: Carburant = Carburant.Gazole,
    /** Le dernier prix au litre tapé dans « Plein fait » ; null : aucun. */
    val dernierPrixLitre: Double? = null,
    /** Le tunnel WireGuard d'Igor. */
    val tunnel: TunnelVu = TunnelVu(),
)

data class AdaptateurVu(val id: String, val nom: String, val detail: String, val choisi: Boolean)
data class MesureReglee(val pid: Int, val nom: String, val unite: String, val rapide: Boolean)
data class CodeIgnore(val code: String, val depuis: Long?)
/** [finPlateau] : le régime où le couple maximal commence à baisser ; null : 2 750 tr/min. */
data class MoteurUsine(val chevaux: Int, val regimePuissance: Int, val coupleNm: Int, val regimeCouple: Int, val finPlateau: Int? = null)

enum class Interrupteur {
    /** Quand lire. */
    DemarrerAvecAutoradio, MoteurAllumeSeulement, Trajets, ProposerReprendre,
    /** GPS. */
    GpsUsb,
    /** Igor. (Le micro de « Parler à Igor » est un choix : [ReglagesAutoradio.micro].) */
    ConnexionPermanente, Notifications,
    /** Les messages du téléphone annoncés à leur arrivée (« Message de Paul sur WhatsApp, je le lis ? ») ; éteint au départ. */
    LectureAutoMessages,
    /** Démarrage. [SonDemarrage] : le petit son du démarrage de l'autoradio (croquis 74, 1.4) ; éteint au départ. */
    DemarrerSeul, FiletDeSecurite, EcranAccueil, SonDemarrage,
    /**
     * Cet écran. [SansCroquisCarrefours] : pas de croquis des carrefours au milieu de Route ; éteint au départ.
     */
    EcranAllume, SansCroquisCarrefours,
    /** Les boutons du volant ouvrent les pages d'Igor (croquis 250) ; éteint au départ. */
    BoutonsVolant,
    /** L'essai de pilotage de Deezer par les commandes média d'Android (ordre `deezer` du cœur) ; éteint au départ. */
    PiloterDeezer,
}

/** Une application de l'autoradio ; [genre] choisit son pictogramme (jamais un logo). [raccourci] : sur l'écran Route. [internet] : elle ne sert à rien, ou presque, dans le tunnel. */
data class ApplicationVue(val id: String, val nom: String, val genre: GenreApplication, val raccourci: Boolean = false, val internet: Boolean = false)
enum class GenreApplication { Navigation, Musique, Radio, Video, Son, Vehicule, Navigateur, Boutique, Reglages, Autre }

/** Les écrans d'Android que l'autoradio ouvre à la demande. */
enum class EcranSysteme { Bluetooth, OptionsDeveloppeurs, EconomieBatterie, VerrouReglages, AccesNotifications }

/** Liste fermée des gestes. Les écrans demandent eux-mêmes la confirmation de ceux qui ne se défont pas. */
sealed interface GesteAutoradio {
    /** Démarrer ou arrêter la lecture de la voiture (« arrêté par l'utilisateur »). */
    data object DemarrerLecture : GesteAutoradio
    data object ArreterLecture : GesteAutoradio
    /** Mode 04 : les écrans ne l'envoient que confirmé, et jamais moteur tournant. */
    data object EffacerDefauts : GesteAutoradio
    data object RelireDefauts : GesteAutoradio
    /** Un nouveau scan des mesures. */
    data object Rescanner : GesteAutoradio
    data object RechercherAdaptateurs : GesteAutoradio
    data object EssayerLiaison : GesteAutoradio
    /** Essayer chaque source du micro (Réglages → Igor → Tester le micro) : le tableau revient dans [ReglagesAutoradio.essaiMicro]. */
    data object EssayerMicro : GesteAutoradio
    /** « Tester le boîtier CAN », et l'arrêter : le résultat revient dans [ReglagesAutoradio.essaiCan]. */
    data class EssayerCan(val marche: Boolean) : GesteAutoradio
    /** « Test complet du boîtier CAN », et l'arrêter : le résultat revient dans [ReglagesAutoradio.sondeCan]. */
    data class EssayerSonde(val marche: Boolean) : GesteAutoradio
    /** L'ordinateur de bord, ouvert du doigt ; l'hôte choisit entre la page d'Igor et celle posée sur la fenêtre du fabricant. */
    data object OuvrirBord : GesteAutoradio
    /** Vider la file vers Igor sans attendre. */
    data object EnvoyerMaintenant : GesteAutoradio
    data class ChoisirAdaptateur(val id: String) : GesteAutoradio
    /** null : automatique. */
    data class ChoisirProtocole(val numero: Int?) : GesteAutoradio
    data class MesureRapide(val pid: Int, val rapide: Boolean) : GesteAutoradio
    data class IgnorerCode(val code: String, val ignore: Boolean) : GesteAutoradio
    data class Regler(val interrupteur: Interrupteur, val allume: Boolean) : GesteAutoradio
    /** Mis dans la file : part quand Igor répond. */
    data class Carnet(val geste: GesteCarnet) : GesteAutoradio
    /** Le kilométrage recalé (0 à 2 000 000), confirmé, à l'arrêt : mis dans la file comme un geste du carnet. */
    data class RecalerKm(val km: Int) : GesteAutoradio
    /** Le plein saisi (croquis 147) : confirmé, à l'arrêt, mis dans la file ; [prixLitre] null : non dit. */
    data class Plein(val litres: Double, val prixLitre: Double?, val km: Int) : GesteAutoradio
    data class Musique(val commande: CommandeMusique) : GesteAutoradio
    /**
     * Un portail tenu jusqu'au bout : une impulsion, par le boîtier branché sur l'autoradio (sans réseau), ou par le site
     * pour celui de l'interphone (`PortailVu.INTERPHONE`). La même ouvre ou ferme.
     */
    data class OuvrirPortail(val numero: Int) : GesteAutoradio
    /** Le nom d'un portail, choisi et gardé sur l'autoradio ; vide : celui que donne le boîtier ou Igor. */
    data class NommerPortail(val numero: Int, val nom: String) : GesteAutoradio
    /** Où est un portail, gardé sur l'autoradio ; null : position retirée, la distance ne se vérifie plus. */
    data class PlacerPortail(val numero: Int, val lieu: work.igor.voiture.portail.LieuPortail?) : GesteAutoradio
    data class OuvrirApplication(val id: String) : GesteAutoradio
    data class Systeme(val ecran: EcranSysteme) : GesteAutoradio
    data object OublierAppareil : GesteAutoradio
    /** Un chiffre d'usine réglé sur l'autoradio ; null : effacé (celui d'Igor revient). */
    data class ChiffreMoteur(val champ: ChampMoteur, val valeur: Int?) : GesteAutoradio
    /** Oublier les chiffres réglés ici : ceux du carnet d'Igor reviennent. */
    data object ReprendreChiffresIgor : GesteAutoradio
    /** Ouvrir le lanceur d'origine de l'autoradio (la sortie quand Igor est son écran d'accueil). */
    data object AncienAccueil : GesteAutoradio

    // ── La route (bloc p8) ──
    /** Un geste du trajet pour la carte du téléphone (télécommande signée par le site) : y aller, étape, choix, arrêt. */
    data class Trajet(val geste: GesteTrajet) : GesteAutoradio
    /** Le cran de la voix du guidage. */
    data class Voix(val mode: ModeVoix) : GesteAutoradio
    /** « Voix du guidage » : Igor ou Android. */
    data class VoixGuidage(val choix: ChoixVoix) : GesteAutoradio
    /** Ouvrir Waze sur l'autoradio, avec ce lien (`Boutons.lienWaze`). */
    data class Waze(val lien: String) : GesteAutoradio
    /** Un point de la frise touché (sa vignette s'ouvre ou se ferme). */
    data class PointFrise(val id: String) : GesteAutoradio
    /** La vignette ouverte touchée : elle reste 6 s de plus. */
    data object ToucheVignette : GesteAutoradio
    /** « Continuer » sur une alerte du milieu (croquis 247) : elle ne revient plus. */
    data class FermerAlerte(val id: String) : GesteAutoradio
    /** L'itinéraire de rang [n] de l'offre du téléphone. */
    data class Itineraire(val n: Int) : GesteAutoradio
    /** La bulle d'Igor touchée (elle s'ouvre en encart), ou l'œil touché (le dernier message non lu). */
    data object BulleIgor : GesteAutoradio
    data object OeilIgor : GesteAutoradio
    /** Une action de l'encart d'Igor ([cle] : celle du message). */
    data class ActionEncart(val cle: String, val action: work.igor.voiture.igor.ActionIgor) : GesteAutoradio
    /** « Reprendre le trajet ? » : oui, nouveau trajet, ou null (la croix : effacer sans répondre). */
    data class Reprise(val oui: Boolean?) : GesteAutoradio
    /** « Effacer l'historique » de la fenêtre Chercher (confirmé) : les derniers lieux choisis s'en vont. */
    data object EffacerHistorique : GesteAutoradio
    /** Les lanceurs du bas réglés. */
    data class Lanceurs(val barre: BarreLanceurs) : GesteAutoradio
    data class ReglerSensibilite(val sensibilite: Sensibilite) : GesteAutoradio
    /** « Micro de Parler à Igor » : la source et la méthode choisies. */
    data class ReglerMicro(val reglage: work.igor.voiture.ecrans.parler.ReglageMicro) : GesteAutoradio
    data class ReglerIgor(val reglages: ReglagesIgor) : GesteAutoradio
    /** « Musique entendue » : essai, allumée ou éteinte. */
    data class ReglerMusique(val detection: work.igor.voiture.ecrans.parler.DetectionMusique) : GesteAutoradio
    /** Les rapports saisis à la main ; null : retour à l'apprentissage. */
    data class Rapports(val k: List<Double>?) : GesteAutoradio
    /** Oublier les rapports appris (autre voiture, boîte changée). */
    data object OublierRapports : GesteAutoradio
    data class ChoisirCarburant(val carburant: Carburant) : GesteAutoradio

    // ── Les messages du téléphone, lus à voix haute ──
    /** La carte « Messages » touchée (ou « lis mes messages ») : le déroulé commence. */
    data object LireMessages : GesteAutoradio
    /** Oui ou non à la question posée (« Le lire ? », « Répondre ? », « Envoyer ? »). */
    data class ReponseMessage(val oui: Boolean) : GesteAutoradio
    /** Tout s'arrête (rien n'est envoyé). */
    data object ArreterMessage : GesteAutoradio
}

/** Ce que l'autoradio demande aux écrans (un bouton du volant). */
enum class DemandeAutoradio { Parler, Bord }

/** Tout ce que les écrans demandent au reste : ils ne voient ni Bluetooth ni réseau. */
interface PortesAutoradio {
    val voiture: StateFlow<EtatVoiture>
    val lien: StateFlow<EtatLien>
    val carnet: StateFlow<CarnetVu?>
    val telephone: StateFlow<TelephoneVu?>
    /**
     * La météo en une ligne (« 7 °C · couvert », ou « 7 °C · couvert · pluie vers 15 h ») ; null : rien n'est montré.
     * Le bandeau la coupe à un « · » quand la place manque.
     */
    val meteo: StateFlow<String?>
    val reglages: ReglagesVus
    fun geste(g: GesteAutoradio)
    /** L'écran de la voix, fourni par l'application : en plein écran (« Parler à Igor », croquis 68 écran 7). */
    @Composable fun Parler(onFerme: () -> Unit)
    /** Le guidage, la conduite et Igor sur la route, recalculés chaque seconde par l'hôte ([work.igor.voiture.ecrans.route.PiloteRoute]). */
    val route: StateFlow<RouteVue> get() = ROUTE_IMMOBILE
    /** Chercher et Stations par la porte geo signée du site ; null : rien n'est demandé (captures, non appairé). */
    val geo: ChercheurLieux? get() = null
    /** Le déroulé d'un message lu à voix haute ; null : aucun. */
    val message: StateFlow<work.igor.voiture.ecrans.messages.EtapeMessage?> get() = AUCUN_MESSAGE
    /** Les derniers trajets du carnet (onglet « Trajets ») ; null : jamais lus. */
    val trajets: StateFlow<TrajetsCarnet?> get() = AUCUNS_TRAJETS
    /** Relire les trajets sur le site (l'onglet « Trajets » s'ouvre) ; hors ligne, la copie reste et la raison est dite. */
    fun lisTrajets() {}
    /** La musique de la maison, jouée sur l'autoradio (page Musique) ; null : captures, non appairé. */
    val musique: work.igor.voiture.musique.ClientMusique? get() = null
    /** Les enceintes d'Igor, et la musique qui passe de l'une à l'autre ; null : captures, non appairé. */
    val partout: work.igor.voiture.musique.ClientPartout? get() = null
    /** La musique retrouvée en montant ; null : aucune carte. */
    val arrivee: StateFlow<work.igor.voiture.ecrans.musique.ArriveeMusique?> get() = AUCUNE_ARRIVEE
    /** « Continuer ici », ou « Plus tard ». */
    fun reponseArrivee(ici: Boolean) {}
    /** Le plein proposé après un arrêt dans une station (croquis 242) ; null : aucune carte. */
    val pleinPropose: StateFlow<PleinVoiture?> get() = AUCUN_PLEIN
    /** Le plein noté seul, pas encore parti : il se modifie encore (croquis 251) ; null : aucun. */
    val pleinSeul: StateFlow<PleinVoiture?> get() = AUCUN_PLEIN
    fun reponsePlein(r: ReponsePlein) {}
    /** Le prix du péage, à l'approche puis au passage (croquis 244) ; null : aucune carte. */
    val peage: StateFlow<work.igor.commun.voiture.CartePeage?> get() = AUCUN_PEAGE
    /** Un code apparu ou un moment noté (croquis 245) ; null : aucune carte. */
    val carteNotee: StateFlow<CarteNotee?> get() = AUCUNE_NOTEE
    /** La carte [cle] a été montrée assez longtemps. */
    fun noteeMontree(cle: String) = Unit
    /** Le téléphone du propriétaire, commandé par le site (page Téléphone) ; null : captures, non appairé. */
    val appels: work.igor.voiture.ecrans.telephone.LigneTelephone? get() = null
    /** Une page à ouvrir, ou la barre de la voix ; null : rien. */
    val demande: StateFlow<DemandeAutoradio?> get() = AUCUNE_DEMANDE
    fun demandeFaite() = Unit
}

/** La route d'un hôte qui ne la calcule pas : rien de guidé. */
private val ROUTE_IMMOBILE: StateFlow<RouteVue> = MutableStateFlow(RouteVue())
private val AUCUNE_DEMANDE: StateFlow<DemandeAutoradio?> = MutableStateFlow(null)
private val AUCUNS_TRAJETS: StateFlow<TrajetsCarnet?> = MutableStateFlow(null)
private val AUCUN_PEAGE: StateFlow<work.igor.commun.voiture.CartePeage?> = MutableStateFlow(null)
private val AUCUNE_NOTEE: StateFlow<CarteNotee?> = MutableStateFlow(null)
private val AUCUN_PLEIN: StateFlow<PleinVoiture?> = MutableStateFlow(null)
private val AUCUNE_ARRIVEE: StateFlow<work.igor.voiture.ecrans.musique.ArriveeMusique?> = MutableStateFlow(null)
private val AUCUN_MESSAGE: StateFlow<work.igor.voiture.ecrans.messages.EtapeMessage?> = MutableStateFlow(null)

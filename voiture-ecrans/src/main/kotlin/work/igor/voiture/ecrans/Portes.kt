package work.igor.voiture.ecrans

import androidx.compose.runtime.Composable
import kotlinx.coroutines.flow.StateFlow
import work.igor.voiture.EtatVoiture
import work.igor.voiture.envoi.ArretFile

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
    val messages: Int,
    val dernierMessage: String?,
    val lectureAuto: Boolean,
    val musique: MusiqueVue?,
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
    /** L'état du récepteur GPS sur USB, en quelques mots ; null : aucun branché. */
    val gpsUsb: String? = null,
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
    /** Igor a l'accès aux notifications de l'autoradio (sans lui, sa musique n'est pas visible). */
    val accesMusique: Boolean = true,
    /** Les chiffres d'usine réglés sur l'autoradio, et ceux du carnet d'Igor (qui ne remplissent que les champs vides). */
    val chiffresLocaux: Map<ChampMoteur, Int> = emptyMap(),
    val chiffresIgor: Map<ChampMoteur, Int> = emptyMap(),
    /** Pourquoi la dernière lecture du carnet a échoué (503, 403, 502, hors ligne…) ; null : lue, ou pas encore essayée. */
    val refusCarnet: ArretFile? = null,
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
    /** Igor. [MicroAppel] : « Parler à Igor » écoute par le micro des appels (réduction du bruit). */
    ConnexionPermanente, Notifications, MicroAppel,
    /** Démarrage. */
    DemarrerSeul, FiletDeSecurite, EcranAccueil,
    /** Cet écran. */
    EcranAllume,
}

/** Une application de l'autoradio ; [genre] choisit son pictogramme (jamais un logo). [raccourci] : sur l'écran Route. */
data class ApplicationVue(val id: String, val nom: String, val genre: GenreApplication, val raccourci: Boolean = false)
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
    data class Musique(val commande: CommandeMusique) : GesteAutoradio
    data class OuvrirApplication(val id: String) : GesteAutoradio
    /** L'écran « Téléphone » de l'application. */
    data object OuvrirTelephone : GesteAutoradio
    data class Systeme(val ecran: EcranSysteme) : GesteAutoradio
    data object OublierAppareil : GesteAutoradio
    /** Un chiffre d'usine réglé sur l'autoradio ; null : effacé (celui d'Igor revient). */
    data class ChiffreMoteur(val champ: ChampMoteur, val valeur: Int?) : GesteAutoradio
    /** Oublier les chiffres réglés ici : ceux du carnet d'Igor reviennent. */
    data object ReprendreChiffresIgor : GesteAutoradio
    /** Ouvrir le lanceur d'origine de l'autoradio (la sortie quand Igor est son écran d'accueil). */
    data object AncienAccueil : GesteAutoradio
}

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
    /** Le panneau de la voix, fourni par l'application : posé en bas de l'écran, sur un voile. */
    @Composable fun Parler(onFerme: () -> Unit)
}

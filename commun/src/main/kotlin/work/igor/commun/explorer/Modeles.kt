package work.igor.commun.explorer

// Les modèles de base d'Explorer, tels qu'igor-geo les donne (geo/igor_geo/areas, un fichier par partie) : seulement
// ce qui se lit. Chaque équipe d'écran ajoute ses champs ici ou dans son propre fichier ; la lecture est dans Lecture.kt.

/** Un point (degrés). igor-geo écrit souvent [lon, lat] : la lecture remet dans l'ordre. */
data class PointGeo(val lat: Double, val lon: Double)

// --- lieux (places, places/info, places/near, place/more) ---
data class Lieu(
    val id: String,
    val position: PointGeo,
    val classe: String,
    val sousClasse: String,
    val nom: String,
    /** 1 (grand repère) à 5 (arrêt de bus) : ce qui se montre de loin. */
    val rang: Int,
    /** Le reste de la fiche (opening_hours, phone, website, cuisine…), en texte. */
    val infos: Map<String, String> = emptyMap(),
    /** Distance au point demandé (places/near), en mètres. */
    val distanceM: Int? = null,
)

data class LieuxTuile(val complet: Boolean, val lieux: List<Lieu>)

data class Source(val titre: String, val url: String, val texte: String)

/** « En savoir plus » d'un lieu : Foursquare (note, prix, horaires) et le web (Tavily). */
data class FicheLieu(
    val note: Double? = null,
    val prix: String? = null,
    val horaires: String? = null,
    val ouvert: Boolean? = null,
    val telephone: String? = null,
    val site: String? = null,
    val categorie: String? = null,
    val photo: String? = null,
    val resume: String? = null,
    val sources: List<Source> = emptyList(),
    val cleFoursquare: Boolean = false,
    val cleTavily: Boolean = false,
)

// --- itinéraires (call/route) ---
data class Etape(
    /** Mètres depuis le départ. */
    val a: Double,
    val position: PointGeo?,
    val manoeuvre: String,
    val texte: String,
    val route: String,
    val numeros: List<String>,
    val sortie: String,
    val direction: String,
    /** L'angle du virage (à droite positif) et la sorte de carrefour (TomTom ; vue du carrefour). */
    val angle: Double? = null,
    val carrefour: String = "",
)

/** Un tronçon de l'itinéraire (bouchon…), par indices dans [Itineraire.trace]. */
data class Troncon(val debut: Int, val fin: Int, val niveau: Int, val retardS: Int, val sorte: String)

data class Itineraire(
    val trace: List<PointGeo>,
    val distanceM: Double,
    val dureeS: Double,
    val retardS: Double,
    val peageEur: Double?,
    val mode: String,
    val source: String?,
    val etapes: List<Etape>,
    val bouchons: List<Troncon>,
    // Ajouts de l'équipe « itinéraires, guidage » (traffic.py, _parse_one) : par indices dans [trace].
    val limites: List<LimiteTroncon> = emptyList(),
    val voies: List<VoiesTroncon> = emptyList(),
    val peages: List<Portion> = emptyList(),
    val tunnels: List<Portion> = emptyList(),
    val ferries: List<Portion> = emptyList(),
    val zfe: List<Portion> = emptyList(),
    /** Les morceaux d'un trajet en transports (HERE) : à pied, bus 73, RER A… */
    val correspondances: List<Correspondance> = emptyList(),
    /** Le détail étape par étape d'un trajet en transports (igor-geo 0.85, croquis 122) ; null avant, ou hors transports. */
    val transports: DetailTransports? = null,
    /** Un tronçon par étape (« legs » du calculateur, igor-geo 0.97.3) : l'heure d'arrivée à l'étape. Vide avant. */
    val troncons: List<TronconEtape> = emptyList(),
    /** Les gares de péage où l'on paie, avec leur prix (HERE, `toll_gares`, croquis 147) ; vide sans clé HERE. */
    val garesPeage: List<GarePeage> = emptyList(),
    /** L'entrée des péages fermés (le ticket), d'après HERE (`toll_entrees`, igor-geo du 20 décembre) ; vide sinon. */
    val entreesPeage: List<EntreePeage> = emptyList(),
)

/** Une gare de péage : le prix qu'on y paie (le tarif le moins cher de HERE), où, et son nom. */
data class GarePeage(val eur: Double, val position: PointGeo, val nom: String)

/** L'entrée d'un péage fermé : on y prend le ticket, on paie à sa gare de sortie. */
data class EntreePeage(val position: PointGeo, val nom: String)

/** D'une étape à la suivante : la longueur (m) et la durée (s) que donne le calculateur. */
data class TronconEtape(val metres: Double, val secondes: Double)

/** Un morceau de l'itinéraire (péage, ferry, ZFE, tunnel), de l'indice [debut] à [fin] de la trace. */
data class Portion(val debut: Int, val fin: Int)

data class LimiteTroncon(val debut: Int, val fin: Int, val kmh: Int)

/** Une voie : ses flèches (« STRAIGHT », « RIGHT »…) et celle à suivre (vide : pas celle-ci). */
data class Voie(val directions: List<String>, val suivre: String)

data class VoiesTroncon(val debut: Int, val fin: Int, val voies: List<Voie>)

/** Un morceau d'un trajet en transports : mode (« pedestrian », « bus »…), heure de départ, sorte, nom de ligne. */
data class Correspondance(val mode: String, val depart: String, val sorte: String, val nom: String)

data class Itineraires(val actif: Boolean, val ok: Boolean, val erreur: String?, val routes: List<Itineraire>, val source: String?)

// --- transports (transit, transit/lines) ---
data class Arret(val id: String, val nom: String)

data class Depart(
    val mode: String, val ligne: String, val couleur: String, val couleurTexte: String, val direction: String,
    val heure: String, val minutes: Int, val tempsReel: Boolean, val retardMin: Int, val girouette: String,
    /** L'heure du passage (ms), quand igor-geo la donne : les minutes se recomptent à l'écran ([Gares.aJour]). */
    val a: Long? = null,
)

/** [lignes] : toutes les lignes de l'arrêt (igor-geo `lines`), même celles sans passage dans les deux heures. */
data class Departs(val actif: Boolean, val ok: Boolean, val erreur: String?, val arret: Arret?, val departs: List<Depart>, val perturbations: List<String>, val source: String?,
                   val lignes: List<LigneArret> = emptyList())

/** Une ligne qui dessert l'arrêt : son mode (« Bus », « Métro »…), son numéro et ses couleurs. */
data class LigneArret(val mode: String, val ligne: String, val couleur: String, val couleurTexte: String)

data class LigneTransport(val id: String, val mode: String, val ref: String, val couleur: String, val nom: String, val reseau: String, val traces: List<List<PointGeo>>)

data class LigneDeStation(val mode: String, val ref: String, val couleur: String)

data class Station(val position: PointGeo, val mode: String, val couleur: String, val badge: String, val refs: String, val lignes: List<LigneDeStation>)

/** Une tuile de lignes (zoom 11) ; `enAttente` : igor-geo la télécharge, redemander plus tard. */
data class LignesTransport(val enAttente: Boolean, val lignes: List<LigneTransport>, val stations: List<Station>)

// --- sentiers (trails, trails/info, elevation) ---
/** [osmc] : le balisage d'OpenStreetMap (« red:white:red_bar »), vide s'il n'est pas dit (anciens carreaux). */
data class Sentier(val id: String, val nom: String, val ref: String, val reseau: String, val couleur: String, val traces: List<List<PointGeo>>, val osmc: String = "")

data class SentiersTuile(val enAttente: Boolean, val horsFrance: Boolean, val sentiers: List<Sentier>)

data class SentierInfo(val id: String, val reseau: String, val kmVus: Double?, val infos: Map<String, String>)

data class Profil(val altitudes: List<Double>, val montee: Double, val descente: Double)

// --- trajets (trips, trips/<clé>) ---
data class Trajet(
    val cle: String,
    /** Le rôle qui l'a enregistré : « autoradio », « telephone »… */
    val source: String,
    val debut: Long,
    val fin: Long,
    val distanceM: Double,
    val dureeS: Double,
    val depart: PointGeo?,
    val arrivee: PointGeo?,
    /** Les chiffres de la voiture (litres, coût…), en texte ; vide pour le téléphone. */
    val obd: Map<String, String>,
    val trace: List<PointGeo> = emptyList(),
    val instants: List<Long> = emptyList(),
    val vitesses: List<Double?> = emptyList(),
)

// --- voiture (car/parked, car/destination) ---
data class VoitureGaree(val position: PointGeo, val depuis: String, val ageS: Long, val roule: Boolean, val traceur: String)

data class Destination(val position: PointGeo, val nom: String, val etapes: List<Destination>, val eviter: List<String>)

// --- souvenirs (souvenirs) ---
data class Souvenir(val id: Long, val position: PointGeo, val prise: Long, val nom: String)

data class Souvenirs(val actif: Boolean, val photos: List<Souvenir>, val total: Int, val places: Int, val aLire: Int)

// --- état des services (map/diag) ---
data class EtatService(val ok: Boolean, val detail: String, val a: Double, val appels: Int, val echecs: Int)

/** Quelles clés igor-geo a (jamais leur valeur) et le dernier mot de chaque service. */
data class EtatServices(val cles: Map<String, Boolean>, val services: Map<String, EtatService>)

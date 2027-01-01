package work.igor.explorer.ecrans.carte

import work.igor.commun.explorer.PlaqueArret

import work.igor.commun.explorer.Alertes
import work.igor.commun.explorer.Calque
import work.igor.commun.explorer.Eclairage
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.PointGeo

/**
 * Ce que les écrans d'Explorer demandent à la carte, sans rien savoir de son moteur. Le module `explorer` le met en
 * œuvre avec Mapbox (CarteMapbox) ; [CarteFactice] le fait en mémoire pour les essais et les captures.
 *
 * Règles pour tous : appelée sur le fil principal ; chaque appel remplace ce qu'il règle (points d'une couche,
 * lignes d'une couche…) ; une liste vide efface. Les couleurs sont en « #RRGGBB » (PaletteExplorer).
 */
interface Carte {
    /**
     * Le reflet de la carte, pour le flou derrière le verre (RefletCarte) : ce qu'elle montre, réduit et déjà flouté ;
     * rien (la valeur par défaut) : pas de flou. Un état Compose, changé sur le fil principal.
     */
    val reflet: androidx.compose.runtime.State<RefletCarte?> get() = Reflets.AUCUN

    /**
     * La lumière de Mapbox Standard ([eclairage] déjà résolu selon le soleil : jamais AUTO ; croquis 119, sans choix de
     * thème). Le moteur prend seul la carte de secours d'Igor s'il ne peut pas montrer Mapbox.
     */
    fun lumiere(eclairage: Eclairage)

    /** Ce que la carte peut dépenser : moins quand elle reste allumée tout le trajet (l'écran déporté). Rien par défaut. */
    fun allure(a: work.igor.explorer.ecrans.etat.Allure) {}

    /** Le bloc de ville du croquis 200, si cette carte sait le dessiner ; null : la carte plein écran seule. */
    val bloc: work.igor.explorer.ecrans.bloc.MoteurBloc? get() = null

    /**
     * La vue satellite (Calques, 12 décembre 2026) : le style Mapbox Standard Satellite au lieu de Mapbox Standard
     * (work.igor.commun.explorer.StylesCarte.mapbox) ; tout ce qui est posé dessus est gardé.
     */
    fun vueSatellite(oui: Boolean) {}

    /** Les calques que le moteur dessine lui-même (trafic, relief…) ; les autres arrivent par [points] et [lignes]. */
    fun calques(actifs: Set<Calque>)

    /**
     * La randonnée (conception GPS, § 6) : la couche raster des sentiers de Waymarked Trails (calque Sentiers allumé) et
     * les courbes de niveau de Mapbox dès le zoom 12 (calque Relief allumé) ; work.igor.commun.explorer.SentiersWaymarked.
     */
    fun randonnee(vue: work.igor.commun.explorer.VueRandonnee) {}

    /**
     * Le bouton 3D / 2D. Sans lui, la carte se penche seule selon le zoom (à plat vue de haut, penchée de près :
     * work.igor.commun.explorer.Inclinaison) ; « 2D » la tient à plat jusqu'à ce que l'on dézoome puis rezoome ;
     * « 3D » a toujours le dernier mot.
     */
    fun vue3d(oui: Boolean)

    /**
     * Ville ou Sport (croquis 148, work.igor.commun.explorer.ModeSport) : le style Standard réglé pour le sport, la
     * caméra penchée à 65°, les sommets plus tôt et plus grands ; false rend la ville (la loi du zoom pour la caméra).
     */
    fun modeSport(oui: Boolean) {}

    /** Suivre la position (la carte se recentre à chaque position reçue), orientée au nord ou dans le sens de la marche. */
    fun suivi(actif: Boolean, orientation: Orientation)

    /** Deux doigts peuvent tourner la carte ; false : nord en haut, elle ne tourne pas. */
    fun rotationPermise(oui: Boolean) {}

    /** Un trajet en cours (guidage, ou le téléphone sur le socle) : le point du véhicule plus bas, la route à venir visible. */
    fun pointBas(oui: Boolean) {}

    /** Remet le nord en haut sans changer le reste. */
    fun nord()

    /** Va à un point (zoom gardé si null). Coupe le suivi, et le dit à l'écouteur ([EcouteurCarte.suiviCoupe]). */
    fun recentre(point: PointGeo, zoom: Double? = null)

    /**
     * La vue « au pied du sommet » d'Igor Sport (work.igor.commun.explorer.VueDuPied) : centre, cap, inclinaison et zoom
     * donnés ; l'inclinaison est tenue comme un geste. Coupe le suivi. Par défaut : [recentre].
     */
    fun vueDuPied(c: work.igor.commun.explorer.CameraPied) = recentre(c.centre, c.zoom)

    /**
     * Le survol d'un tracé (comme l'aperçu d'une épreuve dans un jeu) : les étapes enchaînées, la dernière au départ.
     * Un geste de la personne l'interrompt. Par défaut : la dernière étape seule.
     */
    /**
     * La carte Igor Sport « façon jeu » (croquis 156) : les tuiles de départs d'igor-geo, mes séances, le [VueDepartsSport.filtre]
     * et les courses faites ; null retire tout. Une carte qui ne sait pas dessiner de tuiles l'ignore.
     */
    fun departsSport(vue: VueDepartsSport?) {}

    fun survol(etapes: List<work.igor.commun.explorer.EtapeSurvol>) { etapes.lastOrNull()?.let { vueDuPied(it.camera) } }

    /** Montre tous ces points (un itinéraire, des résultats), avec une marge en dp. Coupe le suivi, et le dit à l'écouteur. */
    fun cadre(points: List<PointGeo>, margeDp: Int = 64)

    /**
     * Montre tout un tracé dans la place que l'interface laisse libre ([marges], en dp), nord
     * en haut, penché si [en3d] : le zoom tient compte de l'inclinaison (Cadrage). Fait quand la carte a sa taille.
     * Coupe le suivi, et le dit à l'écouteur. Par défaut : [cadre] avec la plus grande marge, puis la 3D.
     */
    fun cadreTrace(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, en3d: Boolean) {
        cadre(points, maxOf(marges.haut, marges.droite, marges.bas, marges.gauche))
        if (en3d) vue3d(true)
    }

    /**
     * Comme [cadreTrace] à plat, mais la caméra glisse (easeTo de [dureeMs]) au lieu de sauter : une portion touchée
     * dans la fiche d'une séance, « recadrer sur le tracé » (croquis 164, planche C). Garde l'inclinaison ; la carte
     * revient au nord (le cadrage est calculé carte au nord, Cadrage).
     * Par défaut : [cadreTrace].
     */
    fun glisseVers(points: List<PointGeo>, marges: work.igor.commun.explorer.MargesCadre, dureeMs: Long) = cadreTrace(points, marges, false)

    /**
     * La caméra posée d'un coup, sans animation (la relecture d'une séance, à chaque image) ; tenue comme un geste (la
     * loi du zoom ne la reprend pas). Coupe le suivi. Par défaut : [vueDuPied].
     */
    fun cameraImmediate(c: work.igor.commun.explorer.CameraPied) = vueDuPied(c)

    /**
     * Le réglage « animations réduites » d'Android (croquis 164, planche D) : vrai, les vols deviennent des glissements
     * courts (TransitionsSport). Par défaut : faux.
     */
    val animationsReduites: Boolean get() = false

    /** La caméra du moment (gardée avant un vol, rendue au retour) ; null si la carte ne la connaît pas. */
    fun cameraActuelle(): CameraCarte? = null

    /**
     * La caméra vole ([a].vol : flyTo, elle s'élève puis redescend) ou glisse (easeTo) en [a].dureeMs jusqu'à [point], au
     * [zoom] donné (null : le même). Coupe le suivi. Par défaut : [recentre].
     */
    fun vaVers(point: PointGeo, zoom: Double?, a: work.igor.commun.explorer.AnimationCarte) = recentre(point, zoom)

    /** La caméra revient à [c] (la vue d'avant un vol), animée par [a]. Coupe le suivi. Par défaut : [vueDuPied]. */
    fun rends(c: CameraCarte, a: work.igor.commun.explorer.AnimationCarte) =
        vueDuPied(work.igor.commun.explorer.CameraPied(c.centre, c.cap, c.inclinaison, c.zoom))

    /** La place prise par l'interface en haut et en bas (dp) : la carte centre ce qu'elle montre dans le reste. */
    fun marges(hautDp: Int, basDp: Int)

    fun points(couche: Couche, points: List<PointCarte>)
    fun lignes(couche: Couche, lignes: List<LigneCarte>)
    fun zone(couche: Couche, zone: ZoneCarte?)

    /** Qui écoute la carte (un seul ; null pour se débrancher). */
    fun ecouteur(e: EcouteurCarte?)

    // Ajouts de l'équipe « itinéraires, guidage » (corps vides par défaut : un moteur peut les ignorer).

    /** Le repère de position : la flèche bleue en voiture (croquis 110 et 116), le point bleu sinon (FlechePosition.kt). */
    fun repere(voiture: Boolean) {}

    /** Le zoom du suivi (selon la vitesse, plus près avant un virage) ; null : celui du moteur. */
    fun zoomSuivi(zoom: Double?) {}

    // Ajouts « comme la carte du site » (corps vides par défaut : un moteur peut les ignorer).

    /**
     * Les lieux du fond de carte (ceux de Mapbox), comme sur le site : au thème Igor, redessinés en épingles d'Igor
     * (neuf familles, qui viennent et s'en vont seules selon le zoom) ; au thème Mapbox, les étiquettes d'origine de
     * Mapbox, ou les épingles dès qu'une famille est éteinte. [eteintes] : les familles éteintes dans l'onglet Lieux ;
     * [enVoiture] : un trajet en voiture est en cours (les lieux de la voiture une fois et demie plus gros) ;
     * [couverts] : les carrés de zoom 11 (« 11/x/y ») où les stations d'igor-geo sont dessinées (TRANSPORTS_ARRETS) : les
     * arrêts du fond leur laissent la place là seulement.
     * [enRoute] : le trajet en voiture suivi par la caméra (work.igor.commun.explorer.LieuxEnRoute) : seuls les lieux de
     * la voiture, à tout zoom, jamais cachés par une collision ; le doigt qui déplace la carte rend la carte habituelle.
     */
    fun lieuxDuFond(eteintes: Set<Famille>, enVoiture: Boolean, couverts: Set<String>, enRoute: Boolean = false) {}

    /**
     * Les lieux que le fond connaît à [rayonM] mètres de [centre] (les tuiles de Mapbox déjà chargées autour), lus
     * comme des lieux d'Igor ; vide si le moteur n'en sait rien. Pour « Autour de moi », comme le site. [filtre] passe
     * avant la coupe du nombre (150) : un genre cherché parmi des centaines d'autres lieux n'est pas perdu.
     */
    suspend fun lieuxAutour(centre: PointGeo, rayonM: Int, filtre: (Lieu) -> Boolean = { true }): List<Lieu> = emptyList()

    // Ajouts « calage sur la route » (conception GPS du 10 décembre 2026, § 3 ; corps vides par défaut).

    /**
     * Les routes où roule une voiture à [rayonM] mètres de [centre], lues dans les tuiles affichées
     * (work.igor.commun.explorer.guidage.CalageRoute) ; vide si le moteur n'en sait rien.
     */
    suspend fun routesAutour(centre: PointGeo, rayonM: Int): List<work.igor.commun.explorer.guidage.RouteProche> = emptyList()

    /** La position calée sur la route, qui nourrit le repère ; null : le repère reprend la position brute. */
    fun positionCalee(p: PositionCarte?) {}

    /**
     * Le zoom de jonction (croquis 86, [ZoomJonction]) ou null (retour à la 3D qui suit, en 1,5 s). Tant que la carte
     * suit, elle se pose dessus (à plat, 1,2 s) au lieu de suivre la voiture, cache les épingles des lieux, et ne le
     * compte pas comme un déplacement au doigt ; [suivi] (« Recentrer ») y ramène s'il dure encore.
     */
    fun zoomJonction(zoom: ZoomJonction?) {}

    /**
     * Le guidage (défaut du 11 décembre 2026, le bleu qui restait derrière la flèche) : la ligne de [couche], dessinée
     * entière, ne se dessine plus de son début jusqu'à [metres] le long d'elle (la flèche) ; ce qui est dessous (le
     * tracé pâle) apparaît. Le moteur le fait par « line-trim-offset » à la fraction « line-progress »
     * (work.igor.commun.explorer.guidage.RognageTrace), puis suit sa flèche à chaque image, sans redessiner la ligne.
     * null : la ligne entière. Seules les couches [Couche.degradee] le font ; chaque appel à [lignes] pour la couche
     * l'annule (un nouveau tracé repart entier).
     */
    fun avance(couche: Couche, metres: Double?) {}
}

enum class Orientation { NORD, ROUTE }

/**
 * Les couches, du dessous au-dessus : l'ordre de dessin est celui-ci, quel que soit l'ordre des appels.
 * Chaque équipe a les siennes ; en ajouter une ici ne gêne personne.
 */
enum class Couche {
    ZONE,
    /** Le territoire découvert (Igor Sport) : les cellules parcourues, en clair sous tout le reste. */
    TERRITOIRE,
    SENTIERS,
    /** Les pistes de ski et les remontées (Igor Sport, croquis 148), au-dessus des sentiers. */
    PISTES,
    /** Le tracé de la séance choisie dans Igor Sport (croquis 149, planche C). */
    SEANCE,
    /** Mes tracés GPX (EtatSentiers.gardees) : à part des sentiers balisés, chacun dans sa couleur. */
    TRACES_GPX,
    TRANSPORTS_LIGNES,
    TRAJETS,
    ITINERAIRES_AUTRES,
    ITINERAIRE,
    /**
     * Un trajet en transports (croquis 122) : chaque étape dans la couleur de sa ligne, sur un liseré, la marche en
     * pointillé (Navigation, TransportsDuGuidage) ; plusieurs lignes, jamais en dégradé.
     */
    ITINERAIRE_TRANSPORTS,
    TRACE,
    SOUVENIRS,
    LIEUX,
    CATEGORIES,
    STATIONS,
    TRANSPORTS_ARRETS,
    /** Les stations d'un trajet en transports : épingles du mode, nommées où l'on monte, descend ou change (croquis 122). */
    ARRETS_TRAJET,
    LIEUX_IGOR,
    /** La maison (repère « Maison », « Vous êtes à la maison »). */
    MAISON,
    /** Les incidents et fermetures (MoteurChercher) : à eux seuls, ils la remplacent à chaque relevé du trafic. */
    ALERTES,
    /**
     * Les radars d'un itinéraire, pendant le choix et le guidage (Navigation, RadarsCarte) : une couche à eux, que
     * personne d'autre n'efface, dessinée à tout zoom, le plus proche devant par-dessus les autres ([PointCarte.priorite]).
     */
    RADARS,
    /** Les alertes, péages, bouchons et aires de la route suivie (croquis 247, AlertesDuGuidage), au-dessus des radars. */
    ALERTES_TRAJET,
    /** Les sommets, cols et refuges de la carte Sport : médaille d'or si atteint, grise sinon. */
    SOMMETS,
    /** Les départs de course de la carte Sport : la balise du sport, son nom, sa distance et son D+. */
    DEPARTS,
    /** Le fantôme de la course (Igor Sport, croquis 148) : son tracé pâle et son point. */
    FANTOME,
    VOITURE,
    /** Le lieu dont la fiche est ouverte (grosse épingle). */
    LIEU_CHOISI,
    DESTINATION;

    /**
     * Le zoom sous lequel le moteur ne dessine rien de cette couche, tout de suite et sans attendre les écrans
     * (« minzoom » posé sur chacun de ses calques) : les stations (11, les gares), les incidents (10). null : à tout zoom.
     */
    val zoomMin: Double?
        get() = when (this) { TRANSPORTS_ARRETS -> Gares.ZOOM_GARES; ALERTES -> Alertes.ZOOM_INCIDENTS; else -> null }

    /** Une couche dont la ligne peut être en dégradé (line-gradient, une seule ligne par couche). */
    val degradee: Boolean get() = this == ITINERAIRE

    /** Une couche dont rien ne s'écrit sous les épingles (les arrêts, 13 décembre : l'épingle du mode seule). */
    val sansTitres: Boolean get() = this == TRANSPORTS_ARRETS || this == ALERTES_TRAJET

    /**
     * Une couche dont les épingles se dessinent dans l'ordre de leur [PointCarte.priorite] (« symbol-sort-key ») : les
     * radars (le plus proche devant), les arrêts (la gare et le métro devant le bus), ceux d'un trajet en transports
     * (où l'on monte, descend ou change, devant les arrêts traversés), les drapeaux du trajet (la prochaine étape devant
     * la destination quand elles sont au même endroit).
     */
    val triee: Boolean get() = this == RADARS || this == ALERTES_TRAJET || this == TRANSPORTS_ARRETS || this == ARRETS_TRAJET || this == DEPARTS || this == DESTINATION

    /** Une couche de la ville : cachée en mode Sport, qui ne montre que les lieux du sport (CarteSportive) ; la voiture et la maison comprises (croquis 156). */
    val deLaVille: Boolean get() = this in VILLE

    /**
     * Une couche de la route : la seule chose que montre le téléphone quand il sert d'écran à l'autoradio (demande du
     * 24 décembre 2026). LIEUX n'y porte alors que les lieux de la voiture (LieuxEnRoute, MoteurChercher).
     */
    val deLaRoute: Boolean get() = this in ROUTE

    private companion object {
        val ROUTE = setOf(TRACE, ITINERAIRES_AUTRES, ITINERAIRE, LIEUX, STATIONS, ALERTES, RADARS, ALERTES_TRAJET, DESTINATION)
        val VILLE = setOf(
            TRANSPORTS_LIGNES, TRAJETS, ITINERAIRES_AUTRES, ITINERAIRE, ITINERAIRE_TRANSPORTS, SOUVENIRS, LIEUX, CATEGORIES,
            STATIONS, TRANSPORTS_ARRETS, ARRETS_TRAJET, LIEUX_IGOR, MAISON, ALERTES, RADARS, ALERTES_TRAJET, LIEU_CHOISI, DESTINATION, VOITURE,
        )
    }
}

/**
 * Un point sur la carte : [picto] est le nom d'un pictogramme de [work.igor.explorer.ecrans.ui.Pictos] (« gas-station »…),
 * dessiné blanc sur une pastille de [couleur] ; sans picto, une pastille seule. [titre] s'écrit dessous (de près).
 *
 * Comme sur la carte du site : avec une [forme], le point est une épingle d'Igor (la forme de cette famille, de
 * [couleur], le pictogramme en blanc, la pointe sur le lieu) ; avec un [insigne], une pastille de [couleur] bordée de
 * blanc, l'insigne écrit dedans (« M », la lettre du RER, le numéro du tram), de rayon [rayonDp] ; l'[etiquette]
 * s'écrit au-dessus du point, sur un cartouche sombre (le prix d'une station-service).
 */
data class PointCarte(
    val id: String,
    val position: PointGeo,
    val couleur: String,
    val picto: String? = null,
    val titre: String? = null,
    /** Gros (le lieu choisi, la destination) ou petit (les lieux d'une catégorie). */
    val grand: Boolean = false,
    val forme: Famille? = null,
    val etiquette: String? = null,
    val insigne: String? = null,
    val rayonDp: Float? = null,
    /** Le zoom sous lequel ce point ne se montre pas, en plus de celui de sa couche ([Couche.zoomMin]) : un arrêt de bus, 15. */
    val zoomMin: Double? = null,
    /**
     * L'ordre de dessin dans sa couche (« symbol-sort-key ») : le plus grand est dessiné par-dessus les autres quand
     * ils se touchent (le radar le plus proche devant, la gare et le métro devant le bus). null : 0. Seules les couches
     * [Couche.triee] le lisent.
     */
    val priorite: Double? = null,
    /** Une balise hexagonale (les départs d'Igor Sport) au lieu de la pastille ronde. */
    val hexagone: Boolean = false,
    /** Un arrêt de transport (croquis 159 B) : la lettre du mode et ses lignes dans leurs couleurs, centrées sur le point. */
    val plaque: PlaqueArret? = null,
    /** Une pastille de la route et son mot (croquis 247 : ui.DessinJeton) ; son titre ne s'écrit pas dessous. */
    val jeton: JetonRoute? = null,
)

/** Une pastille de la route : son icône, et ce qui s'écrit à côté (« +14 min », « 8,40 € ») ; vide : rien. */
data class JetonRoute(val icone: work.igor.commun.guidage.frise.IconeFrise, val mot: String)

data class LigneCarte(
    val id: String,
    val points: List<PointGeo>,
    val couleur: String,
    val largeurDp: Float = 6f,
    val pointillee: Boolean = false,
    /** Un liseré plus large et transparent dessous (l'itinéraire choisi, croquis 59). */
    val halo: Boolean = false,
    /** Un liseré de cette couleur (« #RRGGBB » ou « rgba(…) ») sous la ligne, un peu plus large (les sentiers, les lignes de transport). */
    val lisere: String? = null,
    /** Ce qui s'écrit le long de la ligne, dans sa couleur (le numéro d'une ligne, le nom d'un sentier). */
    val texte: String? = null,
    /**
     * Le tracé coloré selon le trafic (work.igor.commun.explorer.guidage.DegradeTrafic) : des arrêts (fraction de la
     * ligne, de 0 à 1, strictement croissante ; couleur « #RRGGBB ») fondus d'un à l'autre. Vide : [couleur] unie.
     * Seules les couches [Couche.degradee] le dessinent (ITINERAIRE, SEANCE ; une ligne à la fois).
     */
    val degrade: List<Pair<Double, String>> = emptyList(),
    /** La largeur suit celle de la route selon le zoom (l'itinéraire : work.igor.commun.explorer.guidage.LargeurTrace). */
    val echelle: Boolean = false,
    /** La couleur du halo ([halo]) ; null : [couleur]. Le tracé de jour a sa lueur (croquis 120 : CouleursTrajet.Teintes.lueur). */
    val couleurHalo: String? = null,
    /** Le dégradé du halo, comme [degrade] ; vide : celui de la ligne. */
    val degradeHalo: List<Pair<Double, String>> = emptyList(),
)

/**
 * Une zone pleine : [contour], moins ses [trous] (le territoire déjà découvert dans le voile d'Igor Sport) ; [hachures] :
 * des rayures claires par-dessus la couleur (le voile du croquis 148).
 */
data class ZoneCarte(
    val id: String, val contour: List<PointGeo>, val couleur: String, val opacite: Float = 0.18f,
    val trous: List<List<PointGeo>> = emptyList(), val hachures: Boolean = false,
)

/**
 * Ce que la carte Igor Sport montre (croquis 156) : [filtre] null pour « tout » ; [faites] les ids `osm-r…` déjà
 * faits (l'anneau or, le trait plein) ; [mesDeparts] le GeoJSON de mes séances (MesDepartsSport) ;
 * [choisi] : ce qui est choisi, son tracé, le seul de la carte, et son épingle en grand (croquis 178).
 */
data class VueDepartsSport(
    val filtre: work.igor.commun.explorer.FamilleSport?, val faites: Set<String>, val mesDeparts: String,
    val choisi: work.igor.commun.explorer.ChoisiSport? = null,
    /** Les stations de ski à la place des départs (croquis 188) ; null : les départs. */
    val ski: VueSki? = null,
)

/** Le ski, une station à la fois : les épingles des stations en vue ([stations], GeoJSON), ou le [domaine] de la choisie et le départ de ses pistes ([departs], croquis 189). */
data class VueSki(val stations: String, val domaine: String, val departs: String = work.igor.commun.explorer.DepartsPistes.VIDE)

data class CameraCarte(val centre: PointGeo, val zoom: Double, val cap: Double, val inclinaison: Double)

/** Une position reçue du téléphone (ou du GPS de l'autoradio) : cap en degrés, vitesse en m/s, précision en mètres. */
/**
 * Une position de la carte. [ligne] : pour une position calée, la route retenue autour d'elle, orientée dans le sens de
 * la marche (le repère avance le long d'elle, `Glisseur`) ; null pour une position brute.
 */
data class PositionCarte(
    val point: PointGeo, val cap: Double?, val vitesse: Double?, val precision: Double?, val instant: Long,
    val ligne: List<PointGeo>? = null,
)

/** Ce que la carte raconte aux écrans. Toutes les méthodes ont un corps vide : on n'écoute que ce qui sert. */
interface EcouteurCarte {
    /** Un point d'une couche touché (son id). */
    fun pointTouche(couche: Couche, id: String) {}
    /** Un départ de la carte Igor Sport touché (croquis 156) : couche `departs` des tuiles ou mes séances. */
    fun departSportTouche(id: String, famille: work.igor.commun.explorer.FamilleSport, nom: String, km: Double, boucle: Boolean, point: PointGeo, balise: String? = null) {}
    /** Une station de ski touchée (croquis 188). */
    fun stationTouchee(id: String) {}
    /** Le départ d'une ou de plusieurs pistes touché (croquis 189). */
    fun departPistesTouche(id: String) {}
    /** Un groupe de départs touché, la carte étant au [zoom]. */
    fun groupeSportTouche(point: PointGeo, zoom: Double) {}
    /** Un lieu du fond de carte touché (un point d'intérêt de Mapbox), déjà lu comme un lieu d'Igor (PoisMapbox). */
    fun lieuTouche(lieu: Lieu) {}
    /** La carte touchée ailleurs que sur un point ou un lieu. */
    fun carteTouchee(point: PointGeo) {}
    fun appuiLong(point: PointGeo) {}
    /** La caméra a bougé ; [parLeDoigt] : l'utilisateur l'a fait (le suivi s'arrête alors). */
    fun cameraBougee(camera: CameraCarte, parLeDoigt: Boolean) {}
    fun position(p: PositionCarte) {}
    /** La carte a cessé de suivre d'elle-même (un cadre, un recentrage demandés par un écran) : l'état doit le savoir. */
    fun suiviCoupe() {}
}

package work.igor.voiture.igor

/** L'urgence dit la couleur : information en bleu, conseil en ambre, alerte en rouge (l'œil reste rouge). */
enum class Urgence(val mot: String, val nom: String) { Info("info", "information"), Conseil("conseil", "conseil"), Alerte("alerte", "alerte") }

/**
 * Les trois formes, de la plus discrète à la plus forte : la bulle de l'œil dans le bandeau (8 s, sans son), l'encart
 * dans la vue du milieu (deux actions au plus, rangé après 30 s), l'alerte (la voix d'abord, bandeau rougi, puis un
 * encart qui reste jusqu'à « J'ai compris »).
 */
enum class Forme { Bulle, Encart, Alerte }

/** Le ton d'une ligne : vert pour une bonne valeur, cyan pour un chiffre de conduite, sinon la couleur de l'urgence. */
enum class Ton { Bon, Info, Conseil, Alerte, Conduite, Neutre }

/** Les pictogrammes des lignes ; les écrans les dessinent. */
enum class PictoIgor { Batterie, Thermometre, Moteur, Cafe, Carburant, Entretien, Pluie, Chrono, Trajet, Historique, Maison, Colis, Sonnette, Porte, Alarme, Message, Info, Conseil, Alerte }

data class LigneIgor(val picto: PictoIgor, val ton: Ton, val texte: String)

/** Les actions d'un encart (deux au plus) ; [principale] : celle qui est colorée. */
enum class ActionIgor(val libelle: String, val principale: Boolean) {
    GuiderStation("Me guider vers la station", true),
    GuiderAire("Me guider vers l'aire", true),
    VoirCarnet("Voir dans le carnet", false),
    PlusTard("Plus tard", false),
    Compris("Compris", true),
    JaiCompris("J'ai compris", false),
    Fermer("Fermer", true),
}

/**
 * Un message prêt, local ou venu du site. Périssable : passé [expire], il est jeté sans être dit (au retour du réseau,
 * rien n'est rattrapé en rafale).
 */
data class MessageIgor(
    /** Jamais deux fois la même clé (un code, un palier de température, un trajet…). */
    val cle: String,
    val urgence: Urgence,
    /** La sorte réglable : elle décide voix haute ou écrit seulement. */
    val sorte: SorteIgor,
    val forme: Forme,
    /** Une ligne lisible d'un coup d'œil (80 caractères au plus). */
    val titre: String,
    val lignes: List<LigneIgor> = emptyList(),
    /** La phrase dite ; null : rien à dire (une information ne parle pas, sauf un bilan). */
    val phrase: String? = null,
    val actions: List<ActionIgor> = emptyList(),
    val cree: Long,
    val expire: Long,
    /** Une alerte grave (moteur qui chauffe, défaut grave) : affichée même pendant un appel, sans voix. */
    val grave: Boolean = false,
    /** Gardé jusqu'au prochain arrêt de 5 s (bilan du matin, « plus tard »). */
    val aLArret: Boolean = false,
    /** Passe la cadence du niveau (alarme, porte, colis, sonnette, bilan d'arrivée) ; jamais le virage ni l'appel. */
    val toutDeSuite: Boolean = false,
    /** Le bilan d'arrivée : il passe aussi en niveau « discret ». */
    val arrivee: Boolean = false,
    /** Les lignes ne se lisent qu'à l'arrêt (le texte d'un proche). */
    val lignesALArret: Boolean = false,
    /** « maintenant », « au démarrage », « à l'arrivée »… */
    val quand: String = "maintenant",
    /** Le petit mot à droite de l'en-tête de l'encart, ou après le titre de la bulle. */
    val pied: String = "",
    /** La station ou l'aire d'un « Me guider vers… ». */
    val station: StationRoute? = null,
)

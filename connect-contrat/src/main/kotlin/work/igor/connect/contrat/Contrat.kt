package work.igor.connect.contrat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * Le contrat entre Igor Connect (le pilote de la montre, AGPL-3.0, sans Internet) et l'application Igor. Version 1.
 * Conception : dépôt privé de travail, architecture/2026-12-07-igor-connect-conception.md, § 4.2.
 *
 * - Les messages (DeConnect, VersConnect) passent en JSON par le Messenger du service lié (Canal).
 * - Les données (Jour, Nuit, Seance, et le FIT brut) sont annoncées par Disponible, lues par Lire (un fichier, pas le
 *   binder : il ne porte pas plus de 1 Mo), puis Igor accuse réception (Accuser) et Connect les efface.
 * - Tout ce qui n'est pas compris (version plus récente, type inconnu, forme fausse) est ignoré, jamais une exception.
 */

const val VERSION = 1

/**
 * Les sports, liste fermée : un sport inconnu devient « autre ». Le détail (tactique, jeux, squash…) est dans
 * `Seance.activite`, clé du catalogue [Activites].
 */
val SPORTS = setOf("course", "trail", "marche", "randonnee", "velo", "vtt", "natation", "salle", "autre")

// ---------- De Connect vers Igor ----------

@Serializable
sealed interface DeConnect

/** L'état de la montre. [derniereSynchro] : heure (ms) de la dernière synchronisation réussie. */
@Serializable @SerialName("etat")
data class Etat(
    val connectee: Boolean,
    val batterie: Int? = null,
    val derniereSynchro: Long? = null,
    val nom: String? = null,
    val direct: Boolean = false,
    /** La montre est sur son chargeur (état de la batterie du protocole) ; null : inconnu. */
    val enCharge: Boolean? = null,
    /** La version du micrologiciel telle que la montre la donne (« 19.10 ») ; null : inconnue. */
    val micrologiciel: String? = null,
    /** Les fichiers reçus de la montre que Connect garde encore pour Igor (pas encore lus ni accusés) ; null : inconnu. */
    val enAttente: Int? = null,
) : DeConnect

/**
 * Ce que la montre annonce d'elle-même, pour le premier essai sur la vraie montre (lecture seule) : rien de personnel.
 * [protocole] : 1 ou 2 ; [capacites] : les noms des capacités annoncées (COURSE_DOWNLOAD…) ; [fichiers] : le
 * répertoire de la montre ; [inconnus] : les numéros de messages FIT rencontrés et non reconnus ; [agps] : les chemins
 * (sans la requête) des données satellites demandées par la montre.
 */
@Serializable @SerialName("diagnostic")
data class Diagnostic(
    val protocole: Int? = null,
    val capacites: List<String> = emptyList(),
    val fichiers: List<FichierMontre> = emptyList(),
    val inconnus: List<Int> = emptyList(),
    val agps: List<String> = emptyList(),
) : DeConnect {
    companion object { const val MAX = 500 }
}

/** Une entrée du répertoire de la montre : type et sous-type FIT (128/4 : activité…), taille en octets. */
@Serializable
data class FichierMontre(val type: Int, val sousType: Int, val taille: Long, val archive: Boolean = false)

/** Le pouls en direct, seulement pendant un abonnement (Direct(true)). */
@Serializable @SerialName("pouls")
data class Pouls(val t: Long, val bpm: Int, val repos: Int? = null) : DeConnect {
    companion object {
        const val MIN = 25
        const val MAX = 240
        /** Une vraie mesure : la montre dit 255 (ou 0) quand elle n'en a pas, retirée du poignet par exemple. */
        fun valide(bpm: Int?): Boolean = bpm != null && bpm in MIN..MAX
    }
}

/**
 * [Fit] : le FIT brut d'une séance ; [Brut] : un fichier FIT de la montre qu'Igor ne sait pas (encore) lire en entier
 * (METRICS 44, HRV 68, HSA 70…), gardé tel quel pour ne jamais le perdre ([Disponible.typeFit] dit lequel).
 */
enum class Sorte { Jour, Nuit, Seance, Fit, Brut }

/** Une donnée attend chez Connect : Igor la lit (Lire), puis accuse réception (Accuser). */
@Serializable @SerialName("disponible")
data class Disponible(val id: String, val sorte: Sorte, val taille: Long, val typeFit: Int? = null) : DeConnect

/**
 * [TrouverTelephone] / [TrouverTelephoneFin] : « trouver le téléphone » lancé ou arrêté sur la montre ; [Musique] : une
 * commande de musique ([Demande.action] : une de [CommandeMusique]) ; [Meteo] : la montre demande la météo (M2) ;
 * [Agenda], [Position] : voir MontreFin.kt.
 * Une sorte inconnue d'une version plus ancienne rend la demande illisible (null), jamais une exception.
 */
enum class SorteDemande {
    Reponse, Rejet, AppelAccepte, AppelRejete, TrouverTelephone, TrouverTelephoneFin, Musique, Meteo,
    /** La montre a demandé l'agenda et Connect n'en a pas, ou un vieux (montre-fin, § 4) : Igor envoie un AgendaMontre. */
    Agenda,
    /** La montre a demandé la position du téléphone et Connect n'en a pas de fraîche : Igor envoie une PositionTelephone. */
    Position,
}

/** Les commandes de musique de la montre (Demande.action). */
object CommandeMusique {
    const val BASCULE = "bascule"
    const val LECTURE = "lecture"
    const val PAUSE = "pause"
    const val SUIVANT = "suivant"
    const val PRECEDENT = "precedent"
    const val VOLUME_PLUS = "volume+"
    const val VOLUME_MOINS = "volume-"
    val TOUTES = setOf(BASCULE, LECTURE, PAUSE, SUIVANT, PRECEDENT, VOLUME_PLUS, VOLUME_MOINS)
}

/** Un appui sur la montre : une réponse rapide à une notification, un rejet, un appel accepté ou rejeté. */
@Serializable @SerialName("demande")
data class Demande(
    val sorte: SorteDemande,
    val notification: String? = null,
    val action: String? = null,
    val texte: String? = null,
) : DeConnect

/** Où en est l'envoi d'un parcours à la montre ([EnvoyerParcours]). [raison] : une valeur de [RaisonParcours]. */
@Serializable @SerialName("parcoursEtat")
data class ParcoursEtat(val id: String, val etape: EtapeParcours, val pourcent: Int = 0, val raison: String? = null) : DeConnect

enum class EtapeParcours { Envoi, Envoye, Refuse }

/** Les raisons d'un refus, liste fermée (une autre est lue comme [INVALIDE]). */
object RaisonParcours {
    const val MONTRE_ABSENTE = "montre_absente"
    const val NON_PRIS = "non_pris_en_charge"
    const val OCCUPE = "occupe"
    const val INVALIDE = "fichier_invalide"
    const val COUPURE = "coupure"
    const val MONTRE_REFUSE = "refuse_par_montre"
    val TOUTES = setOf(MONTRE_ABSENTE, NON_PRIS, OCCUPE, INVALIDE, COUPURE, MONTRE_REFUSE)
}

// ---------- D'Igor vers Connect ----------

@Serializable
sealed interface VersConnect

/** Une notification du téléphone à montrer sur la montre, avec ses réponses rapides possibles. */
@Serializable @SerialName("notifier")
data class Notifier(
    val id: String,
    val app: String,
    val titre: String,
    val texte: String,
    val reponses: List<String> = emptyList(),
    val quand: Long,
) : VersConnect

@Serializable @SerialName("retirer")
data class Retirer(val id: String) : VersConnect

enum class EtatAppel { Sonne, Fini }

@Serializable @SerialName("appel")
data class Appel(val etat: EtatAppel, val nom: String? = null) : VersConnect

/** S'abonner (ou se désabonner) du pouls en direct. */
@Serializable @SerialName("direct")
data class Direct(val actif: Boolean) : VersConnect

@Serializable @SerialName("synchroniser")
data object Synchroniser : VersConnect

/** Désappairer la montre et effacer ce que Connect garde. */
@Serializable @SerialName("oublier")
data object Oublier : VersConnect

/** Demander le fichier d'une donnée annoncée. */
@Serializable @SerialName("lire")
data class Lire(val id: String) : VersConnect

/** Igor a bien reçu (et rangé) la donnée : Connect l'efface. */
@Serializable @SerialName("accuser")
data class Accuser(val id: String) : VersConnect

/**
 * Redire tout ce qui attend encore son accusé (les `Disponible`), comme à une nouvelle liaison : Igor le demande quand
 * sa file vers le site, pleine, avait refusé des données et a retrouvé de la place. Un Connect plus ancien l'ignore.
 */
@Serializable @SerialName("annoncer")
data object Annoncer : VersConnect

/** Lancer l'appairage (Connect montre le choix d'Android). */
@Serializable @SerialName("appairer")
data object Appairer : VersConnect

/** Les réglages de Connect. [synchroMin] : 5, 15, 30 ou 60. */
@Serializable @SerialName("reglages")
data class Reglages(val synchroMin: Int) : VersConnect

/**
 * Envoyer un parcours à la montre (conception : atelier, architecture/2026-12-10-gpx-vers-montre.md). Voyage en
 * `QUOI_FICHIER` (voir [Canal]) : ce message en en-tête, et les [points] dans le fichier, au format de [PointsFichier].
 * [id] : un uuid, que reprennent les [ParcoursEtat] de la réponse. [virages] : annoncer les virages sur la montre.
 */
@Serializable @SerialName("parcours")
data class EnvoyerParcours(val id: String, val nom: String, val virages: Boolean, val points: Int) : VersConnect {
    companion object { const val POINTS_MAX = 200_000; const val NOM_MAX = 15 }
}

/**
 * Un moment de la météo : [t] en ms, [temp] et [ressentie] en °C, [code] : code météo de l'OMM (WMO 0 à 99, celui
 * d'Open-Meteo), [ventKmh], [ventDir] en degrés (d'où vient le vent), [humidite] et [pluieProba] en %.
 */
@Serializable
data class Temps(
    val t: Long,
    val temp: Double,
    val code: Int,
    val ventKmh: Double? = null,
    val ventDir: Int? = null,
    val humidite: Int? = null,
    val pluieProba: Int? = null,
    val ressentie: Double? = null,
)

/** Un jour de prévision : [date] AAAA-MM-JJ local, températures en °C, [code] WMO. */
@Serializable
data class JourMeteo(val date: String, val min: Double, val max: Double, val code: Int, val pluieProba: Int? = null)

/**
 * La météo à donner à la montre (Igor la tient du site, igor-geo) : Connect la garde et répond lui-même aux demandes
 * de la montre, sans Internet. [lieu] : un nom court (la ville), jamais une adresse.
 */
@Serializable @SerialName("meteo")
data class Meteo(
    val lieu: String,
    val t: Long,
    val maintenant: Temps,
    val heures: List<Temps> = emptyList(),
    val jours: List<JourMeteo> = emptyList(),
) : VersConnect {
    companion object { const val HEURES_MAX = 24; const val JOURS_MAX = 7 }
}

/** Ce qui joue sur le téléphone, pour l'écran musique de la montre. [volume] : 0 à 100. */
@Serializable @SerialName("musique")
data class Musique(
    val lecture: Boolean,
    val titre: String? = null,
    val artiste: String? = null,
    val album: String? = null,
    val dureeS: Int? = null,
    val positionS: Int? = null,
    val volume: Int? = null,
) : VersConnect

/** L'en-tête de la réponse à Lire : le fichier lui-même est à côté (Canal.CLE_FICHIER). */
@Serializable @SerialName("fichier")
data class Fichier(val id: String, val sorte: Sorte, val typeFit: Int? = null)

// ---------- Les données ----------

/** Un point du suivi d'un jour (t en ms). [pas] : le cumul du jour à cette heure. */
@Serializable
data class PointJour(
    val t: Long,
    val bpm: Int? = null,
    val stress: Int? = null,
    val energie: Int? = null,
    val spo2: Int? = null,
    val respiration: Double? = null,
    val pas: Int? = null,
)

/**
 * Une activité que la montre a détectée SEULE (Move IQ : une marche, une course sans rien lancer), à part des séances :
 * [debut] en ms, [dureeS] en secondes, [type] une clé du catalogue ([Activites]). Champ facultatif d'un [Jour].
 */
@Serializable
data class Detection(val debut: Long, val dureeS: Int, val type: String) {
    companion object {
        /** Plus courte, une détection n'est pas gardée (des bribes de quelques minutes). */
        const val DUREE_MIN_S = 10 * 60
        const val DUREE_MAX_S = 24 * 3_600
    }
}

/** La recharge solaire (message FIT 318) : [intensite] en % (0 à 100), [gainS] : secondes de batterie gagnées. */
@Serializable
data class PointSolaire(val t: Long, val intensite: Double, val gainS: Int? = null)

/** Le niveau de batterie de la montre à l'heure [t] (message FIT 104), en %. */
@Serializable
data class PointBatterie(val t: Long, val pourcent: Int)

/**
 * Les mesures de forme calculées par la montre elle-même (fichiers METRICS, suivi) : toutes facultatives.
 * [chargeAigue] / [chargeChronique] : charge d'entraînement (7 et 28 jours selon la montre) ; [recuperationH] : temps de
 * récupération restant, en heures ; [ageForme] : âge physique.
 */
@Serializable
data class Forme(
    val vo2max: Double? = null,
    val vo2maxVelo: Double? = null,
    val ageForme: Int? = null,
    val chargeAigue: Int? = null,
    val chargeChronique: Int? = null,
    val recuperationH: Int? = null,
)

/**
 * La variabilité cardiaque de la nuit (fichier HRV 68), en millisecondes. [statut] : « equilibre », « desequilibre »,
 * « bas », « faible » ou « aucun » ; tout autre mot est lu comme null.
 */
@Serializable
data class Vfc(
    val moyenneNuitMs: Int? = null,
    val max5MinMs: Int? = null,
    val baseBasseMs: Int? = null,
    val baseHauteMs: Int? = null,
    val statut: String? = null,
)

/**
 * Le suivi d'un jour. [date] : AAAA-MM-JJ, jour local. [detections] : les activités détectées seules par la montre
 * qui commencent ce jour-là (facultatif : absent dans les données d'avant, lu comme une liste vide).
 */
@Serializable @SerialName("jour")
data class Jour(
    val date: String,
    val points: List<PointJour>,
    val repos: Int? = null,
    val pas: Int? = null,
    val calories: Int? = null,
    val detections: List<Detection> = emptyList(),
    /** Les cumuls du jour, facultatifs (distance en m, montée et descente en m, minutes d'intensité modérée et soutenue). */
    val distanceM: Double? = null,
    val montee: Double? = null,
    val descente: Double? = null,
    val minutesModerees: Int? = null,
    val minutesSoutenues: Int? = null,
    /** La température du boîtier sur la journée (°C). */
    val tempMin: Double? = null,
    val tempMax: Double? = null,
    /** L'état de la montre elle-même (pas de la santé) : recharge solaire et batterie. */
    val solaire: List<PointSolaire> = emptyList(),
    val batterie: List<PointBatterie> = emptyList(),
    val forme: Forme? = null,
    val vfc: Vfc? = null,
) {
    companion object { const val MAX_POINTS = 2_000; const val MAX_DETECTIONS = 100; const val MAX_SOLAIRE = 2_000; const val MAX_BATTERIE = 500 }
}

enum class TypePhase { Profond, Leger, Paradoxal, Eveil }

@Serializable
data class Phase(val debut: Long, val fin: Long, val type: TypePhase)

@Serializable @SerialName("nuit")
data class Nuit(val id: String, val debut: Long, val fin: Long, val phases: List<Phase>, val score: Int? = null)

@Serializable
data class Tour(val debut: Long, val dureeS: Int, val distanceM: Double? = null)

/**
 * Les mesures d'une séance, par colonnes de même longueur que [t] (secondes depuis le début). Une colonne vide : la
 * mesure n'existe pas dans cette séance (pas de position en salle, par exemple).
 */
@Serializable
data class Flux(
    val t: List<Int>,
    val lat: List<Double?> = emptyList(),
    val lon: List<Double?> = emptyList(),
    val alt: List<Double?> = emptyList(),
    val bpm: List<Int?> = emptyList(),
    val cadence: List<Int?> = emptyList(),
    val vitesse: List<Double?> = emptyList(),
    val temp: List<Double?> = emptyList(),
    /** La puissance, en watts. */
    val puissance: List<Int?> = emptyList(),
) {
    /** Chaque colonne est vide ou de la longueur de [t], et il n'y a pas trop de points. */
    fun valide(): Boolean = t.size <= MAX_POINTS &&
        listOf(lat, lon, alt, bpm, cadence, vitesse, temp, puissance).all { it.isEmpty() || it.size == t.size }

    companion object { const val MAX_POINTS = 50_000 }
}

@Serializable @SerialName("seance")
data class Seance(
    val id: String,
    val sport: String,
    val debut: Long,
    val dureeS: Int,
    val distanceM: Double? = null,
    val dPlus: Double? = null,
    val dMoins: Double? = null,
    val calories: Int? = null,
    val poulsMoy: Int? = null,
    val poulsMax: Int? = null,
    val cadenceMoy: Int? = null,
    val tours: List<Tour> = emptyList(),
    val flux: Flux,
    /** L'identifiant du fichier FIT brut (annoncé à part, Sorte.Fit), pour l'export ; null s'il n'est pas gardé. */
    val fitId: String? = null,
    /**
     * Le type précis (clé du catalogue [Activites] : « tactique », « jeux », « squash »…) ; null dans les données
     * d'avant (il se déduit alors de [sportFit] / [sousSportFit], sinon de [sport]). Pas « type » : ce nom est pris
     * par le discriminant du JSON (`"type":"seance"`).
     */
    val activite: String? = null,
    /** Le sport et le sous-sport bruts du fichier FIT (numéros du profil FIT de Garmin), facultatifs. */
    val sportFit: Int? = null,
    val sousSportFit: Int? = null,
    /** Le nom du profil d'activité tel que la montre l'affiche (« Tactique », « Jeux »…), [NOM_PROFIL_MAX] au plus. */
    val nomProfil: String? = null,
    /** Ce que la montre calcule pour la séance : Training Effect (0 à 5), VO2max, récupération (h). */
    val teAerobie: Double? = null,
    val teAnaerobie: Double? = null,
    val vo2max: Double? = null,
    val recuperationH: Int? = null,
    val puissanceMoy: Int? = null,
    val puissanceMax: Int? = null,
    /** Natation en bassin : le nombre de longueurs. */
    val longueurs: Int? = null,
    /** La recharge solaire pendant la séance : intensité moyenne (%) et secondes de batterie gagnées. */
    val solaireIntensite: Double? = null,
    val gainBatterieS: Int? = null,
    /** Un multisport (triathlon, swimrun, « naviguer puis courir ») : chaque étape, dans l'ordre ; vide sinon. */
    val etapes: List<Etape> = emptyList(),
) {
    companion object { const val NOM_PROFIL_MAX = 40; const val MAX_ETAPES = 20 }
}

/** Une étape d'un multisport : son sport (comme [Seance.sport]), son type précis, ses numéros FIT, ses mesures. */
@Serializable
data class Etape(
    val sport: String,
    val debut: Long,
    val dureeS: Int,
    val activite: String? = null,
    val sportFit: Int? = null,
    val sousSportFit: Int? = null,
    val distanceM: Double? = null,
    val poulsMoy: Int? = null,
)

// ---------- Données satellites (AGPS) ----------
// Conception : atelier, architecture/2026-12-11-montre-complete.md (AGPS). Comme Gadgetbridge : la montre demande un
// chemin, Connect le note, l'utilisateur choisit dans Igor un fichier qu'il a lui-même téléchargé, et Connect le sert à
// la montre. Connect ne sort jamais sur Internet ; aucune adresse de téléchargement n'est connue d'Igor.

/**
 * Le fichier de données satellites à servir pour [chemin] (le chemin demandé par la montre, sans la requête, par exemple
 * `/ephemeris/cpe/sony/…`). Voyage en `QUOI_FICHIER` (voir [Canal]), comme [EnvoyerParcours] : ce message en en-tête, et
 * les [taille] octets du fichier dans le descripteur ([TAILLE_MAX] au plus). [modifie] : la date (ms) du fichier choisi,
 * si Android la donne, pour en dire l'âge. Connect répond par un [AgpsEtat].
 */
@Serializable @SerialName("donneesAgps")
data class DonneesAgps(val chemin: String, val taille: Long, val modifie: Long? = null) : VersConnect {
    companion object {
        /** 1 Mo, comme Gadgetbridge (les vrais fichiers font environ 60 Ko). */
        const val TAILLE_MAX = 1024 * 1024
        const val CHEMIN_MAX = 200
        private val CHEMIN = Regex("/(ephemeris|rxnetworks)/[A-Za-z0-9._/-]{1,$CHEMIN_MAX}")

        /** Un chemin d'AGPS : `/ephemeris/…` ou `/rxnetworks/…`, des caractères simples, sans « .. » ni « // ». */
        fun cheminValide(chemin: String?): Boolean =
            chemin != null && chemin.length <= CHEMIN_MAX && CHEMIN.matches(chemin) && ".." !in chemin && "//" !in chemin
    }
}

/** Retirer le fichier de données satellites gardé pour [chemin] (la montre n'en reçoit plus). */
@Serializable @SerialName("effacerAgps")
data class EffacerAgps(val chemin: String) : VersConnect

/** Ce que Connect a répondu à la dernière demande d'un chemin (liste fermée ; une autre valeur est lue comme null). */
object ResultatAgps {
    const val SERVI = "servi"
    /** Le fichier n'a pas changé depuis la dernière fois (réponse 304). */
    const val INCHANGE = "inchange"
    const val ABSENT = "absent"
    const val TROP_GROS = "trop_gros"
    /** RxNetworks de plus de 7 jours. */
    const val TROP_VIEUX = "trop_vieux"
    const val DATE_FUTURE = "date_future"
    /** Le fichier n'a pas la forme attendue pour ce chemin (ou il manque une constellation demandée). */
    const val FORMAT = "format"
    /** Un chemin dont Connect ne connaît pas le format. */
    const val INCONNU = "inconnu"
    val TOUS = setOf(SERVI, INCHANGE, ABSENT, TROP_GROS, TROP_VIEUX, DATE_FUTURE, FORMAT, INCONNU)
}

/**
 * Un chemin demandé par la montre et le fichier en place. [demande] : la dernière demande (ms) ; [resultat] : ce qui
 * lui a été répondu ([ResultatAgps]) ; [taille] : le fichier en place (null : aucun) ; [recu] : quand Connect l'a reçu ;
 * [date] : la date des données (celle écrite dans un RxNetworks, sinon celle du fichier choisi, sinon [recu]) ;
 * [servi] : la dernière fois qu'il est parti vers la montre ; [refus] : pourquoi le dernier fichier envoyé par Igor a
 * été refusé ([ResultatAgps.TROP_GROS], [ResultatAgps.FORMAT], [ResultatAgps.TROP_VIEUX]…), null s'il a été pris.
 */
@Serializable
data class CheminAgps(
    val chemin: String,
    val demande: Long? = null,
    val resultat: String? = null,
    val taille: Long? = null,
    val recu: Long? = null,
    val date: Long? = null,
    val servi: Long? = null,
    val refus: String? = null,
)

/** Les chemins d'AGPS connus de Connect : à la liaison, à chaque demande de la montre, après DonneesAgps et EffacerAgps. */
@Serializable @SerialName("agpsEtat")
data class AgpsEtat(val chemins: List<CheminAgps> = emptyList()) : DeConnect {
    companion object { const val MAX = 8 }
}

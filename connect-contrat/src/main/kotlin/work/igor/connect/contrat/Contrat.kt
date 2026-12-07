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

/** Les sports, liste fermée : un sport inconnu devient « autre ». */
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
) : DeConnect

/** Le pouls en direct, seulement pendant un abonnement (Direct(true)). */
@Serializable @SerialName("pouls")
data class Pouls(val t: Long, val bpm: Int, val repos: Int? = null) : DeConnect

enum class Sorte { Jour, Nuit, Seance, Fit }

/** Une donnée attend chez Connect : Igor la lit (Lire), puis accuse réception (Accuser). */
@Serializable @SerialName("disponible")
data class Disponible(val id: String, val sorte: Sorte, val taille: Long) : DeConnect

enum class SorteDemande { Reponse, Rejet, AppelAccepte, AppelRejete }

/** Un appui sur la montre : une réponse rapide à une notification, un rejet, un appel accepté ou rejeté. */
@Serializable @SerialName("demande")
data class Demande(
    val sorte: SorteDemande,
    val notification: String? = null,
    val action: String? = null,
    val texte: String? = null,
) : DeConnect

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

/** Lancer l'appairage (Connect montre le choix d'Android). */
@Serializable @SerialName("appairer")
data object Appairer : VersConnect

/** Les réglages de Connect. [synchroMin] : 5, 15, 30 ou 60. */
@Serializable @SerialName("reglages")
data class Reglages(val synchroMin: Int) : VersConnect

/** L'en-tête de la réponse à Lire : le fichier lui-même est à côté (Canal.CLE_FICHIER). */
@Serializable @SerialName("fichier")
data class Fichier(val id: String, val sorte: Sorte)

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

/** Le suivi d'un jour. [date] : AAAA-MM-JJ, jour local. */
@Serializable @SerialName("jour")
data class Jour(
    val date: String,
    val points: List<PointJour>,
    val repos: Int? = null,
    val pas: Int? = null,
    val calories: Int? = null,
) {
    companion object { const val MAX_POINTS = 2_000 }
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
) {
    /** Chaque colonne est vide ou de la longueur de [t], et il n'y a pas trop de points. */
    fun valide(): Boolean = t.size <= MAX_POINTS &&
        listOf(lat, lon, alt, bpm, cadence, vitesse, temp).all { it.isEmpty() || it.size == t.size }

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
)

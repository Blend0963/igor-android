package work.igor.voiture

import work.igor.voiture.envoi.ArretFile
import kotlin.math.max

/*
 * Ce que les lots de la voiture se doivent (plan 7, § 3.0) : les interfaces du matériel et les états que tout le monde
 * lit. Rien d'Android ici. Ce fichier appartient au socle : un lot qui a besoin d'y changer quelque chose le demande à
 * l'assembleur au lieu de l'écrire.
 */

/** Le fil vers l'adaptateur ELM327 (Bluetooth classique ou BLE sur l'autoradio, une fausse liaison dans les essais). */
interface Liaison {
    suspend fun ouvre()
    suspend fun ecrit(octets: ByteArray)
    /** Ce qui est arrivé dans le délai ; vide si rien n'est venu. */
    suspend fun lit(delaiMs: Long): ByteArray
    fun ferme()
    val ouverte: Boolean
}

/** Le journal de la voiture (500 lignes sur l'autoradio). Jamais de secret ni d'adresse (ni adresse MAC entière). */
interface Journal { fun note(ligne: String) }

interface Horloge {
    /** L'heure (millisecondes depuis 1970) : elle peut être fausse sur un autoradio hors ligne. */
    fun maintenant(): Long
    /** Le temps écoulé (millisecondes, monotone) : pour les cadences et les délais, jamais pour dater. */
    fun ecoule(): Long
}

/** Les réglages et les caches, par clé ; écrire null efface la clé. */
interface Memoire {
    fun lit(cle: String): String?
    fun ecrit(cle: String, valeur: String?)
}

/** Une mesure lue : [pid] comme dans obd2mqtt (0x0C le régime, 0x100 la tension de l'adaptateur), [a] l'heure de la lecture. */
data class Mesure(val pid: Int, val valeur: Double, val a: Long)

/** Les défauts lus : le voyant (null : non lu), les codes enregistrés, ceux en attente, les moniteurs, le dernier effacement. */
data class Defauts(
    val voyant: Boolean?, val codes: List<CodeDefaut>, val enAttente: List<CodeDefaut>,
    val moniteurs: List<Moniteur>, val a: Long, val effacement: Effacement?,
)
data class CodeDefaut(val code: String, val description: String)
data class Moniteur(val nom: String, val complet: Boolean)
data class Effacement(val reussi: Boolean, val message: String, val a: Long)

enum class EtatLiaison { Arret, Recherche, Connexion, Scan, Lecture, AttenteMoteur, Coupee }

/** Tout ce que les écrans lisent : la mémoire de l'application, jamais le réseau. */
data class EtatVoiture(
    val liaison: EtatLiaison, val adaptateur: String?, val protocole: String?, val cycleMs: Long?,
    val mesures: Map<Int, Mesure>, val defauts: Defauts?, val trajet: Trajet?, val dernierTrajet: Trajet?,
    val position: PositionVoiture?, val file: EtatFile, val message: String?,
    /**
     * Le compte rendu de la dernière tentative d'effacement, publié même quand les défauts n'ont jamais été lus : un
     * effacement raté ne fabrique pas de relevé ([defauts] reste null, « pas encore lus »).
     */
    val effacement: Effacement? = null,
) {
    companion object {
        /** Avant tout démarrage : à l'arrêt, rien de lu, rien en attente. */
        val ARRET = EtatVoiture(
            liaison = EtatLiaison.Arret, adaptateur = null, protocole = null, cycleMs = null, mesures = emptyMap(), defauts = null,
            trajet = null, dernierTrajet = null, position = null,
            file = EtatFile(enAttente = 0, refuses = 0, dernierEnvoi = null, horsLigne = false), message = null,
        )
    }
}

/** La file d'envoi à Igor : ce qui attend, ce qui a été mis de côté (refusé pour sa forme), le dernier envoi réussi. */
/** [arret] : pourquoi le dernier envoi s'est arrêté (null : allé au bout, ou pas encore d'essai). */
data class EtatFile(
    val enAttente: Int, val refuses: Int, val dernierEnvoi: Long?, val horsLigne: Boolean,
    val arret: ArretFile? = null,
)

data class PositionVoiture(val source: SourceGps, val lat: Double, val lon: Double, val a: Long, val satellites: Int?,
    /** En m/s ; null : le GPS ne la dit pas. */
    val vitesse: Double? = null)
enum class SourceGps { Usb, Telephone, Autoradio, Aucune }

/** Ce que l'ordre `obd` du site demande (commun, `DeviceOrder.Obd`) : le lot A2 le lit (`OrdresObd.lit`), le lot A3 le suit (`Voiture.ordre`). */
enum class OrdreObd { Effacer, Relire }

/**
 * Un trajet en cours ou fini : le « Trip » d'obd2mqtt, champs inchangés (le lot A1 le remplit, le lot A2 l'envoie).
 * Tout est cumulé : le carnet peut garder le dernier reçu.
 */
data class Trajet(
    /** L'heure du départ (millisecondes), propre à chaque trajet : le carnet compte chaque trajet une fois. */
    val id: Long,
    val active: Boolean,
    val startMs: Long,
    val endMs: Long,
    val distanceKm: Double,
    val drivingSeconds: Double,
    val idleSeconds: Double,
    val maxSpeedKmh: Double,
    val maxRpm: Double,
    val maxCoolantC: Double?,
    /** Estimé d'après le débit d'air ; le carnet applique la correction apprise des pleins. */
    val fuelLitres: Double,
    val harshAccelerations: Int,
    val harshBrakings: Int,
    val overRevs: Int,
    val coldOverRevs: Int,
    /** La tension la plus basse au démarreur ; null si l'application ne lisait pas pendant le démarrage. */
    val crankVoltage: Double?,
    val zeroTo100Seconds: Double?,
    val eightyTo120Seconds: Double?,
    /** La consommation instantanée, seulement pendant le trajet. */
    val fuelRateLh: Double?,
    val fuelL100: Double?,
    /** Moteur arrêté depuis peu : le trajet peut encore reprendre. */
    val paused: Boolean = false,
    /** Les meilleurs temps de la voiture, tous trajets confondus (gardés sur l'appareil, jamais envoyés). */
    val best0to100Seconds: Double? = null,
    val best80to120Seconds: Double? = null,
    /** Le temps (secondes) en accélération vive, en freinage appuyé, au-dessus de 2 800 tr/min, au-dessus de 130 km/h. */
    val sharpAccelSeconds: Double = 0.0,
    val firmBrakeSeconds: Double = 0.0,
    val highRpmSeconds: Double = 0.0,
    val fastSeconds: Double = 0.0,
) {
    /** Du départ à l'arrivée, arrêts compris. */
    val durationSeconds: Double get() = (endMs - startMs) / 1000.0
    /** Le temps moteur tournant. */
    val engineSeconds: Double get() = drivingSeconds + idleSeconds
    /** Sur le temps passé à rouler : le ralenti à un feu ne la fait pas baisser. */
    val averageSpeedKmh: Double get() = if (drivingSeconds > 0) distanceKm / (drivingSeconds / 3600) else 0.0
    val litresPer100Km: Double? get() = if (distanceKm >= 1) fuelLitres / distanceKm * 100 else null
    val idlePercent: Double get() = if (engineSeconds > 0) idleSeconds / engineSeconds * 100 else 0.0

    /**
     * La note de conduite sur 100. Les événements brusques pèsent par 10 km (un freinage brusque sur un petit trajet
     * ne l'enfonce pas) ; puis la part du temps de conduite (une minute au moins) passée en accélération vive
     * (3 points par %), en freinage appuyé (4), au-dessus de 2 800 tr/min (1) et de 130 km/h (½) ; le ralenti ne
     * compte qu'au-delà de 20 % du trajet.
     */
    val ecoScore: Int
        get() {
            val par10Km = max(distanceKm / 10, 1.0)
            val conduite = max(drivingSeconds, 60.0)
            fun part(s: Double) = s / conduite * 100
            val perdu = (harshAccelerations * 6 + harshBrakings * 8 + overRevs * 4 + coldOverRevs * 6) / par10Km +
                part(sharpAccelSeconds) * 3 + part(firmBrakeSeconds) * 4 + part(highRpmSeconds) + part(fastSeconds) / 2 +
                max(0.0, idlePercent - 20) / 2
            return (100 - perdu).coerceIn(0.0, 100.0).toInt()
        }
}

package work.igor.voiture.envoi

import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.Horloge
import work.igor.voiture.Memoire
import work.igor.voiture.Moniteur
import work.igor.voiture.Trajet

/** Une porte qui répond d'après un script et retient ce qu'on lui envoie ; `null` dans le script : pas de réseau. */
class FaussePorte(vararg reponses: Answer?) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    private val script = ArrayDeque(reponses.toList())
    /** Quand le script est épuisé. */
    var ensuite: Answer? = Answer(200, """{"ok":true,"deja":false}""")
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        val r = if (script.isEmpty()) ensuite else script.removeFirst()
        return r ?: throw SiteException(0, "Pas de réseau.")
    }
}

class FausseHorloge(var heure: Long = 1_765_000_000_000, var temps: Long = 0) : Horloge {
    override fun maintenant() = heure
    override fun ecoule() = temps
}

class FausseMemoire : Memoire {
    val cles = mutableMapOf<String, String>()
    override fun lit(cle: String) = cles[cle]
    override fun ecrit(cle: String, valeur: String?) { if (valeur == null) cles.remove(cle) else cles[cle] = valeur }
}

fun ok(deja: Boolean = false) = Answer(200, """{"ok":true,"deja":$deja}""")
fun refus(statut: Int, mot: String) = Answer(statut, """{"ok":false,"error":"$mot"}""")

/** Le trajet des essais d'obd2mqtt (`WebhookTest`). */
val TRAJET = Trajet(
    id = 1_000L, active = true, startMs = 1_000L, endMs = 601_000L, distanceKm = 5.234,
    drivingSeconds = 540.0, idleSeconds = 60.0, maxSpeedKmh = 72.0, maxRpm = 3100.0, maxCoolantC = 88.0,
    fuelLitres = 0.31, harshAccelerations = 1, harshBrakings = 0, overRevs = 0, coldOverRevs = 0,
    crankVoltage = 10.4, zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = 2.1, fuelL100 = 4.2,
)

/** Le relevé des essais d'obd2mqtt (`DiagnosticsWebhookTest`). */
val DEFAUTS = Defauts(
    voyant = true,
    codes = listOf(CodeDefaut("P0301", "Ratés d'allumage cylindre 1")),
    enAttente = listOf(CodeDefaut("P0420", "Efficacité du catalyseur sous le seuil (banc 1)")),
    moniteurs = listOf(Moniteur("Catalyseur", false), Moniteur("Sonde lambda", true)),
    a = 42L,
    effacement = Effacement(true, "Défauts effacés", 40L),
)

fun trajetFini(n: Long) = TRAJET.copy(id = n, active = false)

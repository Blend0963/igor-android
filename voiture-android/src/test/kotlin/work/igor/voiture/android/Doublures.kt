package work.igor.voiture.android

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatFile
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.Memoire
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import java.io.IOException

/** Les doublures des essais : rien d'Android, rien du réseau, des valeurs inventées. */

class FausseMemoire : Memoire {
    val cles = HashMap<String, String>()
    override fun lit(cle: String): String? = cles[cle]
    override fun ecrit(cle: String, valeur: String?) { if (valeur == null) cles.remove(cle) else cles[cle] = valeur }
}

class FausseHorloge(private val temps: () -> Long) : Horloge {
    override fun maintenant(): Long = 1_700_000_000_000 + temps()
    override fun ecoule(): Long = temps()
}

class FauxJournal : Journal {
    val lignes = ArrayList<String>()
    override fun note(ligne: String) { lignes += ligne }
}

class FausseLiaison(private val panne: String? = null) : Liaison {
    var fermetures = 0
    override var ouverte = false
    override suspend fun ouvre() { if (panne != null) throw IOException(panne); ouverte = true }
    override suspend fun ecrit(octets: ByteArray) = Unit
    override suspend fun lit(delaiMs: Long): ByteArray = ByteArray(0)
    override fun ferme() { ouverte = false; fermetures++ }
}

/** Un moteur réglable : la tension, un calculateur muet, une lecture qui tombe après quelques mesures. */
class FauxMoteur(private val horloge: Horloge) : MoteurObd {
    var tension: Double? = 14.1
    var calculateurMuet = false
    /** La lecture tombe (IOException) après tant de mesures ; null : sans fin. */
    var tombeApres: Int? = null
    var regime = 850.0
    var codes = listOf(CodeDefaut("P0000", "Code inventé"))
    val appels = ArrayList<String>()
    var scansForces = 0
    /** La lecture en boucle ne donne plus rien (le calculateur traîne), sans tomber. */
    var gele = false
    /** La lecture du régime à la demande (01 0C) tombe. */
    var regimeEnPanne = false
    /** La lecture des défauts tombe. */
    var defautsEnPanne = false

    override suspend fun reinitialise() { appels += "reinitialise" }
    override suspend fun tension(): Double? { appels += "tension"; return tension }
    override suspend fun connecte(): String? {
        appels += "connecte"
        if (calculateurMuet) throw IOException("Le calculateur ne répond pas")
        return "Protocole d'essai"
    }
    override suspend fun mesuresConnues(force: Boolean, progres: suspend (Int, Int) -> Unit): Set<Int> {
        appels += "scan"
        if (force) scansForces++
        progres(1, 2)
        return setOf(0x0C, 0x0D)
    }
    override fun mesures(): Flow<Mesure> = flow {
        var n = 0
        while (true) {
            delay(100)
            if (gele) continue
            if (tombeApres?.let { n >= it } == true) throw IOException("Liaison perdue")
            emit(Mesure(if (n % 2 == 0) 0x0C else 0x0D, if (n % 2 == 0) regime else 42.0, horloge.maintenant()))
            n++
        }
    }
    override fun cycleMs(): Long? = 200
    override suspend fun litDefauts(): Defauts {
        appels += "defauts"
        if (defautsEnPanne) throw IOException("Lecture des codes ratée")
        return Defauts(false, codes, emptyList(), emptyList(), horloge.maintenant(), null)
    }
    var figee: Map<String, Double> = emptyMap()
    override suspend fun trameFigee(code: String): Map<String, Double> { appels += "figee($code)"; return figee }
    override suspend fun litSerie() { appels += "serie" }
    override suspend fun regime(): Double? {
        appels += "regime"
        if (regimeEnPanne) throw IOException("Pas de réponse à 010C")
        return regime
    }
    override suspend fun effaceDefauts(regime: Double?): Effacement {
        appels += "efface($regime)"
        val tourne = regime != null && regime > 0
        if (!tourne) codes = emptyList()
        return Effacement(!tourne, if (tourne) "Moteur en marche : les défauts n'ont pas été effacés." else "Défauts effacés.", horloge.maintenant())
    }
}

/** Des relevés réglables : ce qu'ils reçoivent, un relevé fini, un disque ou un site en panne. */
class FauxReleves : Releves {
    var secondes = 0
    val codes = ArrayList<work.igor.commun.voiture.CodeVu>()
    val envois = ArrayList<Long>()
    var fini = false
    var enPanne = false
    var attente: Long? = null
    var temps: () -> Long = { 0 }
    override fun seconde(e: EtatVoiture): Boolean { secondes++; if (enPanne) error("disque plein"); return fini.also { fini = false } }
    override fun code(c: work.igor.commun.voiture.CodeVu) { if (enPanne) error("disque plein"); codes += c }
    override suspend fun envoie(): Long? { envois += temps(); if (enPanne) error("panne"); return attente }
}

class FauxTrajets : SuiviTrajets {
    var recues = 0
    var tics = 0
    var oublis = 0
    /** Le trajet à rendre au prochain appel (il « vient de se fermer »). */
    var aRendre: Trajet? = null
    override var enCours: Trajet? = null
    override var dernier: Trajet? = null
    private fun rend(): Trajet? = aRendre.also { if (it != null) { dernier = it; aRendre = null } }
    override fun recoit(m: Mesure): Trajet? { recues++; return rend() }
    override fun tic(): Trajet? { tics++; return rend() }
    override fun oublie() { oublis++; aRendre = null; enCours = null; dernier = null }
    override fun termine(): Trajet? = (aRendre ?: enCours?.copy(active = false)).also { aRendre = null; enCours = null; if (it != null) dernier = it }
}

fun trajet(id: Long, active: Boolean = false) = Trajet(
    id = id, active = active, startMs = id, endMs = id + 600_000, distanceKm = 12.0, drivingSeconds = 500.0, idleSeconds = 100.0,
    maxSpeedKmh = 90.0, maxRpm = 3000.0, maxCoolantC = 88.0, fuelLitres = 1.0, harshAccelerations = 0, harshBrakings = 0, overRevs = 0,
    coldOverRevs = 0, crankVoltage = null, zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null,
)

/** Un envoi réglable : hors ligne (rien ne part, tout reste), ou en panne (chaque appel lève une erreur). */
class FauxEnvoyeur(private val temps: () -> Long) : Envoyeur {
    var horsLigne = false
    var enPanne = false
    val directs = ArrayList<Pair<Long, EtatVoiture>>()
    val deposes = ArrayList<String>()
    val envois = ArrayList<Long>()
    var enAttente = 0
    private fun panne() { if (enPanne) throw IllegalStateException("panne de l'envoi") }
    override suspend fun direct(etat: EtatVoiture) { panne(); directs += temps() to etat }
    override fun trajet(t: Trajet) { panne(); deposes += "trajet ${t.id}"; enAttente++ }
    override fun defauts(d: Defauts) { panne(); deposes += "defauts ${d.codes.joinToString(",") { it.code }}"; enAttente++ }
    override fun effacement(d: Defauts?, e: Effacement) { panne(); deposes += "effacement ${e.reussi}"; enAttente++ }
    override fun file(): EtatFile { panne(); return EtatFile(enAttente, 0, null, horsLigne) }
    override suspend fun envoieFile(): EtatFile { panne(); envois += temps(); if (!horsLigne) enAttente = 0; return file() }
}

/** Une liaison qui ne s'ouvre jamais et ne rend pas la main : pour arrêter une lecture en pleine connexion. */
class LiaisonQuiAttend : Liaison {
    override val ouverte = false
    override suspend fun ouvre() { awaitCancellation() }
    override suspend fun ecrit(octets: ByteArray) = Unit
    override suspend fun lit(delaiMs: Long): ByteArray = ByteArray(0)
    override fun ferme() = Unit
}

/** Le Bluetooth de l'autoradio, que l'essai éteint ou débloque. */
class FauxSecours : Secours {
    var allume = true
    var allumages = 0
    var relances = 0
    var enRelance: () -> Unit = {}
    override fun eteint(): Boolean = !allume
    override suspend fun allume(): Boolean { allumages++; allume = true; return true }
    override suspend fun relance(): Boolean { relances++; delay(3_000); enRelance(); return true }
}

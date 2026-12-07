package work.igor.commun.montre

import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Seance

/*
 * Des séances fabriquées pour les essais (valeurs inventées, lieu inventé) : une ligne droite vers le nord à vitesse
 * constante, un point par seconde.
 */
object Fabrique {
    const val LAT0 = 45.0
    const val LON0 = 5.0
    /** Un degré de latitude, en mètres (à peu près). */
    const val M_PAR_DEGRE = 111_195.0

    fun flux(
        n: Int,
        vitesse: Double = 3.0,
        alt: (Int) -> Double? = { 300.0 },
        bpm: (Int) -> Int? = { 140 },
        cadence: (Int) -> Int? = { 170 },
        positions: Boolean = true,
    ): Flux {
        val t = (0 until n).toList()
        return Flux(
            t = t,
            lat = if (positions) t.map { LAT0 + it * vitesse / M_PAR_DEGRE } else emptyList(),
            lon = if (positions) t.map { LON0 } else emptyList(),
            alt = t.map(alt),
            bpm = t.map(bpm),
            cadence = t.map(cadence),
            vitesse = t.map { vitesse },
        )
    }

    fun seance(flux: Flux, id: String = "s-1-1000", sport: String = "course") = Seance(
        id = id, sport = sport, debut = 1_765_000_000_000, dureeS = flux.t.lastOrNull() ?: 0,
        distanceM = 3_000.0, dPlus = 12.0, dMoins = 10.0, calories = 300, poulsMoy = 140, poulsMax = 170, cadenceMoy = 170,
        flux = flux, fitId = "f-1-1000",
    )
}

/** Une porte du site jouée par un script ; une réponse nulle : pas de réseau. */
class FaussePorte(vararg reponses: Answer?) : Porte {
    val appels = mutableListOf<Triple<String, String, ByteArray?>>()
    private val script = ArrayDeque(reponses.toList())
    var ensuite: Answer? = Answer(200, """{"ok":true}""")
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body)
        val r = if (script.isEmpty()) ensuite else script.removeFirst()
        return r ?: throw SiteException(0, "Pas de réseau.")
    }
}

/** Un rangement en mémoire, pour la file. */
class FauxRangement : RangementFile {
    val fichiers = sortedMapOf<String, ByteArray>()
    override fun ecrire(nom: String, octets: ByteArray) { fichiers[nom] = octets }
    override fun lire(nom: String): ByteArray? = fichiers[nom]
    override fun effacer(nom: String) { fichiers.remove(nom) }
    override fun noms(): List<String> = fichiers.keys.toList()
}

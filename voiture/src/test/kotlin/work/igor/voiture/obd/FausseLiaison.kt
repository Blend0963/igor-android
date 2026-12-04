package work.igor.voiture.obd

import kotlinx.coroutines.delay
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.Memoire

/**
 * Une fausse liaison pour les essais : elle répond comme un ELM327 (la réponse, puis l'invite « > »), par morceaux
 * de [morceau] octets pour que l'exécuteur ait à recoller. Une commande sans réponse prévue reçoit « NO DATA » ;
 * [repond] qui rend null se tait (délai dépassé).
 */
class FausseLiaison(
    private val reponses: Map<String, String> = emptyMap(),
    private val morceau: Int = 5,
    private val repond: ((String) -> String?)? = null,
) : Liaison {
    val envoyees = mutableListOf<String>()
    val delais = mutableMapOf<String, Long>()
    private var attente = ByteArray(0)
    private var derniere = ""
    override var ouverte = true

    override suspend fun ouvre() { ouverte = true }
    override fun ferme() { ouverte = false }

    override suspend fun ecrit(octets: ByteArray) {
        derniere = octets.toString(Charsets.UTF_8).trim()
        envoyees += derniere
        val reponse = if (repond != null) repond.invoke(derniere) else reponses[derniere] ?: "NO DATA"
        attente = if (reponse == null) ByteArray(0) else "$reponse\r\r>".toByteArray(Charsets.UTF_8)
    }

    override suspend fun lit(delaiMs: Long): ByteArray {
        if (attente.isEmpty()) {
            if (delaiMs > 0) delay(delaiMs)
            return ByteArray(0)
        }
        if (delaiMs > 0) delais[derniere] = delaiMs
        val n = minOf(morceau, attente.size)
        return attente.copyOfRange(0, n).also { attente = attente.copyOfRange(n, attente.size) }
    }
}

class FauxJournal : Journal {
    val lignes = mutableListOf<String>()
    override fun note(ligne: String) { lignes += ligne }
}

class FausseMemoire : Memoire {
    val cles = mutableMapOf<String, String>()
    override fun lit(cle: String): String? = cles[cle]
    override fun ecrit(cle: String, valeur: String?) { if (valeur == null) cles.remove(cle) else cles[cle] = valeur }
}

/** Une horloge que l'essai avance lui-même, ou qui suit le temps virtuel de l'essai. */
class FausseHorloge(var a: Long = 0, private val source: (() -> Long)? = null) : Horloge {
    override fun maintenant(): Long = source?.invoke() ?: a
    override fun ecoule(): Long = source?.invoke() ?: a
}

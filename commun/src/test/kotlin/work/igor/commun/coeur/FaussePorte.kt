package work.igor.commun.coeur

import kotlinx.coroutines.flow.flowOf
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.StreamAnswer

/** Une fausse porte du site : répond d'après un script et retient ce qu'on lui a demandé (méthode, chemin, corps). */
internal class FaussePorte(vararg reponses: Pair<Int, String>) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        val (statut, texte) = file.removeFirst()
        return Answer(statut, texte)
    }
}

/** Un faux flux : rend les lignes données (ou un refus), et retient la demande. */
internal class FauxFlux(private val statut: Int, private val lignes: List<String>, private val corps: String = "") : PorteFlux {
    val appels = mutableListOf<Triple<String, String, String?>>()
    var ferme = 0
    override suspend fun flux(method: String, path: String, body: ByteArray?): StreamAnswer {
        appels += Triple(method, path, body?.decodeToString())
        return StreamAnswer(statut, corps, flowOf(*lignes.toTypedArray())) { ferme++ }
    }
}

/** La même, pour les essais d'autres paquets. */
class FaussePortePublique(vararg reponses: Pair<Int, String>) : Porte by FaussePorte(*reponses)

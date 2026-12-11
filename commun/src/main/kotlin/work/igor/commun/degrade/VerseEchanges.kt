package work.igor.commun.degrade

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Answer
import work.igor.commun.Porte

/**
 * Les échanges du mode dégradé versés au site à son retour, dans le fil de cet appareil (site 0.81.0,
 * `site/echanges-degrades.ts`) : `POST /site/app/degrade/echanges {v: 1, echanges: [{id, a, question, reponse}]}`,
 * 20 au plus par envoi et 64 Ko de corps au plus, dans l'ordre de `a`.
 * - 200 : chaque échange envoyé est traité pour de bon (rangé, déjà là ou refusé pour son heure) : retiré de la file ;
 * - 400 (413) : le lot ne passera jamais : retiré ;
 * - 403 : le rôle n'y a pas droit : rien n'est retiré, plus d'essai avant le prochain retour ([Fin.REFUSE]) ;
 * - 429, 5xx, une panne réseau : rien n'est retiré, l'envoi s'arrête ([Fin.GARDE]).
 * Une question vide ne part jamais (le site refuserait tout le lot) : elle est retirée.
 */
object VerseEchanges {
    const val CHEMIN = "/site/app/degrade/echanges"
    const val PAR_ENVOI = 20
    /** Sous les 64 Ko du site, avec de la marge. */
    const val CORPS_MAX = 60_000
    private const val QUESTION_MAX = 4_000
    private const val REPONSE_MAX = 8_000

    enum class Fin { TOUT, GARDE, REFUSE }

    data class Resultat(val retires: Set<String>, val fin: Fin)

    suspend fun verse(echanges: List<EchangeDegrade>, porte: Porte): Resultat {
        val retires = mutableSetOf<String>()
        val (vides, aVerser) = echanges.sortedBy { it.a }.partition { it.question.isBlank() }
        vides.mapTo(retires) { it.id }
        for (lot in lots(aVerser)) {
            val a = try {
                porte.appel("POST", CHEMIN, corps(lot).toByteArray(Charsets.UTF_8))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return Resultat(retires, Fin.GARDE)
            }
            when (a.status) {
                200, 400, 413 -> lot.mapTo(retires) { it.id }
                403 -> return Resultat(retires, Fin.REFUSE)
                else -> return Resultat(retires, Fin.GARDE)
            }
        }
        return Resultat(retires, Fin.TOUT)
    }

    private fun element(e: EchangeDegrade) = JsonObject(mapOf(
        "id" to JsonPrimitive(e.id), "a" to JsonPrimitive(e.a),
        "question" to JsonPrimitive(e.question.take(QUESTION_MAX)), "reponse" to JsonPrimitive(e.reponse.take(REPONSE_MAX)),
    ))

    private fun corps(lot: List<EchangeDegrade>) = JsonObject(mapOf("v" to JsonPrimitive(1), "echanges" to JsonArray(lot.map(::element)))).toString()

    /** Des lots de [PAR_ENVOI] au plus, dont le corps tient dans [CORPS_MAX] octets (un échange seul tient toujours). */
    private fun lots(l: List<EchangeDegrade>): List<List<EchangeDegrade>> {
        val tete = corps(emptyList()).toByteArray(Charsets.UTF_8).size
        val lots = mutableListOf<List<EchangeDegrade>>()
        var courant = mutableListOf<EchangeDegrade>()
        var taille = tete
        for (e in l) {
            val t = element(e).toString().toByteArray(Charsets.UTF_8).size + 1
            if (courant.isNotEmpty() && (courant.size >= PAR_ENVOI || taille + t > CORPS_MAX)) {
                lots += courant; courant = mutableListOf(); taille = tete
            }
            courant += e; taille += t
        }
        if (courant.isNotEmpty()) lots += courant
        return lots
    }
}

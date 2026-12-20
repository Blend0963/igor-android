package work.igor.commun.voiture

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/** La ville et la rue d'un point, comme les donne igor-geo (`car_limit`, TomTom). */
data class LieuNomme(val ville: String?, val rue: String?)

/**
 * Les noms du départ et de l'arrivée d'un trajet (croquis 147, B : « Départ → Arrivée ») quand le guidage n'en donne
 * pas : la ville de chaque bout ; la rue quand les deux bouts sont dans la même ville ; « Maison » près de la maison.
 * La destination d'un guidage arrivé reste la sienne. Pur ; l'application demande `car_limit` pour chaque bout.
 */
object NomsTrajet {
    const val MAISON = "Maison"

    /** Ce que `car_limit` dit d'un point ; null : pas de clé TomTom, échec, ou rien de lisible. */
    fun lis(o: JsonObject): LieuNomme? {
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        fun texte(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content
            ?.filter { !it.isISOControl() }?.trim()?.take(PartTelephone.LIEU_MAX)?.takeIf { it.isNotEmpty() }
        val l = LieuNomme(texte("town"), texte("street"))
        return l.takeIf { it.ville != null || it.rue != null }
    }

    fun noms(depart: LieuNomme?, arrivee: LieuNomme?, departMaison: Boolean = false, arriveeMaison: Boolean = false): Pair<String?, String?> =
        (if (departMaison) MAISON else nom(depart, arrivee)) to (if (arriveeMaison) MAISON else nom(arrivee, depart))

    private fun nom(ici: LieuNomme?, autre: LieuNomme?): String? {
        ici ?: return null
        val memeVille = ici.ville != null && autre?.ville != null && ici.ville.equals(autre.ville, ignoreCase = true)
        return if (memeVille) ici.rue ?: ici.ville else ici.ville ?: ici.rue
    }

    /** Les noms manquants seulement. */
    fun complete(p: PartTelephone, depart: String?, arrivee: String?): PartTelephone =
        p.copy(depart = p.depart ?: depart, arrivee = p.arrivee ?: arrivee)
}

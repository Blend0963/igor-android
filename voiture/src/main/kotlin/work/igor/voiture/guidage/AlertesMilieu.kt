package work.igor.voiture.guidage

import work.igor.commun.explorer.guidage.AlertesRoute
import work.igor.commun.explorer.guidage.PrixPeages
import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import work.igor.commun.guidage.TrameGuidage
import work.igor.commun.guidage.frise.Frise
import work.igor.commun.guidage.frise.IconeFrise
import work.igor.commun.guidage.frise.Mots
import work.igor.commun.guidage.frise.Vignettes
import kotlin.math.max

/** Une alerte au milieu de l'écran (croquis 247). [autre] : l'autre route, proposée seulement si elle fait gagner assez. */
data class VueAlerte(val id: String, val icone: IconeFrise, val titre: String, val detail: String, val retard: String?, val autre: String?)

data class CaseAire(val icone: GenreCase, val valeur: String, val nom: String)
enum class GenreCase { Gazole, Restaurants, Cafe, Toilettes }

/** Une aire touchée dans « Devant vous ». */
data class VueAire(val id: String, val nom: String, val detail: String, val cases: List<CaseAire>, val lat: Double, val lon: Double)

/**
 * Quand une alerte ou une aire prend le milieu : une alerte grave à l'approche (comme la voix du téléphone), ou 45 s dès
 * qu'un détour est proposé ; une alerte ou une aire touchée dans la frise, 20 s. « Continuer » la ferme pour de bon.
 */
class AlertesMilieu {
    private val fermees = mutableSetOf<String>()
    private val proposees = mutableMapOf<String, Long>()
    private var touchee: Pair<String, Long>? = null

    /** Un point de la frise touché : vrai s'il se montre au milieu (et non en vignette). Touché deux fois : fermé. */
    fun touche(id: String, maintenant: Long): Boolean {
        if (!id.startsWith("i|") && !id.startsWith("a|")) return false
        touchee = if (touchee?.takeIf { maintenant - it.second < TOUCHEE_MS }?.first == id) null else id to maintenant
        return true
    }

    fun ferme(id: String) { if (id.startsWith("i|")) fermees += id; if (touchee?.first?.trimEnd('\'') == id.trimEnd('\'')) touchee = null }

    fun vue(trame: TrameGuidage?, recueA: Long, maintenant: Long, vitesseKmh: Double?): Milieu? {
        // Une coupure ne fait pas revenir une alerte fermée : seule la fin du guidage remet à zéro.
        if (trame == null) return null
        if (!trame.guide) { fermees.clear(); proposees.clear(); touchee = null; return null }
        val kmh = max(0.0, vitesseKmh ?: 0.0)
        // Les distances avancent avec la voiture entre deux trames, 12 s au plus (comme la frise).
        val parcouru = ((maintenant - recueA) / 1000.0).coerceIn(0.0, 12.0) * kmh / 3.6
        fun reste(p: PointDevant) = p.m - parcouru
        val alertes = trame.devant.filter { it.t == SortePoint.Alerte && it.id != null && reste(it) > -50 }
        touchee?.takeIf { maintenant - it.second < TOUCHEE_MS }?.let { (id, _) ->
            alertes.firstOrNull { "i|${it.id}" == id }?.let { return Milieu.Alerte(alerte(it, reste(it), maintenant)) }
            // La frise distingue deux aires du même nom par une apostrophe de plus.
            trame.devant.filter { it.t == SortePoint.Aire && "a|${it.nom}" == id.trimEnd('\'') }.getOrNull(id.length - id.trimEnd('\'').length)
                ?.takeIf { it.lat != null && it.lon != null && reste(it) > 0 }?.let { return Milieu.Aire(aire(it, reste(it), id)) }
        }
        // Tout près d'un virage, la colonne et la voix suffisent : rien ne vient par-dessus.
        if ((trame.virage?.m?.minus(parcouru) ?: Double.MAX_VALUE) < PRES_VIRAGE_M) return null
        val portee = AlertesRoute.portee(kmh / 3.6)
        return alertes.firstOrNull { p ->
            val id = "i|${p.id}"
            if (id in fermees) return@firstOrNull false
            val propose = p.autreMin != null && maintenant - proposees.getOrPut(id) { maintenant } < PROPOSEE_MS
            propose || (p.sorte in AlertesRoute.DITES && reste(p) <= portee)
        }?.let { Milieu.Alerte(alerte(it, reste(it), maintenant)) }
    }

    private fun alerte(p: PointDevant, m: Double, maintenant: Long) = VueAlerte(
        "i|${p.id}", IconeFrise.alerte(p.sorte), if (m < 50) p.nom else "${p.nom} dans ${Mots.metres(m)}",
        listOfNotNull(p.detail, Vignettes.signale(p.a, maintenant)).joinToString(" · "),
        p.retardMin?.takeIf { it > 0 }?.let(Frise::retard), p.autreMin?.let { "+$it min" },
    )

    private fun aire(p: PointDevant, m: Double, id: String) = VueAire(
        id, p.nom, "dans ${Mots.metres(m)}" + if (p.autoroute == true) " · sans sortir de l'autoroute" else "",
        listOfNotNull(
            p.prix?.let { CaseAire(GenreCase.Gazole, PrixPeages.litre(it), "gazole") },
            p.restos?.takeIf { it > 0 }?.let { CaseAire(GenreCase.Restaurants, "$it", if (it > 1) "restaurants" else "restaurant") },
            p.cafe?.let { CaseAire(GenreCase.Cafe, if (it == "h24") "24 h/24" else "sur place", "café") },
            if (p.toilettes == true) CaseAire(GenreCase.Toilettes, "sur place", "toilettes") else null,
        ),
        p.lat!!, p.lon!!,
    )

    private companion object { const val TOUCHEE_MS = 20_000L; const val PROPOSEE_MS = 45_000L; const val PRES_VIRAGE_M = 400.0 }
}

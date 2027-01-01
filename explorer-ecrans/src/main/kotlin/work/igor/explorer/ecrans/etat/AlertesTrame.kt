package work.igor.explorer.ecrans.etat

import work.igor.commun.guidage.PointDevant
import work.igor.commun.guidage.SortePoint
import kotlin.math.max
import kotlin.math.roundToInt

/** Croquis 247 : les alertes et les aires dans les points « devant vous » de la trame et de la barre du téléphone. */
internal object AlertesTrame {
    /** La station d'une aire montrée n'est pas montrée deux fois : l'aire donne déjà son prix. */
    const val STATION_DE_L_AIRE_M = 600.0
    private val AUTOROUTE = Regex("^A ?[0-9]")

    fun ajoute(out: MutableList<PointDevant>, g: GuidageVu, ici: Double, reste: Double) {
        g.alertes.forEach { x ->
            if (x.a + x.long <= ici || x.a - ici > reste) return@forEach
            out += PointDevant(
                SortePoint.Alerte, max(0.0, x.a - ici).roundToInt(), x.texte, long = (x.a + x.long - max(x.a, ici)).roundToInt(), sorte = x.sorte, id = x.id, detail = x.detail,
                a = x.signaleMs, retardMin = (x.retardS / 60.0).roundToInt().takeIf { it > 0 }?.coerceAtMost(1440), autreMin = g.autres[x.id]?.coerceIn(0, 1440),
            )
        }
        g.aires.forEach { x ->
            if (x.a <= ici || x.a - ici > reste) return@forEach
            val route = g.parcours.virages.lastOrNull { it.a <= x.a }?.consigne?.numeros.orEmpty()
            out += PointDevant(
                SortePoint.Aire, (x.a - ici).roundToInt(), x.nom, prix = x.gazole, lat = x.position.lat, lon = x.position.lon,
                restos = x.restos, cafe = x.cafe, toilettes = x.toilettes, autoroute = route.any(AUTOROUTE::containsMatchIn),
            )
        }
    }
}

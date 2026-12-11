package work.igor.telephone.meteo

import android.content.Context
import android.location.Location
import work.igor.commun.meteo.ClientMeteo
import kotlin.math.round

/**
 * La dernière position du téléphone pour la météo d'« ici » (conception « météo et widgets », § 5), arrondie au
 * centième (≈ 1 km) dès qu'elle est gardée, et bonne 6 h. Pur ; [DernierePosition] la garde dans les préférences.
 */
data class PositionGardee(val lat: Double, val lon: Double, val a: Long) {
    fun valide(maintenant: Long) = maintenant - a in -5 * 60_000L..DUREE_MS

    fun ecris() = "$lat;$lon;$a"

    companion object {
        const val DUREE_MS = 6 * 3_600_000L

        fun de(lat: Double, lon: Double, a: Long): PositionGardee? =
            if (!ClientMeteo.plausible(lat, lon)) null else PositionGardee(centieme(lat), centieme(lon), a)

        fun relis(s: String?): PositionGardee? {
            val p = s?.split(';')?.takeIf { it.size == 3 } ?: return null
            val lat = p[0].toDoubleOrNull() ?: return null
            val lon = p[1].toDoubleOrNull() ?: return null
            val a = p[2].toLongOrNull() ?: return null
            return de(lat, lon, a)
        }

        private fun centieme(v: Double) = round(v * 100) / 100
    }
}

/** La position gardée, mise à jour par la météo de la montre et l'envoi de position ; lue par les widgets et l'écran. */
object DernierePosition {
    private const val PREFS = "igor-meteo"
    private const val CLE = "position"

    fun garde(ctx: Context, l: Location) {
        val p = PositionGardee.de(l.latitude, l.longitude, l.time.takeIf { it > 0 } ?: System.currentTimeMillis()) ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(CLE, p.ecris()).apply()
    }

    /** La position gardée si elle a moins de 6 h ; sinon la dernière d'Android (si elle est permise), gardée au passage. */
    fun lis(ctx: Context, maintenant: Long = System.currentTimeMillis()): PositionGardee? {
        PositionGardee.relis(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CLE, null))?.takeIf { it.valide(maintenant) }?.let { return it }
        // Lue d'Android, elle est gardée au passage (MeteoMontre.position).
        val l = runCatching { work.igor.telephone.montre.MeteoMontre.position(ctx) }.getOrNull() ?: return null
        return PositionGardee.de(l.latitude, l.longitude, l.time)?.takeIf { it.valide(maintenant) }
    }

    fun oublie(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply() }
}

/**
 * Le choix explicite d'« ici » (relecture de sécurité) : la position, arrondie à 1 km, ne part au site pour la météo
 * qu'après que la personne a choisi Ici (widget Météo, ou l'onglet Ici et son bouton), ou si elle envoie déjà la
 * position du téléphone (réglage « Position du téléphone »). Gardé avec la position : l'oubli de l'appairage l'efface.
 */
object ConsentementIci {
    private const val PREFS = "igor-meteo"
    private const val CLE = "ici-accepte"
    const val PHRASE = "Votre position, arrondie à 1 km, part au site d'Igor pour la météo."

    /** Ici peut-il être lu d'avance (sans que la personne touche l'onglet) ? */
    fun davance(positionDuTelephone: Boolean, accepte: Boolean) = positionDuTelephone || accepte

    fun accepte(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(CLE, false)
    fun accepter(ctx: Context) { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(CLE, true).apply() }
    fun permis(ctx: Context) = davance(work.igor.telephone.position.PositionPrefs(ctx).phonePosition, accepte(ctx))
}

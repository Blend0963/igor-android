package work.igor.commun.explorer

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * La charge du téléphone pendant qu'il sert d'écran à l'autoradio (1er janvier 2027 : il se décharge sur le socle, et la
 * cause n'a jamais été mesurée). Une mesure toutes les 30 s dit si la batterie monte ou baisse, et si le téléphone
 * chauffe : chaud, il réduit de lui-même la charge sans fil. La carte se fait alors plus sobre, et le trajet laisse ses
 * chiffres dans « Ce qu'Igor peut faire sur ce téléphone ». Logique pure ; la lecture est dans ChargeTelephone.
 */

/** Une mesure : le niveau (0 à 100), la température de la batterie, le courant (négatif : elle se vide), branché ou non. */
data class MesureCharge(val t: Long, val niveau: Int, val degres: Double?, val courantMa: Int?, val branche: Boolean)

class SuiviCharge {
    private var premiere: MesureCharge? = null
    private var derniere: MesureCharge? = null
    /** Le plus haut et, une fois sobre, le plus bas niveau vu : c'est d'eux que se mesurent la baisse et la remontée. */
    private var repere = 0
    private var chaudMax: Double? = null
    private var somme = 0L
    private var courants = 0
    private var brancheVu = 0
    private var mesures = 0
    private var baisse = false
    private var chaud = false

    /** La carte doit dessiner moins : la batterie baisse, ou le téléphone chauffe. */
    val sobre: Boolean get() = baisse || chaud

    fun ajoute(m: MesureCharge) {
        if (m.niveau !in 0..100) return
        if (premiere == null) { premiere = m; repere = m.niveau }
        derniere = m; mesures++
        if (m.branche) brancheVu++
        m.courantMa?.let { somme += it; courants++ }
        m.degres?.let { d ->
            chaudMax = maxOf(chaudMax ?: d, d)
            chaud = d >= CHAUD || (chaud && d > REFROIDI)
        }
        // Un point de moins suffit : sur le socle, elle doit monter. Il en faut deux de plus pour s'en croire sorti.
        if (!baisse) { if (m.niveau > repere) repere = m.niveau else if (m.niveau < repere) { baisse = true; repere = m.niveau } }
        else if (m.niveau < repere) repere = m.niveau
        else if (m.niveau >= repere + 2) { baisse = false; repere = m.niveau }
    }

    /** « 62 % à 58 % en 40 min · 41 °C au plus · −320 mA en moyenne » ; null avant deux minutes. */
    fun resume(): String? {
        val a = premiere ?: return null; val b = derniere ?: return null
        val min = ((b.t - a.t) / 60_000).toInt()
        if (min < 2) return null
        return buildList {
            add("${a.niveau} % à ${b.niveau} % en $min min")
            chaudMax?.let { add(String.format(Locale.FRANCE, "%.0f °C au plus", it)) }
            if (courants > 0) (somme.toDouble() / courants).roundToInt().let { add((if (it < 0) "−" else "+") + "${abs(it)} mA en moyenne") }
            if (brancheVu * 10 < mesures * 9) add("en charge ${100 * brancheVu / mesures} % du temps")
        }.joinToString(" · ")
    }

    companion object {
        /** Dès 39 °C, les téléphones commencent à réduire la charge sans fil ; on s'en croit sorti à 37 °C. */
        const val CHAUD = 39.0
        const val REFROIDI = 37.0
        const val PAS_MS = 30_000L

        /** Le courant d'Android est en microampères, sauf chez les marques qui le donnent en milliampères. */
        fun milliamperes(brut: Int): Int? = when {
            brut == Int.MIN_VALUE || brut == 0 -> null
            abs(brut) >= 20_000 -> brut / 1000
            else -> brut
        }
    }
}

/** Les réglages partagés entre la carte, qui mesure, et l'application, qui montre (les mêmes préférences). */
object ReglageCharge {
    const val PREFS = "igor-charge-voiture"
    const val DERNIER = "dernier"
    const val BAISSER = "baisser-luminosite"
}

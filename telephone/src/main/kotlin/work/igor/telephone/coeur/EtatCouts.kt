package work.igor.telephone.coeur

import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.Tarif
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/* Les coûts dans l'application (croquis 71, écrans 27 à 30) : l'état pur. Montants en euros. */

enum class VueCouts(val titre: String) { PORTE("Porte"), MODELE("Modèle"), SORTE("Sorte") }

data class CoutsEtat(
    /** « YYYY-MM ». */
    val mois: String,
    val donnees: CoutsMois? = null,
    val probleme: String? = null,
    val vue: VueCouts = VueCouts.PORTE,
    /** L'alerte en cours de saisie (null : fermée). */
    val alerte: String? = null,
    val tarifs: List<Tarif>? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
) {
    fun peutAvancer(maintenant: Long, zone: ZoneId) = mois < Mois.courant(maintenant, zone)
}

object Mois {
    private val NOMS = listOf("Janvier", "Février", "Mars", "Avril", "Mai", "Juin", "Juillet", "Août", "Septembre", "Octobre", "Novembre", "Décembre")

    fun courant(maintenant: Long, zone: ZoneId): String = YearMonth.from(Instant.ofEpochMilli(maintenant).atZone(zone)).toString()
    fun precedent(m: String): String = YearMonth.parse(m).minusMonths(1).toString()
    fun suivant(m: String): String = YearMonth.parse(m).plusMonths(1).toString()
    fun titre(m: String): String = YearMonth.parse(m).let { "${NOMS[it.monthValue - 1]} ${it.year}" }

    /** À ce rythme, la fin du mois en cours (null pour un mois fini). */
    fun projection(c: CoutsMois, maintenant: Long, zone: ZoneId): Double? {
        val z = Instant.ofEpochMilli(maintenant).atZone(zone)
        val ym = YearMonth.from(z)
        if (c.mois != ym.toString()) return null
        return c.total / z.dayOfMonth * ym.lengthOfMonth()
    }
}

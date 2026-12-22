package work.igor.telephone.maison

import work.igor.commun.maison.EtatMaison
import java.time.Instant
import java.time.ZoneId

/** Quelles notifications permanentes doivent être là. */
data class PlanNotifs(val sourdine: Boolean, val invite: Boolean)

/** Une case du montage des clichés (pixels). */
data class Case(val x: Int, val l: Int, val h: Int)

data class Montage(val cases: List<Case>, val hauteur: Int)

/** Les règles pures de la sourdine, du mode invité et de l'alarme sur le téléphone (lot « la maison qui écoute »). */
object ReglesMaison {
    const val ECART = 8
    /** Les attentes avant de redemander un cliché pas encore pris (le cœur les prend à 0, +5 et +10 s). */
    val ATTENTES_PHOTO_MS = listOf(3_000L, 4_000L, 6_000L)
    const val SANS_VERROU = "Mettez un verrouillage d'écran au téléphone (empreinte ou code) pour désactiver le mode invité."

    fun plan(e: EtatMaison?): PlanNotifs = PlanNotifs(sourdine = e?.sourdine != null, invite = e?.invite == true)

    /** L'écran plein de l'alarme : permis d'office avant Android 14 ; ensuite, seulement s'il est accordé. */
    fun pleinEcran(sdk: Int, permis: Boolean?): Boolean = sdk < 34 || permis == true

    /** Combien attendre avant le [essai]+1ᵉ appel d'un cliché qui a répondu [status] ; null : ne plus essayer. */
    fun attentePhoto(essai: Int, status: Int): Long? =
        if (status == 404 || status == 425 || status == 503) ATTENTES_PHOTO_MS.getOrNull(essai) else null

    /** [n] clichés côte à côte, en 4:3, dans une image de [largeur] pixels. */
    fun montage(n: Int, largeur: Int): Montage {
        if (n <= 0) return Montage(emptyList(), 0)
        val l = (largeur - ECART * (n - 1)) / n
        val h = l * 3 / 4
        return Montage((0 until n).map { Case(it * (l + ECART), l, h) }, h)
    }

    /** « 7:00 » : la fin de la sourdine à l'heure du téléphone. */
    fun heure(t: Long?, zone: ZoneId = ZoneId.systemDefault()): String? =
        t?.let { Instant.ofEpochMilli(it).atZone(zone).let { z -> "${z.hour}:${"%02d".format(z.minute)}" } }

    fun peutDesactiver(verrouDisponible: Boolean): Boolean = verrouDisponible
}

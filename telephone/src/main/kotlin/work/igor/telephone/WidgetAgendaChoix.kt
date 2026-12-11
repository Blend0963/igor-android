package work.igor.telephone

import work.igor.commun.Ouvre
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.GrilleAgenda
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Le widget de l'agenda (chantier « agenda et notes », § 3), étirable autant qu'on veut : ce qu'il montre selon sa
 * taille, et ce qu'il en prend. Pur (essayé dans WidgetAgendaChoixTest).
 *   petit : le prochain rendez-vous et son heure ; moyen : la journée ; grand : les jours à venir ;
 *   très grand : la grille du mois et la liste du jour choisi.
 */
enum class FormeWidget { PETIT, MOYEN, GRAND, TRES_GRAND }

object WidgetAgendaChoix {
    /** La hauteur d'une ligne d'événement (dp), titre de jour compris. */
    const val LIGNE = 30f

    fun forme(largeur: Float, hauteur: Float): FormeWidget = when {
        hauteur < 120f || largeur < 150f -> FormeWidget.PETIT
        hauteur < 220f -> FormeWidget.MOYEN
        largeur >= 280f && hauteur >= 400f -> FormeWidget.TRES_GRAND
        else -> FormeWidget.GRAND
    }

    /** Combien de lignes tiennent dans [hauteur] dp (l'en-tête du widget retiré) ; au moins une. */
    fun lignes(hauteur: Float): Int = ((hauteur - 56f) / LIGNE).toInt().coerceAtLeast(1)

    /** Le rendez-vous en cours ou le prochain ; une journée entière d'aujourd'hui seulement s'il n'y a rien d'autre. */
    fun prochain(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId): OccurrenceAgenda? {
        val aVenir = l.filter { it.fin > maintenant }
        aVenir.filter { !it.journee }.minWithOrNull(compareBy({ it.debut }, { it.titre }))?.let { return it }
        return aVenir.filter { it.journee && it.debut <= maintenant }.minByOrNull { it.debut }
    }

    /** Les jours à venir à partir de [de], sans les jours vides ni ce qui est fini, coupés à [lignes] (un titre de jour compte une ligne). */
    fun aVenir(l: List<OccurrenceAgenda>, de: LocalDate, zone: ZoneId, lignes: Int, jours: Int = 14, maintenant: Long = Long.MIN_VALUE): List<Pair<LocalDate, List<OccurrenceAgenda>>> {
        var reste = lignes
        val sortie = mutableListOf<Pair<LocalDate, List<OccurrenceAgenda>>>()
        for (i in 0 until jours) {
            if (reste < 2) break
            val d = de.plusDays(i.toLong())
            val duJour = duJour(l, d, zone).filter { it.fin > maintenant }
            if (duJour.isEmpty()) continue
            val pris = duJour.take(reste - 1)
            sortie += d to pris
            reste -= 1 + pris.size
        }
        return sortie
    }

    /** Ce qui touche le jour [d] : journées entières d'abord, puis par heure. */
    fun duJour(l: List<OccurrenceAgenda>, d: LocalDate, zone: ZoneId): List<OccurrenceAgenda> {
        val de = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val a = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return l.filter { it.debut < a && it.fin > de }.sortedWith(compareBy({ if (it.journee) 0 else 1 }, { it.debut }, { it.titre }))
    }

    /** Ce que le widget lit : la grille du mois du jour, et au moins deux semaines devant. */
    fun periode(aujourdhui: LocalDate): Pair<LocalDate, LocalDate> {
        val (de, a) = GrilleAgenda.periode(work.igor.telephone.coeur.VueAgenda.MOIS, aujourdhui)
        return de to maxOf(a, aujourdhui.plusDays(14))
    }

    /** Ce qu'ouvre le toucher d'un événement (`agenda/<occurrence>`), seulement s'il a une forme permise. */
    fun ouvre(o: OccurrenceAgenda): String? = Ouvre.lis("agenda/${o.id}")?.texte

    fun jour(t: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
}

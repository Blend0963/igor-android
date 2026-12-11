package work.igor.telephone

import work.igor.commun.coeur.OccurrenceAgenda
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** La ligne de titre de l'agenda : le début, le mot qui compte (coloré), la fin. */
data class LigneTitre(val debut: String, val accent: String, val fin: String)

/*
 * Le widget Agenda dans l'habit du vivant B (croquis 100, choix du 11 décembre) : la couleur de l'œil, la ligne de
 * titre, ce que dit chaque case, l'avancement du rendez-vous en cours, les ajouts récents (bord dessiné 10 min), les
 * points du mois et le pied « Demain ». Pur (essayé dans AgendaBTest).
 */
object AgendaB {
    /** Les couleurs d'Igor (ARGB), pour l'œil : rouge au calme, cyan un jour libre. */
    const val ROUGE = 0xFFE0372FL
    const val CYAN = 0xFF59D0E0L
    const val NOUVEAU_MS = 10 * 60_000L
    /** En dessous, « dans 2 h 48 » ; au-delà, « à 18:00 ». */
    private const val PROCHE_MS = 6 * 3_600_000L

    private val FR = Locale.FRENCH

    private fun date(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone)
    private fun hm(t: Long, zone: ZoneId) = date(t, zone).let { "%02d:%02d".format(it.hour, it.minute) }

    /** Ce qui touche aujourd'hui et n'est pas fini. */
    private fun restants(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId): List<OccurrenceAgenda> =
        WidgetAgendaChoix.duJour(l, date(maintenant, zone).toLocalDate(), zone).filter { it.fin > maintenant }

    /** Le rendez-vous en cours (pas une journée entière), le premier commencé s'il y en a deux. */
    fun enCours(l: List<OccurrenceAgenda>, maintenant: Long): OccurrenceAgenda? =
        l.filter { !it.journee && it.debut <= maintenant && it.fin > maintenant }.minByOrNull { it.debut }

    fun oeil(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId, couleur: (OccurrenceAgenda) -> Long): Long {
        enCours(l, maintenant)?.let { return couleur(it) }
        return if (restants(l, maintenant, zone).isEmpty()) CYAN else ROUGE
    }

    fun titre(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId): LigneTitre {
        val j = date(maintenant, zone)
        val jour = j.format(DateTimeFormatter.ofPattern("EEEE d", FR)).replaceFirstChar { it.uppercase() }
        val long = j.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR)).replaceFirstChar { it.uppercase() }
        enCours(l, maintenant)?.let { return LigneTitre("$jour · ", "en cours", " jusqu'à ${hm(it.fin, zone)}") }
        val reste = restants(l, maintenant, zone)
        val duJour = WidgetAgendaChoix.duJour(l, j.toLocalDate(), zone)
        return when {
            reste.isNotEmpty() -> LigneTitre("$long · ", "${reste.size} rendez-vous", "")
            duJour.isEmpty() -> LigneTitre("$long · ", "Journée libre", "")
            else -> LigneTitre("$long · ", "Fini pour aujourd'hui", "")
        }
    }

    /** « 40 min », « 2 h 48 », « 1 h 05 ». */
    fun duree(ms: Long): String {
        val min = ((ms + 59_999) / 60_000).coerceAtLeast(1)
        return if (min < 60) "$min min" else "${min / 60} h %02d".format(min % 60)
    }

    fun relatif(o: OccurrenceAgenda, maintenant: Long, nouveau: Boolean, zone: ZoneId): String {
        if (o.journee) return "journée"
        if (o.debut <= maintenant && o.fin > maintenant) return "encore ${duree(o.fin - maintenant)}"
        if (nouveau) return "ajouté à l'instant"
        val aujourdhui = date(maintenant, zone).toLocalDate()
        val jour = date(o.debut, zone).toLocalDate()
        return when {
            jour == aujourdhui && o.debut - maintenant in 0 until PROCHE_MS -> "dans ${duree(o.debut - maintenant)}"
            jour == aujourdhui -> "à ${hm(o.debut, zone)}"
            jour == aujourdhui.plusDays(1) -> "demain"
            else -> jour.format(DateTimeFormatter.ofPattern("EEEE d", FR))
        }
    }

    /** L'avancement (0..1) du rendez-vous en cours, sinon null. */
    fun avancement(o: OccurrenceAgenda, maintenant: Long): Float? {
        if (o.journee || maintenant < o.debut || maintenant >= o.fin || o.fin <= o.debut) return null
        return (maintenant - o.debut).toFloat() / (o.fin - o.debut)
    }

    /**
     * Les ajouts récents (id → vu la première fois), d'une lecture à l'autre : [connus] est ce que la lecture
     * précédente avait (null : première lecture, rien n'est « ajouté ») ; oubliés après 10 min ou s'ils ont disparu.
     */
    fun nouveaux(avant: Map<String, Long>, connus: Set<String>?, ids: Set<String>, maintenant: Long): Map<String, Long> {
        val gardes = avant.filter { (id, t) -> id in ids && maintenant - t in 0 until NOUVEAU_MS }
        if (connus == null) return gardes
        return gardes + (ids - connus - gardes.keys).associateWith { maintenant }
    }

    fun recent(nouveaux: Map<String, Long>, id: String, maintenant: Long) = nouveaux[id]?.let { maintenant - it in 0 until NOUVEAU_MS } == true

    /** Une couleur par calendrier occupé ce jour-là, dans l'ordre de la journée, trois au plus. */
    fun couleursDuJour(l: List<OccurrenceAgenda>, d: LocalDate, zone: ZoneId, couleur: (OccurrenceAgenda) -> Long): List<Long> =
        WidgetAgendaChoix.duJour(l, d, zone).map(couleur).distinct().take(3)

    /** Le premier rendez-vous de demain et combien d'autres. */
    fun demain(l: List<OccurrenceAgenda>, aujourdhui: LocalDate, zone: ZoneId): Pair<OccurrenceAgenda?, Int> {
        val d = WidgetAgendaChoix.duJour(l, aujourdhui.plusDays(1), zone)
        return d.firstOrNull() to (d.size - 1).coerceAtLeast(0)
    }
}

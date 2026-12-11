package work.igor.telephone.coeur

import work.igor.commun.coeur.Agenda
import work.igor.commun.coeur.CalendrierAgenda
import work.igor.commun.coeur.ChangementEvenement
import work.igor.commun.coeur.ClientAgenda
import work.igor.commun.coeur.FrequenceAgenda
import work.igor.commun.coeur.NouvelEvenement
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.commun.coeur.Portee
import work.igor.commun.coeur.Reveils
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* L'agenda dans l'application (croquis 91, planches 1 et 2) : l'état pur. Les heures sont celles de la maison. */

enum class VueAgenda(val titre: String) { JOUR("Jour"), SEMAINE("Semaine"), MOIS("Mois"), LISTE("Liste") }

sealed interface FeuilleAgenda {
    /**
     * Ajouter ([id] null) ou modifier une occurrence. [debut], [fin] : « HH:MM » (ignorés pour une journée entière) ;
     * [jourFin] : le dernier jour (inclus pour une journée entière). [portee] : pour une occurrence d'une série.
     */
    data class Edition(
        val id: String?, val recurrent: Boolean, val titre: String, val jour: LocalDate, val debut: String, val fin: String,
        val journee: Boolean, val jourFin: LocalDate, val lieu: String, val notes: String, val calendrier: String?,
        val repetition: FrequenceAgenda?, val alerteMin: Int?, val portee: Portee = Portee.CELLE_CI,
    ) : FeuilleAgenda {
        /** Ce qui ne va pas, en mots ; null si tout peut partir. */
        fun probleme(): String? {
            if (titre.isBlank()) return "Écrivez un titre."
            if (journee) return if (jourFin < jour) FIN_AVANT else null
            val d = Reveils.heure(debut) ?: return HEURE
            val f = Reveils.heure(fin) ?: return HEURE
            return if (LocalDateTime.of(jourFin, LocalTime.parse(f)) <= LocalDateTime.of(jour, LocalTime.parse(d))) FIN_AVANT else null
        }

        private fun bornes(): Pair<String, String> =
            if (journee) jour.toString() to jourFin.toString() else "${jour}T${Reveils.heure(debut)}" to "${jourFin}T${Reveils.heure(fin)}"

        fun nouvel(): NouvelEvenement? {
            if (probleme() != null) return null
            val (d, f) = bornes()
            return NouvelEvenement(titre.trim(), d, f, journee, lieu.trim().ifEmpty { null }, notes.trim().ifEmpty { null }, calendrier, repetition, alerteMin)
        }

        /** Le changement d'une occurrence : tout part (le site ne touche qu'à ce qui diffère vraiment). */
        fun changement(): ChangementEvenement? {
            if (probleme() != null) return null
            val (d, f) = bornes()
            return ChangementEvenement(titre.trim(), d, f, lieu.trim(), notes.trim(), alerteMin, sansAlerte = alerteMin == null)
        }

        companion object {
            const val HEURE = "L'heure s'écrit 10:00."
            const val FIN_AVANT = "La fin doit venir après le début."

            fun nouveau(jour: LocalDate, calendrier: String?) =
                Edition(null, false, "", jour, "09:00", "10:00", false, jour, "", "", calendrier, null, null)

            fun de(o: OccurrenceAgenda, zone: ZoneId): Edition {
                val d = Instant.ofEpochMilli(o.debut).atZone(zone)
                val f = Instant.ofEpochMilli(if (o.journee) o.fin - 1 else o.fin).atZone(zone)
                return Edition(o.id, o.recurrent, o.titre, d.toLocalDate(), hhmm(d.hour, d.minute), hhmm(f.hour, f.minute), o.journee, f.toLocalDate(),
                    o.lieu ?: "", o.notes ?: "", o.calendrier, null, o.alerteMin)
            }
        }
    }

    data class Ouvert(val id: String) : FeuilleAgenda
    data class Supprimer(val id: String, val portee: Portee = Portee.CELLE_CI) : FeuilleAgenda
    /** Les calendriers à montrer ou masquer (cases à cocher). */
    data object Filtre : FeuilleAgenda
}

data class AgendaEtat(
    val agenda: Agenda? = null,
    val occurrences: List<OccurrenceAgenda>? = null,
    val probleme: String? = null,
    val vue: VueAgenda = VueAgenda.JOUR,
    val jour: LocalDate = LocalDate.now(),
    val feuille: FeuilleAgenda? = null,
    val dit: String? = null,
    val occupe: Boolean = false,
    /** Les calendriers masqués par la personne (retenus dans les préférences du téléphone). */
    val masques: Set<String> = emptySet(),
    /** Sans le site : l'heure de la lecture gardée montrée (null : lecture du site). */
    val horsLigne: Long? = null,
) {
    /** Le fuseau de la maison (rendu par le site), sinon celui du téléphone. */
    fun zone(): ZoneId = agenda?.fuseau?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    fun semaine(): List<LocalDate> = GrilleAgenda.semaine(jour)

    /** Ce qui est demandé au site pour la vue choisie ([GrilleAgenda.periode]). */
    fun periode(): Pair<LocalDate, LocalDate> = GrilleAgenda.periode(vue, jour)

    /** Le calendrier [id] est-il montré ? */
    fun montre(id: String) = id !in masques

    /** Masque un calendrier montré, ou montre un calendrier masqué. */
    fun bascule(id: String) = copy(masques = if (id in masques) masques - id else masques + id)

    /** Les occurrences des calendriers montrés. */
    fun visibles(): List<OccurrenceAgenda> = (occurrences ?: emptyList()).filter { montre(it.calendrier) }

    fun occurrence(id: String) = occurrences?.firstOrNull { it.id == id }
    fun calendrier(id: String) = agenda?.calendriers?.firstOrNull { it.id == id }
    fun couleur(o: OccurrenceAgenda): Long = calendrier(o.calendrier)?.couleur ?: ClientAgenda.SOURD
    fun modifiables(): List<CalendrierAgenda> = agenda?.calendriers?.filter { it.ecriture } ?: emptyList()

    /** Ce qui touche le jour [d] : les journées entières d'abord, puis par heure de début. */
    fun duJour(d: LocalDate, zone: ZoneId): List<OccurrenceAgenda> {
        val de = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val a = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return visibles().filter { it.debut < a && it.fin > de }
            .sortedWith(compareBy<OccurrenceAgenda>({ if (it.journee) 0 else if (it.debut < de) 1 else 2 }, { it.debut }, { it.titre }))
    }

    /** La liste : par jour de début (ce qui a commencé avant est rangé sous le premier jour montré). */
    fun parJour(zone: ZoneId): List<Pair<LocalDate, List<OccurrenceAgenda>>> {
        val premier = periode().first
        return visibles().groupBy { maxOf(Instant.ofEpochMilli(it.debut).atZone(zone).toLocalDate(), premier) }
            .toSortedMap().map { (d, _) -> d to duJour(d, zone).filter { o -> maxOf(Instant.ofEpochMilli(o.debut).atZone(zone).toLocalDate(), premier) == d } }
    }
}

internal fun hhmm(h: Int, m: Int) = "%02d:%02d".format(h, m)

/** Les heures d'une occurrence, en mots (« 15:00 – 16:00 », « journée », « du 9 au 11 déc. »). */
object HeuresAgenda {
    private val FR = Locale.FRENCH

    fun plage(o: OccurrenceAgenda, zone: ZoneId): String {
        val d = Instant.ofEpochMilli(o.debut).atZone(zone)
        val f = Instant.ofEpochMilli(if (o.journee) o.fin - 1 else o.fin).atZone(zone)
        if (o.journee) {
            if (d.toLocalDate() == f.toLocalDate()) return "journée"
            val mois = DateTimeFormatter.ofPattern("MMM", FR)
            return if (d.month == f.month) "du ${d.dayOfMonth} au ${f.dayOfMonth} ${f.format(mois)}" else "du ${d.dayOfMonth} ${d.format(mois)} au ${f.dayOfMonth} ${f.format(mois)}"
        }
        return "${hhmm(d.hour, d.minute)} – ${hhmm(f.hour, f.minute)}"
    }

    /** « jeudi 10 décembre ». */
    fun jour(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", FR))
}

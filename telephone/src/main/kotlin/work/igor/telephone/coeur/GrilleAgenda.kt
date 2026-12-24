package work.igor.telephone.coeur

import work.igor.commun.Ouvre
import work.igor.commun.coeur.CoeurWire
import work.igor.commun.coeur.OccurrenceAgenda
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Les quatre vues de l'agenda (chantier « agenda et notes », § 2) : le calcul pur des grilles. La semaine commence le
 * lundi ; un mois est fait de semaines entières, du lundi de la semaine du 1er au dimanche de celle du dernier jour
 * (il déborde donc sur les mois voisins). Les heures sont celles de la maison (le fuseau rendu par le site).
 */
object GrilleAgenda {
    /** La plus petite durée dessinée dans la vue Semaine (en minutes), pour qu'un rendez-vous court se touche encore. */
    const val DUREE_MIN = 20

    fun semaine(d: LocalDate): List<LocalDate> {
        val lundi = d.with(DayOfWeek.MONDAY)
        return (0L..6L).map { lundi.plusDays(it) }
    }

    /** Les semaines (lundi → dimanche) qui couvrent le mois de [d] : quatre à six. */
    fun mois(d: LocalDate): List<List<LocalDate>> {
        val premier = d.withDayOfMonth(1).with(DayOfWeek.MONDAY)
        val dernier = d.withDayOfMonth(d.lengthOfMonth()).with(DayOfWeek.SUNDAY)
        return generateSequence(premier) { it.plusDays(7) }.takeWhile { it <= dernier }.map(::semaine).toList()
    }

    /** Ce qui est demandé au site pour une vue (le Jour lit sa semaine, pour le bandeau des sept jours, et le lendemain du dimanche). */
    fun periode(vue: VueAgenda, jour: LocalDate): Pair<LocalDate, LocalDate> = when (vue) {
        VueAgenda.JOUR -> semaine(jour).let { it.first() to it.last().plusDays(1) }
        VueAgenda.SEMAINE -> semaine(jour).let { it.first() to it.last() }
        VueAgenda.MOIS -> mois(jour).let { it.first().first() to it.last().last() }
        VueAgenda.LISTE -> jour to jour.plusDays(27)
    }

    /** « ‹ » et « › » : un jour, une semaine, un mois ou quatre semaines. */
    fun avance(vue: VueAgenda, jour: LocalDate, sens: Int): LocalDate = when (vue) {
        VueAgenda.JOUR -> jour.plusDays(sens.toLong())
        VueAgenda.SEMAINE -> jour.plusWeeks(sens.toLong())
        VueAgenda.MOIS -> jour.plusMonths(sens.toLong())
        VueAgenda.LISTE -> jour.plusDays(28L * sens)
    }

    /** Un rendez-vous dans la vue Semaine : son jour (0 = lundi), ses minutes dans ce jour, et sa colonne parmi ceux qui se chevauchent. */
    data class Bloc(val o: OccurrenceAgenda, val jour: Int, val debutMin: Int, val finMin: Int, val colonne: Int, val colonnes: Int)

    /** Les rendez-vous à l'heure de la [semaine], coupés à minuit ; les journées entières vont dans [journees]. */
    fun blocs(occurrences: List<OccurrenceAgenda>, semaine: List<LocalDate>, zone: ZoneId): List<Bloc> = semaine.flatMapIndexed { i, d ->
        val de = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val a = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val bruts = occurrences.filter { !it.journee && it.debut < a && it.fin > de }.map { o ->
            val debut = if (o.debut <= de) 0 else minutes(o.debut, zone)
            val fin = if (o.fin >= a) 24 * 60 else minutes(o.fin, zone)
            Triple(o, debut, maxOf(fin, minOf(debut + DUREE_MIN, 24 * 60)))
        }.sortedWith(compareBy({ it.second }, { -it.third }, { it.first.titre }))
        colonnes(bruts).map { (t, c) -> Bloc(t.first, i, t.second, t.third, c.first, c.second) }
    }

    /** Range les rendez-vous d'un jour en colonnes : un groupe qui se chevauche partage la largeur. */
    private fun colonnes(l: List<Triple<OccurrenceAgenda, Int, Int>>): List<Pair<Triple<OccurrenceAgenda, Int, Int>, Pair<Int, Int>>> {
        val sortie = mutableListOf<Pair<Triple<OccurrenceAgenda, Int, Int>, Pair<Int, Int>>>()
        var groupe = mutableListOf<Pair<Triple<OccurrenceAgenda, Int, Int>, Int>>()
        var finGroupe = -1
        fun ferme() {
            val n = (groupe.maxOfOrNull { it.second } ?: -1) + 1
            groupe.forEach { sortie += it.first to (it.second to n) }
            groupe = mutableListOf()
        }
        for (t in l) {
            if (t.second >= finGroupe) { ferme(); finGroupe = -1 }
            val prises = groupe.filter { it.first.third > t.second }.map { it.second }.toSet()
            val c = generateSequence(0) { it + 1 }.first { it !in prises }
            groupe += t to c
            finGroupe = maxOf(finGroupe, t.third)
        }
        ferme()
        return sortie
    }

    /** Les journées entières de la [semaine] : l'occurrence et ses jours (0 = lundi). */
    fun journees(occurrences: List<OccurrenceAgenda>, semaine: List<LocalDate>, zone: ZoneId): List<Pair<OccurrenceAgenda, IntRange>> =
        occurrences.filter { it.journee }.mapNotNull { o ->
            val jours = semaine.indices.filter { i ->
                val de = semaine[i].atStartOfDay(zone).toInstant().toEpochMilli()
                val a = semaine[i].plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                o.debut < a && o.fin > de
            }
            if (jours.isEmpty()) null else o to (jours.first()..jours.last())
        }.sortedWith(compareBy({ it.second.first }, { it.first.titre }))

    /** Les heures dessinées : de 8 h à 20 h, élargies à ce que la semaine demande. */
    fun heures(blocs: List<Bloc>): IntRange {
        val de = minOf(8, blocs.minOfOrNull { it.debutMin / 60 } ?: 8)
        val a = maxOf(20, blocs.maxOfOrNull { (it.finMin + 59) / 60 } ?: 20)
        return de..a
    }

    private fun minutes(t: Long, zone: ZoneId): Int = Instant.ofEpochMilli(t).atZone(zone).let { it.hour * 60 + it.minute }
}

/** Ce que l'agenda retient entre deux ouvertures (préférences du téléphone) : la dernière vue, les calendriers masqués. */
object ChoixAgenda {
    fun vue(t: String?): VueAgenda = VueAgenda.entries.firstOrNull { it.name == t } ?: VueAgenda.JOUR

    fun masquesTexte(m: Set<String>): String = m.sorted().joinToString(",")

    fun masques(t: String?): Set<String> =
        t?.split(',')?.filter { it.isNotEmpty() && CoeurWire.ID.matches(it) && !it.contains("..") }?.toSet() ?: emptySet()
}

/** L'événement à ouvrir (une notification, le widget) : trouvé parmi les occurrences lues. */
object CibleAgenda {
    fun cherche(l: List<OccurrenceAgenda>, c: Ouvre.Agenda): OccurrenceAgenda? =
        l.firstOrNull { it.id == c.occurrence } ?: if (c.debut == null) l.filter { it.evenement == c.evenement || it.id == c.evenement }.minByOrNull { it.debut } else null

    /** Le jour à montrer : celui du début donné, s'il l'est. */
    fun jour(c: Ouvre.Agenda, zone: ZoneId): LocalDate? = c.debut?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
}

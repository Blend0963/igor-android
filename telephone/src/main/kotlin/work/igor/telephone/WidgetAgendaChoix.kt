package work.igor.telephone

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import work.igor.commun.DeviceRules
import work.igor.commun.LockMode
import work.igor.commun.Ouvre
import work.igor.commun.coeur.OccurrenceAgenda
import work.igor.telephone.coeur.GrilleAgenda
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Le widget de l'agenda (chantier « agenda et notes », § 3), étirable autant qu'on veut : ce qu'il montre selon sa
 * taille, et ce qu'il en prend. Pur (essayé dans WidgetAgendaChoixTest).
 *   (croquis 186, planche B) petit : le prochain, puis le suivant ; moyen (4 × 2) : le jour en grand et les prochains ;
 *   semaine (4 × 3) : la semaine et les prochains, ou le rendez-vous en cours ; grand (4 × 4) : la semaine, la journée,
 *   puis les jours suivants ; très grand : la grille du mois et la liste du jour choisi.
 */
enum class FormeWidget { PETIT, MOYEN, SEMAINE, GRAND, TRES_GRAND }

/** Ce que le widget a le droit de montrer : rien (« Ouvrez Igor »), les heures seules, ou tout. */
enum class AccesWidgetAgenda { RIEN, MASQUE, COMPLET }

object WidgetAgendaChoix {
    /** Un jour touché dans la grille reste affiché ce temps-là, puis le widget revient seul à aujourd'hui (16 décembre). */
    const val CHOIX_MS = 5 * 60_000L

    /** Le jour touché à [choisiA] vaut encore à [maintenant] (moins de 5 min, horloge qui n'a pas reculé). */
    fun choixValide(choisiA: Long?, maintenant: Long): Boolean = choisiA != null && maintenant - choisiA in 0 until CHOIX_MS

    fun forme(largeur: Float, hauteur: Float): FormeWidget = when {
        hauteur < 120f || largeur < 220f -> FormeWidget.PETIT
        hauteur < 230f -> FormeWidget.MOYEN
        hauteur < 360f -> FormeWidget.SEMAINE
        hauteur < 480f || largeur < 280f -> FormeWidget.GRAND
        else -> FormeWidget.TRES_GRAND
    }

    /** Une carte de rendez-vous : son titre (« DEMAIN »), sinon la suite de ce qui la précède. */
    data class Carte(val jour: LocalDate?, val rdv: List<OccurrenceAgenda>)

    const val LIGNE_MIN = 45f
    const val BORDS = 4f
    /** Le titre d'une carte et les écarts qui l'entourent. */
    const val TITRE = 34f

    /**
     * Les cartes qui tiennent dans [place] dp : la journée d'abord (ce qui n'est pas fini), puis chaque jour suivant sous
     * son titre ; s'il ne reste de la place que pour une ligne, elle va dans la carte d'avant. [choisi] : ce jour seul.
     */
    fun cartes(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId, place: Float, choisi: LocalDate? = null, sans: String? = null): List<Carte> {
        val aujourdhui = jour(maintenant, zone)
        fun lignes(p: Float) = ((p - BORDS) / LIGNE_MIN).toInt().coerceAtLeast(0)
        if (choisi != null && choisi != aujourdhui) return listOf(Carte(null, duJour(l, choisi, zone).take(lignes(place).coerceAtLeast(1))))
        val journee = duJour(l, aujourdhui, zone).filter { it.fin > maintenant && it.id != sans }
        var tete = journee.take(lignes(place).coerceAtLeast(1))
        // (Une journée sans plus rien garde sa ligne pour le dire.)
        var reste = place - BORDS - tete.size.coerceAtLeast(1) * LIGNE_MIN
        val suite = mutableListOf<Carte>()
        if (tete.size == journee.size) for (i in 1L..14L) {
            val j = aujourdhui.plusDays(i)
            val du = duJour(l, j, zone).filter { jour(it.debut, zone) == j }
            if (du.isEmpty()) continue
            val n = lignes(reste - TITRE)
            if (n < 1) {
                val plus = du.take((reste / LIGNE_MIN).toInt())
                if (plus.isNotEmpty() && tete.isNotEmpty()) { if (suite.isEmpty()) tete = tete + plus }
                break
            }
            suite += Carte(j, du.take(n))
            reste -= TITRE + BORDS + LIGNE_MIN * minOf(n, du.size)
        }
        return listOf(Carte(null, tete)) + suite
    }

    /** Le rendez-vous en cours ou le prochain ; une journée entière d'aujourd'hui seulement s'il n'y a rien d'autre. */
    fun prochain(l: List<OccurrenceAgenda>, maintenant: Long, zone: ZoneId): OccurrenceAgenda? {
        val aVenir = l.filter { it.fin > maintenant }
        aVenir.filter { !it.journee }.minWithOrNull(compareBy({ it.debut }, { it.titre }))?.let { return it }
        return aVenir.filter { it.journee && it.debut <= maintenant }.minByOrNull { it.debut }
    }

    /** Ce qui touche le jour [d] : journées entières d'abord, puis par heure. */
    fun duJour(l: List<OccurrenceAgenda>, d: LocalDate, zone: ZoneId): List<OccurrenceAgenda> {
        val de = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val a = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return l.filter { it.debut < a && it.fin > de }.sortedWith(compareBy({ if (it.journee) 0 else 1 }, { it.debut }, { it.titre }))
    }

    /** Les sept jours de la semaine de [aujourdhui] (lundi d'abord), et s'ils sont occupés. */
    fun semaine(l: List<OccurrenceAgenda>, aujourdhui: LocalDate, zone: ZoneId): List<Pair<LocalDate, Boolean>> {
        val lundi = aujourdhui.minusDays((aujourdhui.dayOfWeek.value - 1).toLong())
        return (0L until 7L).map { lundi.plusDays(it) }.map { it to duJour(l, it, zone).isNotEmpty() }
    }

    /** Ce que le widget lit : la grille du mois du jour, et au moins deux semaines devant. */
    fun periode(aujourdhui: LocalDate): Pair<LocalDate, LocalDate> {
        val (de, a) = GrilleAgenda.periode(work.igor.telephone.coeur.VueAgenda.MOIS, aujourdhui)
        return de to maxOf(a, aujourdhui.plusDays(14))
    }

    /** Ce qu'ouvre le toucher d'un événement (`agenda/<occurrence>`), seulement s'il a une forme permise. */
    fun ouvre(o: OccurrenceAgenda): String? = Ouvre.lis("agenda/${o.id}")?.texte

    fun jour(t: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()

    /**
     * Le droit de montrer : l'agenda est réservé au téléphone (même règle que PagesTableau) ; quand le verrou d'Igor
     * est choisi, le widget, visible sans le lever, ne montre que les heures et le nombre de rendez-vous.
     */
    fun acces(role: String?, verrou: LockMode): AccesWidgetAgenda = when {
        !DeviceRules.healthTab(role, false) -> AccesWidgetAgenda.RIEN
        verrou != LockMode.None -> AccesWidgetAgenda.MASQUE
        else -> AccesWidgetAgenda.COMPLET
    }

    /** Les rendez-vous sans rien de ce qu'ils disent : leurs heures et leur calendrier seulement. */
    fun masque(l: List<OccurrenceAgenda>): List<OccurrenceAgenda> =
        l.map { OccurrenceAgenda(it.id, it.evenement, it.calendrier, MASQUE, it.debut, it.fin, it.journee) }

    const val MASQUE = "Rendez-vous"

    /** Ce que le widget garde de `/agenda/calendriers` : le fuseau, et l'id, le nom et la couleur de chaque calendrier. */
    fun cacheCalendriers(corps: String): String {
        val o = objet(corps)
        val l = (o?.get("calendriers") as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.garde("id", "nom", "couleur") }
        return JsonObject(listOfNotNull(o?.get("fuseau")?.let { "fuseau" to it }, "calendriers" to JsonArray(l)).toMap()).toString()
    }

    /** Ce que le widget garde de `/agenda/evenements` : ce qu'il affiche ; ni lieu, ni notes, ni alerte. */
    fun cacheOccurrences(corps: String): String {
        val l = (objet(corps)?.get("occurrences") as? JsonArray).orEmpty()
            .mapNotNull { (it as? JsonObject)?.garde("id", "calendrier", "titre", "debut", "fin", "journee") }
        return JsonObject(mapOf("occurrences" to JsonArray(l))).toString()
    }

    private fun objet(corps: String): JsonObject? = runCatching { Json.parseToJsonElement(corps) as? JsonObject }.getOrNull()
    private fun JsonObject.garde(vararg cles: String): JsonObject = JsonObject(cles.mapNotNull { k -> get(k)?.let { k to it } }.toMap<String, JsonElement>())
}

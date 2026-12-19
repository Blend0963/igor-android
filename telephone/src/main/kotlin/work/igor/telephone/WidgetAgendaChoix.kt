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
 *   petit : le prochain rendez-vous et son heure ; moyen : la journée ; semaine (deux cellules de haut, toute la
 *   largeur, croquis 98) : la semaine en cours avec des points, et le prochain rendez-vous ; grand : les jours à venir ;
 *   très grand : la grille du mois et la liste du jour choisi.
 */
enum class FormeWidget { PETIT, MOYEN, SEMAINE, GRAND, TRES_GRAND }

/** Ce que le widget a le droit de montrer : rien (« Ouvrez Igor »), les heures seules, ou tout. */
enum class AccesWidgetAgenda { RIEN, MASQUE, COMPLET }

object WidgetAgendaChoix {
    /** Un jour touché dans la grille reste affiché ce temps-là, puis le widget revient seul à aujourd'hui (16 décembre). */
    const val CHOIX_MS = 5 * 60_000L

    /** Le jour touché à [choisiA] vaut encore à [maintenant] (moins de 5 min, horloge qui n'a pas reculé). */
    fun choixValide(choisiA: Long?, maintenant: Long): Boolean = choisiA != null && maintenant - choisiA in 0 until CHOIX_MS

    /** La hauteur d'une ligne d'événement (dp), titre de jour compris. */
    const val LIGNE = 30f

    fun forme(largeur: Float, hauteur: Float): FormeWidget = when {
        hauteur < 120f || largeur < 150f -> FormeWidget.PETIT
        hauteur < 220f -> if (largeur >= 280f) FormeWidget.SEMAINE else FormeWidget.MOYEN
        largeur >= 280f && hauteur >= 400f -> FormeWidget.TRES_GRAND
        else -> FormeWidget.GRAND
    }

    /**
     * Glance ne garde que [ENFANTS_MAX] enfants par colonne (ou ligne, ou boîte) et jette les suivants sans rien dire :
     * c'est ce qui faisait disparaître la liste du jour sous la grille du mois. Une liste se range donc en paquets de
     * 10 au plus, 10 paquets au plus (100 éléments, bien plus que ce que l'écran montre).
     */
    const val ENFANTS_MAX = 10

    fun paquets(n: Int): List<IntRange> =
        (0 until n.coerceIn(0, ENFANTS_MAX * ENFANTS_MAX)).chunked(ENFANTS_MAX).map { it.first()..it.last() }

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

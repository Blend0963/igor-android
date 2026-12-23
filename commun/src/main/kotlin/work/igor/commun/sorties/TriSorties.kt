package work.igor.commun.sorties

import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.MarqueBalise
import work.igor.commun.explorer.TracesSport

/* Trier et filtrer les Sorties (croquis 189, planche B, écrans 4 et 5), sur ce que la liste sait vraiment. */

/** L'ordre de la liste ; [phrase] : dit sous les filtres. Ce qui n'est pas connu (une montée) passe à la fin. */
enum class TriSorties(val nom: String, val phrase: String) {
    PROCHE("Plus proche", "de la plus proche à la plus lointaine"), LONGUE("Plus longue", "de la plus longue à la plus courte"),
    COURTE("Plus courte", "de la plus courte à la plus longue"), MONTEE("Plus de montée", "de la plus à la moins pentue"),
    PLAT("Moins de montée", "de la moins à la plus pentue");

    fun trie(l: List<Sortie>): List<Sortie> = when (this) {
        PROCHE -> l.sortedBy { it.eloignementKm ?: Double.MAX_VALUE }
        LONGUE -> l.sortedByDescending { it.distanceKm }
        COURTE -> l.sortedBy { it.distanceKm }
        MONTEE -> l.sortedByDescending { it.monteeM ?: -1 }
        PLAT -> l.sortedBy { it.monteeM ?: Int.MAX_VALUE }
    }
}

/** La longueur du parcours (à ne pas confondre avec la distance jusqu'à son départ). */
enum class LongueurSortie(val nom: String, private val de: Double, private val a: Double) {
    COURTE("Moins de 5 km", 0.0, 5.0), MOYENNE("5 à 10 km", 5.0, 10.0), LONGUE("Plus de 10 km", 10.0, 1e9), TRES_LONGUE("Plus de 20 km", 20.0, 1e9);
    fun garde(km: Double) = km >= de && km < a
}

enum class DureeSortie(val nom: String, private val de: Int, private val a: Int) {
    COURTE("Moins de 2 h", 0, 119), MOYENNE("2 à 5 h", 120, 300), JOURNEE("La journée", 301, Int.MAX_VALUE);
    fun garde(min: Int?) = min != null && min in de..a
}

/** Le type d'une randonnée, d'après son balisage ; [AUTRE] : un autre balisage, ou rien de sûr dans OpenStreetMap. */
enum class TypeRando(val nom: String, val balise: String?) {
    GR("GR", "gr"), PAYS("GR de Pays", "grp"), PR("PR", "pr"), AUTRE("Autre", null);
    val marque: MarqueBalise? get() = TracesSport.marque(FamilleSport.RANDO, balise)
}

data class Filtres(
    val tri: TriSorties = TriSorties.PROCHE,
    val longueur: LongueurSortie? = null,
    /** true : une boucle ; false : un aller simple. */
    val boucle: Boolean? = null,
    val type: TypeRando? = null,
    /** À votre rythme ; une sortie sans durée connue est écartée quand ce filtre est posé. */
    val duree: DureeSortie? = null,
    /** Jusqu'où chercher les départs : igor-geo est relu quand il change. */
    val rayonKm: Int = RAYONS[0],
) {
    fun garde(s: Sortie): Boolean = (longueur == null || longueur.garde(s.distanceKm)) && (boucle == null || s.boucle == boucle) &&
        (type == null || s.type == type) && (duree == null || duree.garde(s.tempsMin))

    fun applique(l: List<Sortie>): List<Sortie> = tri.trie(l.filter(::garde))

    /** Les filtres posés : leur nom, et ce qui reste quand on retire chacun (la croix). Le tri n'en est pas un. */
    fun actifs(): List<Pair<String, Filtres>> = listOfNotNull(
        longueur?.let { it.nom to copy(longueur = null) },
        boucle?.let { (if (it) "Boucle" else "Aller simple") to copy(boucle = null) },
        type?.let { (if (it == TypeRando.AUTRE) "Autre balisage" else it.nom) to copy(type = null) },
        duree?.let { it.nom to copy(duree = null) },
        rayonKm.takeIf { it != RAYONS[0] }?.let { "Départ à moins de $it km" to copy(rayonKm = RAYONS[0]) },
    )

    /** « Effacer » : tout, sauf le tri. */
    fun efface() = Filtres(tri = tri)

    companion object { val RAYONS = listOf(15, 30, 50) }
}

/** Le type d'une sortie : son balisage, sinon ce que dit son réseau (nwn, iwn : un sentier national). */
val Sortie.type: TypeRando get() = TypeRando.entries.firstOrNull { it.balise != null && it.balise == balise }
    ?: if (balise.isNullOrBlank() && reseau in setOf("iwn", "nwn")) TypeRando.GR else TypeRando.AUTRE

/**
 * Le type en clair, jamais le sigle d'OpenStreetMap (« lwn », « rwn » : retour du 23 décembre) : « GR », « Sentier
 * local », « Véloroute régionale », ou le nom donné par Geotrek ; null quand rien n'est sûr.
 */
val Sortie.typeEnClair: String? get() {
    if (type != TypeRando.AUTRE) return type.nom
    if (reseau.length == 3 && reseau.endsWith("n")) {
        val (mot, f) = when (reseau[1]) { 'w' -> "Sentier" to ""; 'c' -> "Véloroute" to "e"; 'm' -> "Circuit VTT" to ""; 'p' -> "Parcours de kayak" to ""; else -> return null }
        return "$mot " + when (reseau[0]) { 'i' -> "international$f"; 'n' -> "national$f"; 'r' -> "régional$f"; 'l' -> "local$f"; else -> return null }
    }
    return reseau.takeIf { it.length > 4 }
}

/** Une durée de marche : « 45 min », « 4 h 50 » ; au-delà de dix heures, en jours de sept heures. */
fun dureeSortie(min: Int): String = when {
    min < 60 -> "$min min"
    min > 600 -> "${(min + 419) / 420} jours"
    else -> "${min / 60} h %02d".format(min % 60)
}

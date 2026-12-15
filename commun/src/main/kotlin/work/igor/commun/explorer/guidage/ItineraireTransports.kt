package work.igor.commun.explorer.guidage

import work.igor.commun.explorer.ArretTrajet
import work.igor.commun.explorer.DetailTransports
import work.igor.commun.explorer.EtapeTransport
import work.igor.commun.explorer.Formats
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Itineraire
import work.igor.commun.explorer.LigneDuTrajet
import work.igor.commun.explorer.Pastille
import work.igor.commun.explorer.PointGeo
import kotlin.math.max
import kotlin.math.roundToInt

/** Un maillon de la chaîne d'une option (croquis 122, écran 2) : des minutes à pied, ou une ligne dans sa pastille. */
sealed interface Maillon {
    data class Marche(val minutes: Int) : Maillon
    data class Ligne(val pastille: Pastille) : Maillon
}

/**
 * Ce qui part d'un arrêt de la frise jusqu'au suivant : la couleur de la ligne (null à pied), le pointillé de la
 * marche, les arrêts traversés (à déplier) et « 5 arrêts · 11 min » (vide à pied).
 */
data class TronconFrise(val couleur: String?, val pointille: Boolean, val arrets: List<ArretTrajet>, val resume: String)

/**
 * Un arrêt de la frise (croquis 122, écran 4) : son nom (« Gare de l'Est · descendez »), son heure, la pastille de la
 * ligne qu'on y prend, ce qu'il faut savoir (la direction et le quai, la marche), la couleur de son rond (null : celle
 * d'Igor) et le tronçon qui suit (null pour l'arrivée).
 */
data class PasFrise(val titre: String, val heure: String, val pastille: Pastille?, val detail: String, val couleur: String?, val troncon: TronconFrise?)

/** Une étape tracée sur la carte : la couleur de sa ligne, la marche en pointillé, un liseré pour le fond clair ou sombre. */
data class TraitTrajet(val id: String, val points: List<PointGeo>, val couleur: String, val pointille: Boolean, val lisere: String?, val largeur: Float)

/**
 * Un arrêt du trajet sur la carte, en épingle de station ([mode] : celui des épingles de la carte, Gares.picto) ;
 * [principal] : où l'on monte, descend ou change, avec son nom ; les arrêts traversés, sans nom.
 */
data class ArretCarte(val id: String, val position: PointGeo, val mode: String, val titre: String?, val principal: Boolean)

/**
 * Les itinéraires en transports (croquis 122), sans Android : la liste des options (heures, durée, chaîne des lignes,
 * marche, correspondances), la frise du trajet, et ce que la carte dessine (chaque ligne dans sa couleur, la marche en
 * pointillé, les stations en épingles).
 */
object ItineraireTransports {
    /** La marche, en pointillé : sombre sur la carte claire, claire sur la carte sombre. */
    const val MARCHE_JOUR = "#4A5160"
    const val MARCHE_NUIT = "#C9CED8"
    /** Le liseré sous une ligne : blanc sur la carte claire, bleu nuit sur la carte sombre. */
    const val LISERE_JOUR = "#FFFFFF"
    const val LISERE_NUIT = "#0E1424"
    const val LARGEUR_LIGNE = 6f
    const val LARGEUR_MARCHE = 4f

    /** Le mode d'une étape de HERE en mode d'épingle de la carte (Gares.picto) : métro, tram, bus, et le train pour le reste. */
    fun modeArret(mode: String): String {
        val m = mode.lowercase()
        return when {
            m == "subway" || m == "metro" -> "subway"
            m == "tram" || m == "lightrail" -> "tram"
            m.contains("bus") -> "bus"
            else -> "train"
        }
    }

    /** La couleur d'une ligne : celle d'igor-geo, sinon celle de son mode (les épingles de la carte). */
    fun couleur(e: EtapeTransport): String = e.couleur.ifBlank { Gares.couleurEpingle(modeArret(e.mode)) }

    private fun encre(couleur: String, donnee: String) = donnee.ifBlank { Gares.texteSur(couleur) }

    /** Carrée pour le RER, le train et le tram ; ronde pour le métro et le bus (comme les pastilles des gares). */
    private fun carree(mode: String) = modeArret(mode) == "train" || modeArret(mode) == "tram"

    fun pastille(e: EtapeTransport): Pastille {
        val k = couleur(e)
        return Pastille(e.ligne.ifBlank { e.nom }.ifBlank { e.sorte }.take(6), k, encre(k, e.couleurTexte), carree(e.mode))
    }

    fun pastille(l: LigneDuTrajet): Pastille {
        val k = l.couleur.ifBlank { Gares.couleurEpingle(modeArret(l.mode)) }
        return Pastille(l.ligne.ifBlank { l.sorte }.take(6), k, encre(k, l.couleurTexte), carree(l.mode))
    }

    /** Les minutes d'une marche (une au moins). */
    fun minutes(s: Double): Int = max(1, (s / 60).roundToInt())

    /** « 🚶4 › 7 › 🚶3 › E › A › 🚶6 » : les marches et les lignes, dans l'ordre. */
    fun maillons(d: DetailTransports): List<Maillon> = d.etapes.map { e -> if (e.aPied) Maillon.Marche(minutes(e.dureeS)) else Maillon.Ligne(pastille(e)) }

    /** « 14:02 → 14:44 ». */
    fun horaires(d: DetailTransports): String = "${d.dep} → ${d.arr}"

    /** La durée porte à porte (attentes comprises), sinon celle de l'option. */
    fun duree(d: DetailTransports, r: Itineraire): String = Formats.duree(d.trajetS ?: r.dureeS)

    /** « métro 7 », « RER E », « tram T3a », « bus 26 ». */
    fun nomLigne(e: EtapeTransport): String {
        val l = e.ligne.ifBlank { e.nom }
        val s = e.sorte.trim()
        return when {
            s.isBlank() -> l
            l.isBlank() -> s
            l.startsWith(s, ignoreCase = true) -> l
            else -> "$s $l"
        }
    }

    /** « 17 min de marche · 2 correspondances · métro 7 à 14:06 ». */
    fun resume(d: DetailTransports): String {
        val parts = mutableListOf(if (d.marcheMin <= 0) "sans marche" else "${d.marcheMin} min de marche")
        parts += when (d.correspondances) { 0 -> "sans correspondance"; 1 -> "une correspondance"; else -> "${d.correspondances} correspondances" }
        d.etapes.firstOrNull { !it.aPied }?.let { e -> parts += nomLigne(e) + (e.depart.heure.takeIf { it.isNotBlank() }?.let { " à $it" } ?: "") }
        return parts.joinToString(" · ")
    }

    /** « quai 1 », « quai A », « voie 2 » ; vide si inconnu. Un nom déjà écrit (« Voie 2 ») garde le sien, en minuscule. */
    fun quai(q: String): String {
        val t = q.trim()
        return when {
            t.isBlank() -> ""
            Regex("^\\p{L}{2,}\\s+\\S").containsMatchIn(t) -> t.replaceFirstChar { it.lowercase() }
            else -> "quai $t"
        }
    }

    /** « le RER E », « la ligne 7 », « le bus 26 » : ce que dit la voix. */
    fun ditLigne(e: EtapeTransport): String = when (modeArret(e.mode)) {
        "subway" -> "la ligne ${e.ligne.ifBlank { e.nom }}".trim()
        else -> "le ${nomLigne(e)}"
    }

    private fun marche(e: EtapeTransport) = "${minutes(e.dureeS)} min · ${Formats.distance(e.distanceM)}"

    private fun direction(e: EtapeTransport) = listOf(e.direction.takeIf { it.isNotBlank() }?.let { "direction $it" }, quai(e.depart.quai).ifBlank { null })
        .filterNotNull().joinToString(" · ")

    /** « Correspondance à pied 3 min vers le RER E ». */
    private fun versLaSuivante(marche: EtapeTransport, suivante: EtapeTransport) = "Correspondance à pied ${minutes(marche.dureeS)} min vers le ${nomLigne(suivante)}"

    /**
     * La frise du trajet (croquis 122, écran 4) : d'où l'on part (« Votre position »), où l'on monte (la ligne, la
     * direction, le quai), les arrêts traversés (à déplier), où descendre, les correspondances à pied et leurs minutes,
     * l'arrivée ([arrivee] et [adresse]).
     */
    fun frise(d: DetailTransports, arrivee: String, adresse: String = "", depart: String = "Votre position"): List<PasFrise> {
        val e = d.etapes
        if (e.isEmpty()) return emptyList()
        return (0..e.size).map { k ->
            val entrant = e.getOrNull(k - 1)
            val sortant = e.getOrNull(k)
            val titre = when {
                sortant == null -> arrivee
                k == 0 -> if (sortant.aPied) depart else sortant.depart.nom.ifBlank { depart }
                !sortant.aPied -> sortant.depart.nom
                entrant != null && !entrant.aPied -> "${entrant.arrivee.nom} · descendez"
                else -> sortant.depart.nom
            }
            val heure = sortant?.depart?.heure?.ifBlank { null } ?: entrant?.arrivee?.heure.orEmpty()
            val detail = when {
                sortant == null -> adresse
                sortant.aPied -> {
                    val suivante = e.getOrNull(k + 1)
                    when {
                        k == 0 -> "À pied ${marche(sortant)}"
                        suivante != null && !suivante.aPied -> versLaSuivante(sortant, suivante)
                        suivante == null -> "Puis à pied ${marche(sortant)}"
                        else -> "À pied ${marche(sortant)}"
                    }
                }
                entrant != null && !entrant.aPied -> "Correspondance · ${direction(sortant)}"
                else -> direction(sortant).replaceFirstChar { it.uppercase() }
            }
            val couleur = sortant?.takeIf { !it.aPied }?.let(::couleur) ?: entrant?.takeIf { !it.aPied }?.let(::couleur)
            val troncon = sortant?.let { s ->
                if (s.aPied) TronconFrise(null, true, emptyList(), "")
                else TronconFrise(couleur(s), false, s.intermediaires, "${s.arrets} ${if (s.arrets > 1) "arrêts" else "arrêt"} · ${minutes(s.dureeS)} min")
            }
            PasFrise(titre, heure, sortant?.takeIf { !it.aPied }?.let(::pastille), detail, couleur, troncon)
        }
    }

    /** Au moins une étape a son tracé (sinon, la carte dessine le trajet de l'option, comme avant). */
    fun dessinable(d: DetailTransports): Boolean = d.etapes.any { it.trace.size >= 2 }

    /** Chaque étape sur la carte : la ligne dans sa couleur sur un liseré, la marche en pointillé ; [sombre] : la carte de nuit. */
    fun traits(d: DetailTransports, sombre: Boolean): List<TraitTrajet> = d.etapes.mapIndexedNotNull { i, e ->
        if (e.trace.size < 2) return@mapIndexedNotNull null
        if (e.aPied) TraitTrajet("tt$i", e.trace, if (sombre) MARCHE_NUIT else MARCHE_JOUR, true, null, LARGEUR_MARCHE)
        else TraitTrajet("tt$i", e.trace, couleur(e), false, if (sombre) LISERE_NUIT else LISERE_JOUR, LARGEUR_LIGNE)
    }

    /**
     * Les arrêts sur la carte : où l'on monte, descend ou change (avec leur nom ; un même arrêt une fois), et les
     * stations traversées (sans nom). Un arrêt sans position n'est pas dessiné.
     */
    fun arrets(d: DetailTransports): List<ArretCarte> {
        val out = mutableListOf<ArretCarte>()
        fun pareil(a: ArretCarte, nom: String, p: PointGeo) = a.principal && a.titre == nom && Geodesie.distance(a.position, p) < 150
        d.etapes.forEachIndexed { i, e ->
            if (e.aPied) return@forEachIndexed
            val m = modeArret(e.mode)
            e.depart.position?.let { p -> if (out.none { pareil(it, e.depart.nom, p) }) out += ArretCarte("ta$i-d", p, m, e.depart.nom, true) }
            e.intermediaires.forEachIndexed { k, a -> a.position?.let { out += ArretCarte("ta$i-$k", it, m, null, false) } }
            e.arrivee.position?.let { p -> if (out.none { pareil(it, e.arrivee.nom, p) }) out += ArretCarte("ta$i-a", p, m, e.arrivee.nom, true) }
        }
        return out
    }

    /** Ce que la caméra doit montrer : tout le trajet, un point sur quelques-uns par étape (et chaque bout). */
    fun cadre(d: DetailTransports): List<PointGeo> = d.etapes.flatMap { e ->
        val k = max(1, e.trace.size / 30)
        e.trace.filterIndexed { i, _ -> i % k == 0 || i == e.trace.size - 1 }
    }
}

package work.igor.telephone.musique

import kotlin.math.hypot
import work.igor.voiture.musique.ArretMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.EnceintePartout
import work.igor.voiture.musique.EtatLecture
import work.igor.voiture.musique.GenreEnceinte
import work.igor.voiture.musique.LigneParoles
import work.igor.voiture.musique.SuiteMusique
import work.igor.voiture.musique.VuePartout

/** Les pages Musique du téléphone (croquis 239) : trois onglets, et trois pages qui s'ouvrent depuis Lecture. */
enum class PageMusiqueTel(val nom: String, val onglet: Boolean = true) {
    Ecouter("Écouter"), Lecture("Lecture"), Bibliotheque("Bibliothèque"), Paroles("Paroles", false), Suite("À suivre", false), Enceintes("Enceintes", false)
}

/** Un titre à sa place dans la file ; [cle] : le même titre peut y être deux fois. */
data class RangFile(val cle: String, val element: ElementMusique)

/** Ce qui se décide de la musique partout sans écran ni réseau. */
object ReglesPartoutTel {
    /** Le rang de la ligne chantée à [ms] ; -1 : aucune encore. Une ligne sans heure ne compte pas. */
    fun ligne(l: List<LigneParoles>, ms: Long): Int = l.indexOfLast { x -> x.ms.let { it != null && it <= ms } }

    /** Le titre au rang [de] passe au rang [vers] ; hors de la file, il s'arrête au bout. */
    fun <T> deplace(l: List<T>, de: Int, vers: Int): List<T> =
        if (de !in l.indices) l else l.toMutableList().apply { add(vers.coerceIn(0, l.lastIndex), removeAt(de)) }

    fun rangs(l: List<ElementMusique>): List<RangFile> { val n = mutableMapOf<String, Int>(); return l.map { x -> val i = n.getOrDefault(x.uri, 0); n[x.uri] = i + 1; RangFile("${x.uri}#$i", x) } }

    /** Ce téléphone, s'il est déjà une enceinte allumée. */
    fun leTelephone(v: VuePartout?): EnceintePartout? = v?.enceintes?.firstOrNull { it.genre == GenreEnceinte.Telephone && it.ici }

    /** Le lecteur montré est ce téléphone : lui seul connaît alors la position exacte. */
    fun joueIci(v: VuePartout?, lecteur: String?): Boolean = lecteur != null && leTelephone(v)?.lecteur == lecteur

    /** Un titre se retire tant qu'il en reste un autre : Igor refuse une suite sans titre. */
    fun retirable(titres: Int): Boolean = titres > 1

    /** Le lecteur commandé : [aPart], une enceinte qui joue autre chose, tant qu'elle joue ; sinon celle qui a la musique ; sinon [choisie], sinon ce téléphone. */
    fun aCommander(v: VuePartout?, aPart: String?, choisie: String?): String? {
        if (v == null) return null
        if (aPart != null && v.enceintes.any { it.lecteur == aPart && active(it) }) return aPart
        v.joue?.let { return it.lecteur }
        return v.enceintes.firstOrNull { it.lecteur != null && it.lecteur == choisie }?.lecteur ?: leTelephone(v)?.takeIf { it.present }?.lecteur
    }
    fun active(x: EnceintePartout) = x.etat == EtatLecture.Lecture || x.etat == EtatLecture.Pause

    /** Ce que montre la grande carte d'« Écouter » : la musique proposée, sinon celle en pause. */
    fun carte(v: VuePartout?): EnceintePartout? {
        if (v == null) return null
        val x = v.proposer ?: v.joue?.takeIf { it.etat == EtatLecture.Pause } ?: return null
        return x.takeIf { it.titre != null && (it.ici || v.suite != SuiteMusique.Jamais) }
    }
    fun reprendre(x: EnceintePartout): String = if (x.ici) "Reprendre" else "Reprendre, depuis " + when (x.genre) {
        GenreEnceinte.Telephone -> "le téléphone"; GenreEnceinte.Voiture -> "l'autoradio"; GenreEnceinte.Pc -> "le PC"; GenreEnceinte.Maison -> "l'enceinte ${x.nom}"
    }

    /** La page qui s'ouvre d'elle-même. */
    fun premiere(v: VuePartout): PageMusiqueTel = if (v.joue?.etat == EtatLecture.Lecture && v.proposer == null) PageMusiqueTel.Lecture else PageMusiqueTel.Ecouter

    /** Celles qui jouent la même musique, la première en tête. */
    fun ensemble(v: VuePartout?): List<EnceintePartout> { val j = v?.joue ?: return emptyList(); return listOf(j) + v.enceintes.filter { it.cle != j.cle && it.lecteur != null && it.lecteur in j.groupe } }
    fun chef(j: EnceintePartout): String? = j.groupe.firstOrNull() ?: j.lecteur
    /** « Séjour », ou « Séjour + 1 » ; null : aucune musique. */
    fun nom(v: VuePartout?): String? { val l = ensemble(v); return l.firstOrNull()?.let { it.nom + if (l.size > 1) " + ${l.size - 1}" else "" } }
    /** Écouter ensemble n'a de sens qu'avec de la musique et deux lecteurs. */
    fun groupable(v: VuePartout?): Boolean = v?.joue?.lecteur != null && v.enceintes.count { it.lecteur != null } > 1

    private val ORDRE = listOf(GenreEnceinte.Telephone, GenreEnceinte.Voiture, GenreEnceinte.Maison, GenreEnceinte.Pc)
    /** L'ordre des places : le téléphone en haut, la voiture et la maison de chaque côté, le PC en bas. */
    fun rangees(v: VuePartout?): List<EnceintePartout> = v?.enceintes.orEmpty().sortedBy { ORDRE.indexOf(it.genre) }

    /** Où poser chaque appareil autour de la pochette : la part de la largeur (son milieu), et sa hauteur en points du croquis. Huit au plus. */
    fun places(n: Int): List<Pair<Float, Float>> {
        val cotes = listOf(.165f to MILIEU, .835f to MILIEU)
        fun rang(k: Int, y: Float) = when (k) { 1 -> listOf(.5f); 2 -> listOf(.3f, .7f); 3 -> listOf(.165f, .5f, .835f); else -> emptyList() }.map { it to y }
        return when (n.coerceIn(0, PLACES)) { 0 -> emptyList(); 1 -> rang(1, 0f); 2 -> cotes; 3 -> rang(1, 0f) + cotes; 4 -> rang(1, 0f) + cotes + rang(1, BAS); 5 -> rang(1, 0f) + cotes + rang(2, BAS); 6 -> rang(2, 0f) + cotes + rang(2, BAS); 7 -> rang(3, 0f) + cotes + rang(2, BAS); else -> rang(3, 0f) + cotes + rang(3, BAS) }
    }
    const val PLACES = 8
    private const val MILIEU = 188f
    private const val BAS = 374f

    /** L'appareil le plus proche de la pochette tenue, à moins de [portee] ; null : aucun. */
    fun vise(x: Float, y: Float, centres: List<Pair<Float, Float>>, portee: Float): Int? =
        centres.indices.minByOrNull { hypot(centres[it].first - x, centres[it].second - y) }?.takeIf { hypot(centres[it].first - x, centres[it].second - y) <= portee }

    fun arret(a: ArretMusique?, maintenant: Long): String = when (a) {
        null -> "Aucun"; ArretMusique.FinDuTitre -> "Fin du titre"
        is ArretMusique.A -> if (a.ms <= maintenant) "Aucun" else "Dans ${(a.ms - maintenant + 59_999) / 60_000} min"
    }
    fun suite(s: SuiteMusique): String = when (s) { SuiteMusique.Proposer -> "Proposer"; SuiteMusique.Auto -> "Automatique"; SuiteMusique.Jamais -> "Jamais" }
}

/**
 * Où en est le morceau, à la milliseconde : Igor ne donne que des secondes entières, donc jusqu'à une seconde de retard. Le
 * début du morceau est le plus tôt de ceux que disent les dernières relectures ; ainsi les paroles ne reculent jamais.
 */
class HorlogeParoles {
    private var titre: String? = null
    private val debuts = ArrayDeque<Long>()
    private var arretee: Long? = 0
    private var tenueJusqua = 0L

    fun position(maintenant: Long): Long = (arretee ?: (maintenant - (debuts.minOrNull() ?: maintenant))).coerceAtLeast(0)

    fun recale(titre: String?, secondes: Int, recueA: Long, joue: Boolean) {
        if (titre != this.titre) { this.titre = titre; debuts.clear(); tenueJusqua = 0 } else if (recueA < tenueJusqua) return
        if (!joue) { arretee = secondes * 1000L; debuts.clear(); return }
        arretee = null
        val d = recueA - secondes * 1000L
        if (debuts.isNotEmpty() && kotlin.math.abs(d - debuts.min()) > SAUT_MS) debuts.clear()
        debuts.addLast(d); if (debuts.size > MESURES) debuts.removeFirst()
    }

    /** Une ligne touchée : on y est, avant même qu'Igor le redise. */
    fun va(ms: Long, maintenant: Long, joue: Boolean) { debuts.clear(); if (joue) { arretee = null; debuts.addLast(maintenant - ms) } else arretee = ms; tenueJusqua = maintenant + TENUE_MS }

    private companion object { const val SAUT_MS = 1_500L; const val MESURES = 4; const val TENUE_MS = 1_200L }
}

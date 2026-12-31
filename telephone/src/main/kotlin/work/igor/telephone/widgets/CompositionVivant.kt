package work.igor.telephone.widgets

import work.igor.commun.explorer.BandeFavoris
import work.igor.commun.meteo.ActionMoment
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.HeureMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import kotlin.math.roundToInt

/*
 * Où va chaque chose dans le widget Igor (croquis 186 : une composition par taille, qui la remplit exactement ;
 * croquis 187, proposition 1 : Igor répartit la place selon le moment). L'ordre suit toujours la même règle : ce
 * qu'Igor dit, l'alerte s'il y en a une, le bloc du moment en grand, puis le reste en petit ; une urgence passe devant
 * tout. Pur (essayé dans RepartitionMomentTest) ; le dessin est dans PeintureVivant.
 */

/** Ce qui décide de la répartition. */
enum class MomentWidget {
    URGENCE, MATIN, SOIR, CALME;

    companion object {
        /** Le matin d'un jour de travail, près d'un arrêt favori, les transports prennent la grande place. */
        val HEURES_MATIN = 5..9
        fun soir(heure: Int) = heure >= 20 || heure < 4

        fun de(e: EntreeVivant): MomentWidget = when {
            TonVivant.alerte(e.tete?.niveau) -> URGENCE
            e.transports != null && e.travail && e.heure in HEURES_MATIN -> MATIN
            soir(e.heure) -> SOIR
            else -> CALME
        }
    }
}

/** Tout ce que le widget sait au moment de se dessiner. [autres] : les moments après celui de tête ; [travail] : du lundi au vendredi. */
data class EntreeVivant(
    val tete: Moment?, val phrase: String, val autres: List<Moment>, val meteo: MeteoMoment?, val cases: List<CaseMoment>,
    val bourse: List<PageBande>, val transports: BandeFavoris.Bande?, val heure: Int, val travail: Boolean,
    val comptes: ComptesAffiches? = null,
    /** Ce qui joue, ou vient d'être mis en pause (croquis 243) : sa carte sous la phrase. */
    val musique: MusiqueAffichee? = null,
)

/** Un morceau du widget. */
sealed interface BlocVivant {
    data object EnTete : BlocVivant
    data class Phrase(val taille: Float, val lignes: Int) : BlocVivant
    data class Urgence(val m: Moment, val boutons: List<ActionMoment>, val taille: Float, val lignes: Int, val detail: Boolean, val avecBoutons: Boolean) : BlocVivant
    /** Une ligne d'alerte : la vigilance de Météo-France ([m] nul), ou un autre moment de la maison. */
    data class Alerte(val m: Moment?) : BlocVivant
    data object MeteoGrande : BlocVivant
    data object MeteoMince : BlocVivant
    /** Le 4 × 2 : la météo sans carte, la phrase à côté ; [heures] : la frise dessous. */
    data class MeteoNue(val heures: Boolean, val taille: Float, val lignes: Int) : BlocVivant
    data class Musique(val m: MusiqueAffichee) : BlocVivant
    /** Le 4 × 2 : la musique sans carte, à la place du reste. */
    data class MusiqueNue(val m: MusiqueAffichee) : BlocVivant
    data class TransportsGrand(val lignes: List<BandeFavoris.LigneFavori>, val reste: Int) : BlocVivant
    data class Transports(val lignes: List<BandeFavoris.LigneFavori>) : BlocVivant
    /** Les comptes courants (croquis 189 A) : une ligne, ou [detail], les deux côte à côte avec leur écart et leur total. */
    data class Comptes(val c: ComptesAffiches, val detail: Boolean) : BlocVivant
    data class Bourse(val valeurs: List<PageBande>) : BlocVivant
    data class Cases(val cases: List<CaseMoment>) : BlocVivant
}

/** Un bloc à sa place, en dp depuis le coin du widget. */
data class Pose<out T : BlocVivant>(val bloc: T, val x: Float, val y: Float, val l: Float, val h: Float)

data class PlanMoment(val moment: MomentWidget, val poses: List<Pose<BlocVivant>>)

object CompositionVivant {
    const val MARGE = 16f
    const val ECART = 12f
    const val ENTETE = 20f
    /** Sous cette hauteur, la météo n'a plus de carte et porte la phrase (4 × 2) ; à partir de cette largeur, deux colonnes. */
    const val BAS = 215f
    const val LARGE = 520f
    /** L'interligne d'un texte de plusieurs lignes, rapporté à sa taille. */
    const val INTERLIGNE = 1.28f
    val TAILLES = listOf(17f, 15f, 13.5f)
    private val GRANDES = listOf(24f, 21f, 19f)

    private class Mesure(val bloc: BlocVivant, val min: Float, val nat: Float, val max: Float)
    private class Zone(val x: Float, val y: Float, val l: Float, val h: Float)

    fun hauteurTexte(lignes: Int, taille: Float) = lignes * taille * INTERLIGNE

    /** Le plan pour un widget de [l] × [h] dp ; [lignes] dit combien de lignes un texte prend à une largeur et une taille. */
    fun de(e0: EntreeVivant, l: Float, h: Float, lignes: (String, Float, Float) -> Int): PlanMoment {
        val moment = MomentWidget.de(e0)
        val e = epure(e0)
        val haut = MARGE + ENTETE + ECART
        val corps = Zone(MARGE, haut, l - 2 * MARGE, h - haut - MARGE)
        val c = Calcul(e, moment, lignes)
        val poses = when {
            corps.h < 150f && l >= LARGE -> {
                val (g, d) = colonnes(corps)
                val droite = c.options(Seau(d.h), true)
                if (droite.blocs.isEmpty()) c.serre(corps) else c.serre(g) + range(droite.blocs, d)
            }
            h < BAS -> c.serre(corps)
            l >= LARGE -> {
                val (g, d) = colonnes(corps)
                val droite = c.options(Seau(d.h), true)
                if (droite.blocs.isEmpty()) c.pile(corps, tout = true) else c.pile(g, tout = false) + range(droite.blocs, d)
            }
            else -> c.pile(corps, tout = true)
        }
        return PlanMoment(moment, listOf(Pose(BlocVivant.EnTete, MARGE, MARGE, l - 2 * MARGE, ENTETE)) + poses)
    }

    /** La vigilance ne se dit qu'une fois : par la météo (ou sa ligne), jamais en plus par une case ou un moment du site. */
    private fun epure(e: EntreeVivant): EntreeVivant {
        val meteo = if (e.tete?.id == VIGILANCE && TonVivant.alerte(e.tete.niveau)) e.meteo?.copy(vigilance = null) else e.meteo
        val ditMeteo = e.meteo?.vigilance != null
        val cases = if (ditMeteo) e.cases.filter { it.type != TypeCase.VIGILANCE } else e.cases
        // Ce que dit déjà la carte Musique ne se redit pas dans une case.
        val sansMusique = if (e.musique == null) cases else cases.filter { it.type != TypeCase.MEDIA || it.titre != e.musique.titre }
        val ids = cases.map { it.id }.toSet()
        val autres = e.autres.filter {
            it.niveau <= NiveauMoment.SAVOIR && it.id !in ids && !(ditMeteo && it.id == VIGILANCE) && it.sujet != "agenda"
        }
        return e.copy(meteo = meteo, cases = sansMusique.filter { it.id != e.tete?.id || !TonVivant.alerte(e.tete.niveau) }, autres = autres)
    }

    private const val VIGILANCE = "vigilance"

    private fun colonnes(c: Zone): Pair<Zone, Zone> {
        val l = (c.l - MARGE) / 2
        return Zone(c.x, c.y, l, c.h) to Zone(c.x + l + MARGE, c.y, l, c.h)
    }

    /** Une pile en train de se remplir : ce qu'elle porte et la place qui reste au minimum. */
    private class Seau(val h: Float) {
        val blocs = mutableListOf<Mesure>()
        val reste: Float get() = h - blocs.sumOf { it.min.toDouble() }.toFloat() - blocs.size * ECART
        fun tient(m: Mesure) = m.min <= reste + 0.01f
        fun ajoute(m: Mesure?): Boolean = if (m != null && tient(m)) { blocs += m; true } else false
        fun remplace(a: Mesure, b: Mesure): Boolean =
            if (b.min - a.min <= reste + ECART + 0.01f) { blocs[blocs.indexOf(a)] = b; true } else false
    }

    private class Calcul(val e: EntreeVivant, val moment: MomentWidget, val lignes: (String, Float, Float) -> Int) {
        private val transports = e.transports?.lignes.orEmpty()

        fun alerte(m: Moment?) = Mesure(BlocVivant.Alerte(m), 50f, 54f, 76f)
        val grande = if (e.meteo == null) null else Mesure(BlocVivant.MeteoGrande, 132f, 158f, 230f)
        val mince = if (e.meteo == null) null else Mesure(BlocVivant.MeteoMince, 48f, 54f, 76f)
        fun bourse(n: Int) = if (n < 1 || e.bourse.size < n) null else Mesure(BlocVivant.Bourse(e.bourse.take(n)), 4f + 35f * n, 4f + 38f * n, 4f + 54f * n)
        fun comptes(detail: Boolean): Mesure? {
            val c = e.comptes ?: return null
            if (!detail) return Mesure(BlocVivant.Comptes(c, false), 50f, 58f, 76f)
            return if (c.masque || c.c.ecart == null) null else Mesure(BlocVivant.Comptes(c, true), 86f, 94f, 116f)
        }
        fun departs(n: Int) = if (n < 1 || transports.size < n) null else Mesure(BlocVivant.Transports(transports.take(n)), 4f + 38f * n, 4f + 42f * n, 4f + 56f * n)
        fun grandDepart(n: Int) = if (n < 1 || transports.size < n) null
            else Mesure(BlocVivant.TransportsGrand(transports.take(n), transports.size - n + (e.transports?.autres ?: 0)), 70f + 38f * (n - 1), 88f + 42f * (n - 1), 130f + 56f * (n - 1))
        fun cases(l: List<CaseMoment>) = if (l.isEmpty()) null else Mesure(BlocVivant.Cases(l), 50f, 58f, 84f)

        val musique = e.musique?.let { Mesure(BlocVivant.Musique(it), 84f, 84f, 96f) }

        fun urgence(m: Moment, l: Float, place: Float): Mesure {
            val maison = m.sujet == "maison" || m.sujet == "homelab"
            val boutons = ((if (maison) listOf(ActionMoment(VOIR_MAISON, OuvreMoment.Conversation)) else emptyList()) + m.actions).take(2)
            // Tout, puis sans l'heure, puis sans les boutons ; le texte rapetisse avant.
            val dit = m.depuis > 0 || m.source.isNotEmpty()
            for ((detail, avec) in listOf(dit to true, false to true, false to false)) for (t in listOf(22f, 19f, 17f, 15f)) {
                val n = lignes(m.phrase, l - 32f, t)
                val h = 24f + hauteurTexte(n, t) + (if (detail) 22f else 0f) + (if (avec && boutons.isNotEmpty()) 45f else 0f)
                if (h <= place && n <= 4) return Mesure(BlocVivant.Urgence(m, boutons, t, n, detail, avec), h, h + 6f, h + 50f)
            }
            val n = ((place - 20f) / (15f * INTERLIGNE)).toInt().coerceAtLeast(1)
            return Mesure(BlocVivant.Urgence(m, boutons, 15f, n, false, false), minOf(place, 20f + hauteurTexte(n, 15f)), place, place)
        }

        private fun phrase(l: Float, t: Float, max: Int = 99): Mesure {
            val n = lignes(e.phrase, l, t).coerceAtMost(max)
            val h = hauteurTexte(n, t)
            return Mesure(BlocVivant.Phrase(t, n), h, h, h)
        }

        /** Le 4 × 2, sans cartes : l'urgence, les transports du matin, sinon la météo et la phrase à côté. */
        fun serre(z: Zone): List<Pose<BlocVivant>> {
            if (moment == MomentWidget.URGENCE) return range(listOf(urgence(e.tete!!, z.l, z.h)), z)
            e.musique?.let { return range(listOf(Mesure(BlocVivant.MusiqueNue(it), z.h, z.h, z.h)), z) }
            if (moment == MomentWidget.MATIN) for (n in transports.size downTo 1) grandDepart(n)?.takeIf { it.min <= z.h }?.let { return range(listOf(it), z) }
            if (e.meteo == null) return range(listOf(phraseSeule(z)), z)
            val heures = z.h >= 110f && e.meteo.heures.size >= 4
            val haut = if (heures) z.h - 62f else z.h
            val l = z.l - ICONE_NUE
            for (t in listOf(16f, 15f, 13.5f, 12.5f)) {
                val n = lignes(e.phrase, l, t)
                if (hauteurTexte(n, t) <= haut) return listOf(Pose(BlocVivant.MeteoNue(heures, t, n), z.x, z.y, z.l, z.h))
            }
            return listOf(Pose(BlocVivant.MeteoNue(heures, 12.5f, (haut / (12.5f * INTERLIGNE)).toInt().coerceAtLeast(1)), z.x, z.y, z.l, z.h))
        }

        private fun phraseSeule(z: Zone): Mesure {
            for (t in GRANDES + TAILLES) phrase(z.l, t).let { if (it.min <= z.h) return it }
            val t = TAILLES.last()
            return phrase(z.l, t, (z.h / (t * INTERLIGNE)).toInt().coerceAtLeast(1))
        }

        /** Une colonne qui commence par ce qu'Igor dit ; [tout] : tout le reste y va aussi, sinon seulement le bloc du moment. */
        fun pile(z: Zone, tout: Boolean): List<Pose<BlocVivant>> {
            val s = Seau(z.h)
            val principal = when (moment) {
                MomentWidget.URGENCE -> null
                MomentWidget.MATIN -> grandDepart(1)
                MomentWidget.SOIR -> if (tout) mince else grande
                // La musique prend la place de la grande météo, qui tient alors en une ligne (croquis 243).
                MomentWidget.CALME -> if (musique != null && tout) mince else grande
            }
            // Le bloc du moment garde sa place ; s'il ne tient pas avec la phrase, la météo passe en une ligne.
            val m = if (moment == MomentWidget.URGENCE) null else musique
            val dessous = if (m == null) 0f else m.min + ECART
            val choix = listOf(principal, if (principal === grande) mince else null).filterNotNull()
            if (moment == MomentWidget.URGENCE) s.ajoute(urgence(e.tete!!, z.l, z.h))
            else {
                val possible = choix.firstNotNullOfOrNull { p -> TAILLES.map { phrase(z.l, it) }.firstOrNull { it.min + dessous + ECART + p.min <= z.h }?.let { it to p } }
                if (possible != null) { s.ajoute(possible.first); s.ajoute(m); s.ajoute(possible.second) }
                else {
                    val seule = if (m == null) null else TAILLES.map { phrase(z.l, it) }.firstOrNull { it.min + dessous <= z.h }
                    s.ajoute(seule ?: if (m != null) m else phraseSeule(z)); if (seule != null) s.ajoute(m)
                }
            }
            if (moment == MomentWidget.URGENCE) s.ajoute(musique)
            if (tout) options(s, false)
            else {
                if (moment == MomentWidget.URGENCE) { if (e.meteo?.vigilance != null) s.ajoute(alerte(null)); s.ajoute(mince) }
                if (moment == MomentWidget.MATIN) s.ajoute(mince)
                if (m != null && moment != MomentWidget.URGENCE && e.meteo?.vigilance != null && s.blocs.none { it.bloc is BlocVivant.MeteoGrande }) s.ajoute(alerte(null))
                grandit(s, false)
            }
            // La phrase seule en haut d'un grand widget : elle reprend toute la place qu'elle peut.
            if (s.blocs.size == 1 && s.blocs[0].bloc is BlocVivant.Phrase) return range(listOf(phraseSeule(z)), z)
            // Peu de choses dans un grand widget : la phrase grandit avant que le reste ne s'étire.
            val p = s.blocs.firstOrNull { it.bloc is BlocVivant.Phrase }
            if (p != null) for (t in GRANDES) {
                val plus = phrase(z.l, t)
                val reste = s.blocs.filter { it !== p }
                if (plus.min + reste.sumOf { it.max.toDouble() }.toFloat() + reste.size * ECART <= z.h) { s.blocs[s.blocs.indexOf(p)] = plus; break }
            }
            return range(ordre(s.blocs), z)
        }

        /** Le reste, du plus utile au moins utile, tant qu'il tient. [colonne] : la colonne de droite d'un widget large. */
        fun options(s: Seau, colonne: Boolean): Seau {
            val dejaGrande = s.blocs.any { it.bloc is BlocVivant.MeteoGrande } || (colonne && moment != MomentWidget.URGENCE && moment != MomentWidget.MATIN)
            val dejaMeteo = colonne || s.blocs.any { it.bloc is BlocVivant.MeteoMince || it.bloc is BlocVivant.MeteoGrande }
            val alertes = (if (e.meteo?.vigilance != null && !dejaGrande && !(colonne && moment == MomentWidget.URGENCE)) listOf(alerte(null)) else emptyList()) + e.autres.map { alerte(it) }
            // Le détail d'une case large (jauge, média) demande sa ligne ; les autres vont par deux.
            val (utiles, calmes) = e.cases.partition { it.ton == TonCase.ALERTE || it.ton == TonCase.SAVOIR }
            val rangees = (if (moment == MomentWidget.SOIR) GrilleCases.rangees(calmes, 3) + GrilleCases.rangees(utiles, 3) else GrilleCases.rangees(utiles + calmes, 3)).map { cases(it) }
            val presse = rangees.filter { r -> (r!!.bloc as BlocVivant.Cases).cases.any { it in utiles } }
            val tard = rangees - presse.toSet()
            alertes.take(2).forEach { s.ajoute(it) }
            if (!dejaMeteo && moment != MomentWidget.CALME) s.ajoute(mince)
            if (moment != MomentWidget.MATIN) s.ajoute(departs(1))
            presse.forEach { s.ajoute(it) }
            if (moment == MomentWidget.SOIR) tard.take(1).forEach { s.ajoute(it) }
            s.ajoute(comptes(false))
            s.ajoute(bourse(2)) || s.ajoute(bourse(1))
            if (moment == MomentWidget.SOIR) tard.drop(1).forEach { s.ajoute(it) }
            else tard.forEach { s.ajoute(it) }
            grandit(s, true)
            s.blocs.sortBy { rang(it.bloc) }
            return s
        }

        /** La place qui reste : la météo reprend sa grande forme, puis des départs et des valeurs de plus. */
        private fun grandit(s: Seau, valeurs: Boolean) {
            val m = s.blocs.firstOrNull { it.bloc is BlocVivant.MeteoMince }
            // (Pas le matin ni en urgence tant qu'il manque un départ : ils passent d'abord.)
            fun agrandis(genre: (BlocVivant) -> Int?, fait: (Int) -> Mesure?): Boolean {
                val b = s.blocs.firstOrNull { genre(it.bloc) != null } ?: return false
                val plus = fait(genre(b.bloc)!! + 1) ?: return false
                return s.remplace(b, plus)
            }
            while (agrandis({ (it as? BlocVivant.TransportsGrand)?.lignes?.size }, ::grandDepart)) Unit
            if (m != null && s.reste >= grande!!.min - m.min + 40f - ECART) {
                s.remplace(m, grande)
                // La grande météo porte la vigilance : sa ligne n'a plus lieu d'être.
                s.blocs.removeAll { (it.bloc as? BlocVivant.Alerte)?.let { a -> a.m == null } == true }
            }
            if (!valeurs) return
            s.blocs.firstOrNull { (it.bloc as? BlocVivant.Comptes)?.detail == false }?.let { b -> comptes(true)?.let { s.remplace(b, it) } }
            var encore = true
            while (encore) {
                encore = agrandis({ (it as? BlocVivant.Bourse)?.valeurs?.size }, ::bourse)
                encore = agrandis({ (it as? BlocVivant.Transports)?.lignes?.size }, ::departs) || encore
            }
        }

        private fun ordre(l: List<Mesure>) = l.sortedBy { rang(it.bloc) }

        private fun rang(b: BlocVivant): Int = when (b) {
            BlocVivant.EnTete, is BlocVivant.Phrase, is BlocVivant.Urgence, is BlocVivant.MeteoNue, is BlocVivant.Musique, is BlocVivant.MusiqueNue -> 0
            is BlocVivant.Alerte -> if (moment == MomentWidget.SOIR) 8 else 1
            is BlocVivant.TransportsGrand -> 2
            BlocVivant.MeteoGrande, BlocVivant.MeteoMince -> 3
            is BlocVivant.Transports -> 4
            is BlocVivant.Comptes -> 5
            is BlocVivant.Bourse -> 6
            // Le soir, demain et la maison d'abord ; ce qui est à faire (une pile, la batterie) ferme la marche.
            is BlocVivant.Cases -> if (moment == MomentWidget.SOIR && b.cases.none { it.ton == TonCase.ALERTE || it.ton == TonCase.SAVOIR }) 1 else 7
        }
    }

    const val VOIR_MAISON = "Voir la maison"
    /** Dans le 4 × 2, ce que prennent l'icône et la température avant la phrase. */
    const val ICONE_NUE = 126f

    /** Chaque bloc à sa hauteur : la naturelle, resserrée ou étirée ensemble pour remplir la zone, la phrase exceptée. */
    private fun range(l: List<Mesure>, z: Zone): List<Pose<BlocVivant>> {
        val place = z.h - (l.size - 1) * ECART
        val h = l.map { it.nat }.toFloatArray()
        fun vers(borne: (Mesure) -> Float) {
            val manque = place - h.sum()
            val course = l.mapIndexed { i, m -> borne(m) - h[i] }
            val total = course.sum()
            if (total == 0f || manque * total <= 0f) return
            val f = (manque / total).coerceAtMost(1f)
            for (i in h.indices) h[i] += course[i] * f
        }
        if (h.sum() > place) vers { it.min } else {
            vers { it.max }
            val souples = l.indices.filter { l[it].bloc !is BlocVivant.Phrase }.ifEmpty { l.indices.toList() }
            val reste = place - h.sum()
            if (reste > 0f) souples.forEach { h[it] += reste / souples.size }
        }
        var y = z.y
        return l.mapIndexed { i, m -> Pose(m.bloc, z.x, y, z.l, h[i]).also { y += h[i] + ECART } }
    }
}

/** La ligne de météo du widget (croquis 187) : le temps à dire en deux mots, demain matin quand vient le soir. */
data class LigneMeteo(val t: Double?, val code: Int?, val jour: Boolean, val titre: String, val sous: String) {
    companion object {
        private fun maj(s: String) = s.replaceFirstChar { it.uppercase() }

        fun de(m: MeteoMoment, heure: Int): LigneMeteo {
            val h = m.heures
            if (MomentWidget.soir(heure) && heure >= 20) h.firstOrNull { it.h == 8 }?.let { d ->
                val mouille = h.filter { it.h in 6..10 }.any { it.pluie >= BandeMeteo.PLUIE_MM }
                val ciel = work.igor.telephone.meteo.Ciel.texte(d.code, true)?.lowercase()
                return LigneMeteo(d.t, d.code, d.jour, "Demain matin", listOfNotNull(ciel, if (mouille) "pluie" else "sec").distinct().joinToString(", "))
            }
            val tout = h.firstOrNull()
            val pluie = h.indexOfFirst { it.pluie >= BandeMeteo.PLUIE_MM }
            val lieu = BandeMeteo.lieu(m) + (m.vent?.let { " · vent ${it.roundToInt()} km/h" } ?: "")
            return when {
                pluie == 0 -> LigneMeteo(m.t, tout?.code, tout?.jour ?: true, "Pluie en ce moment", "prenez le parapluie")
                pluie > 0 -> LigneMeteo(m.t, h[pluie].code, h[pluie].jour, "Pluie dès ${h[pluie].h} h", "prenez le parapluie")
                else -> LigneMeteo(m.t, tout?.code, tout?.jour ?: true, maj(m.condition ?: "Temps sec"), lieu)
            }
        }

        /** « ↑ 11° ↓ 9° », sur les heures qui viennent ; vide sans elles. */
        fun bornes(m: MeteoMoment): String = if (m.heures.size < 2) "" else "↑ ${m.heures.maxOf { it.t }.roundToInt()}° ↓ ${m.heures.minOf { it.t }.roundToInt()}°"
    }
}

/** La frise de la météo : l'heure en cours puis une toutes les deux heures. */
object FriseMeteo {
    /** [n] colonnes ; une pluie tombée dans l'heure sautée compte dans la colonne d'avant (ni l'averse ni son ciel ne se perdent). */
    fun colonnes(h: List<HeureMoment>, n: Int): List<HeureMoment> = h.chunked(2).take(n).map { p ->
        val a = p[0]
        val b = p.getOrNull(1)
        if (b != null && b.pluie >= BandeMeteo.PLUIE_MM && b.pluie > a.pluie) a.copy(pluie = b.pluie, code = b.code ?: a.code) else a
    }
}

package work.igor.telephone.widgets

import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.LieuMeteoMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.NiveauMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/*
 * Ce que montre le widget vivant d'Igor, disposition B (croquis 99 B ; conception « widget vivant v2 »), selon sa taille
 * et ses données. Pur (essayé dans WidgetVivantBTest et WidgetsMeteoTest) ; le dessin est dans VivantWidget et
 * DessinsWidget.
 */

/** La couleur de l'œil du widget vivant (croquis 98 et 99). */
enum class TonOeil { ROUGE, AMBRE, ORANGE, VERT, CYAN }

object TonVivant {
    /** Rouge calme (la journée), ambre (à savoir), orange (alerte, sécurité), vert (la nuit, rien de spécial), cyan (loisirs). */
    fun oeil(niveau: NiveauMoment?, heure: Int): TonOeil = when (niveau) {
        NiveauMoment.SECURITE, NiveauMoment.ALERTE -> TonOeil.ORANGE
        NiveauMoment.SAVOIR -> TonOeil.AMBRE
        NiveauMoment.LOISIRS -> TonOeil.CYAN
        NiveauMoment.JOURNEE -> if (heure >= 22 || heure < 6) TonOeil.VERT else TonOeil.ROUGE
        null -> TonOeil.ROUGE
    }

    /** Une alerte : le cadre prend la couleur. */
    fun alerte(niveau: NiveauMoment?) = niveau == NiveauMoment.SECURITE || niveau == NiveauMoment.ALERTE
}

/** Ce que le widget vivant affiche : le moment en tête (sa phrase), deux autres au plus, ou la phrase du vide. */
data class VivantAffiche(val tete: Moment?, val aussi: List<Moment>, val vide: String) {
    companion object {
        const val AGENDA_MASQUE = "Un rendez-vous dans les prochaines heures."
        const val JOURNEE_MASQUEE = "Rien de spécial pour l'instant."

        /**
         * [verrou] : le verrou d'Igor est choisi ; le widget se lit sans le lever, donc l'agenda et la journée (qui
         * citent un rendez-vous) n'y disent plus de titre, comme le widget agenda.
         */
        fun de(l: MomentListe?, verrou: Boolean): VivantAffiche {
            val liste = (l?.liste ?: emptyList()).map { if (verrou) masque(it) else it }
            return VivantAffiche(liste.firstOrNull(), liste.drop(1).take(2), JOURNEE_MASQUEE)
        }

        private fun masque(m: Moment): Moment = when {
            m.sujet == "agenda" -> m.copy(phrase = AGENDA_MASQUE, mot = null)
            m.niveau == NiveauMoment.JOURNEE -> m.copy(phrase = JOURNEE_MASQUEE, mot = null)
            else -> m
        }
    }
}

/** La grille des cases : une case large prend une rangée, deux petites par rangée, deux rangées au plus. */
object GrilleCases {
    fun rangees(cases: List<CaseMoment>, max: Int = 2): List<List<CaseMoment>> {
        if (max <= 0 || cases.isEmpty()) return emptyList()
        val large = cases.firstOrNull { it.large }
        val petites = cases.filter { it !== large }.chunked(2)
        val rangees = when {
            large == null -> petites
            // La large en tête si le site la met parmi les deux premières, sinon après la première paire.
            cases.indexOf(large) <= 1 -> listOf(listOf(large)) + petites
            else -> petites.take(1) + listOf(listOf(large)) + petites.drop(1)
        }
        return rangees.take(max)
    }
}

object CasesVivant {
    const val NOUVELLE_MS = 10 * 60_000L

    /** La case « prochain rendez-vous » laisse sa place quand un widget Agenda est posé (pas de doublon). */
    fun visibles(cases: List<CaseMoment>, agendaPose: Boolean) = cases.filter { !(agendaPose && it.type == TypeCase.RDV) }

    /** Ce qui vient d'apparaître garde un bord dessiné pendant 10 minutes. */
    fun nouvelle(c: CaseMoment, maintenant: Long) = c.apparu > 0 && maintenant - c.apparu in 0 until NOUVELLE_MS

    private val NOMBRE = Regex("\\d+")

    /**
     * La case « messages » sans prénom : « Messages » et « N messages » (N pris dans le titre, sinon la somme des
     * nombres du texte ; rien s'il n'y en a pas). Les autres cases ne changent pas.
     */
    fun sansPrenom(c: CaseMoment): CaseMoment {
        if (c.type != TypeCase.MESSAGES) return c
        val n = NOMBRE.find(c.titre)?.value?.toIntOrNull()
            ?: NOMBRE.findAll(c.texte).mapNotNull { it.value.toIntOrNull() }.toList().takeIf { it.isNotEmpty() }?.sum()
        val texte = when {
            n == null || n <= 0 -> ""
            n == 1 -> "1 message"
            else -> "$n messages"
        }
        return c.copy(titre = "Messages", texte = texte)
    }

    fun sansPrenoms(l: work.igor.commun.meteo.MomentListe) = l.copy(cases = l.cases.map(::sansPrenom))

    /** Ce que le widget montre : avec le verrou d'Igor, aucun prénom. */
    fun affichees(l: work.igor.commun.meteo.MomentListe?, verrou: Boolean) = if (verrou) l?.let(::sansPrenoms) else l
}

/** La couleur du titre d'une case. */
enum class TonCouleur {
    TEXTE, VERT, VIOLET, CYAN, AMBRE, ORANGE;

    companion object {
        fun de(c: CaseMoment): TonCouleur = when (c.ton) {
            TonCase.ALERTE -> ORANGE
            TonCase.SAVOIR -> AMBRE
            TonCase.LOISIRS -> CYAN
            TonCase.CALME -> when (c.type) {
                TypeCase.MESSAGES -> VIOLET
                TypeCase.MAISON -> VERT
                else -> TEXTE
            }
        }
    }
}

/** Les mots de la bande météo (le dessin est dans DessinsWidget). */
object BandeMeteo {
    const val PLUIE_MM = 0.1

    fun temperature(m: MeteoMoment): String? = m.t?.let { "${it.roundToInt()}°" }

    fun alerte(m: MeteoMoment) = m.vigilance != null

    fun lieu(m: MeteoMoment) = if (m.lieu == LieuMeteoMoment.ICI) "Ici" else "Maison"

    /** « Ici · pluie 13 h – 15 h », « Maison · Couvert », « Ici · sec » ; en vigilance, le vent (s'il est connu). */
    fun titre(m: MeteoMoment): String {
        val lieu = lieu(m)
        val pluie = m.heures.filter { it.pluie >= PLUIE_MM }
        val detail = when {
            alerte(m) && m.vent != null -> "vent ${m.vent!!.roundToInt()} km/h"
            pluie.isNotEmpty() -> if (pluie.size == 1) "pluie vers ${pluie[0].h} h" else "pluie ${pluie.first().h} h – ${pluie.last().h} h"
            m.condition != null -> m.condition!!
            else -> "sec"
        }
        return "$lieu · $detail"
    }
}

/** La frise de la bande météo (croquis 138) : l'heure en cours puis une toutes les deux heures, six au plus. */
object FriseMeteo {
    fun <T> moments(h: List<T>): List<T> = h.filterIndexed { i, _ -> i % 2 == 0 }.take(6)

    /** La hauteur (dp) du bloc d'un moment : l'heure, le ciel et la température, la barre de pluie. */
    const val BLOC = 40f

    /** Le facteur unique qui grossit le bloc dans [hauteur] dp : 0,9 à 1,4 (rien n'est étiré, tout grossit pareil). */
    fun facteur(hauteur: Float): Float = (hauteur / BLOC).coerceIn(0.9f, 1.4f)

    /** Ce que la case « Maint. » dépasse du bloc, en haut comme en bas (dp). */
    const val DEBORD = 3f

    /**
     * L'air (dp) ajouté entre les lignes du bloc quand la bande est plus haute que le bloc grossi au maximum : la frise
     * occupe alors toute la [hauteur] de sa zone (moins le débord de la case « Maint. »), au lieu de laisser un vide
     * au-dessus et au-dessous. Zéro tant que le bloc remplit sa zone ; jamais plus de la moitié du bloc.
     */
    fun air(hauteur: Float, k: Float): Float = (hauteur - 2 * DEBORD - BLOC * k).coerceIn(0f, BLOC * k * 0.5f)
}

/** Les hauteurs (dp) de la bande météo et de la bande Bourse ; 0 pour une bande absente. */
data class HauteursBandes(val meteo: Float, val bourse: Float)

/**
 * La place libre du widget vivant (décision du 16 décembre) : la phrase entière et les cases d'abord (DispositionVivant),
 * puis ce qui reste en bas se partage moitié-moitié entre la météo (au plus une fois et demie sa base) et la bourse
 * (jusqu'à sa borne) ; au-delà, la place reste vide en bas. Chaque bande est dessinée à sa vraie hauteur.
 */
object PlaceLibre {
    const val METEO = 76f
    const val BOURSE = 56f
    const val BOURSE_MAX = 90f

    fun de(libre: Float, meteo: Boolean, bourse: Boolean): HauteursBandes {
        val l = libre.coerceAtLeast(0f)
        val partMeteo = if (!meteo) 0f else minOf(if (bourse) l / 2 else l, METEO * 0.5f)
        val partBourse = if (!bourse) 0f else minOf(l - partMeteo, BOURSE_MAX - BOURSE)
        return HauteursBandes(if (meteo) METEO + partMeteo else 0f, if (bourse) BOURSE + partBourse else 0f)
    }
}

object EnTeteVivant {
    fun heure(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

    /** « Igor · 07:42 », ou hors ligne « Igor · dernier relevé 07:12 ». */
    fun texte(maintenant: Long, horsLigne: Boolean, releve: Long?, zone: ZoneId): String =
        if (horsLigne && releve != null && releve > 0) "Igor · dernier relevé ${heure(releve, zone)}" else "Igor · ${heure(maintenant, zone)}"
}

/** Ce qui tient dans la hauteur du widget : les lignes de la phrase, la bande météo, les rangées de cases. */
data class DispositionVivant(val lignesPhrase: Int, val bande: Boolean, val rangees: Int) {
    companion object {
        const val CADRE = 24f
        const val ENTETE = 28f
        const val LIGNE = 21f
        const val BANDE = 84f
        const val RANGEE = 72f

        fun de(hauteur: Float, avecBande: Boolean): DispositionVivant {
            fun place(lignes: Int, bande: Boolean, rangees: Int) =
                CADRE + ENTETE + lignes * LIGNE + 6f + (if (bande) BANDE else 0f) + rangees * RANGEE <= hauteur
            // La météo d'ici est toujours là tant qu'elle tient (croquis 99 B) ; sinon la phrase et les cases.
            val essais = if (avecBande) listOf(DispositionVivant(3, true, 2), DispositionVivant(2, true, 2), DispositionVivant(2, true, 1), DispositionVivant(2, false, 1))
            else listOf(DispositionVivant(3, false, 2), DispositionVivant(2, false, 2), DispositionVivant(2, false, 1))
            return essais.firstOrNull { place(it.lignesPhrase, it.bande, it.rangees) } ?: DispositionVivant(2, false, 0)
        }

        /**
         * Les lignes que la phrase peut prendre (12 décembre : plus de « … » quand la place est là) : la hauteur moins le
         * cadre, l'en-tête, la bande et les rangées vraiment montrées ; deux au moins, huit au plus.
         */
        fun lignesPossibles(hauteur: Float, bande: Boolean, rangees: Int, alerte: Boolean = false, ligne: Float = LIGNE): Int {
            val reste = hauteur - CADRE - ENTETE - 6f - (if (bande) BANDE else 0f) - rangees * RANGEE - (if (alerte) 4f else 0f)
            return (reste / ligne).toInt().coerceIn(2, 8)
        }

        /** Les tailles essayées pour que la phrase tienne entière : 17, puis 15, puis 13,5. */
        val TAILLES = listOf(17f, 15f, 13.5f)

        /** Sans case ni bourse sous la phrase (19 décembre : pas de vide), elle peut grossir jusqu'à 24. */
        val TAILLES_SEULE = listOf(24f, 21f, 19f) + TAILLES

        /**
         * Comment la phrase tient entière (12 décembre : plus de « … ») : la plus grande taille où elle tient avec la
         * bande, sinon sans la bande ; [lignesA] dit combien de lignes elle prend à une taille. Rien ne tient : la plus
         * petite taille, sans la bande, coupée aux lignes possibles.
         */
        fun placePhrase(hauteur: Float, bande: Boolean, rangees: Int, alerte: Boolean, tailles: List<Float> = TAILLES, lignesA: (Float) -> Int): PlacePhrase {
            for (avec in if (bande) listOf(true, false) else listOf(false)) for (t in tailles) {
                val n = lignesA(t)
                if (n <= lignesPossibles(hauteur, avec, rangees, alerte, t * 1.3f)) return PlacePhrase(t, n, avec)
            }
            val t = TAILLES.last()
            return PlacePhrase(t, lignesPossibles(hauteur, false, rangees, alerte, t * 1.3f), false)
        }
    }
}

/** La taille de la phrase, ses lignes, et si la bande météo reste. */
data class PlacePhrase(val taille: Float, val lignes: Int, val bande: Boolean)

/** Le plan du bas du widget vivant : les rangées de cases et la hauteur (dp) de chaque section, dans l'ordre affiché. */
data class PlanVivant(val rangees: List<List<CaseMoment>>, val meteo: Float, val bourse: Float, val rangee: List<Float>) {
    /** Les hauteurs des sections présentes : météo, bourse, puis chaque rangée. */
    val sections: List<Float> get() = listOfNotNull(meteo.takeIf { it > 0f }, bourse.takeIf { it > 0f }) + rangee
}

/**
 * La répartition du bas du widget vivant (19 décembre : « jamais de vide, aucune section plus grosse que les autres ;
 * vigilance et message peuvent prendre une ligne entière ») : chaque case a sa ligne entière quand la place le permet,
 * sinon deux par ligne ; puis toute la place libre est partagée pour que les sections aient la même hauteur (aucune
 * ne descend sous sa base). Chaque section est précédée d'un espace de [ECART].
 */
object RepartitionVivant {
    const val METEO = PlaceLibre.METEO
    const val BOURSE = PlaceLibre.BOURSE
    const val CASE = 64f
    const val ECART = 8f

    fun de(libre: Float, meteo: Boolean, bourse: Boolean, cases: List<CaseMoment>): PlanVivant {
        val bandes = (if (meteo) METEO + ECART else 0f) + (if (bourse) BOURSE + ECART else 0f)
        val pourCases = libre - bandes
        val rangees = if (cases.isNotEmpty() && cases.size * (CASE + ECART) <= pourCases) seules(cases)
        else GrilleCases.rangees(cases, (pourCases / (CASE + ECART)).toInt().coerceAtMost(cases.size))
        val bases = listOfNotNull(METEO.takeIf { meteo }, BOURSE.takeIf { bourse }) + rangees.map { CASE }
        val h = egalise(libre - bases.size * ECART, bases)
        var i = 0
        val m = if (meteo) h[i++] else 0f
        val b = if (bourse) h[i++] else 0f
        return PlanVivant(rangees, m, b, h.drop(i))
    }

    /** Une case par ligne, la large à sa place dans l'ordre du site. */
    private fun seules(cases: List<CaseMoment>) = cases.map { listOf(it) }

    /**
     * Le partage de [place] : une même hauteur T pour tous, sans descendre sous sa base (max(base, T)), de façon que
     * la somme fasse [place] ; trop peu de place : les bases.
     */
    fun egalise(place: Float, bases: List<Float>): List<Float> {
        if (bases.isEmpty() || place <= bases.sum()) return bases
        var bas = 0f
        var haut = place
        repeat(40) {
            val t = (bas + haut) / 2
            if (bases.sumOf { maxOf(it, t).toDouble() } > place) haut = t else bas = t
        }
        return bases.map { maxOf(it, bas) }
    }

    /** Les lignes du texte d'une case à sa hauteur : 2 à 64 dp, une de plus par 20 dp, 4 au plus. */
    fun lignesTexte(hauteur: Float): Int = (2 + ((hauteur - CASE) / 20f).toInt()).coerceIn(2, 4)
}

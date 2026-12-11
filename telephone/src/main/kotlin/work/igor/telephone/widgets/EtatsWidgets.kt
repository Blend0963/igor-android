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

object EnTeteVivant {
    fun heure(t: Long, zone: ZoneId) = Instant.ofEpochMilli(t).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

    /** « Igor · 07:42 », ou hors ligne « Igor · dernier relevé 07:12 ». */
    fun texte(maintenant: Long, horsLigne: Boolean, releve: Long?, zone: ZoneId): String =
        if (horsLigne && releve != null && releve > 0) "Igor · dernier relevé ${heure(releve, zone)}" else "Igor · ${heure(maintenant, zone)}"

    /** La couleur de la batterie : verte en charge, ambre à 25 % et moins, sinon discrète (null). */
    fun batterie(niveau: Int, enCharge: Boolean): TonOeil? = when {
        enCharge -> TonOeil.VERT
        niveau <= 25 -> TonOeil.AMBRE
        else -> null
    }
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
    }
}

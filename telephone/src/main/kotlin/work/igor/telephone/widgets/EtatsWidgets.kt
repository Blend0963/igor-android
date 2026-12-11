package work.igor.telephone.widgets

import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.Dashboard
import work.igor.commun.EntityState
import work.igor.commun.Tile
import work.igor.commun.meteo.Moment
import work.igor.commun.meteo.MomentListe
import work.igor.commun.meteo.Moments
import work.igor.commun.meteo.NiveauMoment
import java.time.LocalDateTime

/*
 * Ce que montrent les widgets d'Igor (conception « météo et widgets », § 5 ; croquis 97 et 98), selon leur taille et
 * leurs données. Pur (essayé dans WidgetsMeteoTest) ; le dessin est dans les fichiers des widgets.
 */

/** La météo grandit sans changer de nature : 2×1, 2×2, 4×2, 4×3. */
enum class FormeMeteo { BANDE, CARRE, LARGE, GRAND }

object FormesWidgets {
    fun meteo(largeur: Float, hauteur: Float): FormeMeteo = when {
        hauteur < 120f -> FormeMeteo.BANDE
        largeur < 250f -> FormeMeteo.CARRE
        hauteur < 220f -> FormeMeteo.LARGE
        else -> FormeMeteo.GRAND
    }

    /** Le widget vivant de 3 cellules de haut et plus montre aussi « Aussi : » ; plus bas, la phrase et ses boutons. */
    fun vivantComplet(largeur: Float, hauteur: Float) = hauteur >= 220f

    /** La maison : une rangée de quatre tuiles en 4×2, deux rangées de deux en 4×3. */
    fun rangeesMaison(hauteur: Float) = if (hauteur >= 220f) 2 else 1
}

/** La couleur de l'œil du widget vivant (croquis 98). */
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

/** Ce que le widget vivant affiche : le moment en tête, deux autres au plus, ou la phrase du vide. */
data class VivantAffiche(val tete: Moment?, val aussi: List<Moment>, val vide: String) {
    companion object {
        const val AGENDA_MASQUE = "Un rendez-vous dans les prochaines heures."
        const val JOURNEE_MASQUEE = "Rien de spécial pour l'instant."

        /**
         * [loisirs] : le widget « loisirs et homelab ». [verrou] : le verrou d'Igor est choisi ; le widget se lit sans le
         * lever, donc l'agenda et la journée (qui citent un rendez-vous) n'y disent plus de titre, comme le widget agenda.
         */
        fun de(l: MomentListe?, loisirs: Boolean, verrou: Boolean): VivantAffiche {
            val liste = (l?.let { if (loisirs) Moments.loisirsEtHomelab(it) else it }?.liste ?: emptyList()).map { if (verrou) masque(it) else it }
            return VivantAffiche(liste.firstOrNull(), liste.drop(1).take(2), if (loisirs) "Rien en cours" else JOURNEE_MASQUEE)
        }

        private fun masque(m: Moment): Moment = when {
            m.sujet == "agenda" -> m.copy(phrase = AGENDA_MASQUE, mot = null)
            m.niveau == NiveauMoment.JOURNEE -> m.copy(phrase = JOURNEE_MASQUEE, mot = null)
            else -> m
        }
    }
}

/** Une tuile du widget Maison : [ouvreAppli] pour le portail, la serrure et l'alarme (jamais un geste depuis l'écran d'accueil). */
data class TuileWidget(val tile: Tile, val ouvreAppli: Boolean)

data class EtatMaisonWidget(val dashboard: Dashboard, val tuiles: List<TuileWidget>) {
    companion object {
        private val PORTES = setOf("gate", "garage", "door")

        fun de(states: List<EntityState>, maintenant: LocalDateTime): EtatMaisonWidget {
            val d = Dashboard.of(states, maintenant)
            val parId = states.associateBy { it.entityId }
            return EtatMaisonWidget(d, d.tiles.take(4).map { t -> TuileWidget(t, parId[t.entityId]?.let(::ouvreAppli) ?: true) })
        }

        /** Ce que dit l'identifiant d'un volet qui est en fait un portail (sans classe d'appareil). */
        private val NOMS_PORTES = listOf("portail", "portillon", "barriere", "gate", "garage")

        /** Les seuls gestes d'un widget, par domaine. */
        private val GESTES = mapOf(
            "light" to setOf("light.toggle"),
            "fan" to setOf("fan.toggle"),
            "cover" to setOf("cover.open_cover", "cover.close_cover"),
        )

        fun ouvreAppli(s: EntityState): Boolean = when (s.domain) {
            "lock", "alarm_control_panel" -> true
            "cover" -> (s.attributes["device_class"] as? JsonPrimitive)?.content in PORTES || NOMS_PORTES.any { it in s.entityId }
            else -> s.domain !in GESTES
        }

        /** Un geste permis depuis l'écran d'accueil : l'entité connue, pas un portail ni une serrure, le service de son domaine. */
        fun gestePermis(s: EntityState?, service: String): Boolean =
            s != null && !ouvreAppli(s) && service in GESTES[s.domain].orEmpty()
    }
}

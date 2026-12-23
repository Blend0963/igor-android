package work.igor.commun.theme

import kotlinx.serialization.json.JsonPrimitive
import work.igor.commun.EntityState

/**
 * Les lueurs du fond (croquis 177, validé le 23 décembre 2026) : « pas d'information, pas de lueur ». Ici, la règle
 * seule, sans dessin : ce que la maison ou la route veulent voir derrière l'écran. Les fondus sont l'affaire de l'écran.
 *
 * - En haut, l'ambre : des lampes sont allumées (trois paliers : 1, 2 à 4, 5 et plus) ; rien si tout est éteint.
 * - En bas : le violet si de la musique joue, sinon la sarcelle si un ventilateur tourne, sinon rien.
 * - Une alerte en cours (alarme déclenchée, fumée, fuite) prend le haut ET le bas, en rouge, devant tout le reste.
 * - Sans la maison (plus de connexion, appareil refusé) : rien. Mieux vaut un fond nu qu'une lueur qui ment.
 */
object LueursFond {
    /** Une couleur de lueur ; [argb] sans transparence, la force est donnée à part. */
    enum class Teinte(val argb: Long) { AMBRE(0xFFB9762AL), VIOLET(0xFF6B4BB8L), SARCELLE(0xFF1D7F8FL), ROUGE(0xFFE5323BL) }

    /** Une lueur voulue : sa [teinte], sa [force] (l'opacité au cœur), et [vive] pour une alerte (elle arrive en 0,6 s). */
    data class Voulue(val teinte: Teinte, val force: Float, val vive: Boolean = false)

    /** Les deux lueurs voulues ; null : rien à cet endroit. */
    data class Voulues(val haut: Voulue? = null, val bas: Voulue? = null) {
        companion object { val AUCUNE = Voulues() }
    }

    /** Tout ce qui apparaît, change ou disparaît : 2 s. L'arrivée d'une alerte : 0,6 s (son départ : 2 s). */
    const val FONDU_MS = 2_000
    const val ALERTE_MS = 600

    /** Les trois paliers des lampes : « un peu, moyen, beaucoup ». On ne compte pas les lampes dans une lueur. */
    const val LAMPES_PEU = 0.22f
    const val LAMPES_MOYEN = 0.32f
    const val LAMPES_BEAUCOUP = 0.42f
    const val MUSIQUE = 0.50f
    const val VENTILATEUR = 0.50f
    const val ALERTE_HAUT = 0.40f
    const val ALERTE_BAS = 0.34f

    /** La durée du fondu vers [cible] (null : la lueur s'éteint). */
    fun dureeMs(cible: Voulue?): Int = if (cible?.vive == true) ALERTE_MS else FONDU_MS

    fun forceLampes(allumees: Int): Float? = when {
        allumees <= 0 -> null
        allumees == 1 -> LAMPES_PEU
        allumees <= 4 -> LAMPES_MOYEN
        else -> LAMPES_BEAUCOUP
    }

    /** La règle, sur des faits. [enDirect] faux : l'application ne reçoit plus la maison. */
    fun maison(enDirect: Boolean, lampes: Int, musique: Boolean, ventilateur: Boolean, alerte: Boolean): Voulues = when {
        !enDirect -> Voulues.AUCUNE
        alerte -> Voulues(Voulue(Teinte.ROUGE, ALERTE_HAUT, vive = true), Voulue(Teinte.ROUGE, ALERTE_BAS, vive = true))
        else -> Voulues(
            forceLampes(lampes)?.let { Voulue(Teinte.AMBRE, it) },
            when {
                musique -> Voulue(Teinte.VIOLET, MUSIQUE)
                ventilateur -> Voulue(Teinte.SARCELLE, VENTILATEUR)
                else -> null
            },
        )
    }

    /** Les dangers qui allument le rouge : ceux de la légende (fumée, fuite), pas un « problème » quelconque. */
    private val DANGERS = setOf("smoke", "moisture")

    /** La même règle, lue dans les états que l'application reçoit déjà pour ses tuiles (rien de plus n'est demandé). */
    fun maison(etats: Collection<EntityState>, enDirect: Boolean): Voulues = maison(
        enDirect,
        lampes = etats.count { it.domain == "light" && it.state == "on" },
        musique = etats.any { it.domain == "media_player" && it.state == "playing" },
        ventilateur = etats.any { it.domain == "fan" && it.state == "on" },
        alerte = etats.any { (it.domain == "alarm_control_panel" && it.state == "triggered") ||
            (it.domain == "binary_sensor" && it.state == "on" && (it.attributes["device_class"] as? JsonPrimitive)?.content in DANGERS) },
    )

    /** La force des lueurs de l'autoradio (croquis 177, planche D), derrière la colonne du guidage et derrière la vitesse. */
    const val ROUTE_SIMPLE = 0.62f
    const val ROUTE_ETAPE = 0.60f
    const val ROUTE_DEGRADE = 0.56f
    const val RADAR = 0.42f

    /**
     * L'autoradio : UNE lueur derrière la colonne du guidage, de la couleur que porte déjà la flèche (rien sans trajet,
     * sarcelle en guidage simple, violet tant qu'une étape reste, ambre en guidage dégradé), en bas ; et le rouge derrière
     * la vitesse à l'approche d'un radar, en haut : il s'ajoute, il ne remplace pas.
     */
    fun route(guide: Boolean, etape: Boolean, degrade: Boolean, radar: Boolean): Voulues = Voulues(
        haut = if (radar) Voulue(Teinte.ROUGE, RADAR, vive = true) else null,
        bas = when {
            !guide -> null
            degrade -> Voulue(Teinte.AMBRE, ROUTE_DEGRADE)
            etape -> Voulue(Teinte.VIOLET, ROUTE_ETAPE)
            else -> Voulue(Teinte.SARCELLE, ROUTE_SIMPLE)
        },
    )

    /** Igor Sport : la couleur de la discipline choisie ou de la séance en cours, en haut ; rien sinon. */
    const val SPORT = 0.36f
}

package work.igor.commun.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Le thème « verre fumé » d'Igor (croquis 171, 172 et 173, validés le 22 déc.) : LA source des couleurs de l'interface,
 * en ARGB, sans Compose. Téléphone, tablette, autoradio, Explorer et Igor Sport s'y branchent par `theme-ecrans`.
 *
 * Les règles :
 *   - trois niveaux de texte : [TEXTE], [PALE], [SOURD] ;
 *   - la couleur dit un état, jamais un décor : rouge = Igor et le danger, ambre = actif ou à surveiller, vert = bon,
 *     bleu = la pluie et le froid, sarcelle = la trace, violet = le guidage et le son ;
 *   - une carte est du verre : un dégradé de [VERRE_HAUT] à [VERRE_BAS], un liseré [LISERE], un reflet en haut ;
 *   - une flèche ou un chevron n'est jamais au troisième niveau ([FLECHE_REPOS]) ; la route non prise est un gris
 *     opaque ([ROUTE_NON_PRISE]), un seul trait continu sous la flèche.
 * Les couleurs réglementaires ou de marque (panneaux, cartouches de route, lignes de transport) n'en font pas partie.
 */
object ThemeIgor {
    const val TEXTE = 0xFFECE7DEL
    const val PALE = 0xFF9A948AL
    const val SOURD = 0xFF6F6A62L

    const val ROUGE = 0xFFE5323BL
    const val AMBRE = 0xFFE2A94AL
    const val VERT = 0xFF7FC79AL
    const val BLEU = 0xFF62B6EAL
    const val SARCELLE = 0xFF4FC8BDL
    const val VIOLET = 0xFFB79CF0L
    /** Le rouge clair d'un texte de danger sur le verre (le rouge plein ne s'y lit pas assez). */
    const val ROUGE_CLAIR = 0xFFFF6B73L
    /** L'orange des alertes et de la vigilance : un signal, gardé tel quel. */
    const val ORANGE = 0xFFE8833AL

    /** Le fond d'un écran : un dégradé du haut vers le bas, en trois arrêts (0, 38 % et 100 %). */
    const val FOND_HAUT = 0xFF242B35L
    const val FOND_MILIEU = 0xFF191C20L
    const val FOND_BAS = 0xFF111214L
    /** Le fond de l'autoradio, un peu plus sombre (0, 45 % et 100 %). */
    const val FOND_AUTO_HAUT = 0xFF1B2027L
    const val FOND_AUTO_MILIEU = 0xFF141619L
    const val FOND_AUTO_BAS = 0xFF0E0F10L

    /** La matière d'une carte, sous son voile. */
    const val CARTE = 0xFF1A1B1CL
    /** Le verre : le voile blanc de 6,5 % en haut et de 2,2 % en bas, posé sur [CARTE] (valeurs opaques). */
    val VERRE_HAUT: Long = melange(0xFFFFFFFFL, CARTE, 0.065)
    val VERRE_BAS: Long = melange(0xFFFFFFFFL, CARTE, 0.022)
    /** Le liseré d'une carte (blanc à 7,5 %) et son reflet du haut (blanc à 7 %). */
    const val LISERE = 0x13FFFFFFL
    const val REFLET = 0x12FFFFFFL
    /** L'encre sombre posée sur un aplat de couleur (bouton ambre, case violette, pastille ivoire). */
    const val ENCRE = 0xFF17140FL
    /** Le voile qui assombrit l'écran derrière une feuille. */
    const val VOILE = 0xB80B0C0EL

    const val FLECHE_REPOS = PALE
    const val ROUTE_NON_PRISE = 0xFF827C74L

    /** [part] de [a] sur [b] (0 = b, 1 = a), couleurs opaques. */
    fun melange(a: Long, b: Long, part: Double): Long {
        val p = min(1.0, max(0.0, part))
        fun canal(d: Int) = (((a shr d) and 0xFF) * p + ((b shr d) and 0xFF) * (1 - p)).roundToLong()
        return (0xFFL shl 24) or (canal(16) shl 16) or (canal(8) shl 8) or canal(0)
    }

    /** Le fond d'une tuile allumée de la couleur [c], là où il est le plus teinté (30 % de couleur sur [CARTE]). */
    fun allume(c: Long): Long = melange(c, CARTE, 0.30)

    /** Le rapport de contraste WCAG de deux couleurs opaques (de 1 à 21). */
    fun contraste(a: Long, b: Long): Double {
        val la = luminance(a); val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun luminance(c: Long): Double {
        fun lin(v: Long): Double { val s = v / 255.0; return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * lin((c shr 16) and 0xFF) + 0.7152 * lin((c shr 8) and 0xFF) + 0.0722 * lin(c and 0xFF)
    }
}

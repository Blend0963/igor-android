package work.igor.commun.theme

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Le thème « verre et relief » d'Igor (croquis 175, retenu le 22 déc. ; pictogrammes du 173 ; gris neutre du 182, B, retenu le 23 déc.) : LA source des couleurs de l'interface,
 * en ARGB, sans Compose. Téléphone, tablette, autoradio, Explorer et Igor Sport s'y branchent par `theme-ecrans`.
 *
 * Les règles :
 *   - trois niveaux de texte : [TEXTE], [PALE], [SOURD] ;
 *   - la couleur dit un état, jamais un décor : rouge = Igor et le danger, ambre = actif ou à surveiller, vert = bon,
 *     bleu = la pluie et le froid, sarcelle = la trace, violet = le guidage et le son ;
 *   - la matière est un gris NEUTRE (rouge = vert = bleu), hors Igor Sport, bleu nuit ;
 *   - une seule matière mate ([MATIERE]) : ce qui est au repos en SORT (relief, de [BOSSE_HAUT] à [BOSSE_BAS], deux ombres),
 *     ce qui se règle ou se remplit s'y ENFONCE ([CREUX]), ce qui est allumé devient du VERRE teinté ([verreAllume]) ;
 *   - une flèche ou un chevron n'est jamais au troisième niveau ([FLECHE_REPOS]) ; la route non prise est un gris
 *     opaque ([ROUTE_NON_PRISE]), un seul trait continu sous la flèche.
 * Les couleurs réglementaires ou de marque (panneaux, cartouches de route, lignes de transport) n'en font pas partie.
 */
object ThemeIgor {
    const val TEXTE = 0xFFECE7DEL
    const val PALE = 0xFFA29C92L
    const val SOURD = 0xFF767168L

    const val ROUGE = 0xFFE5323BL
    const val AMBRE = 0xFFE2A94AL
    const val VERT = 0xFF7FC79AL
    const val BLEU = 0xFF62B6EAL
    const val SARCELLE = 0xFF4FC8BDL
    const val VIOLET = 0xFFB79CF0L
    /** Le rouge clair d'un texte de danger sur le verre (le rouge plein ne s'y lit pas assez). */
    const val ROUGE_CLAIR = 0xFFFF6B73L
    /** L'orange des alertes et de la vigilance : un signal, gardé tel quel. */
    const val ORANGE = 0xFFFF6B2CL

    /** La matière : le fond uni de tous les écrans, d'où sortent les reliefs. Celle d'Igor Sport est bleu nuit. */
    const val MATIERE = 0xFF202020L
    const val SPORT_MATIERE = 0xFF182033L
    /** Le relief : un dégradé en biais, du coin haut gauche (éclairé) au coin bas droit. */
    const val BOSSE_HAUT = 0xFF343434L
    const val BOSSE_BAS = 0xFF292929L
    const val SPORT_BOSSE_HAUT = 0xFF1E2940L
    const val SPORT_BOSSE_BAS = 0xFF141B2CL
    /** Le creux : le fond d'une gorge (jauge, interrupteur, sélecteur). */
    const val CREUX = 0xFF171717L
    const val SPORT_CREUX = 0xFF131A2AL
    /** Les deux ombres du relief : la sombre (bas droite) et la claire (haut gauche). */
    const val OMBRE = 0x85000000L
    const val LUMIERE = 0x0EFFFFFFL
    const val SPORT_LUMIERE = 0x17AAC3FFL
    /** La plaque du verre allumé, sous sa teinte, et les deux lueurs posées derrière les écrans. */
    const val PLAQUE = 0xFF353535L
    /** Le fond opaque d'une feuille ou d'une boîte posée devant l'écran, du haut vers le bas. */
    const val FEUILLE_HAUT = 0xFF282828L
    const val FEUILLE_BAS = 0xFF181818L
    /** Le dessous sombre d'une plaque teintée d'un halo (bouton allumé, encart). */
    const val SOMBRE = 0xFF1B1B1BL
    /** L'intérieur d'un petit rond posé sur un rail (frise, vignettes, lignes de transport). */
    const val JETON = 0xFF1F1F1FL
    const val LUEUR_CHAUDE = 0x57B9762AL
    const val LUEUR_FROIDE = 0x5C1D7F8FL
    const val LUEUR_AUTO = 0x4D6B4BB8L
    const val LUEUR_SPORT_CHAUDE = 0x42FF6B2CL
    const val LUEUR_SPORT_FROIDE = 0x573C78DCL

    /** Anciens noms, gardés pour les écrans : le fond est désormais uni, la carte est un relief. */
    const val FOND_HAUT = MATIERE
    const val FOND_MILIEU = MATIERE
    const val FOND_BAS = MATIERE
    const val FOND_AUTO_HAUT = MATIERE
    const val FOND_AUTO_MILIEU = MATIERE
    const val FOND_AUTO_BAS = MATIERE
    const val CARTE = 0xFF272727L
    const val VERRE_HAUT = BOSSE_HAUT
    const val VERRE_BAS = BOSSE_BAS
    /** Un filet de séparation (blanc à 7,5 %) et le reflet du haut d'une plaque de verre (blanc à 26 %). */
    const val LISERE = 0x13FFFFFFL
    const val REFLET = 0x42FFFFFFL
    /** L'encre sombre posée sur un aplat de couleur (bouton ambre, case violette, pastille ivoire). */
    const val ENCRE = 0xFF17140FL
    /** Le voile qui assombrit l'écran derrière une feuille. */
    const val VOILE = 0xB80C0C0CL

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

    /** Le fond d'une plaque de verre allumée de la couleur [c], là où il est le plus teinté (34 % de couleur sur [PLAQUE]). */
    fun verreAllume(c: Long): Long = melange(c, PLAQUE, 0.34)

    /** Les [n] paliers d'une ombre dessinée sans flou : la part (de 0 à 1) de l'étalement de chacun, du plus proche au plus loin. */
    fun paliers(n: Int): List<Double> = List(n) { (it + 0.5) / n }

    /**
     * Les [n] paliers d'un flou dessiné sans flou : la position de chacun, en écarts-types (l'écart-type vaut la moitié du
     * flou CSS), tirée d'une cloche de Gauss. Des rectangles posés à ces positions, de même poids, rendent le fondu d'une
     * ombre floue, avec sa traîne.
     */
    fun paliersCloche(n: Int): List<Double> = List(n) { quantile((it + 0.5) / n) }

    /**
     * Le nombre de paliers d'une ombre dessinée sans flou : un par pixel de flou (de 7 à 48), mais jamais tant que la
     * part de chacun tombe sous 2/255 d'opacité, qu'un écran 8 bits arrondit à rien (la lumière du relief, à 5,5 %).
     */
    fun nombreDePaliers(flouPx: Float, alpha: Double): Int =
        min(flouPx.toInt().coerceIn(7, 48), max(3, Math.round(alpha * 255 / 2).toInt()))

    /** Le quantile de la loi normale (Abramowitz et Stegun 26.2.23, précis à 0,0005). */
    private fun quantile(p: Double): Double {
        if (p == 0.5) return 0.0
        val q = if (p < 0.5) p else 1 - p
        val t = kotlin.math.sqrt(-2 * kotlin.math.ln(q))
        val x = t - (2.515517 + 0.802853 * t + 0.010328 * t * t) / (1 + 1.432788 * t + 0.189269 * t * t + 0.001308 * t * t * t)
        return if (p < 0.5) -x else x
    }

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

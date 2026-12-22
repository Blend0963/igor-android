package work.igor.commun.guidage

import work.igor.commun.theme.ThemeIgor
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/*
 * Les flèches de manœuvre et les voies du guidage (croquis 78, finition du croquis 85, variante A) : une seule famille,
 * dessinée par Igor, la même sur l'autoradio, le téléphone et le site (cards/src/shared/fleches.js en est la copie en
 * SVG : changer l'un, c'est changer l'autre). Pur Kotlin : les dessins sont des DONNÉES (tracés SVG dans une grille),
 * l'écran les peint.
 *
 * La règle :
 *   - Une flèche = UNE seule forme fermée (le trait et la tête, voir FormePleine), remplie d'une couleur opaque ; le
 *     liseré (couleur de la tuile) est le contour de cette même forme. Rien ne se superpose, rien n'est transparent.
 *   - Manœuvre : grille 48 × 48. Chemin : trait 6,5, tête 13 de long et 19 de large, liseré de 3 (1,5 dehors). Route
 *     quittée : trait 3,5 (#57524B). « À gauche » = miroir exact de « à droite » ; demi-tour par la gauche.
 *   - Rond-point (croquis 125, Ra) : un petit anneau de rayon 7,5 poussé à l'opposé de la sortie, de petites branches
 *     grises, entrée par le bas, rotation dans le sens inverse des aiguilles d'une montre, sortie à son angle réel ;
 *     le chemin a le trait et la tête des virages (6,5 ; 13 × 19), raccourci tant que la tête toucherait le bord ou
 *     la pastille. Le numéro de la sortie dans une pastille au coin haut opposé à la sortie (hors de la grille),
 *     jamais sous le trait. Au demi-tour, l'entrée et la sortie sont écartées.
 *   - Péage (croquis 125, Pb) : la flèche tout droit et une pastille « € », la même que celle du rond-point.
 *   - Sortie et insertion (croquis 125, versions simples) : deux bords gris fins, sans pointillé.
 *   - Deux niveaux : ≥ 28 dp le dessin complet ; < 28 dp le chemin seul en trait 8 (le rond-point garde son anneau
 *     et sa pastille, agrandie ; le péage sa pastille).
 *   - Voie : grille 32 × 36, pied commun en (16, 35) (demi-tour en (21, 35)), trait 4,4, tête 8 × 14 ; les virages
 *     ont un vrai bras horizontal.
 *   - Barre des voies : case w = clamp(L / n, 20, 40), hauteur 1,2 w (40 × 48 dp) ; trop de voies : les conseillées et
 *     une voisine de chaque côté, le reste en compteurs « ‹ n » / « n › ». Rien n'est jamais coupé, jusqu'à 12 voies.
 */

/** Les pictogrammes de manœuvre de la trame (liste fermée), et ceux d'avant le croquis 78, toujours lus. */
object Pictos {
    const val TOUT_DROIT = "tout-droit"
    const val LEGER_GAUCHE = "leger-gauche"
    const val LEGER_DROITE = "leger-droite"
    const val TOURNER_GAUCHE = "tourner-gauche"
    const val TOURNER_DROITE = "tourner-droite"
    const val FORT_GAUCHE = "fort-gauche"
    const val FORT_DROITE = "fort-droite"
    const val DEMI_TOUR = "demi-tour"
    const val SORTIE_GAUCHE = "sortie-gauche"
    const val SORTIE_DROITE = "sortie-droite"
    /** La bretelle d'entrée qui arrive par la gauche (on s'insère vers la droite). */
    const val INSERTION_GAUCHE = "insertion-gauche"
    /** La bretelle d'entrée qui arrive par la droite (on s'insère vers la gauche) : le cas ordinaire. */
    const val INSERTION_DROITE = "insertion-droite"
    const val FOURCHE_GAUCHE = "fourche-gauche"
    const val FOURCHE_DROITE = "fourche-droite"
    const val FIN_DE_VOIE = "fin-de-voie"
    const val DEPART = "depart"
    const val ARRIVEE = "arrivee"
    const val ARRIVEE_GAUCHE = "arrivee-gauche"
    const val ARRIVEE_DROITE = "arrivee-droite"
    const val ETAPE = "etape"
    const val PEAGE = "peage"
    const val FERRY = "ferry"
    /** Le rond-point : son rang (`virage.rang`) et l'angle de sa sortie (`virage.angle`) disent le dessin. */
    const val ROND_POINT = "rond-point"

    /** Les noms d'aujourd'hui, dans l'ordre du catalogue. */
    val NOUVEAUX: List<String> = listOf(
        TOUT_DROIT, LEGER_GAUCHE, LEGER_DROITE, TOURNER_GAUCHE, TOURNER_DROITE, FORT_GAUCHE, FORT_DROITE, DEMI_TOUR,
        SORTIE_GAUCHE, SORTIE_DROITE, INSERTION_GAUCHE, INSERTION_DROITE, FOURCHE_GAUCHE, FOURCHE_DROITE, FIN_DE_VOIE,
        DEPART, ARRIVEE, ARRIVEE_GAUCHE, ARRIVEE_DROITE, ETAPE, PEAGE, FERRY, ROND_POINT,
    )

    /** Les noms d'avant (Material Design Icons), encore lus pour un téléphone ou un autoradio pas encore à jour, et leur dessin d'aujourd'hui. */
    val ANCIENS: Map<String, String> = mapOf(
        "arrow-up" to TOUT_DROIT, "arrow-left-top" to TOURNER_GAUCHE, "arrow-right-top" to TOURNER_DROITE,
        "arrow-top-left" to LEGER_GAUCHE, "arrow-top-right" to LEGER_DROITE, "arrow-left-bottom" to FORT_GAUCHE,
        "arrow-right-bottom" to FORT_DROITE, "arrow-u-left-top" to DEMI_TOUR, "rotate-left" to ROND_POINT,
        "call-split" to FOURCHE_DROITE, "call-merge" to INSERTION_DROITE, "navigation-variant" to DEPART,
        "flag-checkered" to ARRIVEE, "ferry" to FERRY, "bus-clock" to TOUT_DROIT,
    )

    /** Le nom d'aujourd'hui d'un pictogramme (un ancien est traduit ; un inconnu devient « tout droit »). */
    fun normalise(p: String): String = if (p in NOUVEAUX) p else ANCIENS[p] ?: TOUT_DROIT

    /** -1 à gauche, 1 à droite, 0 sans côté. */
    fun cote(p: String): Int = normalise(p).let { n -> if (n.endsWith("-gauche")) -1 else if (n.endsWith("-droite")) 1 else 0 }

    fun estArrivee(p: String): Boolean = normalise(p).startsWith(ARRIVEE)

    fun estRondPoint(p: String): Boolean = normalise(p) == ROND_POINT

    /** La couleur propre d'un dessin : le vert de l'arrivée, le violet de l'étape, sinon celle du chemin (cyan, ambre en mode dégradé). */
    fun teinte(p: String): Encre = when {
        estArrivee(p) -> Encre.Arrivee
        normalise(p) == ETAPE -> Encre.Etape
        else -> Encre.Chemin
    }
}

/** Les encres d'un dessin ; l'écran leur donne leur couleur (voir [Encre.argb] pour celles qui ne changent jamais). */
enum class Encre(val argb: Long?) {
    /** Le chemin à prendre : cyan #59D0E0, ambre en mode dégradé (choisi par l'écran). */
    Chemin(null),
    /** Le fond de la tuile (le liseré du chemin). */
    Fond(null),
    /** La route quittée. */
    Contexte(ThemeIgor.ROUTE_NON_PRISE),
    /** L'anneau du rond-point dans le petit dessin. */
    ContexteClair(ThemeIgor.ROUTE_NON_PRISE),
    Arrivee(0xFF5CC28F),
    Etape(0xFFB48CE0),
    Nuit(0xFF131211),
    Eau(0xFF6CC4F5),
}

/** Un élément d'un dessin, dans sa grille. */
sealed interface Forme {
    /**
     * Un trait. [chemin] : il fait partie du chemin à prendre (il se trace dans l'animation, le halo le suit) ;
     * [tirets] : en tirets de 4 ; [rond] : bouts ronds (sinon carrés).
     */
    data class Trait(val d: String, val encre: Encre, val largeur: Double, val tirets: Boolean = false, val chemin: Boolean = false, val rond: Boolean = true) : Forme

    /** Une surface pleine ; [contour] : un trait de cette largeur autour (pointes aux angles adoucis) ; [pointe] : la pointe du chemin. */
    data class Plein(val d: String, val encre: Encre, val contour: Double = 0.0, val pointe: Boolean = false) : Forme

    /** Un cercle : plein sans [largeur], cerné avec. */
    data class Rond(val cx: Double, val cy: Double, val r: Double, val encre: Encre, val largeur: Double? = null) : Forme

    /** Un texte centré sur [x], posé sur sa ligne de base [y] (Barlow 500). */
    data class Lettre(val x: Double, val y: Double, val texte: String, val taille: Double, val encre: Encre) : Forme

    /**
     * Une flèche pleine (croquis 85) : [contour] est la forme fermée (trait + tête, voir [FormePleine.fleche]) qui se
     * remplit d'une couleur opaque ; [axe] son axe, du pied à la pointe (l'animation le trace, le halo le suit) ;
     * [trait], [tete], [largeurTete] ses mesures ; [lisere] : la largeur du contour de la couleur du fond, peint
     * dessous (0 : aucun).
     */
    data class Fleche(
        val contour: String, val axe: String, val trait: Double, val tete: Double, val largeurTete: Double,
        val encre: Encre = Encre.Chemin, val lisere: Double = 0.0,
        /** La pointe peinte (croquis 172) : un chevron ouvert « M coin L sommet L coin », le sommet au bout de l'axe. */
        val pointe: String = "",
    ) : Forme

    /** La pastille du numéro de rond-point (et du « € » du péage) : un disque de la couleur du chemin cerné de nuit, le [texte] en nuit, centré. */
    data class Pastille(val cx: Double, val cy: Double, val r: Double, val texte: String, val taille: Double) : Forme
}

/** Un dessin : ses formes dans l'ordre, dans une grille de [largeur] × [hauteur] ; [miroir] : à retourner autour du milieu. */
data class Dessin(val formes: List<Forme>, val miroir: Boolean = false, val largeur: Double = 48.0, val hauteur: Double = 48.0)

/** Le sens d'une flèche de voie et sa lettre dans le code des voies du téléphone. */
enum class SensVoie(val lettre: Char) {
    ToutDroit('s'), LegerGauche('a'), Gauche('l'), FortGauche('c'), DemiTour('u'), LegerDroite('b'), Droite('r'), FortDroite('d');

    companion object { fun de(c: Char): SensVoie? = entries.firstOrNull { it.lettre == c } }
}

/** Une voie : toutes ses flèches, et celle à suivre quand c'est une voie conseillée. */
data class VoieLue(val sens: List<SensVoie>, val suivre: SensVoie? = null) {
    val conseillee: Boolean get() = suivre != null
    /** Les flèches dans l'ordre où elles se peignent : celle à suivre en dernier (par-dessus). */
    val dessus: List<SensVoie> get() = sens.filter { it != suivre } + listOfNotNull(suivre)
}

/** La barre des voies, mise en place : les voies montrées (à partir de la [premiere]), combien sont repliées de chaque côté, la case. */
data class BarreVoies(val voies: List<VoieLue>, val premiere: Int, val avant: Int, val apres: Int, val case: Double, val hauteur: Double) {
    /** La largeur entière, compteurs compris (dp). */
    val largeur: Double get() = (if (avant > 0) CodeVoies.COMPTEUR else 0.0) + voies.size * case + (if (apres > 0) CodeVoies.COMPTEUR else 0.0)
}

/** Le code des voies (« l,s,s,sr*r ») : sa lecture complète et la règle de largeur. */
object CodeVoies {
    const val MIN = 20.0
    const val MAX = 40.0
    /** La place d'un compteur « ‹ n ». */
    const val COMPTEUR = 26.0
    const val MAX_VOIES = 12

    /**
     * Toutes les voies d'un code : une voie par virgule, ses flèches (toutes les lettres, s a l c u b r d ; les autres
     * sont ignorées), puis « * » et la flèche à suivre. Une voie sans flèche connue va tout droit ; la flèche à suivre
     * fait toujours partie des flèches de sa voie. 12 voies au plus ; un code vide ne donne aucune voie.
     */
    fun lire(code: String?): List<VoieLue> = code.orEmpty().split(",").filter { it.isNotBlank() }.take(MAX_VOIES).map { q ->
        val parts = q.trim().split("*")
        val suivre = parts.getOrNull(1)?.firstNotNullOfOrNull { SensVoie.de(it) }
        val sens = parts[0].mapNotNull { SensVoie.de(it) }.distinct().ifEmpty { listOf(suivre ?: SensVoie.ToutDroit) }
        VoieLue(if (suivre != null && suivre !in sens) sens + suivre else sens, suivre)
    }

    /**
     * La barre des [voies] dans [place] dp : `w = clamp(L / n, 20, 40)` ; trop de voies, les conseillées ± 1 et des
     * compteurs. [caseMax] : une case plus petite là où la hauteur manque (la colonne de l'autoradio).
     */
    fun barre(voies: List<VoieLue>, place: Double, caseMax: Double = MAX): BarreVoies {
        val haut = caseMax.coerceIn(MIN, MAX)
        val n = voies.size
        if (n == 0) return BarreVoies(emptyList(), 0, 0, 0, haut, haut * 1.2)
        if (n * MIN <= place) {
            val w = (place / n).coerceIn(MIN, haut)
            return BarreVoies(voies, 0, 0, 0, w, w * 1.2)
        }
        val i0 = voies.indexOfFirst { it.conseillee }
        val i1 = voies.indexOfLast { it.conseillee }
        var a: Int
        var b: Int
        if (i0 >= 0) { a = max(0, i0 - 1); b = min(n - 1, i1 + 1) } else { a = 0; b = n - 1 }
        fun tient(a: Int, b: Int) = (b - a + 1) * MIN + (if (a > 0) COMPTEUR else 0.0) + (if (b < n - 1) COMPTEUR else 0.0) <= place
        if (!tient(a, b)) {
            // Même les conseillées ± 1 ne tiennent pas : une fenêtre aussi large que possible, centrée sur elles.
            val k = max(1, floor((place - 2 * COMPTEUR) / MIN).toInt())
            val centre = if (i0 >= 0) (i0 + i1) / 2.0 else (n - 1) / 2.0
            a = (centre - (k - 1) / 2.0).roundToLong().toInt().coerceIn(0, n - k)
            b = a + k - 1
        }
        val montrees = voies.subList(a, b + 1)
        val reste = place - (if (a > 0) COMPTEUR else 0.0) - (if (b < n - 1) COMPTEUR else 0.0)
        val w = (reste / montrees.size).coerceIn(MIN, haut)
        return BarreVoies(montrees, a, a, n - 1 - b, w, w * 1.2)
    }
}

/** Le catalogue des dessins. */
object Fleches {
    /** En dessous (dp), le dessin simplifié : le chemin seul, trait 8. */
    const val SEUIL_SIMPLE = 28.0

    /** Les mesures de la manœuvre (grille 48) : trait, tête (longueur × largeur), liseré. */
    const val TRAIT = 4.4
    const val TETE = 9.0
    const val TETE_LARGEUR = 18.0
    /** Plus de liseré (croquis 172) : le dessin est au trait, la route non prise passe dessous d'un seul tenant. */
    const val LISERE = 0.0
    /** Le trait du dessin simplifié (< 28 dp). */
    const val TRAIT_SIMPLE = 5.5

    /** Les mesures des flèches de voie (grille 32 × 36). */
    const val VOIE_TRAIT = 4.4
    const val VOIE_TETE = 8.0
    const val VOIE_TETE_LARGEUR = 14.0

    private fun r1(v: Double): String {
        val r = (v * 100).roundToLong() / 100.0
        return if (r == floor(r)) r.toLong().toString() else r.toString()
    }

    /** Les formes pleines déjà calculées (une flèche se calcule une fois). */
    private val FORMES = HashMap<String, String>()

    /** La forme pleine de l'axe [d] (calculée une fois, puis gardée). */
    fun forme(d: String, trait: Double, tete: Double, largeurTete: Double): String = synchronized(FORMES) {
        FORMES.getOrPut("$d|$trait|$tete|$largeurTete") { FormePleine.fleche(d, trait, tete, largeurTete) }
    }

    /** La flèche pleine d'un axe. */
    private fun fleche(axe: String, trait: Double, tete: Double, largeur: Double, lisere: Double, encre: Encre = Encre.Chemin) =
        Forme.Fleche(forme(axe, trait, tete, largeur), axe, trait, tete, largeur, encre, lisere, chevron(axe, tete, largeur))

    /** Le chevron de la pointe : ses deux coins à [tete] en arrière du bout de l'axe, écartés de [largeur]. */
    internal fun chevron(axe: String, tete: Double, largeur: Double): String {
        val a = FormePleine.axe(axe)
        val (tx, ty) = a.point(a.longueur)
        val (bx, by) = a.point(a.longueur - min(tete, a.longueur) * 0.5)
        val l = Math.hypot(tx - bx, ty - by).takeIf { it > 1e-6 } ?: return ""
        val ux = (tx - bx) / l; val uy = (ty - by) / l
        val cx = tx - tete * ux; val cy = ty - tete * uy
        val h = largeur / 2
        return "M${r1(cx - h * uy)} ${r1(cy + h * ux)}L${r1(tx)} ${r1(ty)}L${r1(cx + h * uy)} ${r1(cy - h * ux)}"
    }

    /**
     * Une manœuvre « à droite » (croquis 85) : l'axe du chemin jusqu'à la pointe, la route quittée en trait fin (de
     * largeur [ctxL]), ses tirets, une branche (la fourche) ; [gauche] : déjà dessinée à gauche.
     */
    private class M(val d: String, val ctx: String = "", val gauche: Boolean = false)

    /**
     * Les manœuvres du croquis 172 (planche J, validée le 22 déc.), dessinées « à droite » : des courbes, la pointe
     * droite. [M.ctx] : la route non prise, un seul trait gris opaque qui part du bas, peint sous la flèche.
     */
    private val CATALOGUE: Map<String, M> by lazy {
        mapOf(
            "droit" to M("M24 42V8"),
            "leger" to M("M18 44V32Q18 24 24 19L34 9", ctx = "M18 44V7"),
            "tourner" to M("M17 42V25A6 6 0 0 1 23 19H39", ctx = "M17 42V7"),
            "fort" to M("M15 44V20C15 8 27 10 30 18L37 34", ctx = "M15 44V6"),
            "demitour" to M("M31 42V19A8.5 8.5 0 0 0 14 19V36", gauche = true),
            "sortie" to M("M15 44V36Q15 30 21 26L38 13", ctx = "M15 44V6"),
            "insertion" to M("M36 44V38C36 28 20 30 20 18V6", ctx = "M20 44V20"),
            "fourche" to M("M24 44V33C24 24 35 25 35 16V6", ctx = "M24 44V33C24 24 13 25 13 16V9"),
            "finvoie" to M("M35 44V40C35 29 12 33 12 22V6", ctx = "M35 44V16M30 16H40", gauche = true),
        )
    }

    /**
     * Le dessin d'un pictogramme de la trame (les anciens noms compris). [simple] : la version des petites tailles.
     * [rang] et [angle] : le rond-point (rang de la sortie, cap de la sortie : 0 en face, 90 à droite) ; l'étape (son numéro).
     */
    fun dessin(picto: String, simple: Boolean = false, rang: Int? = null, angle: Int? = null): Dessin {
        val p = Pictos.normalise(picto)
        val cote = if (p.endsWith("-gauche")) "g" else ""
        return when (p) {
            Pictos.TOUT_DROIT -> manoeuvre("droit", "", simple)
            Pictos.LEGER_GAUCHE, Pictos.LEGER_DROITE -> manoeuvre("leger", cote, simple)
            Pictos.TOURNER_GAUCHE, Pictos.TOURNER_DROITE -> manoeuvre("tourner", cote, simple)
            Pictos.FORT_GAUCHE, Pictos.FORT_DROITE -> manoeuvre("fort", cote, simple)
            Pictos.DEMI_TOUR -> manoeuvre("demitour", "", simple)
            Pictos.SORTIE_GAUCHE, Pictos.SORTIE_DROITE -> manoeuvre("sortie", cote, simple)
            Pictos.INSERTION_GAUCHE, Pictos.INSERTION_DROITE -> manoeuvre("insertion", cote, simple)
            Pictos.FOURCHE_GAUCHE, Pictos.FOURCHE_DROITE -> manoeuvre("fourche", cote, simple)
            Pictos.FIN_DE_VOIE -> manoeuvre("finvoie", "", simple)
            Pictos.ROND_POINT -> rondPoint(rang, angle, simple)
            else -> special(p, simple, rang)
        }
    }

    private fun manoeuvre(nom: String, cote: String, simple: Boolean): Dessin {
        val k = CATALOGUE.getValue(nom)
        val f = mutableListOf<Forme>()
        if (!simple) {
            if (k.ctx.isNotEmpty()) f += Forme.Trait(k.ctx, Encre.Contexte, TRAIT)
        }
        f += if (simple) fleche(k.d, TRAIT_SIMPLE, TETE, TETE_LARGEUR, 0.0) else fleche(k.d, TRAIT, TETE, TETE_LARGEUR, LISERE)
        return Dessin(f, miroir = cote == "g" && !k.gauche)
    }

    /** Les branches régulières d'un rond-point de [nb] branches, l'entrée (180) mise à part, dans l'ordre où on les rencontre. */
    fun branchesRegulieres(nb: Int): List<Double> = (0 until nb - 1).map { i -> 180.0 - (i + 1) * 360.0 / nb }

    /**
     * Le rond-point : entrée par le bas, on tourne dans le sens inverse des aiguilles d'une montre (par la droite), la
     * sortie au cap [angle] (0 en face, 90 à droite, ±180 demi-tour) ou, à défaut, à la [rang]-ième branche régulière
     * d'un rond-point de quatre branches (ou plus si le rang le demande). Le numéro de la sortie dans une pastille.
     */
    fun rondPoint(rang: Int?, angle: Int?, simple: Boolean = false): Dessin {
        val nb = max(4, (rang?.coerceIn(0, CodeVoies.MAX_VOIES) ?: 0) + 1)
        val regulieres = branchesRegulieres(nb)
        val k = rang?.takeIf { it in 1..regulieres.size }
        var bx = angle?.toDouble() ?: k?.let { regulieres[it - 1] } ?: 0.0
        bx = ((bx + 180) % 360 + 360) % 360 - 180
        // Les branches montrées : les régulières, celle de la sortie mise à son angle réel.
        val branches = regulieres.toMutableList()
        val proche = branches.indices.minByOrNull { abs(branches[it] - bx) }
        if (proche != null && abs(abs(bx) - 180) > 1) branches[proche] = bx
        return rond(bx, branches + 180.0, rang?.takeIf { it in 1..99 }, simple)
    }

    /**
     * Le rond-point Ra (croquis 125) : le petit anneau de rayon [RP_R], poussé de [RP_DECALAGE] à l'opposé de la
     * sortie (son centre part de (24, [RP_CY])), l'entrée gardant un pied d'au moins [RP_PIED] ; la sortie la plus
     * longue possible jusqu'à [RP_SORTIE], raccourcie de 0,5 en 0,5 tant que sa tête sortirait de la tuile (marge
     * [RP_MARGE]) ou toucherait la pastille.
     */
    private const val RP_R = 7.0
    private const val RP_DECALAGE = 6.5
    private const val RP_CY = 26.0
    private const val RP_PIED = 6.0
    private const val RP_SORTIE = 30.0
    private const val RP_MARGE = 1.5
    /** L'écart le plus petit entre l'entrée et la sortie (degrés) : celui du demi-tour (140 et −140). */
    private const val RP_ECART = 80.0

    /** Les pastilles (numéro du rond-point, « € » du péage) : au coin haut-droit, ou haut-gauche quand la sortie va à droite. */
    private fun pastille(gauche: Boolean, texte: String, simple: Boolean): Forme.Pastille =
        if (simple) Forme.Pastille(if (gauche) -2.0 else 50.0, -2.0, 14.0, texte, 19.0)
        else Forme.Pastille(if (gauche) -2.0 else 50.0, -1.0, 12.0, texte, 15.0)

    /** Les sommets d'une forme pleine (« M x yL x y…Z », voir [FormePleine.fleche]). */
    private fun pointsForme(d: String): List<Pair<Double, Double>> =
        Regex("-?\\d*\\.?\\d+").findAll(d).map { it.value.toDouble() }.chunked(2).filter { it.size == 2 }.map { Pair(it[0], it[1]) }.toList()

    private fun rond(bxDonne: Double, branches: List<Double>, n: Int?, simple: Boolean): Dessin {
        val r = RP_R
        var be = 180.0
        var bx = bxDonne
        // Le demi-tour : l'entrée et la sortie bien écartées, les deux têtes ne se touchent plus (croquis 125). Une
        // sortie presque en face de l'entrée (à moins de RP_ECART) s'en écarte de même, l'entrée et la sortie chacune
        // de la moitié de ce qui manque.
        val ecart = 180 - abs(bx)
        if (ecart < 1) { be = 140.0; bx = -140.0 }
        else if (ecart < RP_ECART) {
            val k = if (bx > 0) 1 else -1
            val manque = (RP_ECART - ecart) / 2
            bx -= k * manque; be += k * manque
        }
        val sb = sin(bx * PI / 180); val cb = cos(bx * PI / 180)
        val cx = 24 - RP_DECALAGE * sb
        val cy = min(RP_CY + RP_DECALAGE * cb, 45 - r - RP_PIED)
        fun pt(b: Double, d: Double) = Pair(cx + d * sin(b * PI / 180), cy - d * cos(b * PI / 180))
        val trait = if (simple) TRAIT_SIMPLE else TRAIT
        val pas = n?.let { pastille(bx > 20, it.toString(), simple) }
        fun axe(l: Double): String {
            val e1 = pt(be, r); val x0 = pt(bx, r); val x1 = pt(bx, r + l)
            val span = ((be - bx) % 360 + 360) % 360
            return "M${r1(e1.first)} 45L${r1(e1.first)} ${r1(e1.second)}A${r1(r)} ${r1(r)} 0 ${if (span > 180) 1 else 0} 0 " +
                "${r1(x0.first)} ${r1(x0.second)}L${r1(x1.first)} ${r1(x1.second)}"
        }
        var l = RP_SORTIE
        while (l > TETE + 3) {
            val p = pointsForme(FormePleine.fleche(axe(l), trait, TETE, TETE_LARGEUR))
            val dans = p.all { (x, y) -> x in RP_MARGE..48 - RP_MARGE && y in RP_MARGE..48 - RP_MARGE }
            val loin = pas == null || p.minOf { (x, y) -> Math.hypot(x - pas.cx, y - pas.cy) } >= pas.r + 4
            if (dans && loin) break
            l -= 0.5
        }
        val f = mutableListOf<Forme>()
        f += Forme.Rond(cx, cy, r, if (simple) Encre.ContexteClair else Encre.Contexte, if (simple) 4.0 else TRAIT)
        // Les autres branches : de petits traits gris, du même gris opaque que l'anneau et soudés à lui (croquis 172).
        if (!simple) for (b in branches) {
            if (abs(b - bx) < 1 || abs(b - bxDonne) < 1 || abs(b - be) < 1) continue
            val a = pt(b, r); val z = pt(b, r + 7.0)
            f += Forme.Trait("M${r1(a.first)} ${r1(a.second)}L${r1(z.first)} ${r1(z.second)}", Encre.Contexte, TRAIT)
        }
        f += if (simple) fleche(axe(l), TRAIT_SIMPLE, TETE, TETE_LARGEUR, 0.0) else fleche(axe(l), TRAIT, TETE, TETE_LARGEUR, LISERE)
        // Le numéro : dans une pastille au coin libre de la tuile, par-dessus tout, jamais sous le trait.
        if (pas != null) f += pas
        return Dessin(f)
    }

    private fun special(nom: String, simple: Boolean, rang: Int?): Dessin {
        val s = if (simple) TRAIT_SIMPLE else TRAIT
        val lis = if (simple) 0.0 else LISERE
        fun tige(d: String) = Forme.Trait(d, Encre.Chemin, s, chemin = true)
        fun pin(x: Double, y: Double, k: Encre, txt: String?): List<Forme> = listOf(
            Forme.Plein("M${r1(x)} ${r1(y + 13)}C${r1(x - 3)} ${r1(y + 8)} ${r1(x - 9)} ${r1(y + 4)} ${r1(x - 9)} ${r1(y - 2)}A9 9 0 0 1 ${r1(x + 9)} ${r1(y - 2)}" +
                "C${r1(x + 9)} ${r1(y + 4)} ${r1(x + 3)} ${r1(y + 8)} ${r1(x)} ${r1(y + 13)}Z", k),
            if (txt != null) Forme.Lettre(x, y + 1.6, txt, 11.0, Encre.Nuit) else Forme.Rond(x, y - 2, 3.4, Encre.Nuit),
        )
        val f = mutableListOf<Forme>()
        when (nom) {
            Pictos.ARRIVEE -> { f += tige("M24 44V36"); f += pin(24.0, 18.0, Encre.Arrivee, null) }
            Pictos.ARRIVEE_DROITE -> {
                if (!simple) f += Forme.Trait("M18 44V4", Encre.Contexte, TRAIT)
                f += tige("M18 44V30Q18 24 24 24H26"); f += pin(34.0, 17.0, Encre.Arrivee, null)
            }
            Pictos.ARRIVEE_GAUCHE -> {
                if (!simple) f += Forme.Trait("M30 44V4", Encre.Contexte, TRAIT)
                f += tige("M30 44V30Q30 24 24 24H22"); f += pin(14.0, 17.0, Encre.Arrivee, null)
            }
            Pictos.ETAPE -> { f += tige("M24 44V36"); f += pin(24.0, 18.0, Encre.Etape, rang?.takeIf { it in 1..9 && !simple }?.toString()) }
            Pictos.DEPART -> {
                f += Forme.Rond(24.0, 34.0, 6.0, Encre.Chemin, 4.0); f += Forme.Rond(24.0, 34.0, 1.8, Encre.Chemin)
                f += fleche("M24 26V4", s, TETE, TETE_LARGEUR, 0.0)
            }
            // Le péage (croquis 125, Pb) : la flèche tout droit et la pastille « € », comme celle du rond-point.
            Pictos.PEAGE -> {
                f += fleche("M24 44V4", s, TETE, TETE_LARGEUR, lis)
                f += pastille(false, "€", simple)
            }
            Pictos.FERRY -> {
                f += Forme.Trait("M10 26H38L34 34H14Z", Encre.Chemin, 4.0)
                f += Forme.Trait("M18 26V19H30V26", Encre.Chemin, 4.0)
                f += Forme.Trait("M24 19V12", Encre.Chemin, 4.0)
                f += Forme.Trait("M5 41Q9 37 13 41T21 41T29 41T37 41T45 41", if (simple) Encre.Chemin else Encre.Eau, 3.0)
            }
            else -> return manoeuvre("droit", "", simple)
        }
        return Dessin(f)
    }

    /* ----- les flèches de voie (grille 32 × 36, pied en (16, 35) ; croquis 85) ----- */

    private val VOIE: Map<Char, String> by lazy {
        mapOf(
            'S' to Tortue(16.0, 35.0).av(31.0).d,
            'B' to Tortue(16.0, 35.0).av(13.0).vire(8.0, 45.0).av(15.0).d,
            'R' to Tortue(16.0, 35.0).av(12.0).vire(6.0, 90.0).av(8.5).d,
            'D' to Tortue(16.0, 35.0).av(17.0).vire(5.5, 135.0).av(9.0).d,
            'U' to Tortue(21.0, 35.0).av(17.0).vire(5.5, -180.0).av(12.0).d,
        )
    }

    /** L'axe de la flèche de voie [s] dans la grille 32 × 36 (dessiné « à droite »), et s'il faut le retourner (les « à gauche »). */
    internal fun axeVoie(s: SensVoie): Pair<String, Boolean> {
        val (k, miroir) = when (s) {
            SensVoie.ToutDroit -> 'S' to false
            SensVoie.LegerDroite -> 'B' to false; SensVoie.LegerGauche -> 'B' to true
            SensVoie.Droite -> 'R' to false; SensVoie.Gauche -> 'R' to true
            SensVoie.FortDroite -> 'D' to false; SensVoie.FortGauche -> 'D' to true
            SensVoie.DemiTour -> 'U' to false
        }
        return VOIE.getValue(k) to miroir
    }

    /**
     * La flèche d'une voie dans le sens [s] (les « à gauche » en miroir) : une forme pleine, trait 4,4, tête 8 × 14,
     * dans la grille 32 × 36. La barre des voies les pose dans ses cases par [CaseVoie] (centrées, même taille).
     */
    fun voie(s: SensVoie): Dessin {
        val (axe, miroir) = axeVoie(s)
        return Dessin(listOf(fleche(axe, VOIE_TRAIT, VOIE_TETE, VOIE_TETE_LARGEUR, 0.0)), miroir = miroir, largeur = 32.0, hauteur = 36.0)
    }
}

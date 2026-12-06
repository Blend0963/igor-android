package work.igor.commun.guidage

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/*
 * Les flèches de manœuvre et les voies du guidage (croquis 78) : une seule famille, dessinée par Igor, la même sur
 * l'autoradio, le téléphone et le site (cards/src/shared/fleches.js en est la copie en SVG : changer l'un, c'est
 * changer l'autre). Pur Kotlin : les dessins sont des DONNÉES (tracés SVG dans une grille), l'écran les peint.
 *
 * La règle :
 *   - Manœuvre : grille 48 × 48, marge de 4. Chemin à prendre : trait 6, bouts et angles ronds, liseré de la couleur
 *     du fond de 1,5 de chaque côté. Route quittée : trait 3,5 (#57524B). Pointe pleine 11 × 17 sur la tangente de la
 *     fin du trait. « À gauche » = miroir exact de « à droite » ; demi-tour par la gauche.
 *   - Rond-point : anneau de rayon 9 centré en (24, 25), entrée par le bas, rotation dans le sens inverse des aiguilles
 *     d'une montre, sortie à son angle réel, numéro dans l'îlot ; chemin en trait 5 et pointe 9 × 15.
 *   - Deux niveaux : ≥ 28 dp le dessin complet ; < 28 dp le chemin seul en trait 7 (le rond-point garde son anneau).
 *   - Voie : grille 24 × 30, pied commun en (12, 28) (demi-tour en (15, 28)), trait 3,6, pointe 7 × 10.
 *   - Barre des voies : case w = clamp(L / n, 20, 36), hauteur 1,2 w ; trop de voies : les conseillées et une
 *     voisine de chaque côté, le reste en compteurs « ‹ n » / « n › ». Rien n'est jamais coupé, jusqu'à 12 voies.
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
    Contexte(0xFF57524B),
    /** L'anneau du rond-point dans le petit dessin. */
    ContexteClair(0xFF8A847A),
    Arrivee(0xFF5CC28F),
    Etape(0xFFB48CE0),
    Texte(0xFFECE7DE),
    Nuit(0xFF131211),
    Pale(0xFF9A948A),
    Rouge(0xFFE0372F),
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
    const val MAX = 36.0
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
     * La barre des [voies] dans [place] dp : `w = clamp(L / n, 20, 36)` ; trop de voies, les conseillées ± 1 et des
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
    /** En dessous (dp), le dessin simplifié : le chemin seul, trait 7. */
    const val SEUIL_SIMPLE = 28.0

    private fun r1(v: Double): String {
        val r = (v * 100).roundToLong() / 100.0
        return if (r == floor(r)) r.toLong().toString() else r.toString()
    }

    /** Une pointe : (x, y) sa base, [a] son angle (degrés, 0 = droite, -90 = haut), [l] sa longueur, [w] sa demi-largeur. */
    fun pointe(x: Double, y: Double, a: Double, l: Double = 11.0, w: Double = 8.5): String {
        val t = a * PI / 180; val dx = cos(t); val dy = sin(t); val px = -dy; val py = dx
        return "M${r1(x + dx * l)} ${r1(y + dy * l)}L${r1(x + px * w)} ${r1(y + py * w)}L${r1(x - px * w)} ${r1(y - py * w)}Z"
    }

    /** Une manœuvre « à droite » : la route quittée, ses tirets, une branche, le chemin, la pointe ; [gauche] : déjà dessinée à gauche. */
    private class M(val ctx: String = "", val tir: String = "", val branche: String = "", val d: String, val h: Triple<Double, Double, Double>, val gauche: Boolean = false)

    private val CATALOGUE = mapOf(
        "droit" to M(d = "M24 44V15", h = Triple(24.0, 15.0, -90.0)),
        "leger" to M(ctx = "M24 30V4", d = "M24 44V31Q24 24 29 19L31 17", h = Triple(31.0, 17.0, -45.0)),
        "tourner" to M(ctx = "M24 4V44M4 18H24", d = "M24 44V26Q24 18 32 18H33", h = Triple(33.0, 18.0, 0.0)),
        "fort" to M(ctx = "M17 4V44", d = "M17 44V15Q17 8 23 11.5L29 17.5", h = Triple(29.0, 17.5, 45.0)),
        "demitour" to M(d = "M33 44V20A8 8 0 0 0 17 20V26", h = Triple(17.0, 26.0, 90.0), gauche = true),
        "sortie" to M(ctx = "M12 4V44M30 44V30Q30 24 24 4", tir = "M18 4V44", d = "M21 44V31Q21 22 28 16L30 14", h = Triple(30.0, 14.0, -45.0)),
        "insertion" to M(ctx = "M14 4V44M30 4V30", tir = "M22 4V44", d = "M40 44C40 34 26 34 26 24V15", h = Triple(26.0, 15.0, -90.0)),
        "fourche" to M(branche = "M24 30Q24 22 16 15L8 8", d = "M24 44V30Q24 22 32 15L33.5 13.5", h = Triple(33.5, 13.5, -45.0)),
        "finvoie" to M(ctx = "M14 4V44M38 44V30L30 20V4", tir = "M26 44V26", d = "M32 44V33C32 26 22 27 22 20V15", h = Triple(22.0, 15.0, -90.0), gauche = true),
    )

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
        val s = if (simple) 7.0 else 6.0
        val f = mutableListOf<Forme>()
        if (!simple) {
            if (k.ctx.isNotEmpty()) f += Forme.Trait(k.ctx, Encre.Contexte, 3.5)
            if (k.tir.isNotEmpty()) f += Forme.Trait(k.tir, Encre.Contexte, 2.0, tirets = true, rond = false)
            if (k.branche.isNotEmpty()) f += Forme.Trait(k.branche, Encre.Contexte, 6.0)
            f += Forme.Trait(k.d, Encre.Fond, s + 3, chemin = true)
        }
        f += Forme.Trait(k.d, Encre.Chemin, s, chemin = true)
        f += Forme.Plein(pointe(k.h.first, k.h.second, k.h.third), Encre.Chemin, contour = 1.0, pointe = true)
        return Dessin(f, miroir = cote == "g" && !k.gauche)
    }

    /** Les branches régulières d'un rond-point de [nb] branches, l'entrée (180) mise à part, dans l'ordre où on les rencontre. */
    fun branchesRegulieres(nb: Int): List<Double> = (0 until nb - 1).map { i -> 180.0 - (i + 1) * 360.0 / nb }

    /**
     * Le rond-point : entrée par le bas, on tourne dans le sens inverse des aiguilles d'une montre (par la droite), la
     * sortie au cap [angle] (0 en face, 90 à droite, ±180 demi-tour) ou, à défaut, à la [rang]-ième branche régulière
     * d'un rond-point de quatre branches (ou plus si le rang le demande). Le numéro de la sortie dans l'îlot.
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

    private fun rond(bxDonne: Double, branches: List<Double>, n: Int?, simple: Boolean): Dessin {
        val cx = 24.0; val cy = 25.0; val r = 9.0
        fun pt(b: Double, d: Double) = Pair(cx + d * sin(b * PI / 180), cy - d * cos(b * PI / 180))
        fun dmax(b: Double): Double {
            val sx = sin(b * PI / 180); val sy = -cos(b * PI / 180); var d = 99.0
            if (sx > 1e-6) d = min(d, (44 - cx) / sx); if (sx < -1e-6) d = min(d, (4 - cx) / sx)
            if (sy > 1e-6) d = min(d, (44 - cy) / sy); if (sy < -1e-6) d = min(d, (4 - cy) / sy)
            return d
        }
        var be = 180.0
        var bx = bxDonne
        if (abs(((bx % 360) + 360) % 360 - 180) < 1) { be = 162.0; bx = -162.0 }
        val f = mutableListOf<Forme>()
        f += Forme.Rond(cx, cy, r, if (simple) Encre.ContexteClair else Encre.Contexte, if (simple) 4.0 else 3.5)
        if (!simple) for (b in branches) {
            val a = pt(b, r); val z = pt(b, dmax(b) - 1)
            f += Forme.Trait("M${r1(a.first)} ${r1(a.second)}L${r1(z.first)} ${r1(z.second)}", Encre.Contexte, 3.5)
        }
        val e0 = pt(be, dmax(be)); val e1 = pt(be, r); val x0 = pt(bx, r)
        val base = max(r + 2, dmax(bx) - 9); val x1 = pt(bx, base)
        val span = ((be - bx) % 360 + 360) % 360
        val d = "M${r1(e0.first)} ${r1(e0.second)}L${r1(e1.first)} ${r1(e1.second)}A${r1(r)} ${r1(r)} 0 ${if (span > 180) 1 else 0} 0 ${r1(x0.first)} ${r1(x0.second)}L${r1(x1.first)} ${r1(x1.second)}"
        val ang = atan2(-cos(bx * PI / 180), sin(bx * PI / 180)) * 180 / PI
        if (!simple) f += Forme.Trait(d, Encre.Fond, 8.0, chemin = true)
        f += Forme.Trait(d, Encre.Chemin, if (simple) 7.0 else 5.0, chemin = true)
        f += Forme.Plein(pointe(x1.first, x1.second, ang, 9.0, 7.5), Encre.Chemin, contour = 1.0, pointe = true)
        if (n != null && !simple) f += Forme.Lettre(cx, cy + 3.6, n.toString(), 10.5, Encre.Texte)
        return Dessin(f)
    }

    private fun special(nom: String, simple: Boolean, rang: Int?): Dessin {
        val s = if (simple) 7.0 else 6.0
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
                if (!simple) f += Forme.Trait("M18 4V44", Encre.Contexte, 3.5)
                f += tige("M18 44V30Q18 24 24 24H26"); f += pin(34.0, 17.0, Encre.Arrivee, null)
            }
            Pictos.ARRIVEE_GAUCHE -> {
                if (!simple) f += Forme.Trait("M30 4V44", Encre.Contexte, 3.5)
                f += tige("M30 44V30Q30 24 24 24H22"); f += pin(14.0, 17.0, Encre.Arrivee, null)
            }
            Pictos.ETAPE -> { f += tige("M24 44V36"); f += pin(24.0, 18.0, Encre.Etape, rang?.takeIf { it in 1..9 && !simple }?.toString()) }
            Pictos.DEPART -> {
                f += Forme.Rond(24.0, 34.0, 6.0, Encre.Chemin, 4.0); f += Forme.Rond(24.0, 34.0, 1.8, Encre.Chemin)
                f += tige("M24 26V16"); f += Forme.Plein(pointe(24.0, 16.0, -90.0), Encre.Chemin, pointe = true)
            }
            Pictos.PEAGE -> {
                f += tige("M24 44V15"); f += Forme.Plein(pointe(24.0, 15.0, -90.0), Encre.Chemin, pointe = true)
                f += Forme.Trait("M7 22H12A2 2 0 0 1 14 24V32A2 2 0 0 1 12 34H7A2 2 0 0 1 5 32V24A2 2 0 0 1 7 22Z", if (simple) Encre.Chemin else Encre.Pale, 3.0)
                f += Forme.Trait("M14 26H43", Encre.Texte, 4.0)
                f += Forme.Trait("M22 26H27M33 26H38", Encre.Rouge, 4.0, rond = false)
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

    /* ----- les flèches de voie (grille 24 × 30, pied en (12, 28)) ----- */

    private val VOIE = mapOf(
        'S' to Pair("M12 28V11", Triple(12.0, 11.0, -90.0)),
        'B' to Pair("M12 28V18Q12 14 14.5 11.5L15 11", Triple(15.0, 11.0, -45.0)),
        'R' to Pair("M12 28V16Q12 11 14 11", Triple(14.0, 11.0, 0.0)),
        'D' to Pair("M12 28V14Q12 10 14.5 12.5", Triple(14.5, 12.5, 45.0)),
        'U' to Pair("M15 28V12A4 4 0 0 0 7 12V15", Triple(7.0, 15.0, 90.0)),
    )

    /** La flèche d'une voie dans le sens [s] (les « à gauche » en miroir) : trait 3,6, pointe 7 × 10. */
    fun voie(s: SensVoie): Dessin {
        val (k, miroir) = when (s) {
            SensVoie.ToutDroit -> 'S' to false
            SensVoie.LegerDroite -> 'B' to false; SensVoie.LegerGauche -> 'B' to true
            SensVoie.Droite -> 'R' to false; SensVoie.Gauche -> 'R' to true
            SensVoie.FortDroite -> 'D' to false; SensVoie.FortGauche -> 'D' to true
            SensVoie.DemiTour -> 'U' to false
        }
        val (d, h) = VOIE.getValue(k)
        return Dessin(
            listOf(Forme.Trait(d, Encre.Chemin, 3.6, chemin = true), Forme.Plein(pointe(h.first, h.second, h.third, 7.0, 5.0), Encre.Chemin, pointe = true)),
            miroir = miroir, largeur = 24.0, hauteur = 30.0,
        )
    }
}

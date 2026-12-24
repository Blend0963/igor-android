package work.igor.fleches

import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import work.igor.theme.Teintes
import work.igor.theme.Matiere
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import work.igor.commun.guidage.BarreVoies
import work.igor.commun.guidage.CaseVoie
import work.igor.commun.guidage.CodeVoies
import work.igor.commun.guidage.Dessin
import work.igor.commun.guidage.Encre
import work.igor.commun.guidage.Forme

/*
 * La peinture des dessins de `commun/guidage/Fleches.kt` dans un DrawScope : une manœuvre dans un carré, une barre de
 * voies. Les composables (Manoeuvre, BarreDeVoies) et la vue de jonction de l'autoradio s'en servent ; rien d'autre ne
 * dessine une flèche de guidage.
 */

/** Les couleurs de la famille (croquis 78). */
object CouleursFleches {
    val cyan = Teintes.sarcelle
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val violet = Teintes.violet
    /** La route quittée (anneau du petit rond-point). */
    val gris = Teintes.routeNonPrise
    /** Les flèches d'une voie qu'on ne prend pas : gris opaque (croquis 85), jamais de transparence. */
    val grisVoie = Teintes.routeNonPrise
    val fondVoies = Teintes.verreHaut
    /** Le contour sombre de la pastille du rond-point, son chiffre. */
    val nuit = Color(0xFF131211)

    /** Le fond opaque d'une voie conseillée : 16 % de [c] sur le fond des voies (#2B3C3D pour le cyan). */
    fun fondConseille(c: Color): Color = lerp(fondVoies, c.copy(alpha = 1f), 0.16f)
    val trait = Teintes.sourd
    val pale = Teintes.pale

    /** La couleur d'une encre ; [chemin] : celle du chemin à prendre, [fond] : celle de la tuile. */
    fun de(e: Encre, chemin: Color, fond: Color): Color = when (e) {
        Encre.Chemin -> chemin
        Encre.Fond -> fond
        else -> Color(e.argb!!)
    }

    /**
     * Sur une case pleine (croquis 116 : la case de la couleur du trajet, le dessin sombre dessus) : le chemin et les
     * drapeaux dans l'encre sombre [encre] ; le liseré et le creux des drapeaux dans la couleur de la case [tuile] ; la
     * route quittée et l'eau entre les deux. Aucune autre couleur (croquis 125 : plus de rouge au péage).
     */
    fun surPlein(e: Encre, encre: Color, tuile: Color): Color = when (e) {
        Encre.Chemin, Encre.Arrivee, Encre.Etape -> encre
        Encre.Fond, Encre.Nuit -> tuile
        Encre.Contexte, Encre.Eau -> lerp(tuile, encre, 0.5f)
        Encre.ContexteClair -> lerp(tuile, encre, 0.4f)
    }
}

/** Les tracés déjà lus (une centaine de chaînes au plus en usage : le catalogue, quelques ronds-points). */
private val TRACES = object : LinkedHashMap<String, Path>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Path>?): Boolean = size > 256
}

internal fun trace(d: String): Path = TRACES.getOrPut(d) { PathParser().parsePathString(d).toPath() }

/** Le début d'un tracé, [part] de 0 à 1 de sa longueur (l'animation du trait). */
private fun debut(p: Path, part: Float): Path {
    if (part >= 1f) return p
    val m = PathMeasure()
    m.setPath(p, false)
    val out = Path()
    if (part > 0f) m.getSegment(0f, m.length * part, out, true)
    return out
}

/**
 * Peint [d] dans le carré (ou la case) qui commence en ([x], [y]) à [echelle] pixels par unité de la grille.
 * [trace] : la part du chemin déjà tracée (1 : entier) ; la pointe n'apparaît qu'au bout. [halo] : 0 à 1, le halo
 * autour du chemin. [alpha] : l'opacité de tout le dessin. [plein] : la case est pleine, de la couleur [fond], et
 * [chemin] est l'encre sombre posée dessus (CouleursFleches.surPlein).
 */
fun DrawScope.peinsDessin(
    d: Dessin, x: Float, y: Float, echelle: Float, chemin: Color, fond: Color,
    trace: Float = 1f, halo: Float = 0f, alpha: Float = 1f, mesure: TextMeasurer? = null, police: FontFamily? = null, plein: Boolean = false,
) {
    fun encre(e: Encre) = if (plein) CouleursFleches.surPlein(e, chemin, fond) else CouleursFleches.de(e, chemin, fond)
    translate(x, y) {
        scale(echelle, echelle, pivot = Offset.Zero) {
            scale(if (d.miroir) -1f else 1f, 1f, pivot = Offset((d.largeur / 2).toFloat(), 0f)) {
                if (halo > 0f) for (f in d.formes) {
                    val axe = when { f is Forme.Fleche && f.encre == Encre.Chemin -> f.axe; f is Forme.Trait && f.chemin && f.encre == Encre.Chemin -> f.d; else -> null } ?: continue
                    // Sur une case pleine, l'encre est sombre : la lueur y est blanche et discrète, jamais une ombre.
                    val lueur = if (plein) Color.White.copy(alpha = 0.3f * halo * alpha) else chemin.copy(alpha = 0.22f * halo * alpha)
                    drawPath(trace(axe), lueur, style = Stroke(16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                for (f in d.formes) {
                    when (f) {
                        is Forme.Trait -> {
                            val c = encre(f.encre)
                            val p = if (f.chemin) debut(trace(f.d), trace) else trace(f.d)
                            drawPath(
                                p, c, alpha = alpha,
                                style = Stroke(
                                    f.largeur.toFloat(), cap = if (f.rond) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round,
                                    pathEffect = if (f.tirets) PathEffect.dashPathEffect(floatArrayOf(4f, 4f)) else null,
                                ),
                            )
                        }
                        is Forme.Plein -> {
                            if (f.pointe && trace < 1f) continue
                            val c = encre(f.encre)
                            drawPath(trace(f.d), c, alpha = alpha, style = Fill)
                            if (f.contour > 0) drawPath(trace(f.d), c, alpha = alpha, style = Stroke(f.contour.toFloat(), join = StrokeJoin.Round))
                        }
                        is Forme.Rond -> {
                            val c = encre(f.encre)
                            drawCircle(c, f.r.toFloat(), Offset(f.cx.toFloat(), f.cy.toFloat()), alpha = alpha, style = f.largeur?.let { Stroke(it.toFloat()) } ?: Fill)
                        }
                        is Forme.Fleche -> {
                            val c = encre(f.encre)
                            // Au trait (croquis 172) : l'axe, bouts ronds, puis la pointe en chevron ouvert. Pendant
                            // l'animation l'axe se trace du pied vers le bout ; la pointe n'apparaît qu'à la fin.
                            val trait = Stroke(f.trait.toFloat(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            drawPath(debut(trace(f.axe), trace), c, alpha = alpha, style = trait)
                            if (trace >= 1f && f.pointe.isNotEmpty()) drawPath(trace(f.pointe), c, alpha = alpha, style = trait)
                        }
                        is Forme.Pastille -> {
                            val centre = Offset(f.cx.toFloat(), f.cy.toFloat())
                            // Sur une case pleine : la pastille sombre, cerclée et chiffrée de la couleur de la case.
                            val bord = if (plein) fond else CouleursFleches.nuit
                            drawCircle(bord, f.r.toFloat() + 2f, centre, alpha = alpha)
                            drawCircle(chemin, f.r.toFloat(), centre, alpha = alpha)
                            val m = mesure ?: continue
                            val style = TextStyle(color = bord, fontSize = f.taille.toFloat().toSp(), fontWeight = FontWeight.Medium, fontFamily = police)
                            val t = m.measure(f.texte, style, softWrap = false, maxLines = 1, density = this@peinsDessin)
                            drawText(t, topLeft = Offset(centre.x - t.size.width / 2f, centre.y - t.size.height / 2f), alpha = alpha)
                        }
                        is Forme.Lettre -> {
                            val m = mesure ?: continue
                            val c = encre(f.encre)
                            // La taille en unités de la grille : mesurée en pixels « non agrandis », puis agrandie avec le reste.
                            val style = TextStyle(color = c, fontSize = f.taille.toFloat().toSp(), fontWeight = FontWeight.Medium, fontFamily = police)
                            val t = m.measure(f.texte, style, softWrap = false, maxLines = 1, density = this@peinsDessin)
                            drawText(t, topLeft = Offset(f.x.toFloat() - t.size.width / 2f, f.y.toFloat() - t.firstBaseline), alpha = alpha)
                        }
                    }
                }
            }
        }
    }
}

/** Peint une manœuvre (grille 48) dans le carré de [cote] px qui commence en ([x], [y]) ; [plein] : voir [peinsDessin]. */
fun DrawScope.peinsManoeuvre(
    d: Dessin, x: Float, y: Float, cote: Float, chemin: Color, fond: Color,
    trace: Float = 1f, halo: Float = 0f, mesure: TextMeasurer? = null, police: FontFamily? = null, plein: Boolean = false,
) = peinsDessin(d, x, y, cote / 48f, chemin, fond, trace, halo, 1f, mesure, police, plein)

/** Les couleurs neutres de la barre des voies : sombres par défaut ; Explorer prend aussi les sombres (croquis 119). */
data class TeintesVoies(
    val fond: Color, val gris: Color, val trait: Color, val pale: Color,
    /** Des tuiles unies (croquis 200) : la voie à prendre de cette couleur, les autres de [fond] ; nulle : les gorges du croquis 175. */
    val prise: Color? = null,
) {
    companion object {
        val SOMBRE = TeintesVoies(CouleursFleches.fondVoies, CouleursFleches.grisVoie, CouleursFleches.trait, CouleursFleches.pale)
    }
}

/**
 * Peint la barre des voies [b] (mesures en dp) depuis ([x], [y]) : fond, compteurs « ‹ n » / « n › », une case par
 * voie (tireté entre les voies, trait plein aux bords), toutes les flèches d'une voie depuis le même pied, la
 * direction à suivre en [couleur] par-dessus (croquis 85) : chaque flèche est une forme pleine et opaque ; voie
 * conseillée : fond opaque plus lumineux, sans filet (croquis 172) ; les autres flèches en gris opaque #77716A.
 */
fun DrawScope.peinsVoies(
    b: BarreVoies, x: Float, y: Float, couleur: Color, mesure: TextMeasurer?, police: FontFamily? = null, teintes: TeintesVoies = TeintesVoies.SOMBRE,
    tuiles: Boolean = false,
) {
    if (b.voies.isEmpty()) return
    if (tuiles) return peinsVoiesEnTuiles(b, x, y, couleur, mesure, police, teintes)
    val k = density
    val w = b.case.toFloat() * k
    val h = b.hauteur.toFloat() * k
    val cpt = CodeVoies.COMPTEUR.toFloat() * k
    drawRoundRect(teintes.fond, Offset(x, y), Size(b.largeur.toFloat() * k, h), CornerRadius(8 * k))
    var cx = x
    fun compteur(t: String) {
        if (mesure != null) {
            val m = mesure.measure(t, TextStyle(color = teintes.pale, fontSize = (12 * k).toSp(), fontFamily = police), softWrap = false, maxLines = 1)
            drawText(m, topLeft = Offset(cx + (cpt - m.size.width) / 2f, y + (h - m.size.height) / 2f))
        }
        cx += cpt
    }
    if (b.avant > 0) compteur("‹ ${b.avant}")
    val x0 = cx
    val conseille = lerp(teintes.fond, couleur.copy(alpha = 1f), 0.22f)
    b.voies.forEachIndexed { i, l ->
        if (l.conseillee) {
            // La voie à prendre : une case plus lumineuse, sans soulignement (retour du 22 déc.).
            drawRect(conseille, Offset(cx, y), Size(w, h))
        }
        // Les flèches posées dans la case (CaseVoie, en dp) : même taille de case et même trait pour toutes, une
        // marge constante, centrées tête comprise.
        for ((s, d) in CaseVoie.fleches(l.dessus, b.case, b.hauteur)) {
            val suivie = l.conseillee && s == l.suivre
            peinsDessin(d, cx, y, k, if (suivie) couleur else teintes.gris, Color.Transparent)
        }
        if (i > 0) drawLine(
            teintes.trait, Offset(cx, y + 4 * k), Offset(cx, y + h - 4 * k), 1.5f * k,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * k, 4 * k)),
        )
        cx += w
    }
    drawLine(teintes.trait, Offset(x0 + k, y), Offset(x0 + k, y + h), 2 * k)
    drawLine(teintes.trait, Offset(cx - k, y), Offset(cx - k, y + h), 2 * k)
    if (b.apres > 0) compteur("${b.apres} ›")
}

/**
 * Les voies du GPS du téléphone (croquis 175, planche F : « f-voies ») : une tuile arrondie par voie, 4 dp entre
 * elles, sans fond commun ni tireté. La voie à prendre est une tuile plus claire, liserée, sa flèche en [couleur] ;
 * les autres sont en creux, leurs flèches grises. Aucun soulignement.
 */
/**
 * La gorge d'une tuile de voie (« inset 4px 4px 9px » sombre, « inset -3px -3px 7px » clair) : l'ombre du dedans vient
 * du coin haut gauche, la lumière du coin bas droit. Des anneaux décalés, découpés à la tuile, sans flou.
 */
private fun DrawScope.gorge(coin: Offset, taille: Size, rayon: Float) {
    val k = density
    val forme = Path().apply { addRoundRect(RoundRect(Rect(coin, taille), CornerRadius(rayon))) }
    clipPath(forme) {
        // Une ombre du dedans de CSS (« inset d d flou ») : des anneaux de même poids posés sur une cloche de Gauss
        // d'écart-type flou / 2 (ThemeIgor.paliersCloche, comme les ombres du socle), sans marche visible.
        fun dedans(c: Color, decalage: Float, flou: Float) {
            val n = (flou / k).toInt().coerceIn(7, 21)
            val part = c.copy(alpha = c.alpha / n)
            val e = maxOf(taille.width, taille.height)
            for (q in work.igor.commun.theme.ThemeIgor.paliersCloche(n)) {
                // L'anneau i couvre ce qui est à moins de |decalage| + σ·q du bord d'où vient l'ombre.
                val d = decalage + (if (decalage < 0) -1 else 1) * flou / 2 * q.toFloat()
                drawRoundRect(part, Offset(coin.x + d - e / 2, coin.y + d - e / 2), Size(taille.width + e, taille.height + e), CornerRadius(rayon + e / 2), style = Stroke(e))
            }
        }
        dedans(Color.Black.copy(alpha = 0.52f), 4f * k, 9f * k)
        dedans(Matiere.Igor.lumiere, -3f * k, 7f * k)
    }
}

/** La part de la tuile que prend sa flèche. */
private const val PART_FLECHE = 0.7

private fun DrawScope.peinsVoiesEnTuiles(
    b: BarreVoies, x: Float, y: Float, couleur: Color, mesure: TextMeasurer?, police: FontFamily?, teintes: TeintesVoies,
) {
    val k = density
    val w = b.case.toFloat() * k
    val h = b.hauteur.toFloat() * k
    val cpt = CodeVoies.COMPTEUR.toFloat() * k
    val jeu = (if (teintes.prise != null) 2.5f else 2f) * k
    val rayon = CornerRadius(minOf((if (teintes.prise != null) 9 else 10) * k, (w - 2 * jeu) / 3))
    var cx = x
    fun compteur(t: String) {
        if (mesure != null) {
            val m = mesure.measure(t, TextStyle(color = teintes.pale, fontSize = (12 * k).toSp(), fontFamily = police), softWrap = false, maxLines = 1)
            drawText(m, topLeft = Offset(cx + (cpt - m.size.width) / 2f, y + (h - m.size.height) / 2f))
        }
        cx += cpt
    }
    if (b.avant > 0) compteur("‹ ${b.avant}")
    for (l in b.voies) {
        val coin = Offset(cx + jeu, y)
        val taille = Size(w - 2 * jeu, h)
        // Croquis 175 (« f-voies ») : chaque voie est une gorge creusée dans le verre ; celle à prendre s'éclaire
        // (ivoire à 16 %, filet à 30 %), les autres gardent le fond sombre du creux.
        val prise = teintes.prise
        if (prise != null) drawRoundRect(if (l.conseillee) prise else teintes.fond, coin, taille, rayon)
        else drawRoundRect(if (l.conseillee) couleur.copy(alpha = 0.16f) else Matiere.Igor.creux, coin, taille, rayon)
        // Comme en CSS, la gorge reste en dedans du liseré de la voie à prendre (elle ne l'assombrit pas).
        if (prise == null) if (l.conseillee) gorge(Offset(coin.x + k, coin.y + k), Size(taille.width - 2 * k, taille.height - 2 * k), rayon.x - k) else gorge(coin, taille, rayon.x)
        if (l.conseillee && prise == null) drawRoundRect(couleur.copy(alpha = 0.30f), Offset(coin.x + k / 2, coin.y + k / 2), Size(taille.width - k, taille.height - k), rayon, style = Stroke(k))
        // La flèche, fine, dans les deux tiers de la tuile (croquis 172 : 25 dp dans 36 × 38), centrée.
        val fw = b.case * PART_FLECHE; val fh = b.hauteur * PART_FLECHE
        for ((s, d) in CaseVoie.fleches(l.dessus, fw, fh)) {
            val suivie = l.conseillee && s == l.suivre
            peinsDessin(d, cx + ((b.case - fw) / 2).toFloat() * k, y + ((b.hauteur - fh) / 2).toFloat() * k, k, if (suivie) couleur else teintes.gris, Color.Transparent)
        }
        cx += w
    }
    if (b.apres > 0) compteur("${b.apres} ›")
}

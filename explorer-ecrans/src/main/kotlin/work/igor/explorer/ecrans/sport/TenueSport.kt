package work.igor.explorer.ecrans.sport

import work.igor.theme.interrupteur
import work.igor.theme.placeDeChoix
import work.igor.theme.pastilleSuivie
import work.igor.theme.billeQuiRoule
import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.piece
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.explorer.ecrans.ui.BarlowSport
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Teinte
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.SolidColor
import work.igor.commun.theme.ThemeIgor
import work.igor.theme.Lettres
import work.igor.theme.Matiere
import work.igor.theme.dessineFond
import work.igor.theme.Teintes
import work.igor.theme.creux
import work.igor.theme.verre

/**
 * La tenue d'Igor Sport (croquis 175, planches G et H) : la matière « verre et relief » en bleu nuit ([Matiere.Sport]),
 * l'orange de l'actif, les trois niveaux de texte du thème, les chiffres en Rubik. Les cartes, les cases, les pilules et
 * les boutons sortent en relief, sans filet ; les objets du casier et la barre d'onglets sont des plaques de verre ; ce
 * qui flotte sur la carte reste sombre et presque opaque. Les valeurs sont celles des planches (1 px = 1 dp).
 */
object TenueSport {
    /** L'orange d'Igor Sport (« --o » des planches) : l'actif du mode Sport, et lui seul. */
    val orange = work.igor.theme.Teintes.orange
    /** Le texte posé sur un verre orangé (onglet ou filtre choisi, étiquette d'un parcours). */
    val orangeClair = Color(0xFFFF9566)
    /** L'encre posée sur l'orange plein. */
    val encre = Color(0xFF1B0C04)
    val texte = Teintes.texte
    val pale = Teintes.pale
    val sourd = Teintes.sourd
    val ambre = Teintes.ambre
    val vert = Teintes.vert
    val bleu = Teintes.bleu
    val sarcelle = Teintes.sarcelle
    val violet = Teintes.violet
    /** La piste rouge du balisage, adoucie pour le fond de nuit. */
    val pisteRouge = Color(0xFFD9606A)
    /** La matière d'Igor Sport : le bleu nuit du croquis 175. */
    val matiere = Matiere.Sport
    /** Le filet (« --sl ») d'un panneau posé sur la carte, d'un champ et d'une séparation : un bleu clair à 11,5 %. */
    val filet = Color(0x1DAAC3FF)
    /** Le ton du bas d'un relief (les fonds unis posés à la main). */
    val carte = Matiere.Sport.bosseBas
    /** Le ton du haut d'un relief, opaque (les fonds unis). */
    val carteUnie = Matiere.Sport.bosseHaut
    /** Une case posée dans une carte : du blanc à 4 %. */
    val case = Color(0x0AFFFFFF)
    /** Le fond d'une jauge fine (4 dp) : le creux et son ombre intérieure, qui la couvre presque toute. */
    val rail = Color(0xFF0B0F19)
    /** La gorge d'une jauge fine : sombre en haut (l'ombre intérieure), plus claire en bas. */
    val gorge = Brush.verticalGradient(listOf(Color(0xFF060C18), Color(0xFF1D2333)))
    /** Le fond d'un panneau posé sur la carte du monde : la nuit à 92 %. */
    val flottant = Color(0xEB0C1322)
    val nuit = Color(0xFF0C1322)
    /** La matière unie d'une page, sans ses lueurs (pour le fond complet, voir [fondSport]). */
    val fond: Brush = SolidColor(Matiere.Sport.fond)
    /** Le fond d'une feuille qui monte du bas. */
    val feuille = Brush.verticalGradient(listOf(Color(0xFF172238), Color(0xFF0C1322)))
    /** Le filet du haut d'un panneau montant (planche H) : bleu clair à 20 %. */
    val filetFeuille = Color(0x33AAC3FF)
    /** Le bouton principal : l'orange, plus clair en haut. */
    val plein = Brush.verticalGradient(listOf(Color(0xFFFF7A40), Color(0xFFF25A1C)))
    /** La rampe d'une mesure le long d'un tracé : bleu lent, sarcelle, ambre, orange rapide. */
    val rampe = listOf(bleu, sarcelle, ambre, orange)
    /** Les neutres d'Explorer (panneaux partagés, boutons de la carte) vus depuis Igor Sport. */
    val teinte = Teinte(Color(0xFF0E1627), Color(0xFF121B2E), Color(0xFF1A2338), filet, texte, pale, sourd)
}

/**
 * Le fond d'une page d'Igor Sport : la matière bleu nuit et, derrière, la lueur que l'application a à dire (croquis 177 :
 * la couleur de la discipline choisie ou de la séance ouverte, rien sinon), lue dans le socle. [hauteurTotale] : la
 * hauteur (px) de l'écran entier quand la page n'en occupe que le haut (la barre d'onglets est dessous) : la lueur se
 * place sur l'écran, et passe sous la barre.
 */
@androidx.compose.runtime.Composable
fun Modifier.fondSport(hauteurTotale: () -> Int = { 0 }): Modifier {
    val lueurs = work.igor.theme.LocalLueurs.current
    return drawBehind {
        val h = maxOf(size.height, hauteurTotale().toFloat())
        clipRect {
            dessineFond(Matiere.Sport.fond, lueurs?.invoke() ?: work.igor.theme.Lueurs.AUCUNE, work.igor.theme.PlaceLueurs.de(false, size.width, h), size.width, h)
        }
    }
}

/** La part d'une ombre gaussienne encore présente à la distance [d] de son bord (écart type [sigma]) : de 1 (dedans) à 0 (loin). */
internal fun partOmbre(d: Float, sigma: Float): Float {
    // 1 − Φ(d / σ), par l'approximation d'Abramowitz et Stegun de la fonction d'erreur.
    val x = d / (sigma * 1.41421356f); val ax = kotlin.math.abs(x)
    val t = 1f / (1f + 0.3275911f * ax)
    val erf = 1f - (((((1.061405429f * t - 1.453152027f) * t) + 1.421413741f) * t - 0.284496736f) * t + 0.254829592f) * t * kotlin.math.exp(-ax * ax)
    return 0.5f * (1f - if (x >= 0f) erf else -erf)
}

/**
 * L'ombre d'une boîte, sans flou (l'autoradio) et sans palier : des dégradés. Comme en CSS : décalée de ([dx], [dy]),
 * agrandie de [etendue] (négative : rentrée), fondue sur [flou] de part et d'autre de son bord (une gaussienne d'écart
 * type flou / 2), et dessinée seulement HORS de la forme, pour ne pas assombrir une pièce de verre. Quatre bords en
 * dégradé droit, quatre coins en dégradé rond, un cœur plein : aucun anneau, même pour une lueur très légère (des
 * paliers d'alpha trop faibles s'arrondiraient à rien).
 */
internal fun DrawScope.ombreBoite(c: Color, dx: Float, dy: Float, flou: Float, etendue: Float, rayon: Float) =
    OmbreEnImage.pose(this, c, dx, dy, flou, etendue, rayon)

/** Une boîte plus petite que son flou n'atteint jamais la pleine ombre : la part qui en reste. */
internal fun forceDeBoite(s: Size, dx: Float, dy: Float, flou: Float, etendue: Float): Float {
    val l = kotlin.math.round(dx + s.width + etendue) - kotlin.math.round(dx - etendue); val h = kotlin.math.round(dy + s.height + etendue) - kotlin.math.round(dy - etendue)
    if (l <= 0f || h <= 0f) return 0f
    val sigma = kotlin.math.round(flou.coerceAtLeast(1f)) / 2
    return (1f - 2f * partOmbre(l / 2f, sigma)) * (1f - 2f * partOmbre(h / 2f, sigma))
}

/** L'ombre elle-même, à la force de [c], sans tenir compte de la taille de la boîte ([forceDeBoite]) : pour [OmbreEnImage]. */
internal fun DrawScope.ombrePeinte(c: Color, dx: Float, dy: Float, flou: Float, etendue: Float, rayon: Float) {
    val x0 = kotlin.math.round(dx - etendue); val y0 = kotlin.math.round(dy - etendue)
    val x1 = kotlin.math.round(dx + size.width + etendue); val y1 = kotlin.math.round(dy + size.height + etendue)
    if (x1 <= x0 || y1 <= y0) return
    val demi = minOf(x1 - x0, y1 - y0) / 2f
    val f = kotlin.math.round(flou.coerceAtLeast(1f))
    val sigma = f / 2
    // Le flou arrondit les coins : la bande fondue rentre du plus grand des deux, rayon ou flou, sans passer le milieu.
    val m = kotlin.math.floor(maxOf(rayon + etendue, f).coerceAtMost(demi)).coerceAtLeast(0f)
    val force = c.alpha
    val n = 18
    val arrets = Array(n + 1) { i ->
        val d = -m + (m + f) * i / n
        (i.toFloat() / n) to c.copy(alpha = if (i == n) 0f else (force * partOmbre(d, sigma)).coerceIn(0f, 1f))
    }
    val coeur = arrets[0].second
    val ix0 = x0 + m; val iy0 = y0 + m; val ix1 = x1 - m; val iy1 = y1 - m
    val t = m + f
    val forme = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rayon))) }
    clipPath(forme, ClipOp.Difference) {
        if (ix1 > ix0 && iy1 > iy0) drawRect(coeur, Offset(ix0, iy0), Size(ix1 - ix0, iy1 - iy0))
        if (ix1 > ix0) {
            drawRect(Brush.verticalGradient(*arrets, startY = iy0, endY = iy0 - t), Offset(ix0, iy0 - t), Size(ix1 - ix0, t))
            drawRect(Brush.verticalGradient(*arrets, startY = iy1, endY = iy1 + t), Offset(ix0, iy1), Size(ix1 - ix0, t))
        }
        if (iy1 > iy0) {
            drawRect(Brush.horizontalGradient(*arrets, startX = ix0, endX = ix0 - t), Offset(ix0 - t, iy0), Size(t, iy1 - iy0))
            drawRect(Brush.horizontalGradient(*arrets, startX = ix1, endX = ix1 + t), Offset(ix1, iy0), Size(t, iy1 - iy0))
        }
        for ((cx, gx) in listOf(ix0 to ix0 - t, ix1 to ix1)) for ((cy, gy) in listOf(iy0 to iy0 - t, iy1 to iy1))
            drawRect(Brush.radialGradient(*arrets, center = Offset(cx, cy), radius = t), Offset(gx, gy), Size(t, t))
    }
}

/** Le halo d'un rond de rayon [r] centré en [c] (« 0 0 flou étendue ») : un seul dégradé, fondu comme une ombre CSS, hors du rond seulement. */
internal fun DrawScope.haloRond(couleur: Color, c: Offset, r: Float, flou: Float, etendue: Float) {
    val bout = r + etendue + flou
    if (bout <= r) return
    val arrets = ArrayList<Pair<Float, Color>>()
    arrets += 0f to Color.Transparent; arrets += (r / bout - 0.0005f) to Color.Transparent
    val n = 14
    for (i in 0..n) {
        val d = r + (bout - r) * i / n
        arrets += (d / bout) to couleur.copy(alpha = couleur.alpha * partOmbre(d - r - etendue, flou / 2))
    }
    drawCircle(Brush.radialGradient(*arrets.toTypedArray(), center = c, radius = bout), bout, c)
}

/** Le reflet intérieur d'un bord (« inset 0 1px 0 ») : un liseré d'un dp qui suit tout le haut du contour, arrondis compris. */
internal fun DrawScope.refletHaut(c: Color, rayon: Float, dessus: Float = 0f) {
    val e = 1.dp.toPx()
    val forme = Path().apply { addRoundRect(RoundRect(dessus, dessus, size.width - dessus, size.height - dessus, CornerRadius((rayon - dessus).coerceAtLeast(0f)))) }
    val plusBas = Path().apply { addRoundRect(RoundRect(dessus, dessus + e, size.width - dessus, size.height - dessus + e, CornerRadius((rayon - dessus).coerceAtLeast(0f)))) }
    drawPath(Path().apply { op(forme, plusBas, androidx.compose.ui.graphics.PathOperation.Difference) }, c)
}

/** Les deux ombres du relief doux (« --relief-doux ») autour d'une pièce dont le fond n'est pas le relief (pilule choisie, équipement). */
fun Modifier.ombresDouces(rayon: Dp): Modifier = drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    ombreBoite(Color(0x85000000), 4.dp.toPx(), 4.dp.toPx(), 9.dp.toPx(), 0f, r)
    ombreBoite(Matiere.Sport.lumiere, -3.dp.toPx(), -3.dp.toPx(), 8.dp.toPx(), 0f, r)
}

/**
 * Le RELIEF d'Igor Sport (« --relief ») : la pièce sort de la matière, ombre sombre en bas à droite, ombre claire en haut
 * à gauche, dégradé en biais, pas de filet. [doux] : le relief des petites pièces (« --relief-doux » : pilules, cases,
 * boutons, ronds). Les ombres sont fondues comme sur la planche (un palier par dp).
 */
fun Modifier.reliefSport(rayon: Dp, doux: Boolean = false): Modifier = reliefSport(rayon, doux, PartAppui())
private fun Modifier.reliefSport(rayon: Dp, doux: Boolean, appui: PartAppui): Modifier = piece(appui).drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    // Croquis 176 : sous le doigt, les ombres du dehors s'effacent et la pièce se creuse.
    val f = 1f - appui.part
    if (f <= 0f) return@drawBehind
    // Croquis 207 : l'ombre est de la nuit d'Igor Sport, pas du noir ; la lumière vient de l'ardoise.
    val sombre = (if (doux) Color(0xBB0C1220) else Color(0xCC0C1220)).let { if (f == 1f) it else it.copy(alpha = it.alpha * f) }
    val claire = (if (doux) Color(0x4424304A) else Color(0x5524304A)).let { if (f == 1f) it else it.copy(alpha = it.alpha * f) }
    if (doux) {
        ombreBoite(sombre, 4.dp.toPx(), 5.dp.toPx(), 11.dp.toPx(), 0f, r)
        ombreBoite(claire, -2.dp.toPx(), -2.dp.toPx(), 7.dp.toPx(), 0f, r)
    } else {
        ombreBoite(sombre, 6.dp.toPx(), 7.dp.toPx(), 16.dp.toPx(), 0f, r)
        ombreBoite(claire, -3.dp.toPx(), -3.dp.toPx(), 10.dp.toPx(), 0f, r)
    }
}.clip(RoundedCornerShape(rayon)).background(Matiere.Sport.bosse).creuxSousLeDoigt(rayon, appui, Matiere.Sport)
    .then(if (doux) Modifier else Modifier.drawBehind { lisereDeCarte(rayon.toPx().coerceAtMost(size.minDimension / 2)) })

/**
 * Le liseré d'1 dp des cartes de la planche (« border: 1px solid transparent » sur un fond en dégradé) : sous la bordure,
 * le dégradé de la carte se RÉPÈTE. Le haut et la gauche montrent donc sa fin (sombre), le bas et la droite son début
 * (clair). Ici : le même dégradé à 145°, posé en carreaux autour de l'intérieur, et découpé sur l'anneau d'1 dp.
 */
private fun DrawScope.lisereDeCarte(r: Float) {
    val un = 1.dp.toPx(); val wi = size.width - 2 * un; val hi = size.height - 2 * un
    if (wi <= 0f || hi <= 0f) return
    val a = Math.toRadians(145.0); val vx = kotlin.math.sin(a).toFloat(); val vy = -kotlin.math.cos(a).toFloat()
    val demi = (kotlin.math.abs(vx) * wi + kotlin.math.abs(vy) * hi) / 2
    val dedans = Path().apply { addRoundRect(RoundRect(un, un, size.width - un, size.height - un, CornerRadius((r - un).coerceAtLeast(0f)))) }
    clipPath(dedans, ClipOp.Difference) {
        for (i in -1..1) for (j in -1..1) if (i != 0 || j != 0) {
            val x = un + i * wi; val y = un + j * hi; val c = Offset(x + wi / 2, y + hi / 2)
            drawRect(Brush.linearGradient(listOf(Matiere.Sport.bosseHaut, Matiere.Sport.bosseBas), Offset(c.x - vx * demi, c.y - vy * demi), Offset(c.x + vx * demi, c.y + vy * demi)),
                Offset(x, y), Size(wi, hi))
        }
    }
}

/**
 * Garde une cible tactile de [cible] de haut sans changer le dessin : la pièce compte pour [hauteur] dans la page (les
 * cotes de la planche), et sa zone tactile déborde, invisible, au-dessus et au-dessous.
 */
fun Modifier.cibleDebordante(hauteur: Dp, cible: Dp = 48.dp): Modifier = layout { m, c ->
    val h = hauteur.roundToPx(); val t = maxOf(h, cible.roundToPx())
    val p = m.measure(c.copy(minHeight = t, maxHeight = t))
    layout(p.width, h) { p.place(0, (h - t) / 2) }
}

/** Laisse une rangée qui défile sortir de [d] à droite de sa colonne, jusqu'au bord de l'écran (« margin-right: -20px » de la planche). */
fun Modifier.debordeDroite(d: Dp): Modifier = layout { m, c ->
    val plus = d.roundToPx()
    val p = m.measure(if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth + plus, maxWidth = c.maxWidth + plus) else c)
    val l = if (c.hasBoundedWidth) (p.width - plus).coerceAtLeast(0) else p.width
    layout(l, p.height) { p.place(0, 0) }
}

/**
 * Une rangée qui défile de côté : le dessin n'est coupé qu'à gauche et à droite. Au-dessus et au-dessous, les ombres des
 * pastilles gardent leur place : coupées au bord de la rangée, elles laissaient un trait droit (retour du 22 déc. 2026).
 */
fun Modifier.coupe(): Modifier = drawWithContent { clipRect(top = -size.width, bottom = size.height + size.width) { this@drawWithContent.drawContent() } }

/**
 * Le bouton plein d'Igor Sport : l'orange, plus clair en haut, et sa lueur orange diffuse dessous. Comme sur la planche,
 * le dégradé tient dans le cadre d'1 dp (transparent) du bouton et s'y répète : le rang du haut reprend le ton du bas,
 * celui du bas le ton clair du haut ; le reflet blanc est juste sous le cadre, en retrait d'1 dp, et suit les arrondis.
 */
fun Modifier.pleinSport(rayon: Dp): Modifier = pleinSport(rayon, PartAppui())
private fun Modifier.pleinSport(rayon: Dp, appui: PartAppui): Modifier = piece(appui) { enfoncee ->
    // Croquis 176 : le bouton plein s'enfonce d'un seul tenant et sa lueur s'éteint un instant sous le doigt ([enfoncee]).
    ombreBoite(Teintes.orange.copy(alpha = 0.27f * work.igor.commun.theme.Mouvement.lueurSousLeDoigt(enfoncee)), 0f, 8.dp.toPx(), 22.dp.toPx(), 0f, rayon.toPx().coerceAtMost(size.minDimension / 2))
}.clip(RoundedCornerShape(rayon)).drawBehind {
    val un = 1.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color(0xFFFF7A40), Color(0xFFF25A1C)), startY = un, endY = size.height - un))
    drawRect(Color(0xFFF25A1C), Offset.Zero, Size(size.width, un))
    drawRect(Color(0xFFFF7A40), Offset(0f, size.height - un), Size(size.width, un))
}.creuxSousLeDoigt(rayon, appui, Matiere.Sport, plein = true).drawWithContent {
    drawContent()
    refletHaut(Color(0xFFFFB48E), rayon.toPx().coerceAtMost(size.minDimension / 2), 1.dp.toPx())
}

/** La discipline choisie sur le rail de la carte : un rond orange uni et sa lueur diffuse dessous. */
fun Modifier.rondActif(): Modifier = rondActif(PartAppui())
private fun Modifier.rondActif(appui: PartAppui): Modifier = piece(appui) { enfoncee ->
    ombreBoite(Teintes.orange.copy(alpha = 0.7f * work.igor.commun.theme.Mouvement.lueurSousLeDoigt(enfoncee)), 0f, 8.dp.toPx(), 18.dp.toPx(), -6.dp.toPx(), size.minDimension / 2)
}.clip(CircleShape).background(TenueSport.orange).creuxSousLeDoigt(100.dp, appui, Matiere.Sport, plein = true)




/**
 * Une carte d'Igor Sport : un RELIEF bleu nuit, sans filet (deux ombres). [halo] : la couleur qui part du coin haut
 * gauche ; [bord] : le liseré d'une carte active. Le filet neutre ne se dessine plus.
 */
fun Modifier.verreSport(rayon: Dp = 22.dp, bord: Color = TenueSport.filet, halo: Color? = null, forceHalo: Float = 0.14f): Modifier {
    val forme = RoundedCornerShape(rayon)
    return reliefSport(rayon)
        .then(if (halo == null) Modifier else Modifier.drawBehind {
            drawRect(Brush.radialGradient(0f to halo.copy(alpha = forceHalo), 0.58f to Color.Transparent, center = Offset.Zero, radius = size.maxDimension * 1.3f))
        })
        .then(if (bord == TenueSport.filet) Modifier else Modifier.border(1.dp, bord, forme))
}

/** Un creux d'Igor Sport : un champ de saisie, une gorge. [bord] : le liseré de ce qui est rempli ou actif. */
fun Modifier.creuxSport(rayon: Dp, bord: Color? = null): Modifier =
    creux(rayon, Matiere.Sport).then(if (bord == null) Modifier else Modifier.border(1.dp, bord, RoundedCornerShape(rayon)))

/**
 * Ce qui est posé sur la carte (croquis 178) : le bleu nuit d'Igor Sport, plein (ni verre ni flou : demande du 23 décembre), plus clair en haut, son
 * ombre courte dessous ; aucun trait clair en haut. [bord] : un filet pour un état (la recherche ouverte, un bouton allumé).
 */
fun Modifier.flottant(rayon: Dp, bord: Color? = null): Modifier {
    val forme = RoundedCornerShape(rayon)
    val appui = PartAppui()
    return piece(appui).drawBehind { if (appui.part < 1f) ombreBoite(Color.Black.copy(alpha = 0.7f * (1f - appui.part)), 0f, 16.dp.toPx(), 30.dp.toPx(), -14.dp.toPx(), rayon.toPx().coerceAtMost(size.minDimension / 2)) }
        .clip(forme).drawBehind { fondFlottant() }.creuxSousLeDoigt(rayon, appui, Matiere.Sport)
        .then(if (bord == null) Modifier else Modifier.border(1.dp, bord, forme))
}

/** « rgba(150,178,255,.13 → .03) » à 160° sur le bleu nuit plein. */
private fun DrawScope.fondFlottant() {
    drawRect(Color(0xFF0D1424))
    val a = Math.toRadians(160.0); val dx = kotlin.math.sin(a).toFloat(); val dy = -kotlin.math.cos(a).toFloat()
    val demi = (kotlin.math.abs(size.width * dx) + kotlin.math.abs(size.height * dy)) / 2
    val c = Offset(size.width / 2, size.height / 2)
    drawRect(Brush.linearGradient(listOf(Color(0x2196B2FF), Color(0x0896B2FF)), Offset(c.x - dx * demi, c.y - dy * demi), Offset(c.x + dx * demi, c.y + dy * demi)))
}

/** Un titre, un onglet ou un bouton d'Igor Sport : Barlow condensé italique, en capitales. */
@Composable
fun TitreSport(t: String, couleur: Color = TenueSport.texte, taille: TextUnit = 19.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, espace: TextUnit = 0.02.em) =
    Text(t.uppercase(), modifier, style = TextStyle(fontFamily = BarlowSport, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, fontSize = taille,
        color = couleur, letterSpacing = espace, lineHeight = taille * if (taille.value >= 34f) 1f else if (taille.value >= 30f) 1.05f else 1.15f), maxLines = lignes, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** Une étiquette de structure : petites capitales espacées, avec son pictogramme. */
@Composable
fun Etiquette(t: String, modifier: Modifier = Modifier, couleur: Color = TenueSport.pale, picto: String? = null, teintePicto: Color = TenueSport.sourd, taillePicto: Dp = 15.dp, taille: TextUnit = 11.sp, espace: TextUnit = 0.18.em, ligne: Float = 1.4f) =
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        picto?.let { PictoSport(it, teintePicto, taillePicto, Modifier.padding(end = 7.dp)) }
        Text(t.uppercase(), style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Normal, fontSize = taille, color = couleur, letterSpacing = espace, lineHeight = taille * ligne),
            maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }

/**
 * Un chiffre : Rubik. [aligne] : la chasse fixe (« tnum »), que la planche ne met que sur ses grands chiffres (« .num »),
 * les cases de mesure, le chrono et les quatre chiffres du volet d'une séance ; ailleurs le « 1 » garde sa chasse étroite.
 * [espace] : l'interlettrage, quand ce n'est ni 0 ni celui de [serre] (−0,02 em).
 */
@Composable
fun Chiffre(t: String, taille: TextUnit, couleur: Color = TenueSport.texte, modifier: Modifier = Modifier, poids: FontWeight = FontWeight.Normal, serre: Boolean = false, interligne: Float = 1.15f, aligne: Boolean = false, espace: TextUnit? = null) =
    Text(t, modifier, style = TextStyle(fontFamily = Lettres.rubik, fontWeight = poids, fontSize = taille, color = couleur, fontFeatureSettings = if (aligne) "tnum" else null,
        letterSpacing = espace ?: if (serre) (-0.02).em else 0.em, lineHeight = taille * interligne), maxLines = 1)

/** Le texte courant d'Igor Sport : Barlow. */
@Composable
fun Courant(t: String, couleur: Color = TenueSport.pale, taille: TextUnit = 13.sp, modifier: Modifier = Modifier, lignes: Int = Int.MAX_VALUE, poids: FontWeight = FontWeight.Normal) =
    Text(t, modifier, style = TextStyle(fontFamily = Barlow, fontWeight = poids, fontSize = taille, color = couleur, lineHeight = taille * 1.4f), maxLines = lignes,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)

/** Les pictogrammes ajoutés par le croquis 207 (le fichier des autres est fabriqué par un outil). */
private val PICTOS_207 = mapOf(
    "tour" to "M7 19c-3-1-4-4-2.500-7S9 8 10 5.500s5-3 7-.5 2.500 6 1 9-6 5-9 5M6.4 19a1.6 1.6 0 1 1 3.2 0a1.6 1.6 0 1 1 -3.2 0",
    "cible" to "M6 12a6 6 0 1 1 12 0a6 6 0 1 1 -12 0M10.5 12a1.5 1.5 0 1 1 3 0a1.5 1.5 0 1 1 -3 0M12 3v3M12 18v3M3 12h3M18 12h3",
    "points" to "M5.4 12a0.6 0.6 0 1 1 1.2 0a0.6 0.6 0 1 1 -1.2 0M11.4 12a0.6 0.6 0 1 1 1.2 0a0.6 0.6 0 1 1 -1.2 0M17.4 12a0.6 0.6 0 1 1 1.2 0a0.6 0.6 0 1 1 -1.2 0",
    "terre" to "M20.500 12A8.500 8.500 0 1 1 3.500 12A8.500 8.500 0 1 1 20.500 12M3.500 12h17M12 3.500c5 5 5 12 0 17M12 3.500c-5 5-5 12 0 17",
    "etend" to "M9 4H4v5M15 4h5v5M9 20H4v-5M15 20h5v-5",
    "maison" to "M3.500 11.500L12 5l8.500 6.500M6 10v9h12v-9M10.500 19v-5h3v5",
    "recents" to "M4 12a8 8 0 1 0 2.600-5.900L4 8.500M4 4v4.500h4.500M12 8v4.500l3 1.800",
)

/** Un pictogramme au trait d'Igor Sport (PictosSportTrait) ; un nom absent garde le dessin d'Explorer. */
@Composable
fun PictoSport(nom: String, teinte: Color, taille: Dp = 22.dp, modifier: Modifier = Modifier, largeur: Float = PictosSportTrait.LARGEUR) {
    val trait = remember(nom) { (PictosSportTrait.TRACES[nom] ?: PICTOS_207[nom])?.let { PathParser().parsePathString(it).toPath() } }
    if (trait == null) { Picto(nom, teinte, taille, modifier); return }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(trait, teinte, style = Stroke(largeur, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** L'œil d'Igor des planches : un anneau fin et sa pupille, rouges. */
@Composable
fun OeilSport(taille: Dp = 22.dp, modifier: Modifier = Modifier, pupille: Float = 7f) {
    // [pupille] : son diamètre pour un œil de 22 (7 dans un mot d'Igor, 13 au titre d'une feuille, planche H).
    Canvas(modifier.size(taille)) {
        val t = 2.dp.toPx() * size.minDimension / 22.dp.toPx().coerceAtLeast(1f)
        drawCircle(Teintes.rouge, radius = size.minDimension / 2 - t / 2, style = Stroke(t))
        drawCircle(Teintes.rouge, radius = size.minDimension * pupille / 44f)
    }
}

/** Une jauge fine (5 dp) : la part faite dans [couleur], avec sa lueur, dans sa gorge de nuit. */
@Composable
fun JaugeFine(part: Float, modifier: Modifier = Modifier, couleur: Color = TenueSport.orange, hauteur: Dp = 5.dp) {
    val f = part.coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(hauteur).drawBehind {
        val r = 3.dp.toPx()
        drawRoundRect(Color(0xFF0C1220), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
        if (f <= 0f) return@drawBehind
        val l = Size((size.width * f).coerceAtLeast(size.height), size.height)
        inset(0f, 0f, size.width - l.width, 0f) { ombreBoite(couleur.copy(alpha = 0.4f), 0f, 0f, 10.dp.toPx(), 0f, r) }
        drawRoundRect(couleur, size = l, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r))
    })
}

/** Une pastille choisie (croquis 207) : un verre chaud, son anneau orange et sa lueur. */
fun Modifier.pastilleChoisie(rayon: Dp): Modifier {
    val forme = RoundedCornerShape(rayon)
    return drawBehind { ombreBoite(Color(0x33FF6B2C), 0f, 0f, 18.dp.toPx(), 0f, rayon.toPx().coerceAtMost(size.minDimension / 2)) }
        .clip(forme).background(work.igor.theme.degradeEnBiais(145f, Color(0xFF38242A), Color(0xFF241A22))).border(1.3.dp, Color(0x99FF6B2C), forme)
}

/**
 * Une pilule (filtre, onglet, étiquette) : en relief au repos, en verre orangé quand elle est [choisie]. [plein] :
 * l'aplat d'une étiquette (l'orange de la discipline, ou une autre couleur claire). [petite] : 26 dp au lieu de 34.
 * Une pilule qui se touche garde une cible de 48 dp de haut, qui déborde sans changer le dessin.
 */
@Composable
fun Pilule(
    t: String, modifier: Modifier = Modifier, choisie: Boolean = false, petite: Boolean = false, plein: Color? = null, picto: String? = null,
    teintePicto: Color? = null, onClick: (() -> Unit)? = null, avant: (@Composable () -> Unit)? = null,
) {
    val h = if (petite) 26.dp else 36.dp
    val forme = RoundedCornerShape(h / 2)
    val encre = when { plein == TenueSport.orange -> TenueSport.encre; plein != null -> Color(0xFF141516); choisie -> TenueSport.orangeClair; else -> TenueSport.pale }
    val corps = Modifier.height(h)
        .then(when {
            plein != null -> Modifier.ombresDouces(h / 2).clip(forme).background(plein)
            choisie -> Modifier.pastilleChoisie(h / 2)
            else -> Modifier.reliefSport(h / 2, doux = true)
        })
        // La planche : 14 de marge (10 pour une petite) PLUS le filet d'1 dp de chaque côté, que le relief ne dessine pas.
        .padding(start = if (petite) 11.dp else 15.dp, end = if (petite) 11.dp else 14.5.dp)
    val contenu: @Composable () -> Unit = {
        Row(corps, verticalAlignment = Alignment.CenterVertically) {
            avant?.invoke()
            picto?.let { PictoSport(it, if (choisie || plein != null) encre else teintePicto ?: encre, if (petite) 13.dp else 18.dp, Modifier.padding(end = if (petite) 6.dp else 8.dp)) }
            TitreSport(t, encre, if (petite) 13.5.sp else 15.sp, lignes = 1, espace = 0.02.em)
        }
    }
    if (onClick == null) Box(modifier) { contenu() }
    else Box(modifier.cibleDebordante(h).clickable(role = Role.Tab, onClick = onClick).semantics { selected = choisie }, contentAlignment = Alignment.Center) { contenu() }
}

/** Un creux dans le volet (croquis 207) : une mesure, un champ. */
fun Modifier.creuxDoux(rayon: Dp): Modifier = creux(rayon, CREUX_SPORT)
private val CREUX_SPORT = Matiere(Color(0xFF182033), Color(0xFF1E2940), Color(0xFF141B2C), Color(0xFF131A2A), Color(0x4026314A), Color.Transparent, Color.Transparent)

/**
 * Une case de mesure (« DISTANCE 14,2 km ») : l'intitulé en petites capitales, la valeur en Rubik, l'unité en petit.
 * [marge] : la marge de gauche (plus étroite quand quatre cases tiennent sur une ligne du volet d'une séance).
 */
@Composable
fun CaseMesure(titre: String, valeur: String, modifier: Modifier = Modifier, unite: String? = null, couleur: Color = TenueSport.texte, sport: Boolean = false, marge: Dp = 11.dp) {
    Column(modifier.creuxDoux(15.dp).padding(start = marge + 1.dp, end = 4.dp, top = 10.dp, bottom = 10.dp)) {
        // L'intitulé ne se coupe pas (« À votre rythme » sur un écran de 393 dp) : il déborde au besoin sur la marge.
        Text(titre.uppercase(), style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Medium, fontSize = 10.sp, color = TenueSport.pale, letterSpacing = 0.1.em, lineHeight = 13.sp),
            maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Visible)
        Row(Modifier.padding(top = 3.dp), verticalAlignment = Alignment.Bottom) {
            if (sport) TitreSport(valeur, couleur, 17.sp, Modifier.offset(y = 1.dp), lignes = 1) else Chiffre(valeur, 18.sp, couleur, aligne = true)
            unite?.let { Courant(it, TenueSport.pale, 12.sp, Modifier.padding(start = 3.dp, bottom = 2.dp), lignes = 1) }
        }
    }
}

/** Sépare « 14,2 km » en sa valeur et son unité (la dernière partie, si elle ne porte pas de chiffre). */
fun valeurEtUnite(t: String): Pair<String, String?> {
    val i = t.lastIndexOf(' ')
    if (i <= 0) return t to null
    val u = t.substring(i + 1)
    val avant = t.substring(0, i)
    return if (u.any(Char::isDigit) || u.length > 3 || avant.none(Char::isDigit) || avant.endsWith(" h")) t to null else avant to u
}

/**
 * Un bouton d'Igor Sport (52 dp, en pilule) : [principal], l'orange plein en relief, un seul par écran ; sinon un relief.
 * « → » dans le texte devient la flèche au trait ; [picto] se pose devant.
 */
@Composable
fun BoutonTenue(t: String, modifier: Modifier = Modifier, principal: Boolean = false, actif: Boolean = true, hauteur: Dp = 52.dp, picto: String? = null, onClick: () -> Unit) {
    // Sans action possible, le bouton principal n'est pas un orange sali : un creux, son texte pâle.
    val eteint = principal && !actif
    val encre = if (eteint) TenueSport.pale else if (principal) TenueSport.encre else TenueSport.texte
    val court = hauteur < 48.dp
    val retour = picto == "chevron-left"
    // Le bouton prend la largeur qu'on lui donne (poids, pleine largeur) ; sinon celle de son texte.
    // Un bouton court (40) garde une cible de 48 qui déborde, sans changer sa place dans la page.
    Box(modifier.then(if (court) Modifier.cibleDebordante(hauteur) else Modifier.height(hauteur)).clickable(enabled = actif, role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center, propagateMinConstraints = true) {
        Row(Modifier.requiredHeight(hauteur)
            .then(if (eteint) Modifier.creuxSport(hauteur / 2) else if (principal) Modifier.pleinSport(hauteur / 2) else Modifier.reliefSport(hauteur / 2, doux = true))
            .then(if (actif || eteint) Modifier else Modifier.drawWithContent { drawContent(); drawRect(Color(0x99080C16)) })
            // Les marges de la planche : 20 ; 16 pour un bouton court ; « Retour » serre son chevron (8 à gauche, 14 à droite).
            // Sur un écran étroit, les marges cèdent (jusqu'à 8) plutôt que de couper le texte.
            .layout { m, c ->
                val g = (if (retour) 10.5.dp else if (court) 16.dp else 20.dp).roundToPx(); val d = (if (retour) 14.dp else if (court) 16.dp else 20.dp).roundToPx()
                val mini = 8.dp.roundToPx()
                val q = m.measure(c.copy(minWidth = 0, maxWidth = if (c.hasBoundedWidth) (c.maxWidth - 2 * mini).coerceAtLeast(0) else c.maxWidth))
                val voulu = q.width + g + d
                val l = if (c.hasBoundedWidth) voulu.coerceIn(c.minWidth, c.maxWidth) else maxOf(voulu, c.minWidth)
                layout(l, q.height) { q.place(if (l == voulu) g else (l - q.width) / 2, 0) }
            },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            picto?.let { PictoSport(it, encre, if (retour) 15.dp else 18.dp, Modifier.padding(end = if (retour) 3.5.dp else 9.dp)) }
            val bouts = t.split("→").map { it.trim() }
            bouts.forEachIndexed { i, b ->
                if (i > 0) PictoSport("fleche", encre, 18.dp, Modifier.padding(horizontal = if (b.isEmpty() || bouts[i - 1].isEmpty()) 0.dp else 9.dp).padding(end = if (bouts[i - 1].isEmpty()) 9.dp else 0.dp))
                if (b.isNotEmpty()) TitreSport(b, encre, if (principal) if (court) 17.sp else 18.sp else if (court) 15.sp else 17.sp, lignes = 1, espace = 0.02.em)
            }
        }
    }
}

/** L'interrupteur d'Igor Sport (50 × 30) : allumé, un verre orangé, son liseré et la bille orange ; éteint, une gorge en creux et une bille grise. */
@Composable
fun InterrupteurSport(allume: Boolean, nom: String, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(14.dp)
    Box(modifier.size(58.dp, 48.dp).interrupteur(allume) { onChange(!allume) }
        .semantics { contentDescription = nom; stateDescription = if (allume) "allumé" else "éteint" }, contentAlignment = Alignment.CenterEnd) {
        Box(Modifier.size(50.dp, 28.dp)
            .then(if (allume) Modifier.clip(forme).background(Color(0xFF5A2F1C)) else Modifier.creuxDoux(14.dp))) {
            Box(Modifier.align(if (allume) Alignment.CenterEnd else Alignment.CenterStart).offset(x = if (allume) (-4).dp else 4.dp).billeQuiRoule(allume, 20.dp)
                .size(20.dp).then(if (allume) Modifier.drawBehind { ombreBoite(Color(0x88FF6B2C), 0f, 0f, 10.dp.toPx(), 0f, size.minDimension / 2) } else Modifier).clip(CircleShape).background(if (allume) Color(0xFFFF7A40) else TenueSport.sourd))
        }
    }
}

/**
 * Des choix côte à côte, neutres, sur un fond assombri et son filet : la case choisie simplement plus claire. [etendu] :
 * les cases se partagent la largeur. Sinon, quand elles ne tiennent pas, la bande reste ouverte à droite et sort de
 * l'écran (planche H) ; elle défile.
 */
@Composable
fun SegmentsSport(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, etendu: Boolean = false, onChoix: (Int) -> Unit) {
    val forme = RoundedCornerShape(15.dp)
    // Le cadre de la planche fait 44 : 34 de case, 4 de marge et le filet d'1 dp. Il dépasse d'1 dp en haut et en bas de
    // la place qu'il prend dans la page (42), pour ne rien déplacer autour.
    val bande = Modifier.layout { m, c ->
        val p = m.measure(c); val un = 1.dp.roundToPx()
        layout(p.width, (p.height - 2 * un).coerceAtLeast(0)) { p.place(0, -un) }
    }.creuxDoux(17.dp).padding(4.dp)
    // Croquis 176 : la case claire glisse d'un choix à l'autre (220 ms) et prend la largeur du mot.
    val places = remember { work.igor.theme.PlacesChoix() }
    val pastille = Modifier.pastilleSuivie(places, choisi, noms.size) { x, l ->
        translate(x, 0f) { drawRoundRect(Brush.linearGradient(listOf(Color(0xFF2A3752), Color(0xFF1E2940)), Offset.Zero, Offset(l * 0.7f, size.height)), size = Size(l, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(13.dp.toPx())) }
    }
    @Composable fun RowScope.cases() = noms.forEachIndexed { i, n ->
        val oui = i == choisi
        Box((if (etendu) Modifier.weight(1f) else Modifier).placeDeChoix(places, i).height(33.dp).clip(RoundedCornerShape(13.dp))
            .clickable(role = Role.Tab) { onChoix(i) }.semantics { selected = oui }.padding(horizontal = if (etendu) 0.dp else 13.dp), contentAlignment = Alignment.Center) {
            Courant(n, if (oui) TenueSport.texte else TenueSport.pale, 14.sp, lignes = 1)
        }
    }
    if (etendu) { Row(modifier.fillMaxWidth().then(bande).then(pastille), horizontalArrangement = Arrangement.spacedBy(2.dp)) { cases() }; return }
    val marge = 20.dp
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
        val place = constraints.maxWidth
        Box(Modifier.debordeDroite(marge).horizontalScroll(rememberScrollState())) {
            Row(Modifier.layout { m, c ->
                // Tout tient : la bande prend la largeur de la colonne. Sinon elle dépasse l'écran, son bout droit hors champ.
                val voulu = m.maxIntrinsicWidth(c.maxHeight)
                val l = if (voulu <= place) place else voulu + 2 * marge.roundToPx()
                val q = m.measure(c.copy(minWidth = l, maxWidth = l))
                layout(q.width, q.height) { q.place(0, 0) }
            }.then(bande).then(pastille), horizontalArrangement = Arrangement.spacedBy(2.dp)) { cases() }
        }
    }
}

/** Prend [d] de moins dans la page sans bouger : ce qui SUIT remonte de [d] (une « marge négative » du bas). */
fun Modifier.remonteApres(d: Dp): Modifier = layout { m, c ->
    val p = m.measure(c); val r = d.roundToPx()
    layout(p.width, (p.height - r).coerceAtLeast(0)) { p.place(0, 0) }
}

/** Remonte ce qui suit de [d] (la « marge négative » d'une planche) : l'élément garde sa taille, il prend [d] de moins. */
fun Modifier.remonte(d: Dp): Modifier = layout { m, c ->
    val p = m.measure(c); val r = d.roundToPx()
    layout(p.width, (p.height - r).coerceAtLeast(0)) { p.place(0, -r) }
}

/**
 * La glissière d'Igor Sport (planche H) : un fil de 4 dp sur toute la largeur, la part réglée claire, un bouton rond de
 * 20 dont le centre court d'un bord à l'autre ; 22 dp de haut au dessin, 48 au doigt. Le geste est celui de Material.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun GlissiereSport(valeur: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, plage: ClosedFloatingPointRange<Float> = 0f..1f, pas: Int = 0) {
    // Material rentre le fil d'un demi-bouton de chaque côté : la glissière déborde d'autant, le fil retrouve toute la largeur.
    val large = Modifier.layout { m, c ->
        val d = 10.dp.roundToPx()
        val p = m.measure(if (c.hasBoundedWidth) c.copy(minWidth = c.maxWidth + 2 * d, maxWidth = c.maxWidth + 2 * d) else c)
        layout(if (c.hasBoundedWidth) c.maxWidth else p.width, p.height) { p.place(if (c.hasBoundedWidth) -d else 0, 0) }
    }
    androidx.compose.material3.Slider(valeur, work.igor.theme.avecCrans(valeur, plage, onChange = onChange), modifier.cibleDebordante(22.dp).then(large), valueRange = plage, steps = pas,
        thumb = { Box(Modifier.size(20.dp).drawBehind { ombreBoite(Color(0x80000000), 0f, 4.dp.toPx(), 10.dp.toPx(), 0f, size.minDimension / 2) }.clip(CircleShape).background(TenueSport.texte)) },
        track = { e ->
            val part = ((e.value - e.valueRange.start) / (e.valueRange.endInclusive - e.valueRange.start).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0x17FFFFFF))) {
                Box(Modifier.fillMaxWidth(part).height(4.dp).background(TenueSport.texte.copy(alpha = 0.55f)))
            }
        })
}

/** Le curseur d'un réglage (croquis 212) : la part réglée orange dans sa gorge de nuit, un bouton rond en relief et son anneau. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CurseurSport(nom: String, valeur: Int, plage: IntRange, pas: Int, modifier: Modifier = Modifier, onChange: (Int) -> Unit) {
    val p = plage.first.toFloat()..plage.last.toFloat()
    fun juste(v: Float) = (plage.first + Math.round((v - plage.first) / pas) * pas).coerceIn(plage)
    androidx.compose.material3.Slider(valeur.toFloat(), work.igor.theme.avecCrans(valeur.toFloat(), p, pas.toFloat()) { onChange(juste(it)) }, modifier.fillMaxWidth().cibleDebordante(26.dp).semantics { contentDescription = nom }, valueRange = p,
        thumb = { Box(Modifier.size(26.dp).drawBehind { ombreBoite(Color(0xFF070B14), 3.dp.toPx(), 4.dp.toPx(), 10.dp.toPx(), 0f, size.minDimension / 2) }.clip(CircleShape)
            .background(work.igor.theme.degradeEnBiais(145f, Color(0xFF33415F), Color(0xFF1B2438))).border(1.4.dp, Color(0xAAFF6B2C), CircleShape)) },
        track = { e ->
            val part = ((e.value - p.start) / (p.endInclusive - p.start)).coerceIn(0f, 1f)
            // Material rentre le fil d'un demi-bouton de chaque côté : il se dessine jusqu'aux bords.
            Box(Modifier.fillMaxWidth().height(6.dp).drawBehind {
                val b = 13.dp.toPx(); val r = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
                drawRoundRect(Color(0xFF0C1220), Offset(-b, 0f), Size(size.width + 2 * b, size.height), r)
                drawRoundRect(TenueSport.orange, Offset(-b, 0f), Size(b + size.width * part, size.height), r)
            })
        })
}

/** Un bouton flottant de la carte d'une séance (50 × 50, coins de 17) ; [actif] : le filet orange de l'état. */
@Composable
fun BoutonFlottant(nom: String, modifier: Modifier = Modifier, actif: Boolean = false, onClick: () -> Unit, contenu: @Composable () -> Unit) =
    Box(modifier.size(50.dp).flottant(17.dp, if (actif) TenueSport.orange.copy(alpha = 0.5f) else null)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) { contenu() }

/** Une ligne qui mène ailleurs (planche H) : un filet au-dessus, le texte, un petit chevron ; [hauteur] au dessin, 48 dp au doigt (la zone déborde). */
@Composable
fun LienSport(t: String, modifier: Modifier = Modifier, filet: Boolean = true, hauteur: Dp = 39.dp, onClick: () -> Unit) =
    Column(modifier.fillMaxWidth()) {
        if (filet) Box(Modifier.fillMaxWidth().height(1.dp).background(TenueSport.filet))
        Row(Modifier.fillMaxWidth().cibleDebordante(hauteur).clickable(role = Role.Button, onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
            Courant(t, TenueSport.texte, 14.5.sp, Modifier.weight(1f), lignes = 1, poids = FontWeight.Medium)
            PictoSport("chevron-right", TenueSport.sourd, 16.dp)
        }
    }

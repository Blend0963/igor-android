package work.igor.explorer.ecrans.bloc

import work.igor.theme.partGlissante
import work.igor.theme.couleurVivante
import work.igor.theme.placeDeChoix
import work.igor.theme.PlacesChoix
import work.igor.theme.MatiereGlissante
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.bloc.FamilleBloc
import work.igor.explorer.ecrans.ui.Chiffres
import work.igor.explorer.ecrans.ui.Picto
import work.igor.explorer.ecrans.ui.Teinte
import work.igor.explorer.ecrans.ui.Texte
import work.igor.explorer.ecrans.ui.VerreVolet
import work.igor.explorer.ecrans.ui.degradeEnBiais
import work.igor.explorer.ecrans.ui.ombreEnDegrades
import work.igor.explorer.ecrans.ui.refletCarte
import work.igor.theme.PartAppui
import work.igor.theme.creuxSousLeDoigt
import work.igor.theme.piece

/*
 * La matière du croquis 200 : un seul gris, sans teinte ; le verre (la ville floutée, un voile à 62 %), le relief posé
 * dedans et le creux. Aucun effet n'est coupé : une ombre s'éteint avant le bord de ce qui la porte.
 */

internal val FOND = Color(0xFF202020)
internal val CLAIR = Color(0xFFECE7DE)
internal val DOUX = Color(0xFFB3ADA3)
internal val CASSE = Color(0xFFD5CFC5)
internal val ROUGE = Color(0xFFE5343D)
internal val ENCRE = Color(0xFF1D160B)
private val POIGNEE = Color(0xFF8B867D)
internal val VERRE = Color(0x9E282828)
internal val BARRE = Color(0xCC1C1C1C)
internal val NOM = Color(0xDB1E1E1E)
internal val FILET = Color(0x0DFFFFFF)
internal val FamilleBloc.couleur get() = Color(rouge, vert, bleu)

/** La teinte des panneaux d'Explorer dans la maquette : les mêmes gris que le croquis, sur le même verre. */
internal val TEINTE_BLOC: Teinte = Teinte.SOMBRE.copy(
    fond = Color(0xFF282828), carte = Color(0xFF292929), carte2 = Color(0xFF343434), trait = Color(0xFF3B3B3B),
    texte = CLAIR, pale = DOUX, sourd = Color(0xFF9C968C), fume = VERRE,
    verre = VerreVolet(Color(40, 40, 40), Color(40, 40, 40), Color(40, 40, 40), DOUX, Color(0xFF9C968C), Color(52, 52, 52), Color(41, 41, 41), Color(23, 23, 23)),
).dansVolet().copy(base = null)

private fun DrawScope.forme(rayon: Float) = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(rayon.coerceAtMost(size.minDimension / 2)))) }

private class Ombre(val dx: Float, val dy: Float, val flou: Float, val c: Color)
private val OMBRE_VERRE = Ombre(0f, 10f, 26f, Color(0x55000000))
private val OMBRES_POSE = arrayOf(Ombre(-2f, -2f, 7f, Color(0x08FFFFFF)), Ombre(4f, 5f, 12f, Color(0x77000000)))

/** Des ombres de CSS (dx, dy, flou, couleur), hors de la forme : le verre est translucide, elles ne doivent pas s'y voir. */
private fun DrawScope.ombres(rayon: Dp, force: Float, vararg o: Ombre) {
    if (force <= 0f) return
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
    clipPath(forme(r), ClipOp.Difference) {
        for (x in o) ombreEnDegrades(x.c.copy(alpha = x.c.alpha * force), x.dy.dp.toPx(), x.flou.dp.toPx(), 0f, r, dx = x.dx.dp.toPx())
    }
}

/** Le verre : la carte floutée derrière, le voile gris, l'ombre dessous. */
@Composable
internal fun Modifier.verreBloc(rayon: Dp = 26.dp, voile: Color = VERRE): Modifier = this
    .drawBehind { ombres(rayon, 1f, OMBRE_VERRE) }.clip(RoundedCornerShape(rayon)).refletCarte().background(voile)

/** La barre du bas : le même verre, plus sombre, sans ombre ni filet au-dessus. */
@Composable
internal fun Modifier.verreBarre(forme: androidx.compose.ui.graphics.Shape): Modifier = this.clip(forme).refletCarte().background(BARRE)

/** Une pièce posée : le dégradé en biais et ses deux ombres. Elle s'enfonce sous le doigt. */
@Composable
internal fun Modifier.poseBloc(rayon: Dp = 18.dp, de: Color = Color(0xFF343434), a: Color = Color(0xFF292929)): Modifier {
    val appui = remember { PartAppui() }
    return this.piece(appui).drawBehind { ombres(rayon, 1f - appui.part, *OMBRES_POSE) }.clip(RoundedCornerShape(rayon))
        .drawBehind { drawRect(degradeEnBiais(145f, listOf(de, a))) }.creuxSousLeDoigt(rayon, appui)
}

/** Un creux : le fond sombre et l'ombre du bord (« inset 0 2px 6px »), en anneaux qui se resserrent. */
internal fun Modifier.creuxBloc(rayon: Dp): Modifier = this.clip(RoundedCornerShape(rayon)).background(Color(0xFF171717)).drawBehind {
    val r = rayon.toPx().coerceAtMost(size.minDimension / 2); val pas = 6; val e = 8.dp.toPx()
    for (i in 0 until pas) {
        val g = 3.dp.toPx() * (1f - i / (pas - 1f))
        drawRoundRect(Color.Black.copy(alpha = .6f / pas), Offset(-e / 2 + g / 2, -e / 2 + g / 2 + 1.dp.toPx()), Size(size.width + e - g, size.height + e - g), CornerRadius(r + (e - g) / 2), style = Stroke(e))
    }
}

/** Le bouton plein, ambre. */
@Composable
internal fun BoutonOr(texte: String, picto: String?, modifier: Modifier = Modifier, actif: Boolean = true, onClick: () -> Unit) {
    val appui = remember { PartAppui() }
    Row(
        modifier.piece(appui).height(48.dp).drawBehind { if (actif) ombres(24.dp, 1f - appui.part, Ombre(0f, 5f, 14f, Color(0x66000000))) }
            .clip(RoundedCornerShape(24.dp))
            .drawBehind { drawRect(degradeEnBiais(145f, listOf(Color(0xFFEEB95C), Color(0xFFCF9138))), alpha = if (actif) 1f else .4f) }
            .creuxSousLeDoigt(24.dp, appui, plein = true)
            .clickable(enabled = actif, role = Role.Button, onClick = onClick).padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picto != null) Trait(picto, ENCRE, 19.dp)
        Texte(texte, ENCRE, 17.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

/** « Annuler », « Continuer » : un bouton posé ; [rouge] : celui qui arrête. */
@Composable
internal fun BoutonGris(texte: String, modifier: Modifier = Modifier, hauteur: Dp = 48.dp, rouge: Boolean = false, onClick: () -> Unit) =
    Box(
        modifier.height(hauteur).then(if (rouge) Modifier.poseBloc(24.dp, Color(0xFFC8242D), Color(0xFFC8242D)) else Modifier.poseBloc(24.dp))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Texte(texte, CLAIR, 16.sp, poids = FontWeight.Medium, lignes = 1) }

/** Un bouton de verre posé sur la carte. */
@Composable
internal fun RondVerre(nom: String, onClick: () -> Unit, modifier: Modifier = Modifier, taille: Dp = 50.dp, rayon: Dp = 17.dp, tenu: Boolean = false, contenu: @Composable () -> Unit) =
    Box(modifier.size(taille).verreBloc(rayon).then(if (tenu) Modifier.drawBehind { drawRect(degradeEnBiais(145f, listOf(Color(0xFF565656), Color(0xFF404040)))) } else Modifier).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) { contenu() }

/** L'œil d'Igor posé sur le verre : l'anneau, la pupille, un fond sombre. */
@Composable
internal fun OeilBloc(taille: Dp = 42.dp, modifier: Modifier = Modifier) = Canvas(modifier.size(taille)) {
    val e = 2.5.dp.toPx(); val r = size.minDimension / 2
    drawCircle(Color(0xFF1C1A1A), r); drawCircle(ROUGE, r - e / 2, style = Stroke(e)); drawCircle(ROUGE, 6.dp.toPx())
}

/** Une petite étiquette (« AUTOUR DE VOUS »). */
@Composable
internal fun Etiquette(t: String, modifier: Modifier = Modifier) = Texte(t, DOUX, 12.5.sp, modifier, espacement = .5.sp, lignes = 1)

/** La poignée d'un volet, couchée (téléphone plié) ou debout (déplié). */
@Composable
internal fun TraitPoignee(modifier: Modifier = Modifier, debout: Boolean = false, longueur: Dp = 38.dp) =
    Box(modifier.size(if (debout) 4.dp else longueur, if (debout) longueur else 4.dp).background(POIGNEE, RoundedCornerShape(2.dp)))

/** Des lignes dans une même pièce posée. */
@Composable
internal fun Lignes(modifier: Modifier = Modifier, contenu: @Composable () -> Unit) = Column(modifier.fillMaxWidth().poseBloc()) { contenu() }

/** Une ligne de 56 dp ; un filet la sépare de celle du dessus. */
@Composable
internal fun Ligne(premiere: Boolean, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, contenu: @Composable RowScope.() -> Unit) = Row(
    modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .drawBehind { if (!premiere) drawRect(FILET, size = Size(size.width, 1.dp.toPx())) }
        .heightIn(min = if (premiere) 56.dp else 57.dp).padding(start = 14.dp, end = 14.dp, top = if (premiere) 10.dp else 11.dp, bottom = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically, content = contenu,
)

/** L'interrupteur du croquis : 46 × 27 (38 × 23 dans une tuile), ambre quand il est allumé. */
@Composable
internal fun BasculeBloc(allume: Boolean, petite: Boolean = false) {
    val x = animateFloatAsState(if (allume) 1f else 0f, tween(200), label = "bascule")
    Canvas(if (petite) Modifier.size(38.dp, 23.dp) else Modifier.size(46.dp, 27.dp)) {
        val p = x.value
        drawRoundRect(lerp(Color(0xFF141414), Color(0xFF7A5A24), p), cornerRadius = CornerRadius(size.height / 2))
        drawCircle(lerp(Color(0xFF7B766E), Color(0xFFF0BD63), p), (if (petite) 7.5f else 9.5f).dp.toPx(), Offset((if (petite) 11.5f + 15 * p else 13.5f + 19 * p).dp.toPx(), size.height / 2))
    }
}

/** Le choix exclusif dans une gorge (« Quartier · Ville · Pays · La Terre »). */
@Composable
internal fun Segments(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) =
    Box(modifier.fillMaxWidth().height(39.dp).creuxBloc(19.dp).padding(3.dp)) {
        val places = remember { PlacesChoix() }
        MatiereGlissante(places, choisi, noms.size, Modifier.poseBloc(16.dp, Color(0xFF424242), Color(0xFF303030)))
        Row(Modifier.fillMaxWidth()) { noms.forEachIndexed { i, n ->
            val la = i == choisi
            Box(
                Modifier.weight(1f).placeDeChoix(places, i).height(33.dp).clip(RoundedCornerShape(16.dp))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onChoix(i) },
                contentAlignment = Alignment.Center,
            ) { Texte(n, couleurVivante(if (la) Color.White else DOUX), 14.sp, poids = FontWeight.Medium, lignes = 1) }
        } }
    }

private val COURBE_PASTILLE = androidx.compose.animation.core.CubicBezierEasing(.25f, 1.15f, .35f, 1f)

/** La barre des hauteurs, toujours en bas : une pastille en relief glisse sous celle où l'on est, un trait rouge la souligne. */
@Composable
internal fun BarreHauteurs(noms: List<String>, choisi: Int, modifier: Modifier = Modifier, onChoix: (Int) -> Unit) =
    Box(modifier.height(62.dp).verreBloc(31.dp, Color(0xD11C1C1C)).padding(6.dp)) {
        val i = animateFloatAsState(choisi.toFloat(), tween(450, easing = COURBE_PASTILLE), label = "hauteur")
        Box(Modifier.fillMaxWidth(1f / noms.size).height(50.dp).graphicsLayer { translationX = i.value * size.width; compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha }
            .drawBehind { ombres(25.dp, 1f, Ombre(0f, 3f, 8f, Color(0x88000000))) }.clip(RoundedCornerShape(25.dp))
            .drawBehind { drawRect(degradeEnBiais(145f, listOf(Color(0xFF464646), Color(0xFF313131)))) })
        Row(Modifier.fillMaxWidth()) {
            noms.forEachIndexed { n, nom ->
                val la = n == choisi; val k by androidx.compose.animation.animateColorAsState(if (la) Color.White else DOUX, tween(250), label = "nom")
                Box(Modifier.weight(1f).height(50.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onChoix(n) }.semantics { selected = la }, contentAlignment = Alignment.Center) {
                    Texte(nom, k, 15.sp, poids = FontWeight.Medium, lignes = 1)
                    if (la) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).size(18.dp, 3.dp).background(ROUGE, RoundedCornerShape(2.dp)))
                }
            }
        }
    }

/** Une pilule (« Transports », « Éviter les péages ») ; [couleur] : celle de ce qu'elle a choisi, null si elle ne l'est pas. */
@Composable
internal fun Pilule(texte: String, picto: String?, couleur: Color? = null, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // Le choix s'allume et s'éteint en fondu : sa couleur monte sur le relief ordinaire.
    val part = partGlissante(if (couleur != null) 1f else 0f).value
    val derniere = remember { arrayOf(couleur) }; if (couleur != null) derniere[0] = couleur
    val teinte = derniere[0]
    val matiere = if (teinte != null && part > 0f && part < 1f) Modifier.poseBloc(19.dp, Color(0xFF383838), Color(0xFF2B2B2B))
        .drawBehind { drawRect(degradeEnBiais(145f, listOf(teinte.copy(alpha = .5f * part), teinte.copy(alpha = .26f * part)))) }
    else if (couleur == null) Modifier.poseBloc(19.dp, Color(0xFF383838), Color(0xFF2B2B2B)) else Modifier
        .drawBehind { ombres(19.dp, 1f, Ombre(3f, 3f, 8f, Color(0x66000000))) }.clip(RoundedCornerShape(19.dp))
        .drawBehind { drawRect(degradeEnBiais(145f, listOf(couleur.copy(alpha = .5f), couleur.copy(alpha = .26f)))) }
    Row(
        modifier.height(38.dp).then(matiere).clickable(role = Role.Button, onClick = onClick).padding(start = if (picto == null) 14.dp else 11.dp, end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picto != null) Trait(picto, CLAIR, 18.dp)
        Texte(texte, CLAIR, 14.5.sp, poids = FontWeight.Medium, lignes = 1)
    }
}

/** Un pictogramme au trait du croquis 200 (grille de 24) ; « P » s'écrit ; un nom d'Explorer garde son dessin. */
@Composable
internal fun Trait(nom: String, couleur: Color, taille: Dp = 21.dp, modifier: Modifier = Modifier, lettre: TextUnit = 15.sp) {
    if (nom == "P") {
        Box(modifier.size(taille), contentAlignment = Alignment.Center) { Chiffres("P", couleur, lettre, poids = FontWeight.Medium) }
        return
    }
    val d = remember(nom) { PICTOS[nom]?.let { PathParser().parsePathString(it).toPath() } }
    if (d == null) { Picto(nom, couleur, taille, modifier); return }
    Canvas(modifier.size(taille)) {
        scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(d, couleur, style = Stroke(if (nom in FINS) 1.6f else 1.7f, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

internal fun pictoDe(f: FamilleBloc) = when (f) {
    FamilleBloc.A_VOIR -> "etincelle"; FamilleBloc.TRANSPORTS -> "bus"; FamilleBloc.MANGER -> "table"
    FamilleBloc.STATIONS -> "pompe"; FamilleBloc.PARKINGS -> "P"; FamilleBloc.PARCS -> "soleil"
    FamilleBloc.COMMERCES -> "cart"; FamilleBloc.SANTE -> "pill"; FamilleBloc.HOTELS -> "bed"
    FamilleBloc.LOISIRS -> "hiking"; FamilleBloc.SERVICES -> "bank"; FamilleBloc.AUTO -> "voiture"
}

private val FINS = setOf("etincelle", "bus", "soleil", "maison", "coeur", "agenda", "epingle", "couches", "son", "croix", "journal", "recents")
private val PICTOS = mapOf(
    "pompe" to "M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M4 20h11M7.5 8h4M14 11h2a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V9l-3-3",
    "trajets" to "M4 19A2 2 0 1 0 8 19A2 2 0 1 0 4 19ZM16 5A2 2 0 1 0 20 5A2 2 0 1 0 16 5ZM8 19h7a3.5 3.5 0 0 0 0-7H9a3.5 3.5 0 0 1 0-7h7",
    "voiture" to "M4 16v-3.5L6 7.5A2 2 0 0 1 7.9 6h8.2A2 2 0 0 1 18 7.5l2 5V16M4 16h16M4 16v2.5M20 16v2.5M4.5 12h15M7.3 14h.1M16.6 14h.1",
    "pied" to "M11.4 4.5A1.6 1.6 0 1 0 14.6 4.5A1.6 1.6 0 1 0 11.4 4.5ZM9 21l3-6-1-5-3 2v3M11 10l2-1 2 3h3M12 15l3 2 1 4",
    "velo" to "M2.6 16A3.4 3.4 0 1 0 9.4 16A3.4 3.4 0 1 0 2.6 16ZM14.6 16A3.4 3.4 0 1 0 21.4 16A3.4 3.4 0 1 0 14.6 16ZM6 16l3.5-7H15l3 7M9.5 9l4 7H6M14 6h2",
    "cible" to "M6.5 12A5.5 5.5 0 1 0 17.5 12A5.5 5.5 0 1 0 6.5 12ZM12 3v4M12 17v4M3 12h4M17 12h4M11 12A1 1 0 1 0 13 12A1 1 0 1 0 11 12Z",
    "partir" to "M20 4L4 11l7 2 2 7z",
    "inverse" to "M8 4v15M8 4L5 7M8 4l3 3M16 20V5M16 20l3-3M16 20l-3-3",
    "loupe" to "M5 11A6 6 0 1 0 17 11A6 6 0 1 0 5 11ZM16 16l4 4",
    "table" to "M7 3v7a2 2 0 0 0 2 2v9M11 3v7a2 2 0 0 1-2 2M9 3v5M17 3c-2 1-3 4-3 7h3v11z",
    "etapes" to "M4 6A2 2 0 1 0 8 6A2 2 0 1 0 4 6ZM4 18A2 2 0 1 0 8 18A2 2 0 1 0 4 18ZM6 8v8M11 6h9M11 18h9M11 12h6",
    "etincelle" to "M12 3.5l2 6 6 2.5-6 2.5-2 6-2-6-6-2.5 6-2.5z",
    "bus" to "M8 3.5H16A3 3 0 0 1 19 6.5V14.5A3 3 0 0 1 16 17.5H8A3 3 0 0 1 5 14.5V6.5A3 3 0 0 1 8 3.5ZM5 11.5h14M8.5 14.6h.01M15.5 14.6h.01M8 17.5V20M16 17.5V20",
    "soleil" to "M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4",
    "maison" to "M4 11l8-7 8 7v8.5a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1z",
    "coeur" to "M12 20s-7.5-4.8-7.5-10.2a4.2 4.2 0 0 1 7.5-2.6 4.2 4.2 0 0 1 7.5 2.6c0 5.4-7.5 10.2-7.5 10.2z",
    "agenda" to "M6.5 5H17.5A2.5 2.5 0 0 1 20 7.5V18A2.5 2.5 0 0 1 17.5 20.5H6.5A2.5 2.5 0 0 1 4 18V7.5A2.5 2.5 0 0 1 6.5 5ZM4 10h16M8.5 3v4M15.5 3v4",
    "epingle" to "M9 3.5h6l-1 6 3.5 3.5h-11L10 9.5zM12 13v7.5",
    "couches" to "M12 3.5l8.5 4.3-8.5 4.3-8.5-4.3zM3.5 12l8.5 4.3 8.5-4.3M3.5 16.2l8.5 4.3 8.5-4.3",
    "son" to "M4 9.5h3l4.5-4v13l-4.5-4H4zM15 9a4 4 0 0 1 0 6M17.5 6.5a7.5 7.5 0 0 1 0 11",
    "croix" to "M6 6l12 12M18 6L6 18",
    "journal" to "M5 6h14M5 10h14M5 14h9M5 18h12",
    "recents" to "M4 12a8 8 0 1 0 2.5-5.8L4 8.5M4 4.5v4h4M12 8v4.3l2.8 1.7",
    "radar" to "M6 6H15A2 2 0 0 1 17 8V11A2 2 0 0 1 15 13H6A2 2 0 0 1 4 11V8A2 2 0 0 1 6 6ZM6.6 9.5A1.4 1.4 0 1 0 9.4 9.5A1.4 1.4 0 1 0 6.6 9.5ZM17 8.5l3-1v4l-3-1M10 13v6M7 19h6",
    "alertes" to "M4 9.5h3l4.5-4v13l-4.5-4H4zM15 9a4 4 0 0 1 0 6",
    "muet" to "M4 9v6h4l5 4V5L8 9zM17 9l5 6M22 9l-5 6",
    "retour" to "M15 5l-7 7 7 7",
)

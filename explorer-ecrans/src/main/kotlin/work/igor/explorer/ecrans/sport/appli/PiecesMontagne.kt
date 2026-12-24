package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.layout
import work.igor.theme.defileEnLigne
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.MiniTrace
import work.igor.explorer.ecrans.sport.Chiffre
import work.igor.explorer.ecrans.sport.Courant
import work.igor.explorer.ecrans.sport.Etiquette
import work.igor.explorer.ecrans.sport.PictoSport
import work.igor.explorer.ecrans.sport.TenueSport
import work.igor.explorer.ecrans.sport.TitreSport
import work.igor.explorer.ecrans.sport.creuxDoux
import work.igor.explorer.ecrans.sport.ombreBoite
import work.igor.explorer.ecrans.sport.reliefSport
import work.igor.explorer.ecrans.ui.Barlow
import work.igor.theme.degradeEnBiais

/** Les pièces du croquis 207 : ce qui flotte sur la montagne, et les cartes du volet. */

/** Un bouton posé sur la montagne (46 dp) : [actif], son anneau orange. */
@Composable
fun BoutonMontagne(nom: String, modifier: Modifier = Modifier, actif: Boolean = false, taille: Dp = 46.dp, onClick: () -> Unit, contenu: @Composable (Color) -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Box(modifier.size(taille).drawBehind { ombreBoite(Color(0xCC0A0F1C), 4.dp.toPx(), 6.dp.toPx(), 14.dp.toPx(), 0f, 16.dp.toPx()) }.clip(forme)
        .background(degradeEnBiais(145f, Color(0xF51E2940), Color(0xF5141B2C))).then(if (actif) Modifier.border(1.3.dp, Color(0x88FF6B2C), forme) else Modifier)
        .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = nom }, contentAlignment = Alignment.Center) { contenu(if (actif) TenueSport.orangeClair else TenueSport.texte) }
}

/** Un bouton de la montagne à pictogramme ou à mot court (« 3D », « ? »). */
@Composable
fun BoutonMontagne(nom: String, picto: String? = null, mot: String? = null, actif: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) =
    BoutonMontagne(nom, modifier, actif, onClick = onClick) { c -> if (mot != null) Chiffre(mot, 13.sp, c, poids = FontWeight.Medium) else PictoSport(picto ?: "x", c, 20.dp) }

/** Une carte du volet ; [choisie] : son anneau orange et sa lueur. */
@Composable
fun CarteMontagne(modifier: Modifier = Modifier, choisie: Boolean = false, serree: Boolean = false, onClick: (() -> Unit)? = null, contenu: @Composable () -> Unit) {
    Box(modifier.then(if (choisie) Modifier.drawBehind { ombreBoite(Color(0x33FF6B2C), 0f, 0f, 26.dp.toPx(), 0f, 20.dp.toPx()) } else Modifier)
        .reliefSport(20.dp).then(if (choisie) Modifier.border(1.4.dp, Color(0xAAFF6B2C), RoundedCornerShape(20.dp)) else Modifier)
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
        .padding(horizontal = if (serree) 15.dp else 17.dp, vertical = if (serree) 11.dp else 15.dp)) { contenu() }
}

/** Une carte qui mène ailleurs : un titre, une phrase, un chevron ([chaud] : orange). */
@Composable
fun CarteLien(titre: String, phrase: String, modifier: Modifier = Modifier, chaud: Boolean = false, avant: (@Composable () -> Unit)? = null, apres: (@Composable () -> Unit)? = null, onClick: () -> Unit) =
    CarteMontagne(modifier.fillMaxWidth(), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            avant?.invoke()
            Column(Modifier.weight(1f)) { TitreSport(titre, TenueSport.texte, 20.sp); Courant(phrase, TenueSport.pale, 13.5.sp, Modifier.padding(top = 2.dp)) }
            if (apres != null) apres() else PictoSport("chevron-right", if (chaud) TenueSport.orange else TenueSport.sourd, 20.dp)
        }
    }

/** Une ligne de parcours ou de séance : sa mini-trace, son nom, ses chiffres. */
@Composable
fun CarteParcours(points: List<PointGeo>, teinte: Color, nom: String, sous: String, modifier: Modifier = Modifier, choisie: Boolean = false, picto: String? = null, apres: @Composable () -> Unit, onClick: () -> Unit) =
    CarteMontagne(modifier.fillMaxWidth(), choisie, serree = true, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            VignetteTrace(points, teinte, picto = picto)
            Column(Modifier.weight(1f)) { TitreSport(nom, TenueSport.texte, 20.sp, lignes = 2); Courant(sous, TenueSport.pale, 13.5.sp, Modifier.padding(top = 1.dp), lignes = 2) }
            apres()
        }
    }

/** La mini-trace (44 dp) dans son creux ; sans tracé connu, le [picto] du sport. */
@Composable
fun VignetteTrace(points: List<PointGeo>, teinte: Color, modifier: Modifier = Modifier, picto: String? = null) {
    val m = remember(points) { MiniTrace.de(points) }
    Box(modifier.size(44.dp).creuxDoux(13.dp), contentAlignment = Alignment.Center) {
        if (m.size < 2) { picto?.let { PictoSport(it, teinte, 22.dp) }; return@Box }
        Canvas(Modifier.size(28.dp)) {
            val c = Path().apply { m.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * size.width, y * size.height) else lineTo(x * size.width, y * size.height) } }
            drawPath(c, teinte, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** L'épingle d'un départ (42 dp et son pied de 12) : sa pointe est le lieu. [choisie] : plus grande, avec sa lueur. */
@Composable
fun Epingle(picto: String, teinte: Color, nom: String, choisie: Boolean, onClick: () -> Unit) {
    val k = if (choisie) 1.18f else 1f
    Column(Modifier.clickable(role = Role.Button, onClick = onClick, interactionSource = null, indication = null).semantics { contentDescription = nom }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(42.dp * k).drawBehind {
            ombreBoite(Color(0xB30A0F1C), 0f, 5.dp.toPx(), 12.dp.toPx(), 0f, size.minDimension / 2)
            if (choisie) ombreBoite(teinte.copy(alpha = 0.6f), 0f, 0f, 20.dp.toPx(), 0f, size.minDimension / 2)
        }.clip(CircleShape).background(Color(0xFF101828)).border(3.dp * k, teinte, CircleShape), contentAlignment = Alignment.Center) { PictoSport(picto, teinte, 19.dp * k) }
        Box(Modifier.size(2.dp, 12.dp).background(Color(0xFFECE7DE)))
    }
}
val HAUT_EPINGLE = 54.dp

/** Un sommet sur la montagne : son médaillon ambre, ou pointillé s'il reste à gravir, son nom dessous, et sa tige jusqu'à la cime. */
@Composable
fun SommetMontagne(nom: String, gravi: Boolean, tige: Dp) {
    val c = if (gravi) TenueSport.ambre else Color(0xFF7D8698)
    Column(Modifier.width(76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        MedaillonSommet(gravi)
        androidx.compose.material3.Text(nom, Modifier.padding(top = 3.dp), style = TextStyle(fontFamily = Barlow, fontSize = 12.sp, lineHeight = 13.5.sp, textAlign = TextAlign.Center,
            color = if (gravi) TenueSport.texte else Color(0xFF7D8698), shadow = androidx.compose.ui.graphics.Shadow(Color(0xFF0C1322), Offset(0f, 1f), 6f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (tige > 0.dp) Box(Modifier.padding(top = 2.dp).size(1.4.dp, tige).background(Brush.verticalGradient(listOf(c, c.copy(alpha = 0.15f)))))
    }
}

/** Le médaillon d'un sommet (26 dp sur la montagne, 34 dans la collection). */
@Composable
fun MedaillonSommet(gravi: Boolean, taille: Dp = 26.dp) {
    val c = if (gravi) TenueSport.ambre else Color(0xFF7D8698)
    Box(Modifier.size(taille).clip(CircleShape).background(Color(0xE6101828)).drawBehind {
        val t = 1.6.dp.toPx()
        drawCircle(c, size.minDimension / 2 - t / 2, style = Stroke(t, pathEffect = if (gravi) null else PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.6.dp.toPx()))))
    }, contentAlignment = Alignment.Center) { PictoSport("col", c, taille * 0.55f) }
}

/** Le point qui court sur la trace, son halo blanc. À centrer sur le lieu. */
@Composable
fun PointDeTrace() = Box(Modifier.size(24.dp).drawBehind {
    ombreBoite(Color(0xFFFFB48E), 0f, 0f, 22.dp.toPx(), 0f, 12.dp.toPx())
    drawCircle(Color(0x33FFFFFF), 12.dp.toPx()); drawCircle(Color.White, 8.dp.toPx())
})

/** « 5,7 km · 2 040 m », à côté du point. */
@Composable
fun BulleDeTrace(t: String, modifier: Modifier = Modifier) =
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xEE0C1322)).padding(horizontal = 11.dp, vertical = 5.dp)) { Chiffre(t, 13.sp, TenueSport.texte, poids = FontWeight.Medium) }

/** Un grand chiffre fin (Rubik léger, 34) et son unité. */
@Composable
fun GrandNombre(valeur: String, unite: String? = null, modifier: Modifier = Modifier, taille: Int = 34) = Row(modifier, verticalAlignment = Alignment.Bottom) {
    Chiffre(valeur, taille.sp, TenueSport.texte, Modifier.alignByBaseline(), poids = FontWeight.Light, serre = true, interligne = 1.12f, aligne = true)
    unite?.let { Courant(it, TenueSport.pale, 15.sp, Modifier.alignByBaseline().padding(start = 5.dp), lignes = 1) }
}

/** Une ligne simple, avec son filet dessous sauf la dernière. */
@Composable
fun LigneSimple(derniere: Boolean = false, onClick: (() -> Unit)? = null, contenu: @Composable RowScope.() -> Unit) = Column {
    Row(Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp), content = contenu)
    if (!derniere) Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x14AAC3FF)))
}

/** Le surtitre d'une partie du volet. */
@Composable
fun Surtitre(t: String, modifier: Modifier = Modifier) = Etiquette(t, modifier, taille = 11.5.sp, espace = 0.14.em)

/** La bande au-dessus du volet : ce que la montagne montre. */
@Composable
fun RowScope.TitreDeScene(surtitre: String?, nom: String, sous: String? = null, onClick: (() -> Unit)? = null) =
    Column(Modifier.weight(1f).let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }) {
        surtitre?.let { Surtitre(it) }
        TitreSport(nom, TenueSport.texte, 20.sp, lignes = 1)
        sous?.let { Courant(it, TenueSport.pale, 13.5.sp, lignes = 1) }
    }

/** Un bouton court et chaud de la bande : « Voir la séance › ». */
@Composable
fun BoutonDeScene(t: String, onClick: () -> Unit) = Row(Modifier.height(36.dp).drawBehind { ombreBoite(Color(0x33FF6B2C), 0f, 0f, 18.dp.toPx(), 0f, 18.dp.toPx()) }
    .clip(RoundedCornerShape(18.dp)).background(Color(0xFF2C1F26)).border(1.3.dp, Color(0x99FF6B2C), RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 15.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    TitreSport(t, TenueSport.orangeClair, 15.sp, lignes = 1); PictoSport("chevron-right", TenueSport.orangeClair, 18.dp)
}


/** Une rangée qui défile sort du volet par ses deux bords (la planche : −20 de marge). */
fun Modifier.debordeDuVolet(d: Dp = 20.dp): Modifier = layout { m, c ->
    val b = d.roundToPx(); val p = m.measure(if (c.hasBoundedWidth) c.copy(minWidth = c.maxWidth + 2 * b, maxWidth = c.maxWidth + 2 * b) else c)
    layout((p.width - 2 * b).coerceAtLeast(0), p.height) { p.place(-b, 0) }
}
@Composable fun Modifier.defilePilules(): Modifier = defileEnLigne().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 10.dp)
fun Modifier.graphicsLayerAlpha(a: Float): Modifier = alpha(a)

/** Ce qui flotte sur la montagne dans l'en-tête : le relief d'un bouton, à la forme voulue. */
fun Modifier.leveSurMontagne(rayon: Dp): Modifier = drawBehind { ombreBoite(Color(0xCC0A0F1C), 4.dp.toPx(), 6.dp.toPx(), 14.dp.toPx(), 0f, rayon.toPx()) }.clip(RoundedCornerShape(rayon)).background(degradeEnBiais(145f, Color(0xF51E2940), Color(0xF5141B2C)))

package work.igor.voiture.ecrans.musique

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.theme.creux
import work.igor.voiture.ecrans.AuTrait
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.Trait
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.ombreCss
import work.igor.voiture.ecrans.pleine
import work.igor.voiture.ecrans.relief
import work.igor.voiture.ecrans.touche
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ElementMusique
import work.igor.voiture.musique.TypeMusique

/* Les pièces de la page Musique de l'autoradio, aux cotes du croquis 238 (1280 × 720). */

internal val VIOLET_CLAIR = Color(0xFFC4A8EE)
internal val VIOLET = degradeCss(150f, listOf(Color(0xFFCDB4F3), Color(0xFF9775D0)))
internal val ENCRE_VIOLETTE = Color(0xFF1C1230)
private val ETEINT = Color(0xFF8F897F)

internal fun Modifier.violet(rayon: Dp) = pleine(rayon, VIOLET, Color(0x669A78D2), dy = 12.dp, flou = 34.dp)

/** La lueur de la pochette, très doucement derrière la page. */
internal fun Modifier.lueurPochette(c: () -> Color, x: Float, y: Float) = drawBehind {
    val t = c(); if (t.alpha <= 0f) return@drawBehind
    val r = size.width * .62f
    // Une cloche en cinq paliers : un dégradé à deux couleurs laisse un bord visible sur le fond sombre.
    drawRect(Brush.radialGradient(0f to t.copy(alpha = .46f * t.alpha), .3f to t.copy(alpha = .32f * t.alpha), .6f to t.copy(alpha = .13f * t.alpha), .82f to t.copy(alpha = .035f * t.alpha), 1f to t.copy(alpha = 0f), center = Offset(size.width * x, size.height * y), radius = r))
}

/** Un bouton rond : en relief, nu ([nu]), ou violet ([fort]). */
@Composable
internal fun Rond(nom: String, t: Trait, cote: Dp, picto: Dp, nu: Boolean = false, fort: Boolean = false, allume: Boolean = false, onClick: () -> Unit) =
    Box(Modifier.size(cote).then(if (fort) Modifier.violet(cote / 2) else if (nu) Modifier else Modifier.relief(cote / 2)).touche(nom, onClick = onClick), Alignment.Center) {
        AuTrait(t, if (fort) ENCRE_VIOLETTE else if (allume) VIOLET_CLAIR else if (nu) Tons.gris else Tons.texte, picto, epais = 1.7f)
    }

/** Une pochette et son ombre ; [image] null : le creux et le pictogramme de son genre. */
@Composable
internal fun Pochette(image: ImageBitmap?, sinon: Trait, modifier: Modifier, rayon: Dp, grande: Boolean = false) {
    Box(
        modifier.drawBehind {
            val r = rayon.toPx().coerceAtMost(size.minDimension / 2)
            if (image != null) if (grande) ombreCss(Color(0xAA000000), r, 0f, 22.dp.toPx(), 50.dp.toPx()) else ombreCss(Color(0x99000000), r, 0f, 9.dp.toPx(), 20.dp.toPx())
        }.then(if (image == null) Modifier.creux(rayon) else Modifier.clip(RoundedCornerShape(rayon))), Alignment.Center,
    ) {
        if (image != null) Image(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else AuTrait(sinon, ETEINT, if (grande) 120.dp else 30.dp, epais = 1.2f)
    }
}

internal fun traitDe(t: TypeMusique): Trait = when (t) { TypeMusique.Radio -> Trait.Radio; TypeMusique.Podcast, TypeMusique.Episode -> Trait.Voix; else -> Trait.Note }

/** L'image d'un élément ; elle se demande quand elle se montre. */
@Composable
internal fun imageDe(e: EtatMusique, client: ClientMusique?, x: ElementMusique): ImageBitmap? {
    val id = x.image ?: return null
    if (client != null) LaunchedEffect(id) { e.suisImage(client, id) }
    return e.images[id]
}

/** Un élément en pochette : le toucher l'ouvre ou le joue ; un titre porte en plus « Écouter après », une station son cœur ([onStation]). */
@Composable
internal fun CarteMusique(e: EtatMusique, client: ClientMusique?, x: ElementMusique, cote: Dp, genre: Boolean, onJoue: () -> Unit, onEnsuite: () -> Unit, onStation: (() -> Unit)? = null) {
    val petite = cote < 200.dp
    Column(Modifier.width(cote)) {
        Box {
            Pochette(imageDe(e, client, x), traitDe(x.type), Modifier.size(cote).touche((if (ReglesMusique.sOuvre(x)) "Ouvrir : " else "Écouter : ") + x.nom, onClick = onJoue), if (petite) 20.dp else 24.dp)
            if (ReglesMusique.apres(x)) Box(Modifier.align(Alignment.BottomEnd).padding(9.dp).size(56.dp).relief(28.dp).touche("Écouter après : ${x.nom}", onClick = onEnsuite), Alignment.Center) { AuTrait(Trait.Ensuite, Tons.texte, 26.dp) }
            if (onStation != null) {
                val gardee = e.estFavorite(x)
                Box(Modifier.align(Alignment.BottomEnd).padding(9.dp).size(56.dp).relief(28.dp).touche((if (gardee) "Retirer de mes stations : " else "Ajouter à mes stations : ") + x.nom, onClick = onStation), Alignment.Center) { AuTrait(if (gardee) Trait.CoeurPlein else Trait.Coeur, if (gardee) VIOLET_CLAIR else Tons.texte, 26.dp) }
            }
        }
        Mot(x.nom, if (petite) 21f else 24f, modifier = Modifier.fillMaxWidth().padding(top = if (petite) 12.dp else 18.dp))
        Mot(if (genre || x.type == TypeMusique.Radio) ReglesMusique.sousNom(x) else x.artiste ?: "", if (petite) 17f else 19f, Tons.gris, modifier = Modifier.fillMaxWidth().padding(top = 2.dp))
    }
}

/** Les gestes d'un titre, au bout de sa ligne : l'écouter après, et son menu. */
@Composable
internal fun Suites(x: ElementMusique, g: GestesMusique) {
    if (ReglesMusique.apres(x)) Row {
        Rond("Écouter après : ${x.nom}", Trait.Ensuite, 60.dp, 28.dp, nu = true) { g.ensuite(x) }
        if (ReglesMusique.mixable(x)) Rond("Autres actions : ${x.nom}", Trait.Points, 60.dp, 28.dp, nu = true) { g.menu(x) }
    }
}

/** Une ligne de titre ; [g] : ses gestes au bout ; [numero] ou sa pochette devant. Celle qui joue est en creux, son nom en violet. */
@Composable
internal fun LigneMusique(x: ElementMusique, joue: Boolean, numero: Int?, image: ImageBitmap?, onClick: (() -> Unit)?, g: GestesMusique?) {
    Row(
        Modifier.fillMaxWidth().height(if (x.type == TypeMusique.Episode) 104.dp else 88.dp).then(if (joue) Modifier.creux(22.dp) else Modifier)
            .then(if (onClick != null) Modifier.touche((if (ReglesMusique.sOuvre(x)) "Ouvrir : " else "Écouter : ") + x.nom, onClick = onClick) else Modifier).padding(horizontal = 20.dp),
        Arrangement.spacedBy(24.dp), Alignment.CenterVertically,
    ) {
        if (numero != null) Box(Modifier.width(32.dp), Alignment.CenterStart) { Chiffre("$numero", 19, Tons.gris) }
        else Pochette(image, traitDe(x.type), Modifier.size(64.dp), 14.dp)
        Column(Modifier.weight(1f)) {
            if (x.type == TypeMusique.Episode) Mot(x.nom, 22f, if (joue) VIOLET_CLAIR else Tons.texte, lignes = 2, interligne = 1.15f) else Mot(x.nom, 24f, if (joue) VIOLET_CLAIR else Tons.texte)
            (ReglesMusique.jour(x.date) ?: x.artiste)?.let { Mot(it, 18.5f, Tons.gris) }
        }
        x.dureeS?.takeIf { it > 0 }?.let { Chiffre(ReglesMusique.duree(it), 19, Tons.gris) }
        if (g != null) Suites(x, g)
    }
}

/** Un curseur violet : on le touche ou on le tire, et il ne part qu'au lever du doigt. [part] null : rien à tirer. */
@Composable
internal fun Curseur(part: Float?, nom: String, modifier: Modifier = Modifier, onTient: (Float?) -> Unit = {}, onPose: (Float) -> Unit) {
    var tenu by remember { mutableStateOf<Float?>(null) }
    var pose by remember { mutableStateOf<Float?>(null) }
    val onP by rememberUpdatedState(onPose); val onT by rememberUpdatedState(onTient)
    // La place choisie reste montrée jusqu'à ce qu'Igor redise où il en est.
    LaunchedEffect(pose, part) { if (pose != null) { if (part != null && kotlin.math.abs(part - pose!!) < .02f) pose = null else { delay(2_500); pose = null } } }
    val vu = (tenu ?: pose ?: part)?.coerceIn(0f, 1f)
    Box(
        modifier.height(56.dp).semantics {
            contentDescription = nom
            if (vu != null) { progressBarRangeInfo = ProgressBarRangeInfo(vu, 0f..1f); setProgress { onP(it.coerceIn(0f, 1f)); true } }
        }.pointerInput(part != null) {
            if (part == null) return@pointerInput
            fun ou(x: Float) = (x / size.width).coerceIn(0f, 1f)
            awaitEachGesture {
                val d = awaitFirstDown()
                tenu = ou(d.position.x); onT(tenu)
                val glisse = awaitHorizontalTouchSlopOrCancellation(d.id) { c, _ -> c.consume(); tenu = ou(c.position.x); onT(tenu) }
                val fini = if (glisse != null) horizontalDrag(glisse.id) { it.consume(); tenu = ou(it.position.x); onT(tenu) }
                    // Pas glissé : un simple toucher vaut, un doigt parti en hauteur non.
                    else currentEvent.changes.none { it.id == d.id && it.pressed }
                val v = tenu; tenu = null; onT(null)
                if (fini && v != null) { pose = v; onP(v) }
            }
        }, Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(10.dp).creux(5.dp))
        if (vu != null) Box(Modifier.fillMaxWidth().height(10.dp).drawBehind {
            val l = size.width * vu; val h = size.height
            if (l > 0f) drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFF7B61A8), VIOLET_CLAIR), endX = l), size = Size(l, h), cornerRadius = CornerRadius(minOf(h, l) / 2))
            val r = 13.dp.toPx(); val c = Offset(l.coerceIn(r, size.width - r), h / 2)
            drawCircle(Brush.radialGradient(.55f to Color(0x99000000), 1f to Color.Transparent, center = c + Offset(0f, 4.dp.toPx()), radius = r * 1.5f), r * 1.5f, c + Offset(0f, 4.dp.toPx()))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFDF8), Color(0xFFCFC8BC)), center = c - Offset(r * .3f, r * .4f), radius = r * 1.5f), r, c)
        })
    }
}

/** Un gros bouton à mot : « Écouter », « Aléatoire ». */
@Composable
internal fun GrosBouton(mot: String, t: Trait?, fort: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Row(
    modifier.height(64.dp).then(if (fort) Modifier.violet(32.dp) else Modifier.relief(32.dp)).touche(mot, onClick = onClick).padding(horizontal = 30.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) { val c = if (fort) ENCRE_VIOLETTE else Tons.texte; if (t != null) AuTrait(t, c, 24.dp); Mot(mot, 22f, c, FontWeight.Medium) }

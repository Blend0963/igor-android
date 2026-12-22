package work.igor.fleches

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import work.igor.commun.explorer.guidage.Decompte
import work.igor.commun.explorer.guidage.DistanceFluide
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.commun.theme.Mouvement
import work.igor.theme.CourbeIgor
import work.igor.theme.animationsReduites

/** L'horloge du décompte : des millisecondes qui ne reculent pas. */
private fun horloge(): Long = System.nanoTime() / 1_000_000

/**
 * La distance du bandeau, qui décompte au mètre entre deux positions du GPS (croquis 176) : « 300 m », « 299 m »,
 * « 298 m »… Le calcul est celui de [Decompte] ; ici on ne fait que le lire à chaque image (téléphone) ou tous les
 * [pasMs] (l'autoradio : 100 ms, dix mises à jour par seconde au plus), et le texte ne change que quand le mètre
 * montré change. Sans [vive] (pas de guidage, mode dégradé), c'est [repli] tel quel ; si [vive] se retire après un décompte,
 * le dernier mètre montré reste.
 */
@Composable
fun distanceVive(vive: DistanceVive?, repli: String, pasMs: Long = 0L): String {
    val decompte = remember { Decompte() }
    val montre = remember { mutableStateOf(repli) }
    // Chaque position recale le décompte, avant la lecture du texte : pas d'image avec l'ancienne valeur.
    remember(vive) {
        if (vive != null) {
            val t = horloge()
            decompte.releve(vive.cle, vive.metres, vive.vitesse, t)
            montre.value = DistanceFluide.texte(decompte.affichee(t))
        }
    }
    LaunchedEffect(decompte, pasMs) {
        while (true) {
            // Arrêtée, ou sans position : rien ne bouge, on ne réveille pas l'écran à chaque image.
            if (decompte.fige(horloge())) delay(200) else if (pasMs > 0) delay(pasMs) else withFrameMillis { }
            val t = DistanceFluide.texte(decompte.affichee(horloge()))
            if (t.isNotEmpty() && t != montre.value) montre.value = t
        }
    }
    // Sans position mais après un décompte (la consigne qui sort) : le dernier mètre montré, pas un retour à l'arrondi.
    return if (vive == null && !decompte.suit) repli else montre.value
}

/** La même, quand on n'a que la distance en mètres (l'autoradio : la vitesse se déduit des distances reçues). */
@Composable
fun distanceVive(cle: String, metres: Int?, repli: String, pasMs: Long = PAS_AUTORADIO_MS): String =
    distanceVive(metres?.let { DistanceVive(cle, it.toDouble(), null) }, repli, pasMs)

/** Sur l'autoradio, le décompte est lu dix fois par seconde au plus. */
const val PAS_AUTORADIO_MS = 100L

/**
 * D'une manœuvre à la suivante (croquis 176) : quand [cle] change, l'ancienne consigne sort à gauche et la nouvelle
 * entre par la droite, en fondu (220 ms, 40 dp). Sans [glisse] (l'autoradio) : un fondu enchaîné de 160 ms, rien ne
 * bouge. Animations réduites (réglage d'Android) : un fondu court. Tant que [cle] ne change pas, le contenu se met à
 * jour sans transition.
 */
@Composable
fun <T> EnchaineManoeuvres(etat: T, cle: (T) -> Any, modifier: Modifier = Modifier, glisse: Boolean = true, contenu: @Composable (T) -> Unit) {
    val reduit = animationsReduites()
    val pas = with(LocalDensity.current) { 40.dp.roundToPx() }
    AnimatedContent(etat, modifier, transitionSpec = {
        if (glisse && !reduit) {
            val d = Mouvement.ETAT_MS
            (fadeIn(tween(d, easing = CourbeIgor)) + slideInHorizontally(tween(d, easing = CourbeIgor)) { pas })
                .togetherWith(fadeOut(tween(d, easing = CourbeIgor)) + slideOutHorizontally(tween(d, easing = CourbeIgor)) { -pas })
        } else {
            val d = Mouvement.duree(Mouvement.FONDU_AUTO_MS, reduit)
            fadeIn(tween(d)).togetherWith(fadeOut(tween(d)))
        }.using(SizeTransform(clip = false))
    }, contentKey = cle, label = "manœuvre") { contenu(it) }
}

/**
 * [ManoeuvreAnimee] pour l'autoradio (croquis 176) : d'une manœuvre à la suivante, l'ancienne flèche s'efface et la
 * nouvelle paraît dans un fondu enchaîné de 160 ms, sans glissement. Mêmes paramètres, même dessin.
 */
@Composable
fun ManoeuvreEnFondu(
    picto: String, couleur: Color, taille: Dp, cle: Any, proche: Boolean, modifier: Modifier = Modifier, fond: Color = Color.Transparent,
    rang: Int? = null, angle: Int? = null, police: FontFamily? = null,
    etape: Color = CouleursFleches.violet, arrivee: Color = CouleursFleches.vert, plein: Boolean = false,
) {
    val reduit = animationsReduites()
    Crossfade(FlecheMontree(picto, rang, angle, cle), modifier, tween(Mouvement.duree(Mouvement.FONDU_AUTO_MS, reduit)), label = "flèche") { f ->
        ManoeuvreAnimee(f.picto, couleur, taille, f.cle, proche && f.cle == cle, fond = fond, rang = f.rang, angle = f.angle, police = police, etape = etape, arrivee = arrivee, plein = plein)
    }
}

private data class FlecheMontree(val picto: String, val rang: Int?, val angle: Int?, val cle: Any)

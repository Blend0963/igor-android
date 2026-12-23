package work.igor.explorer.ecrans.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import work.igor.commun.explorer.Eclairage
import work.igor.theme.LocalAnimationsReduites
import work.igor.theme.Matiere
import work.igor.theme.animationsSupprimees

// Le verre fumé d'Explorer (croquis 179, version B) : les volets qui montent du bas et la barre du bas sont UNE seule
// plaque, dont le dégradé court de l'un à l'autre. Elle suit le fond de carte : jour, nuit, satellite.

/** Le fond de la carte, pour ce qui se pose dessus. */
enum class FondDeCarte {
    JOUR, NUIT, SATELLITE;

    companion object {
        /** L'aube est claire comme le jour ; le crépuscule est un fond de nuit. */
        fun de(lumiere: Eclairage?, satellite: Boolean): FondDeCarte = when {
            satellite -> SATELLITE
            lumiere == Eclairage.JOUR || lumiere == Eclairage.AUBE -> JOUR
            else -> NUIT
        }
    }
}

/**
 * Le verre d'un fond de carte. [haut] et [bas] : ce que l'œil voit, du haut du volet au bas de la barre, sur une carte de la
 * couleur [carte] ; le voile peint en est déduit ([voile]). [pale], [sourd] : l'écriture secondaire (4,5:1 au moins).
 * [tuileHaut], [tuileBas], [creux] : les reliefs posés dedans, plus sombres que la plaque.
 */
data class VerreVolet(
    val haut: Color, val bas: Color, val carte: Color, val pale: Color, val sourd: Color,
    val tuileHaut: Color, val tuileBas: Color, val creux: Color,
) {
    val matiere: Matiere = Matiere(bas, tuileHaut, tuileBas, creux, Color(0x12FFFFFF), Color.Transparent, Color.Transparent)

    /** La couleur du voile qui, à l'opacité [force] sur [carte], donne la plaque à [part] de sa hauteur (0 en haut, 1 en bas). */
    fun voile(part: Float, force: Float): Color {
        fun c(h: Float, b: Float, k: Float) = ((h + (b - h) * part - (1 - force) * k) / force).coerceIn(0f, 1f)
        return Color(c(haut.red, bas.red, carte.red), c(haut.green, bas.green, carte.green), c(haut.blue, bas.blue, carte.blue), force)
    }

    companion object {
        /** L'opacité du voile : la carte floutée se devine derrière ; sans flou, une carte nette gênerait la lecture. */
        const val FORCE_FLOU = 0.88f
        const val FORCE_NET = 0.97f

        /** Où s'arrête le volet dans le dégradé quand la barre continue dessous. */
        const val COUTURE = 0.86f

        // Des gris neutres (croquis 182). De nuit et en satellite, [carte] est la CLARTÉ du fond, sans sa couleur : le bleu de la
        // nuit, le vert des bois traversent donc un peu le verre, qui ne paraît pas rapporté.
        val JOUR = VerreVolet(Color(68, 68, 68), Color(52, 52, 52), Color(236, 235, 232), Color(0xFFE2DDD4), Color(0xFFC9C4BB), Color(52, 52, 52), Color(42, 42, 42), Color(38, 38, 38))
        val NUIT = VerreVolet(Color(41, 41, 41), Color(28, 28, 28), Color(40, 40, 40), Color(0xFFB8B2A8), Color(0xFFA09A90), Color(34, 34, 34), Color(25, 25, 25), Color(21, 21, 21))
        val SATELLITE = VerreVolet(Color(39, 39, 39), Color(27, 27, 27), Color(46, 46, 46), Color(0xFFC4BEB4), Color(0xFFB3ADA3), Color(34, 34, 34), Color(24, 24, 24), Color(21, 21, 21))

        fun de(f: FondDeCarte): VerreVolet = when (f) { FondDeCarte.JOUR -> JOUR; FondDeCarte.NUIT -> NUIT; FondDeCarte.SATELLITE -> SATELLITE }
    }
}

/** Le verre du fond [f] ; quand la carte change (le soir, le satellite), l'un fond dans l'autre en 600 ms. */
@Composable
fun verreDuFond(f: FondDeCarte): VerreVolet {
    val reduit = LocalAnimationsReduites.current ?: animationsSupprimees(LocalContext.current)
    val t = updateTransition(f, label = "verre")
    @Composable fun de(c: (VerreVolet) -> Color): Color {
        val v by t.animateColor({ tween(if (reduit) 0 else 600) }, label = "verre") { c(VerreVolet.de(it)) }
        return v
    }
    if (!t.isRunning) return VerreVolet.de(f)
    return VerreVolet(de { it.haut }, de { it.bas }, de { it.carte }, de { it.pale }, de { it.sourd }, de { it.tuileHaut }, de { it.tuileBas }, de { it.creux })
}

/**
 * La matière d'un volet ou de la barre : la carte floutée derrière, puis le voile, de [de] à [a] du dégradé commun. À poser
 * après la découpe à la forme.
 */
fun Modifier.verreDeVolet(v: VerreVolet, de: Float, a: Float): Modifier = composed {
    val pose = LocalRefletCarte.current
    refletCarte().drawBehind {
        val force = if (pose?.reflet?.value != null) VerreVolet.FORCE_FLOU else VerreVolet.FORCE_NET
        drawRect(Brush.verticalGradient(listOf(v.voile(de, force), v.voile(a, force))))
    }
}

private tailrec fun Context.activite(): Activity? = when (this) { is Activity -> this; is ContextWrapper -> baseContext.activite(); else -> null }

/**
 * L'heure et les icônes d'Android : sombres sur une carte claire, claires sinon (blanches sur la carte de jour, elles ne se
 * lisaient plus). En bas, la barre du système est sur le verre fumé : icônes claires. Remises comme avant en quittant.
 */
@Composable
fun IconesDuSysteme(carteClaire: Boolean) {
    val activite = LocalContext.current.activite() ?: return
    DisposableEffect(activite) {
        val c = WindowCompat.getInsetsController(activite.window, activite.window.decorView)
        val haut = c.isAppearanceLightStatusBars; val bas = c.isAppearanceLightNavigationBars
        val contraste = if (Build.VERSION.SDK_INT >= 29) activite.window.isNavigationBarContrastEnforced else false
        onDispose {
            c.isAppearanceLightStatusBars = haut; c.isAppearanceLightNavigationBars = bas
            if (Build.VERSION.SDK_INT >= 29) activite.window.isNavigationBarContrastEnforced = contraste
        }
    }
    DisposableEffect(activite, carteClaire) {
        val c = WindowCompat.getInsetsController(activite.window, activite.window.decorView)
        c.isAppearanceLightStatusBars = carteClaire; c.isAppearanceLightNavigationBars = false
        if (Build.VERSION.SDK_INT >= 29) activite.window.isNavigationBarContrastEnforced = false
        onDispose { }
    }
}

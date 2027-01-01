package work.igor.telephone.page205

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import work.igor.telephone.iconPath

/*
 * Les pictogrammes du croquis 205 : dessins d'Igor, grille de 24, trait de 1,6 aux bouts ronds (les mêmes que le mur).
 *     Picto(Traits205.lampe, couleur, 32.u)
 */

/** Un dessin au trait, grille de 24. */
@Immutable data class Trait205(val chemin: String, val plein: Boolean = false)

object Traits205 {
    const val TRAIT = 1.6f

    val soleil = Trait205("M8 12A4 4 0 1 0 16 12A4 4 0 1 0 8 12ZM12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4")
    val nuage = Trait205("M7 18.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 10.5a4 4 0 0 1-.5 8z")
    val pluie = Trait205("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8.5 18.5l-1 2.5M12.5 18.5l-1 2.5M16.5 18.5l-1 2.5")
    val lune = Trait205("M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2z")
    val reveil = Trait205("M4.5 13A7.5 7.5 0 1 0 19.5 13A7.5 7.5 0 1 0 4.5 13ZM12 9v4.2l2.6 1.6M4.5 4.5L2.8 6.2M19.5 4.5l1.7 1.7")
    val sablier = Trait205("M7 3h10M7 21h10M8 3v3.5c0 2 4 3.5 4 5.5s-4 3.5-4 5.5V21M16 3v3.5c0 2-4 3.5-4 5.5s4 3.5 4 5.5V21")
    val lampe = Trait205("M9 18h6M10 21h4M12 3a6 6 0 0 0-3.6 10.8c.7.6 1.1 1.3 1.1 2.2h5c0-.9.4-1.6 1.1-2.2A6 6 0 0 0 12 3z")
    val volet = Trait205("M6 3.5H18A2 2 0 0 1 20 5.5V18.5A2 2 0 0 1 18 20.5H6A2 2 0 0 1 4 18.5V5.5A2 2 0 0 1 6 3.5ZM4 8h16M4 12h16M4 16h16")
    val enceinte = Trait205("M9 2.5H15A3 3 0 0 1 18 5.5V18.5A3 3 0 0 1 15 21.5H9A3 3 0 0 1 6 18.5V5.5A3 3 0 0 1 9 2.5ZM8.8 14.5A3.2 3.2 0 1 0 15.2 14.5A3.2 3.2 0 1 0 8.8 14.5ZM12 6.8h.01")
    val ventilo = Trait205("M10.4 12A1.6 1.6 0 1 0 13.6 12A1.6 1.6 0 1 0 10.4 12ZM12 10.4c-2-3-1.5-6.9 1.2-6.9 2.6 0 2.4 4.3-1.2 6.9zM13.6 12c3-2 6.9-1.5 6.9 1.2 0 2.6-4.3 2.4-6.9-1.2zM12 13.6c2 3 1.5 6.9-1.2 6.9-2.6 0-2.4-4.3 1.2-6.9zM10.4 12c-3 2-6.9 1.5-6.9-1.2 0-2.6 4.3-2.4 6.9 1.2z")
    val ecran = Trait205("M5 4.5H19A2 2 0 0 1 21 6.5V14.5A2 2 0 0 1 19 16.5H5A2 2 0 0 1 3 14.5V6.5A2 2 0 0 1 5 4.5ZM8.5 20h7")
    val maison = Trait205("M4 11l8-7 8 7v8.5a1 1 0 0 1-1 1h-4.5v-6h-5v6H5a1 1 0 0 1-1-1z")
    val grille = Trait205("M5.5 4H9A1.5 1.5 0 0 1 10.5 5.5V9A1.5 1.5 0 0 1 9 10.5H5.5A1.5 1.5 0 0 1 4 9V5.5A1.5 1.5 0 0 1 5.5 4ZM15 4H18.5A1.5 1.5 0 0 1 20 5.5V9A1.5 1.5 0 0 1 18.5 10.5H15A1.5 1.5 0 0 1 13.5 9V5.5A1.5 1.5 0 0 1 15 4ZM5.5 13.5H9A1.5 1.5 0 0 1 10.5 15V18.5A1.5 1.5 0 0 1 9 20H5.5A1.5 1.5 0 0 1 4 18.5V15A1.5 1.5 0 0 1 5.5 13.5ZM15 13.5H18.5A1.5 1.5 0 0 1 20 15V18.5A1.5 1.5 0 0 1 18.5 20H15A1.5 1.5 0 0 1 13.5 18.5V15A1.5 1.5 0 0 1 15 13.5Z")
    /** L'œil d'Igor : un anneau et son point. */
    val oeil = Trait205("M2.8 12A9.2 9.2 0 1 0 21.2 12A9.2 9.2 0 1 0 2.8 12ZM9.8 12A2.2 2.2 0 1 0 14.2 12A2.2 2.2 0 1 0 9.8 12ZM11 12A1 1 0 1 0 13 12A1 1 0 1 0 11 12Z")
    val micro = Trait205("M12 3H12A3 3 0 0 1 15 6V11A3 3 0 0 1 12 14H12A3 3 0 0 1 9 11V6A3 3 0 0 1 12 3ZM5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
    val marche = Trait205("M12 3.5v8M7 6.3a7.5 7.5 0 1 0 10 0")
    val bus = Trait205("M8 3.5H16A3 3 0 0 1 19 6.5V14.5A3 3 0 0 1 16 17.5H8A3 3 0 0 1 5 14.5V6.5A3 3 0 0 1 8 3.5ZM5 11.5h14M8.5 14.6h.01M15.5 14.6h.01M8 17.5V20M16 17.5V20")
    val agenda = Trait205("M6.5 5H17.5A2.5 2.5 0 0 1 20 7.5V18A2.5 2.5 0 0 1 17.5 20.5H6.5A2.5 2.5 0 0 1 4 18V7.5A2.5 2.5 0 0 1 6.5 5ZM4 10h16M8.5 3v4M15.5 3v4")
    val croix = Trait205("M6 6l12 12M18 6L6 18")
    val clavier = Trait205("M5.5 6H18.5A2.5 2.5 0 0 1 21 8.5V15.5A2.5 2.5 0 0 1 18.5 18H5.5A2.5 2.5 0 0 1 3 15.5V8.5A2.5 2.5 0 0 1 5.5 6ZM6.8 9.8h.01M10.3 9.8h.01M13.8 9.8h.01M17.2 9.8h.01M8.5 14.3h7")
    val plus = Trait205("M12 5v14M5 12h14")
    val moins = Trait205("M5 12h14")
    val note = Trait205("M9 18V5.5l10-2V16M4 18A2.5 2.5 0 1 0 9 18A2.5 2.5 0 1 0 4 18ZM14 16A2.5 2.5 0 1 0 19 16A2.5 2.5 0 1 0 14 16Z")
    val cloche = Trait205("M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 2h-15zM10 21h4")
    val film = Trait205("M5.5 5H18.5A2 2 0 0 1 20.5 7V17A2 2 0 0 1 18.5 19H5.5A2 2 0 0 1 3.5 17V7A2 2 0 0 1 5.5 5ZM10 9.5v5l4.5-2.5z")
    val pause = Trait205("M8.5 5.5v13M15.5 5.5v13")
    val chevron = Trait205("M9 5.5l6.5 6.5L9 18.5")
    val chevronGauche = Trait205("M15 5.5L8.5 12l6.5 6.5")
    val lune2 = Trait205("M20 14.2A8 8 0 0 1 9.8 4a8 8 0 1 0 10.2 10.2zM16 4.5v3M14.5 6h3")
    val son = Trait205("M4 9.5h3l4.5-4v13l-4.5-4H4zM15 9a4 4 0 0 1 0 6M17.5 6.5a7.5 7.5 0 0 1 0 11")
    val boussole = Trait205("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM15.5 8.5l-2 5-5 2 2-5z")
    val recents = Trait205("M4 12a8 8 0 1 0 2.5-5.8L4 8.5M4 4.5v4h4M12 8v4.3l2.8 1.7")
    val pages = Trait205("M5.5 6.5H14.5A2 2 0 0 1 16.5 8.5V17.5A2 2 0 0 1 14.5 19.5H5.5A2 2 0 0 1 3.5 17.5V8.5A2 2 0 0 1 5.5 6.5ZM7.5 6.5v-2h13v13h-4")
    val epingle = Trait205("M9 3.5h6l-1 6 3.5 3.5h-11L10 9.5zM12 13v7.5")
    val lecture = Trait205("M8 5.5v13l10.5-6.5z")
    val suivant = Trait205("M6 6v12l9-6zM18 6v12")
    val thermo = Trait205("M10 14.5V5a2 2 0 0 1 4 0v9.5a4 4 0 1 1-4 0z")
    val aspi = Trait205("M3.5 12A8.5 8.5 0 1 0 20.5 12A8.5 8.5 0 1 0 3.5 12ZM9.5 12A2.5 2.5 0 1 0 14.5 12A2.5 2.5 0 1 0 9.5 12ZM12 3.5v2")
    val invite = Trait205("M8.5 8.5A3.5 3.5 0 1 0 15.5 8.5A3.5 3.5 0 1 0 8.5 8.5ZM5 20a7 7 0 0 1 14 0")
    val coche = Trait205("M5 12.5l4.5 4.5L19 7.5")
    val peu = Trait205("M8.2 7.2A3.8 3.8 0 0 1 15 6M10.5 1.8v1.4M4.6 4.6l1 1M16.4 4.6l-1 1M2.6 10h1.4M8 20a4 4 0 0 1-.5-7.96A5.4 5.4 0 0 1 18 12.9a3.6 3.6 0 0 1-.5 7.1z")
    val peunuit = Trait205("M13.5 5.5A4.6 4.6 0 0 1 8.2 1.9a5 5 0 0 0-3.7 7.3M8 20a4 4 0 0 1-.5-7.96A5.4 5.4 0 0 1 18 12.9a3.6 3.6 0 0 1-.5 7.1z")
    val brouillard = Trait205("M4 8h16M6.5 12h13M4 16h12M18.5 16h1.5")
    val neige = Trait205("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM8 19h.01M12 19h.01M16 19h.01M10 21.5h.01M14 21.5h.01")
    val orage = Trait205("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM12.5 13.5l-2.5 4h4l-2.5 4")
    val telephone = Trait205("M6.5 3.5h3l1.5 4-2 1.5a12 12 0 0 0 6 6l1.5-2 4 1.5v3a2 2 0 0 1-2 2A15.5 15.5 0 0 1 4.5 5.5a2 2 0 0 1 2-2z")
    val alerte = Trait205("M12 4L2.8 19.5h18.4zM12 10v4.5M12 17.2h.01")
    val mobile = Trait205("M9 2.5H15A2.5 2.5 0 0 1 17.5 5V19A2.5 2.5 0 0 1 15 21.5H9A2.5 2.5 0 0 1 6.5 19V5A2.5 2.5 0 0 1 9 2.5ZM11 18.5h2")
    val cadenas = Trait205("M7.5 10.5H16.5A2.5 2.5 0 0 1 19 13V18A2.5 2.5 0 0 1 16.5 20.5H7.5A2.5 2.5 0 0 1 5 18V13A2.5 2.5 0 0 1 7.5 10.5ZM8 10.5V8a4 4 0 0 1 8 0v2.5M12 14.5v2")
    val bouclier = Trait205("M12 3l7.500 2.800v5.700c0 4.600-3 8-7.500 9.500-4.500-1.500-7.500-4.900-7.500-9.500V5.800z")
    val prise = Trait205("M8.5 3v5M15.5 3v5M6 8h12v3a6 6 0 0 1-12 0zM12 17v4")
    val mesure = Trait205("M5 19v-5M12 19V9M19 19V5")
    val notes = Trait205("M6 3.5h8.5l4 4v13h-12.5zM14 3.5v4.5h4.5M9 12h6.5M9 16h4.5")
    val bulle = Trait205("M4 5.5h16v10.5h-9.5l-4 3.5v-3.5h-2.5z")
    val couches = Trait205("M12 3.5l8.5 4.3-8.5 4.3-8.5-4.3zM3.5 12l8.5 4.3 8.5-4.3M3.5 16.2l8.5 4.3 8.5-4.3")
    val coeur = Trait205("M12 20s-7.5-4.8-7.5-10.2a4.2 4.2 0 0 1 7.5-2.6 4.2 4.2 0 0 1 7.5 2.6c0 5.4-7.5 10.2-7.5 10.2z")
    /** Aimé. */
    val coeurPlein = Trait205(coeur.chemin, plein = true)
    val points = Trait205("M4.1 12a.9.9 0 1 0 1.8 0a.9.9 0 1 0-1.8 0ZM11.1 12a.9.9 0 1 0 1.8 0a.9.9 0 1 0-1.8 0ZM18.1 12a.9.9 0 1 0 1.8 0a.9.9 0 1 0-1.8 0Z")
    val chevronBas = Trait205("M6 9.500l6 6 6-6")
    /** Écouter ce qui passe autour. */
    val ecoute = Trait205("M5 10v4M8.500 7v10M12 4v16M15.500 7v10M19 10v4")
    val chrono = Trait205("M5 13.5A7 7 0 1 0 19 13.5A7 7 0 1 0 5 13.5ZM12 13.5v-3.5M10 3h4M12 3v3.5M17.5 7.5l1.2-1.2")
    val journal = Trait205("M5 6h14M5 10h14M5 14h9M5 18h12")
    val depenses = Trait205("M4.5 6.5A7.5 3 0 1 0 19.5 6.5A7.5 3 0 1 0 4.5 6.5ZM4.5 6.5v11c0 1.7 3.4 3 7.5 3s7.5-1.3 7.5-3v-11M4.5 12c0 1.7 3.4 3 7.5 3s7.5-1.3 7.5-3")
    val reglages = Trait205("M4 7.5h8M17 7.5h3M4 16.5h3M12 16.5h8M12 7.5A2.5 2.5 0 1 0 17 7.5A2.5 2.5 0 1 0 12 7.5ZM7 16.5A2.5 2.5 0 1 0 12 16.5A2.5 2.5 0 1 0 7 16.5Z")
    val serveur = Trait205("M5.5 4H18.5A2 2 0 0 1 20.5 6V9A2 2 0 0 1 18.5 11H5.5A2 2 0 0 1 3.5 9V6A2 2 0 0 1 5.5 4ZM5.5 13H18.5A2 2 0 0 1 20.5 15V18A2 2 0 0 1 18.5 20H5.5A2 2 0 0 1 3.5 18V15A2 2 0 0 1 5.5 13ZM7 7.5h.01M7 16.5h.01M11 7.5h6M11 16.5h6")
    val courbe = Trait205("M4 4v16h16M7.5 15l4-5 3 3 5-6.5")
    val arrivee = Trait205("M12 4v11M7 10.5l5 5 5-5M5 20h14")
    val precedent = Trait205("M18 6v12l-9-6zM6 6v12")
    val aleatoire = Trait205("M4 7h3.5l9 10h3.5M4 17h3.5l2.5-2.8M14 9.8l2.5-2.8h3.5M17.5 4.5l2.5 2.5-2.5 2.5M17.5 14.5l2.5 2.5-2.5 2.5")
    val repetition = Trait205("M5 11v-1.5a2.5 2.5 0 0 1 2.5-2.5h11.5M16.5 4.5l2.5 2.5-2.5 2.5M19 13v1.5a2.5 2.5 0 0 1-2.5 2.5h-11.5M7.5 14.5l-2.5 2.5 2.5 2.5")
    val repetitionUn = Trait205("M4 11V9a3 3 0 0 1 3-3h13M17 3l3 3-3 3M20 13v2a3 3 0 0 1-3 3H4M7 21l-3-3 3-3M10.500 10.800 12 9.800v4.800")
    val loupe = Trait205("M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0zM15.5 15.5 21 21")
    val ensuite = Trait205("M4 6h13M4 11h13M4 16h6M17.500 13v7M14 16.500h7")
    /** Un mix inspiré d'un titre. */
    val mix = Trait205("M7 8.5c-2 0-3.5 1.6-3.5 3.5s1.5 3.5 3.5 3.5c3.5 0 6.5-7 10-7 2 0 3.5 1.6 3.5 3.5s-1.5 3.5-3.5 3.5c-3.5 0-6.5-7-10-7Z")
    val fleche = Trait205("M4.5 12h15M13.5 6l6 6-6 6")
    val poubelle = Trait205("M4.5 7h15M9.5 7v-2.5h5v2.5M6.5 7l1 13h9l1-13M10.2 11v5M13.8 11v5")
    val vent = Trait205("M3.5 9h10.5a2.5 2.5 0 1 0-2.5-2.5M3.5 13h14.5a2.7 2.7 0 1 1-2.7 2.7M3.5 17h7")
    val grele = Trait205("M7 15.5a4.5 4.5 0 0 1-.6-8.96A6 6 0 0 1 18 7.5a4 4 0 0 1-.5 8zM7.5 19.5A1 1 0 1 0 9.5 19.5A1 1 0 1 0 7.5 19.5ZM11.5 20.8A1 1 0 1 0 13.5 20.8A1 1 0 1 0 11.5 20.8ZM15.5 19.5A1 1 0 1 0 17.5 19.5A1 1 0 1 0 15.5 19.5Z")
    val etincelle = Trait205("M12 3.5l2 6 6 2.5-6 2.5-2 6-2-6-6-2.5 6-2.5z")
    val eclair = Trait205("M13 3 6 13.5h5L10 21l7-10.5h-5z")
    val montagne = Trait205("M3 19 9.5 7.5l4 7 2-3L21 19z")
    val poumons = Trait205("M12 3.5c3.6 4.4 5.6 7.4 5.6 10.2a5.6 5.6 0 0 1-11.2 0C6.4 10.9 8.4 7.9 12 3.5z")
    // La musique partout (croquis 239).
    val voiture = Trait205("M4 16v-4l2-5h12l2 5v4zM4 12h16M6 16v2.500M18 16v2.500")
    val moteur = Trait205("M7 8h7l3 3h3v6h-3l-2 2H8l-3-3H3v-5h2zM9 8V5M7 5h5")
    val pompe = Trait205("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M4 20h11M7.5 8h4M14 11h2a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V9l-3-3")
    val pc = Trait205("M4 5h16v11H4zM2 19.500h20")
    val paroles = Trait205("M4 6h16M4 11h10M4 16h13M4 21h7")
    val poignee = Trait205("M5 9h14M5 15h14")
}

/** Le pictogramme [t], de [taille] de côté, dans la [couleur]. */
@Composable
fun Picto(t: Trait205, couleur: Color, taille: Dp, modifier: Modifier = Modifier) {
    val chemin = remember(t) { iconPath(t.chemin) }
    Canvas(modifier.size(taille)) {
        if (chemin != null) scale(size.minDimension / 24f, pivot = Offset.Zero) { if (t.plein) drawPath(chemin, couleur); drawPath(chemin, couleur, style = Stroke(Traits205.TRAIT, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

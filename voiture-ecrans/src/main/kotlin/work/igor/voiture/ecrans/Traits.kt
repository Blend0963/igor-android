package work.igor.voiture.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Les pictogrammes de l'autoradio (croquis 201) : au trait, sur une grille de 24, bouts ronds. */
enum class Trait(trace: String, val plein: Boolean = false) {
    Tel("M6 3h3l2 5-2.5 1.5a11 11 0 0 0 6 6L16 13l5 2v3a3 3 0 0 1-3 3A15 15 0 0 1 3 6a3 3 0 0 1 3-3z"),
    Nav("M21 3 3 10.5l7.5 3L13.5 21z"),
    Note("M4 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM15 16a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM9 18V6l11-2v12"),
    Radio("M5 8h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2zM6 8l11-5M14 12h4M14 16h4M6 14a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z"),
    Video("M6 4h12a3 3 0 0 1 3 3v10a3 3 0 0 1 -3 3h-12a3 3 0 0 1 -3 -3v-10a3 3 0 0 1 3 -3zM10 9l5 3-5 3z"),
    Son("M5 20v-8M12 20V4M19 20v-5"),
    Plus("M5 5h5v5H5zM14 5h5v5h-5zM5 14h5v5H5zM14 14h5v5h-5z"),
    Loupe("M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0zM15.5 15.5 21 21"),
    Maison("M4 11l8-7 8 7v9h-5v-6H9v6H4z"),
    Pompe("M5 20V6a2 2 0 0 1 2-2h5a2 2 0 0 1 2 2v14M4 20h11M7.5 8h4M14 11h2a1.5 1.5 0 0 1 1.5 1.5V16a1.5 1.5 0 0 0 3 0V9l-3-3"),
    Portail("M3 21V6M21 21V6M3 10h18M3 18h18M7.5 18V6.500M12 18V4M16.500 18V6.500"),
    Etape("M10 21s-6-5.6-6-11a6 6 0 0 1 12 0M18 13v8M14 17h8M8 10a2 2 0 1 0 4 0a2 2 0 1 0 -4 0z"),
    Trajet("M8 21 10.5 3M16 21 13.500 3M12 6v2M12 12v2M12 18v2"),
    Voix("M4 9.500v5h4l5 4v-13l-5 4zM16.500 9a4 4 0 0 1 0 6M19 6.500a8 8 0 0 1 0 11"),
    Stop("M8.5 6.5h7a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2z"),
    Radar("M5 7h9a2 2 0 0 1 2 2v4a2 2 0 0 1 -2 2h-9a2 2 0 0 1 -2 -2v-4a2 2 0 0 1 2 -2zM6.2 11a1.8 1.8 0 1 0 3.6 0a1.8 1.8 0 1 0 -3.6 0zM16 9l5-2v8l-5-2M9 15v5"),
    Alerte("M12 4 21 20H3zM12 10v4M12 17v.1"),
    /** Croquis 247 : accident, véhicule arrêté, route ou voie fermée, travaux, aire et ses commerces. */
    Accident("M4 15l1.5-4.5h6L14 15M4 15h10v3.5H4zM6 18.5V20M12 18.5V20M17 4l-1.5 4M20.5 6.5l-3.5 3M21 11.5h-4"),
    Panne("M5 16l1.5-5h11L19 16v3H5zM7 19v1.5M17 19v1.5M9 7.5h6M12 4.5v3"),
    Ferme("M12 3.5a8.5 8.5 0 1 0 0 17 8.5 8.5 0 0 0 0-17zM7.5 12h9"),
    Travaux("M5 20h14M8 20l3-15h2l3 15M9.2 14h5.6"),
    Parking("M7 20V4h6a4.5 4.5 0 0 1 0 9H7"),
    Couverts("M8 4v16M5.5 4v5a2.5 2.5 0 0 0 5 0V4M16.500 20V4c-2.5 1-3 5-3 8h3"),
    Tasse("M5 9h11v5a5 5 0 0 1-5 5h-1a5 5 0 0 1-5-5zM16 10.5h1.5a2.5 2.5 0 0 1 0 5H16M8 3.5v2.5M12 3.5v2.5"),
    Pain("M4 14c0-5 4-8 8-8s8 3 8 8c0 2-1 3-2 3H6c-1 0-2-1-2-3zM9 9l1 3M13 8.5l1 3"),
    /** Croquis 248 : un lieu à ajouter au trajet, et la liste qui se déplie. */
    Lieu("M12 21s-6-5.5-6-11a6 6 0 0 1 12 0c0 5.5-6 11-6 11zM12 8v4M10 10h4"),
    Deplie("M7 10l5 5 5-5"),
    Toilettes("M8 5.5a1.5 1.5 0 1 0 0-.01M8 8v6M8 14l-1.5 6M8 14l1.5 6M5.5 10h5M16 5.5a1.5 1.5 0 1 0 0-.01M16 8l-2.5 7h5zM15 15v5M17 15v5"),
    Drap("M6 21V4h12l-3 4 3 4H6"),
    Peage("M4 20V9h6v11M10 12h10M3 20h18"),
    Pluie("M7 14a4 4 0 1 1 1-7.8A5 5 0 0 1 17.500 8 3 3 0 0 1 17 14zM8 18l-1 2M12 18l-1 2M16 18l-1 2"),
    Auto("M4 16v-3.500L6 7.500A2 2 0 0 1 8 6h8a2 2 0 0 1 2 1.500l2 5V16zM4 12.500h16M6 16v2M18 16v2"),
    Prec("M7 5v14M18 6l-8 6 8 6z"),
    Pause("M8.500 5v14M15.500 5v14"),
    Suiv("M17 5v14M6 6l8 6-8 6z"),
    Huile("M3 11h4l2-2h6l5-2-3 9H7a4 4 0 0 1-4-4zM21 12c1 1.500 1 2.500 0 3"),
    Filtre("M4 5h16l-6 7v7l-4-2v-5z"),
    Roue("M4 12a8 8 0 1 0 16 0a8 8 0 1 0 -16 0zM9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0zM12 4v5.500M12 14.500V20M4 12h5.500M14.500 12H20"),
    Ok("M5 12.500l4.500 4.500L19 7"),
    Liste("M8 6h12M8 12h12M8 18h12M4 6v.1M4 12v.1M4 18v.1"),
    Effacer("M5 7h14M9 7V4h6v3M7 7l1 13h8l1-13"),
    Relire("M20 11a8 8 0 1 0-2 6M20 5v6h-6"),
    Clef("M14 6a4 4 0 0 1 5-1l-2.500 2.500 1.500 2 2.500-1a4 4 0 0 1-6 4L8 19a2 2 0 0 1-3-3l6.500-6.500A4 4 0 0 1 14 6z"),
    Gps("M6 12a6 6 0 1 0 12 0a6 6 0 1 0 -12 0zM12 2v4M12 18v4M2 12h4M18 12h4"),
    Ecran("M5 5h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2zM9 21h6"),
    /** La page Musique. */
    Aleatoire("M3 7h3.500c5 0 6 10 11 10H21M3 17h3.500c1.800 0 3-1.300 4-3M13.500 10c1-1.800 2.200-3 4-3H21M18 4l3 3-3 3M18 14l3 3-3 3"),
    Repete("M4 11V9a3 3 0 0 1 3-3h13M17 3l3 3-3 3M20 13v2a3 3 0 0 1-3 3H4M7 21l-3-3 3-3"),
    RepeteUn("M4 11V9a3 3 0 0 1 3-3h13M17 3l3 3-3 3M20 13v2a3 3 0 0 1-3 3H4M7 21l-3-3 3-3M10.500 10.800 12 9.800v4.800"),
    Coeur("M12 20S4 15 4 9.500A4.300 4.300 0 0 1 12 7.300A4.300 4.300 0 0 1 20 9.500C20 15 12 20 12 20z"),
    /** Aimé. */
    CoeurPlein("M12 20S4 15 4 9.500A4.300 4.300 0 0 1 12 7.300A4.300 4.300 0 0 1 20 9.500C20 15 12 20 12 20z", plein = true),
    Ensuite("M4 6h13M4 11h13M4 16h6M17.500 13v7M14 16.500h7"),
    /** Un mix inspiré d'un titre. */
    Mix("M7 8.5c-2 0-3.5 1.6-3.5 3.5s1.5 3.5 3.5 3.5c3.5 0 6.5-7 10-7 2 0 3.5 1.6 3.5 3.5s-1.5 3.5-3.5 3.5c-3.5 0-6.5-7-10-7Z"),
    /** Le menu d'un titre. */
    Points("M4.100 12a.900.900 0 1 0 1.800 0a.900.900 0 1 0-1.800 0zM11.100 12a.900.900 0 1 0 1.800 0a.900.900 0 1 0-1.800 0zM18.100 12a.900.900 0 1 0 1.800 0a.900.900 0 1 0-1.800 0z"),
    Moins("M5 12h14"), Ajoute("M5 12h14M12 5v14"),
    /** Les enceintes d'Igor. */
    Mobile("M7 3h10v18H7zM11 18h2"), Voiture("M4 16v-4l2-5h12l2 5v4zM4 12h16M6 16v2.500M18 16v2.500"),
    Enceinte("M6 3h12v18H6zM9 14.500a3 3 0 1 0 6 0a3 3 0 1 0-6 0zM11.500 7h1"), Pc("M4 5h16v11H4zM2 19.500h20"),
    /** Le tunnel vers la maison. */
    Tunnel("M3 20v-8a9 9 0 0 1 18 0v8M8 20v-7.500a4 4 0 0 1 8 0V20M3 20h18"),
    Info("M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0zM12 11v5M12 8v.1"),
    Droit("M12 21V4M7 9l5-5 5 5"),
    Droite("M8 21v-8a4 4 0 0 1 4-4h7M15 4l5 5-5 5"),
    Rond("M10 22v-5M5 11.5a5 5 0 1 0 10 0a5 5 0 1 0 -10 0zM15 9.500 20 7M16 5l4.500 1.800L18.500 11"),
    Sortie("M9 21v-7c0-4 3-5 8-9M12 4l5.500.6L18 10"),
    Mess("M4 5h16v11H10l-5 4v-4H4z"),
    Gauche("M16 21v-8a4 4 0 0 0-4-4H5M9 4 4 9l5 5"),
    AiguG("M17 21V6L7 15M7 8v7h7"),
    BifG("M12 21v-7L6 5M5 10V4h6M12 14l6-9"),
    /** Un pictogramme que le croquis ne montre pas, dessiné dans la même famille. */
    Valise("M4 9a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM9 7V5.500a1.500 1.500 0 0 1 1.500-1.500h3A1.500 1.500 0 0 1 15 5.500V7M4 12.500h16"),
    VoixMuette("M4 9.500v5h4l5 4v-13l-5 4zM17 10l4 4M21 10l-4 4"),
    VoixBasse("M4 9.500v5h4l5 4v-13l-5 4zM16.500 9a4 4 0 0 1 0 6"),
    Lecture("M8 5l11 7-11 7z"),
    Monter("M6 13l6-6 6 6M6 19l6-6 6 6"),
    Descendre("M6 5l6 6 6-6M6 11l6 6 6-6"),
    Coupe("M4 4l16 16M7 12a7 7 0 0 1 3-1.500M4.500 8.500A11 11 0 0 1 8 6.700M12 6a11 11 0 0 1 7.500 2.500M14.500 11A7 7 0 0 1 17 12M12 18v.1"),
    Envoi("M12 20V5M6 11l6-6 6 6"),
    Marche("M12 4v8M7.500 6.500a7 7 0 1 0 9 0"),
    Euro("M17 7a6 6 0 1 0 0 10M5 10.500h8M5 13.500h8"),
    Neige("M12 3v18M4.200 7.500l15.600 9M19.800 7.500l-15.600 9"),
    Vent("M3 9h11a2.500 2.500 0 1 0-2.500-2.500M3 13h15a2.500 2.500 0 1 1-2.500 2.500M3 17h8"),
    Brouillard("M5 8h14M3 12h18M6 16h12"),
    Orage("M7 13a4 4 0 1 1 1-7.800A5 5 0 0 1 17.500 7 3 3 0 0 1 17 13M13 11l-3 5h4l-3 5"),
    Nuage("M7 17a4 4 0 1 1 1-7.800A5 5 0 0 1 17.500 11 3 3 0 0 1 17 17z"),
    Soleil("M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0zM12 3v2M12 19v2M3 12h2M19 12h2M5.600 5.600l1.400 1.400M17 17l1.400 1.400M5.600 18.400L7 17M17 7l1.400-1.400"),
    Retour("M15 5l-7 7 7 7"),
    Croix("M6 6l12 12M18 6 6 18"),
    Suite("M6 12v.1M12 12v.1M18 12v.1"),
    ;

    /** Le tracé, lu une seule fois. */
    val chemin: Path by lazy { PathParser().parsePathString(trace).toPath() }
}

/** Dessine [t] dans un carré de [taille] pixels posé en [coin] ; [epais] : le trait, sur la grille de 24. */
fun DrawScope.dessineTrait(t: Trait, couleur: Color, coin: Offset, taille: Float, epais: Float = 1.8f) {
    translate(coin.x, coin.y) { scale(taille / 24f, pivot = Offset.Zero) { if (t.plein) drawPath(t.chemin, couleur); drawPath(t.chemin, couleur, style = Stroke(epais, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

@Composable
fun AuTrait(t: Trait, couleur: Color, taille: Dp = 24.dp, modifier: Modifier = Modifier, epais: Float = 1.8f) {
    Canvas(modifier.size(taille)) { dessineTrait(t, couleur, Offset.Zero, size.minDimension, epais) }
}

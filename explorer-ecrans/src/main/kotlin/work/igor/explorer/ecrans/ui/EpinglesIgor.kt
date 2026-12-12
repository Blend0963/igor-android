package work.igor.explorer.ecrans.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.CalquesPoints
import work.igor.commun.explorer.Epingles
import work.igor.commun.explorer.Famille
import work.igor.commun.explorer.Gares
import work.igor.commun.explorer.Trait

/**
 * Les épingles d'Igor, dessinées comme sur la carte du site (gpsPlaceIcon) : le contour de la famille
 * ([Epingles.contour], dans un cadre de 48 × 60, la pointe en bas), rempli de sa couleur, bordé de blanc, le
 * pictogramme en blanc dedans. Le même dessin sert à l'écran (l'onglet Lieux, les photos) et à la carte ([ImagesCarte]).
 */
object DessinEpingle {
    /** Le contour d'une famille, dans le cadre 48 × 60 du site ; un arrêt des transports a la forme de son mode (croquis 108). */
    fun contour(f: Famille?, picto: String? = null): Path = Path().apply {
        val traits = (if (f == Famille.TRANSPORT) Epingles.contourArret(picto) else null) ?: Epingles.contour(f)
        for (t in traits) when (t) {
            is Trait.Va -> moveTo(t.x.toFloat(), t.y.toFloat())
            is Trait.Ligne -> lineTo(t.x.toFloat(), t.y.toFloat())
            is Trait.Courbe2 -> quadraticBezierTo(t.cx.toFloat(), t.cy.toFloat(), t.x.toFloat(), t.y.toFloat())
            is Trait.Courbe3 -> cubicTo(t.ax.toFloat(), t.ay.toFloat(), t.bx.toFloat(), t.by.toFloat(), t.x.toFloat(), t.y.toFloat())
            is Trait.Arc -> arcTo(
                Rect((t.cx - t.r).toFloat(), (t.cy - t.r).toFloat(), (t.cx + t.r).toFloat(), (t.cy + t.r).toFloat()),
                t.debut.toFloat(), t.balayage.toFloat(), false,
            )
            Trait.Ferme -> close()
        }
    }

    /** Où poser le pictogramme (24 × 24) dans le cadre : le site, `translate(24 − 10.8, cy − 10.8) scale(0.9)`. */
    fun origine(f: Famille?, picto: String? = null): Pair<Float, Float> {
        val demi = 12 * Epingles.ECHELLE_PICTO
        val centre = if (f == Famille.TRANSPORT && Epingles.contourArret(picto) != null) Epingles.centreArret(picto) else Epingles.centre(f)
        return (Epingles.LARGEUR / 2 - demi).toFloat() to (centre - demi).toFloat()
    }
}

/** Une épingle d'Igor à l'écran : [hauteur] pour 60 unités du site. [couleur] : celle de la famille, sauf mention. */
@Composable
fun Epingle(f: Famille?, picto: String, hauteur: Dp = 30.dp, modifier: Modifier = Modifier, couleur: Color = hex(Epingles.couleur(f))) {
    val contour = remember(f, picto) { DessinEpingle.contour(f, picto) }
    val dessin = remember(picto) { Pictos.chemin(picto) }
    Canvas(modifier.size(hauteur * (Epingles.LARGEUR / Epingles.HAUTEUR).toFloat(), hauteur)) {
        val k = size.height / Epingles.HAUTEUR.toFloat()
        scale(k, k, Offset.Zero) {
            drawOval(Color(0x6107080A), Offset(17f, 53.9f), androidx.compose.ui.geometry.Size(14f, 5.2f))
            drawPath(contour, couleur)
            drawPath(contour, Color.White, style = Stroke(Epingles.BORD.toFloat(), join = StrokeJoin.Round))
            if (dessin != null) {
                val (x, y) = DessinEpingle.origine(f, picto)
                translate(x, y) { scale(Epingles.ECHELLE_PICTO.toFloat(), Epingles.ECHELLE_PICTO.toFloat(), Offset.Zero) { drawPath(dessin, Color.White) } }
            }
        }
    }
}

/**
 * Les images que la carte pose : les mêmes épingles, en bitmap (le moteur de carte les reçoit une fois, au
 * chargement du style), et le cartouche sombre des étiquettes (le prix au-dessus d'une station).
 */
object ImagesCarte {
    /** L'épingle d'une famille : 36 × 45 dp ([Epingles.FACTEUR_IMAGE] fois la taille du site), à [densite] pixels par dp. */
    fun epingle(f: Famille?, picto: String?, couleur: String, densite: Float): Bitmap {
        val k = (Epingles.FACTEUR_IMAGE * 24.0 / Epingles.LARGEUR).toFloat() * densite
        val l = Math.ceil(Epingles.LARGEUR * k).toInt().coerceAtLeast(1)
        val h = Math.ceil(Epingles.HAUTEUR * k).toInt().coerceAtLeast(1)
        val image = Bitmap.createBitmap(l, h, Bitmap.Config.ARGB_8888)
        val toile = android.graphics.Canvas(image)
        toile.scale(k, k)
        val trait = Paint(Paint.ANTI_ALIAS_FLAG)
        trait.color = 0x6107080A
        toile.drawOval(RectF(17f, 53.9f, 31f, 59.1f), trait)
        val contour = DessinEpingle.contour(f, picto).asAndroidPath()
        trait.color = runCatching { android.graphics.Color.parseColor(couleur) }.getOrDefault(android.graphics.Color.GRAY)
        toile.drawPath(contour, trait)
        trait.color = android.graphics.Color.WHITE
        trait.style = Paint.Style.STROKE
        trait.strokeWidth = Epingles.BORD.toFloat()
        trait.strokeJoin = Paint.Join.ROUND
        toile.drawPath(contour, trait)
        Pictos.chemin(picto)?.let { p ->
            val (x, y) = DessinEpingle.origine(f, picto)
            trait.style = Paint.Style.FILL
            toile.translate(x, y)
            toile.scale(Epingles.ECHELLE_PICTO.toFloat(), Epingles.ECHELLE_PICTO.toFloat())
            toile.drawPath(p.asAndroidPath(), trait)
        }
        return image
    }

    /** Le cartouche d'une étiquette : sombre, arrondi, étiré par la carte à la mesure du texte (icon-text-fit). */
    fun etiquette(densite: Float): Bitmap {
        val c = Math.ceil(16.0 * densite).toInt().coerceAtLeast(4)
        val image = Bitmap.createBitmap(c, c, Bitmap.Config.ARGB_8888)
        val trait = Paint(Paint.ANTI_ALIAS_FLAG)
        trait.color = android.graphics.Color.parseColor(CalquesPoints.FOND_ETIQUETTE)
        trait.alpha = Math.round(255 * CalquesPoints.OPACITE_ETIQUETTE).toInt()
        android.graphics.Canvas(image).drawRoundRect(RectF(0f, 0f, c.toFloat(), c.toFloat()), 5f * densite, 5f * densite, trait)
        return image
    }
}

/** Un mot passager posé sur la carte (« Sentiers balisés : chargement des environs… »). */
@Composable
fun AvisCarte(t: String, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(12.dp)
    Box(modifier.clip(forme).background(Couleurs.carteVoile).border(1.dp, Couleurs.trait, forme).padding(horizontal = 14.dp, vertical = 9.dp).semantics { contentDescription = t }) {
        Texte(t, Couleurs.pale, 14.sp)
    }
}

/** Le cartouche d'un prix, tel que la carte le pose au-dessus d'une station. */
@Composable
fun EtiquettePrix(t: String, modifier: Modifier = Modifier) {
    val forme = RoundedCornerShape(5.dp)
    Box(modifier.clip(forme).background(hex(CalquesPoints.FOND_ETIQUETTE, CalquesPoints.OPACITE_ETIQUETTE.toFloat())).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Texte(t, hex(CalquesPoints.TEXTE_ETIQUETTE), 13.sp, poids = FontWeight.Medium)
    }
}

/**
 * Une station telle que la carte la pose : l'épingle des transports (le panneau), le pictogramme de son mode, à la
 * taille des autres épingles ; ses lignes dessous (de près seulement : Gares.lignesDessous).
 */
@Composable
fun EpingleStation(mode: String, lignes: String?, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Epingle(Famille.TRANSPORT, Gares.picto(mode), 30.dp)
        if (lignes != null) Texte(lignes, Couleurs.texte, 11.5.sp, lignes = 1)
    }
}

/** La planche des épingles (pour les photos) : les neuf familles, la voiture en trajet, le prix, les stations. */
@Composable
fun PlancheEpingles(modifier: Modifier = Modifier) {
    val pictos = mapOf(
        Famille.MANGER to "silverware-fork-knife", Famille.COURSES to "cart", Famille.SANTE to "hospital-box",
        Famille.VOITURE to "gas-station", Famille.TRANSPORT to "train", Famille.TOURISME to "binoculars",
        Famille.NATURE to "terrain", Famille.HEBERGEMENT to "bed", Famille.SERVICES to "bank",
    )
    Column(modifier.background(Couleurs.fond).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Texte("Les épingles d'Igor", Couleurs.texte, 16.sp, poids = FontWeight.Medium)
        for (rang in Famille.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (f in rang) Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Epingle(f, pictos[f] ?: "map-marker", 45.dp)
                Spacer(Modifier.height(4.dp))
                Texte(f.nom, Couleurs.pale, 12.sp, lignes = 1)
            }
        }
        Texte("En trajet en voiture : une fois et demie plus gros, le prix au-dessus", Couleurs.sourd, 12.sp)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Epingle(Famille.VOITURE, "gas-station", 45.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                EtiquettePrix("1,689 €")
                Spacer(Modifier.height(3.dp))
                Epingle(Famille.VOITURE, "gas-station", 67.5.dp)
            }
        }
        Texte("Les stations : une épingle des transports, ses lignes dessous de près (3 au plus)", Couleurs.sourd, 12.sp)
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            EpingleStation("subway", "1 · 4 · 7 +2")
            EpingleStation("rer", "A · L")
            EpingleStation("tram", "T3a")
            EpingleStation("bus", "141 · 163")
            EpingleStation("bus", null)
        }
    }
}

package work.igor.voiture.ecrans.degrade

import work.igor.fleches.Manoeuvre
import work.igor.fleches.couleurDe
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.Carte
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.cible
import work.igor.voiture.guidage.EtatColonne
import work.igor.voiture.guidage.VueGuidage
import work.igor.voiture.guidage.VueInterrompu

/*
 * La colonne de guidage quand le téléphone ne guide plus (lot D du bloc p8) : « guidage interrompu » et le mode
 * dégradé. Composables à états purs : ils reçoivent la vue d'EtatGuidage (voiture/…/guidage/) et rendent des rappels,
 * sans réseau ni Android. DA d'Igor (croquis 68) : l'ambre dit « le téléphone ne guide plus », le cyan est la route.
 */

/** Un tracé 24 × 24 (voir [Fleches]). */
@Composable
internal fun Trace(trace: String, couleur: Color, taille: Dp, modifier: Modifier = Modifier) {
    val p = remember(trace) { PathParser().parsePathString(trace).toPath() }
    Canvas(modifier.size(taille)) { scale(size.minDimension / 24f, pivot = Offset.Zero) { drawPath(p, couleur) } }
}

/** Un bouton large de la colonne (60 de haut sur la planche : 48 dp au moins sur l'écran le plus serré). */
@Composable
internal fun BoutonLarge(nom: String, trace: String, k: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().clip(forme).background(Couleurs.teinte(k, 0.14f)).border(1.dp, k.copy(alpha = 0.55f), forme)
            .cible(nom, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Trace(trace, k, 22.dp, Modifier.padding(end = 8.dp))
        Texte(nom, 16, k, FontWeight.Medium, lignes = 1)
    }
}

/** La petite étiquette en tête du bloc : pictogramme et mot, dans la couleur [k]. */
@Composable
private fun Etiquette(texte: String, trace: String, k: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Trace(trace, k, 20.dp, Modifier.padding(end = 7.dp))
        Texte(texte, 15, k, FontWeight.Medium, lignes = 1)
    }
}

/**
 * « Guidage interrompu » (trames arrêtées depuis 20 s, lien vivant, une destination en cours ; ou téléphone parti) :
 * vers où, pourquoi, « reposez le téléphone », et les deux gestes. [wazeInstalle] : « Continuer avec Waze » ne se
 * montre que si Waze est installé sur l'autoradio (décision du 5 décembre, § 8.4).
 */
@Composable
fun ColonneInterrompue(
    vue: VueInterrompu, wazeInstalle: Boolean, onWaze: () -> Unit, onArreter: () -> Unit, modifier: Modifier = Modifier,
    onRouvrir: (() -> Unit)? = null,
) {
    Carte(modifier, bord = Couleurs.ambre.copy(alpha = 0.6f), pointille = true) {
        Etiquette("guidage interrompu", Fleches.INTERROMPU, Couleurs.ambre)
        Texte(vue.vers, 21, lignes = 2, modifier = Modifier.padding(top = 8.dp))
        Texte(vue.raison, 14, Couleurs.pale, lignes = 3, modifier = Modifier.padding(top = 4.dp))
        if (vue.reposez.isNotEmpty()) Texte(vue.reposez, 14, Couleurs.cyan, lignes = 2, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.weight(1f).size(1.dp))
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Croquis 144 : Explorer fermé, le téléphone sur le socle : le rouvrir d'ici.
            if (onRouvrir != null) BoutonLarge(TextesDegrade.ROUVRIR, Fleches.NAVIGATION, Couleurs.vert, onClick = onRouvrir)
            if (wazeInstalle) BoutonLarge("Continuer avec Waze", Fleches.NAVIGATION, Couleurs.cyan, onClick = onWaze)
            BoutonLarge("Arrêter", Fleches.ARRET, Couleurs.rouge, onClick = onArreter)
        }
    }
}

/**
 * Le mode dégradé : l'autoradio guide sur son propre GPS (ModeDegrade). Liseré et pictogramme ambre, distances
 * précédées de « ≈ », le radar proche de la liste officielle, l'arrivée, l'encadré « GPS de l'autoradio · … » et
 * « Continuer avec Waze » si Waze est installé. [vue] : `EtatGuidage.vue(…)` à l'état [EtatColonne.Degrade].
 */
@Composable
fun ColonneDegradee(vue: VueGuidage, wazeInstalle: Boolean, onWaze: () -> Unit, modifier: Modifier = Modifier, onRouvrir: (() -> Unit)? = null) {
    val v = vue.virage
    val d = vue.degrade
    Carte(modifier, bord = Couleurs.ambre.copy(alpha = 0.7f)) {
        Etiquette(d?.etiquette ?: "mode dégradé", Fleches.SATELLITE, Couleurs.ambre)
        if (v != null) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val tuile = Couleurs.teinte(couleurDe(v.picto, Couleurs.ambre), 0.22f)
                Box(Modifier.size(56.dp).background(tuile, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    // Le même dessin que la colonne de guidage, en ambre ; sans animation (le mode dégradé reste sobre).
                    Manoeuvre(v.picto, Couleurs.ambre, 44.dp, fond = tuile, rang = v.rang, angle = v.angle, police = Barlow)
                }
                val (chiffre, unite) = TextesDegrade.decoupe(v.distance)
                if (chiffre.isNotEmpty()) Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.Bottom) {
                    if (v.approx) Text("≈ ", Modifier.alignByBaseline(), style = style(22, Couleurs.ambre))
                    Text(chiffre, Modifier.alignByBaseline(), maxLines = 1, style = style(42, Couleurs.texte, FontWeight.Light))
                    Text(" $unite", Modifier.alignByBaseline(), maxLines = 1, style = style(17, Couleurs.pale))
                }
            }
            Texte(v.texte, 21, lignes = 1, modifier = Modifier.padding(top = 4.dp))
            if (v.puis.isNotEmpty()) Texte(v.puis, 14, Couleurs.pale, lignes = 1)
        }
        vue.trame?.radar?.let { r ->
            val k = if (r.sansVitesse) Couleurs.ambre else Couleurs.rouge
            Row(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(k, 0.16f)).padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Trace(Fleches.RADAR, k, 20.dp, Modifier.padding(end = 7.dp))
                Texte(TextesDegrade.radar(r), 15, Couleurs.texte, lignes = 1)
            }
        }
        vue.arrivee?.let { a ->
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Texte("arrivée ", 14, Couleurs.pale, lignes = 1)
                Texte(a.heure, 17, poids = FontWeight.Light, lignes = 1)
                Texte("  ·  reste ", 14, Couleurs.pale, lignes = 1)
                Texte("≈ ${a.reste}", 17, poids = FontWeight.Light, lignes = 1)
            }
        }
        Spacer(Modifier.weight(1f).size(1.dp))
        if (d != null) Texte("${d.source} · ${d.note}", 12, Couleurs.sourd, lignes = 2, modifier = Modifier.padding(top = 4.dp))
        if (onRouvrir != null && vue.rouvrir) BoutonLarge(TextesDegrade.ROUVRIR, Fleches.NAVIGATION, Couleurs.vert, Modifier.padding(top = 6.dp), onRouvrir)
        if (wazeInstalle && vue.waze) BoutonLarge("Continuer avec Waze", Fleches.NAVIGATION, Couleurs.cyan, Modifier.padding(top = 6.dp), onWaze)
    }
}

private fun style(taille: Int, couleur: Color, poids: FontWeight = FontWeight.Normal) =
    TextStyle(color = couleur, fontSize = taille.sp, fontWeight = poids, fontFamily = Barlow, lineHeight = taille.sp)

/** La colonne quand le téléphone ne guide plus, d'après l'état : nul si l'état n'est pas l'un des deux. */
@Composable
fun ColonneSansTelephone(
    vue: VueGuidage, wazeInstalle: Boolean, onWaze: () -> Unit, onArreter: () -> Unit, modifier: Modifier = Modifier, onRouvrir: (() -> Unit)? = null,
): Boolean {
    val rouvrir = onRouvrir?.takeIf { vue.rouvrir }
    when {
        vue.etat == EtatColonne.Interrompu && vue.interrompu != null -> ColonneInterrompue(vue.interrompu!!, wazeInstalle && vue.waze, onWaze, onArreter, modifier, rouvrir)
        vue.etat == EtatColonne.Degrade -> ColonneDegradee(vue, wazeInstalle, onWaze, modifier, rouvrir)
        else -> return false
    }
    return true
}

package work.igor.voiture.ecrans.degrade

import work.igor.theme.verre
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
    work.igor.voiture.ecrans.PictoDeTrace(trace, couleur, taille, modifier)
}

/** Un bouton large de la colonne (60 de haut sur la planche : 48 dp au moins sur l'écran le plus serré). */
@Composable
internal fun BoutonLarge(nom: String, trace: String, k: Color, modifier: Modifier = Modifier, court: String = nom, onClick: () -> Unit) {
    val forme = RoundedCornerShape(12.dp)
    Row(
        modifier.fillMaxWidth().verre(12.dp, allume = k)
            .cible(nom, onClick = onClick).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Trace(trace, k, 22.dp, Modifier.padding(end = 8.dp))
        Texte(court, 16, k, FontWeight.Medium, lignes = 1)
    }
}

/**
 * « Rouvrir la carte » puis « Continuer avec Waze », l'un sous l'autre (croquis 144). Pour que Waze ne sorte plus écrasé
 * par le bas, les textes secondaires (« puis », la note, « reposez ») se taisent quand « Rouvrir » s'affiche.
 */
@Composable
private fun BoutonsRouvrir(onRouvrir: (() -> Unit)?, waze: Boolean, onWaze: () -> Unit, haut: Dp = 4.dp) {
    if (onRouvrir != null) BoutonLarge(TextesDegrade.ROUVRIR, Fleches.NAVIGATION, Couleurs.vert, Modifier.padding(top = haut), court = TextesDegrade.ROUVRIR_COURT, onClick = onRouvrir)
    if (waze) BoutonLarge("Continuer avec Waze", Fleches.NAVIGATION, Couleurs.cyan, Modifier.padding(top = haut), onClick = onWaze)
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
    // Colonne pleine (hors croquis 175) : des marges de 12, pour que le dernier bouton garde ses 48 dp.
    Carte(modifier, bord = Couleurs.ambre.copy(alpha = 0.6f), pointille = true, haut = 11.dp, bas = 11.dp) {
        Etiquette("guidage interrompu", Fleches.INTERROMPU, Couleurs.ambre)
        val serre = onRouvrir != null // trois boutons : la destination et la raison se resserrent
        Texte(vue.vers, 21, lignes = if (serre) 1 else 2, modifier = Modifier.padding(top = 8.dp))
        Texte(vue.raison, 14, Couleurs.pale, lignes = if (serre) 2 else 3, modifier = Modifier.padding(top = 4.dp))
        // Le téléphone est là quand « Rouvrir la carte » s'affiche : « reposez-le » ne sert plus, la place va aux boutons.
        if (vue.reposez.isNotEmpty() && onRouvrir == null) Texte(vue.reposez, 14, Couleurs.cyan, lignes = 2, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.weight(1f).size(1.dp))
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(if (serre) 6.dp else 8.dp)) {
            // Croquis 144 : Explorer fermé, le téléphone sur le socle : le rouvrir d'ici.
            BoutonsRouvrir(onRouvrir, wazeInstalle, onWaze, haut = 0.dp)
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
    val rouvrir = onRouvrir?.takeIf { vue.rouvrir }
    val tuileDp = if (rouvrir != null) 48.dp else 56.dp // deux boutons : la tuile du virage se resserre
    Carte(modifier, bord = Couleurs.ambre.copy(alpha = 0.7f), haut = 11.dp, bas = 11.dp) {
        Etiquette(d?.etiquette ?: "mode dégradé", Fleches.SATELLITE, Couleurs.ambre)
        if (v != null) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val tuile = Couleurs.teinte(couleurDe(v.picto, Couleurs.ambre), 0.22f)
                Box(Modifier.size(tuileDp).background(tuile, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                    // Le même dessin que la colonne de guidage, en ambre ; sans animation (le mode dégradé reste sobre).
                    Manoeuvre(v.picto, Couleurs.ambre, tuileDp - 12.dp, fond = tuile, rang = v.rang, angle = v.angle, police = Barlow)
                }
                val (chiffre, unite) = TextesDegrade.decoupe(v.distance)
                if (chiffre.isNotEmpty()) Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.Bottom) {
                    if (v.approx) Text("≈ ", Modifier.alignByBaseline(), style = style(22, Couleurs.ambre))
                    Text(chiffre, Modifier.alignByBaseline(), maxLines = 1, style = style(42, Couleurs.texte, FontWeight.Light))
                    Text(" $unite", Modifier.alignByBaseline(), maxLines = 1, style = style(17, Couleurs.pale))
                }
            }
            Texte(v.texte, 21, lignes = 1, modifier = Modifier.padding(top = 4.dp))
            if (v.puis.isNotEmpty() && rouvrir == null) Texte(v.puis, 14, Couleurs.pale, lignes = 1)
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
        // Avec « Rouvrir la carte », la note se tait : la place va aux deux boutons.
        if (d != null && rouvrir == null) Texte("${d.source} · ${d.note}", 12, Couleurs.sourd, lignes = 2, modifier = Modifier.padding(top = 4.dp))
        BoutonsRouvrir(rouvrir, wazeInstalle && vue.waze, onWaze)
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

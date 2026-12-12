package work.igor.explorer.ecrans.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.commun.explorer.SelecteurThemePerso

/** Une couleur « #rgb » / « #rrggbb » (ou défaut) pour l'aperçu d'un thème. */
internal fun coul(s: String?, defaut: Color = Teinte.SOMBRE.sourd): Color {
    val h = (s ?: return defaut).removePrefix("#")
    return try {
        when (h.length) {
            3 -> Color(h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17)
            6 -> { val v = h.toLong(16); Color((v shr 16 and 0xFF).toInt(), (v shr 8 and 0xFF).toInt(), (v and 0xFF).toInt()) }
            else -> defaut
        }
    } catch (e: Exception) { defaut }
}

/** La couleur de la pastille de lisibilité : vert « lisible », ambre « limite », rouge « illisible ». */
internal fun couleurNiveau(niveau: Int): Color = when (niveau) { 2 -> Couleurs.vert; 1 -> Couleurs.ambre; else -> Couleurs.rouge }

/**
 * Le SÉLECTEUR de thème de la carte (croquis 75) : de grandes tuiles, une par thème,
 * avec un aperçu nuit/jour, le nom, la base (style d'Igor ou Standard) et la PASTILLE de
 * lisibilité (elle AVERTIT, elle ne bloque jamais). Conçu pour le doigt et pour l'autoradio,
 * qui CHOISIT seulement : on lui passe des tuiles déjà filtrées (sans Standard).
 *
 * Vue pure : elle ne dessine aucune carte Mapbox, seulement le ruban de couleurs d'aperçu.
 * [titre] : la section du haut (null : aucune) ; [defile] : faux quand elle est posée dans un panneau qui défile
 * déjà (la feuille d'Explorer), sans marge ni fond à elle.
 */
@Composable
fun SelecteurTheme(
    vignettes: List<SelecteurThemePerso.Vignette>,
    choisi: String?,
    modifier: Modifier = Modifier,
    titre: String? = "Thème de la carte",
    defile: Boolean = true,
    surChoix: (String) -> Unit = {},
) {
    BoxWithConstraints(if (defile) modifier.background(Couleurs.fond) else modifier) {
        // De grandes tuiles : au moins 240 dp de large, au plus 3 colonnes (lisible à la voiture).
        val colonnes = (maxWidth.value / 240f).toInt().coerceIn(1, 3)
        Column(if (defile) Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp) else Modifier.fillMaxWidth()) {
            if (titre != null) Section(titre)
            vignettes.chunked(colonnes).forEach { rangee ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rangee.forEach { v ->
                        Box(Modifier.weight(1f)) { Tuile(v, v.id == choisi, surChoix) }
                    }
                    repeat(colonnes - rangee.size) { Box(Modifier.weight(1f)) {} }
                }
            }
        }
    }
}

/** Une grande tuile de thème. */
@Composable
private fun Tuile(v: SelecteurThemePerso.Vignette, choisi: Boolean, surChoix: (String) -> Unit) {
    val forme = RoundedCornerShape(16.dp)
    Column(
        Modifier.fillMaxWidth().clip(forme).background(Couleurs.carte2)
            .border(if (choisi) 2.dp else 1.dp, if (choisi) Couleurs.accent else Couleurs.trait, forme)
            .clickable(role = Role.RadioButton) { surChoix(v.id) }
            .semantics { contentDescription = "Thème ${v.nom}, ${v.mot}" }
            .padding(2.dp),
    ) {
        // L'aperçu : moitié nuit, moitié jour.
        Row(Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(14.dp))) {
            Apercu(v.apercuNuit, Modifier.weight(1f).fillMaxHeight())
            Apercu(v.apercuJour, Modifier.weight(1f).fillMaxHeight())
        }
        Column(Modifier.padding(10.dp)) {
            Texte(v.nom, taille = 16.sp, poids = FontWeight.Medium, lignes = 1)
            Texte(if (v.base == "standard") "Mapbox Standard" else "Style d'Igor", Couleurs.pale, 12.sp)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(couleurNiveau(v.niveau)))
                Texte(v.mot, couleurNiveau(v.niveau), 12.sp, Modifier.padding(start = 6.dp), FontWeight.Medium)
            }
        }
    }
}

/** Le ruban d'aperçu d'une variante : le fond, l'eau, un parc, un axe, le tracé et la position. */
@Composable
private fun Apercu(couleurs: List<String>, modifier: Modifier) {
    val fond = coul(couleurs.getOrNull(0))
    val eau = coul(couleurs.getOrNull(1))
    val parc = coul(couleurs.getOrNull(2))
    val axe = coul(couleurs.getOrNull(3))
    val trace = coul(couleurs.getOrNull(4), Couleurs.bleu)
    val position = coul(couleurs.getOrNull(5), Couleurs.rouge)
    androidx.compose.foundation.Canvas(modifier.fillMaxSize().background(fond)) {
        // Une rivière en biais, un parc, un grand axe : juste de quoi juger les couleurs.
        drawRect(eau, topLeft = Offset(0f, size.height * 0.62f), size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.38f))
        drawRect(parc, topLeft = Offset(size.width * 0.55f, 0f), size = androidx.compose.ui.geometry.Size(size.width * 0.45f, size.height * 0.5f))
        drawLine(axe, Offset(0f, size.height * 0.28f), Offset(size.width, size.height * 0.4f), strokeWidth = size.height * 0.07f)
        // Le tracé d'Igor et la position par-dessus.
        drawLine(trace, Offset(size.width * 0.1f, size.height * 0.85f), Offset(size.width * 0.85f, size.height * 0.2f), strokeWidth = size.height * 0.08f)
        drawCircle(position, radius = size.height * 0.1f, center = Offset(size.width * 0.85f, size.height * 0.2f))
    }
}

package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import work.igor.commun.montre.Charge
import work.igor.voiture.conduite.Sens
import work.igor.voiture.ecrans.Cap
import work.igor.voiture.ecrans.Chiffre
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.Nombre
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Tons
import work.igor.voiture.ecrans.arc
import work.igor.voiture.ecrans.bosse
import work.igor.voiture.ecrans.gorge
import work.igor.voiture.ecrans.lettres
import work.igor.voiture.ecrans.suit
import work.igor.voiture.guidage.BarreMoteur
import work.igor.voiture.guidage.ChronoMoteur
import work.igor.voiture.guidage.VueMoteur
import work.igor.voiture.guidage.ZoneRegime

/*
 * La page du moteur à l'accélération (croquis 201) : elle prend le milieu toute seule, puis s'en va. Le compte-tours et son
 * pic, trois petits cadrans (turbo, charge, poussée), la puissance et le couple estimés, les températures, le conseil de
 * rapport et le chrono. Les aiguilles glissent d'une seconde à l'autre ; elles sont lues au dessin seul.
 */

/** Le régime au bout du compte-tours (tr/min) : cinq graduations de mille. */
private const val MILLIERS = 5

/** Le milieu, sous les boutons. [vitesse] : pour la piste du chrono (0 à 100 km/h). */
@Composable
internal fun PageAcceleration(v: VueMoteur, plus: MoteurEnPlus, vitesse: Double?, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val g = if (maxWidth < 600.dp) 232.dp else 264.dp
        val droite = maxWidth - g - 12.dp
        val petit = minOf(112f, floor((droite.value) / 3) - 3).dp
        Row(Modifier.offset(y = 80.dp).fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Mot(MotsColonne.majuscule(v.titre.substringBefore(" · ")), 18f, Tons.or, FontWeight.Medium)
            Mot(v.titre.substringAfter(" · ", ""), 17f, Tons.gris, modifier = Modifier.weight(1f).padding(start = 8.dp))
            if (v.depuisS > 0) Mot("depuis ${v.depuisS} s", 16f, Tons.gris)
        }
        Box(Modifier.offset(y = 106.dp + (264.dp - g) / 2).size(g), Alignment.Center) {
            CompteTours(v, Modifier.fillMaxSize())
            Column(Modifier.size(g - (if (g > 240.dp) 56.dp else 51.dp) * 2).bosse(g / 2), Arrangement.Center, Alignment.CenterHorizontally) {
                Chiffre(v.regime?.let { Textes.entier(it) } ?: Textes.VIDE, if (g > 240.dp) 45 else 38, Tons.texte, tabulaire = false)
                Mot("tr/min", 15f, Tons.gris)
            }
        }
        Conseil(v, plus, Modifier.offset(y = 344.dp).width(g).height(28.dp))
        Column(Modifier.offset(x = g + 12.dp, y = 112.dp).width(droite), Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                v.barres.forEachIndexed { i, b -> PetitCadran(b, NOMS_CADRANS[b.nom] ?: MotsColonne.majuscule(b.nom), TEINTES_CADRANS[i % 3], petit, Modifier.weight(1f)) }
            }
            Column(Modifier.fillMaxWidth().height(122.dp).bosse().padding(horizontal = 18.dp, vertical = 11.dp), Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth()) {
                    Estimation("Puissance ≈", plus.puissanceCh, "ch", Tons.vert, Modifier.weight(0.54f))
                    Estimation("Couple ≈", plus.coupleNm, "Nm", Tons.violet, Modifier.weight(0.46f))
                }
                Row(Modifier.fillMaxWidth()) {
                    Temperature("eau", v.eau, Modifier.weight(0.54f)); Temperature("admission", v.admission, Modifier.weight(0.46f))
                }
            }
        }
        v.chrono?.let { Chrono(it, vitesse, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(maxHeight - 388.dp)) }
    }
}

private val NOMS_CADRANS = mapOf("turbo" to "Turbo", "charge" to "Charge", "accélération" to "Poussée")
private val TEINTES_CADRANS = listOf(Tons.bleu, Tons.or, Tons.sarcelle)

/** « Passez la 3e » : le conseil de la conduite, sinon celui du téléphone. */
@Composable
private fun Conseil(v: VueMoteur, plus: MoteurEnPlus, modifier: Modifier) {
    val c = plus.conseil
    if (c == null && v.conseil.isEmpty()) return
    val k = if (c != null && c.sens != Sens.Monter) Tons.rougeMot else Tons.or
    Row(modifier, Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (c != null) Pictogramme(if (c.sens == Sens.Monter) Traces.MONTER else Traces.DESCENDRE, k, 20)
        Mot(c?.texte ?: v.conseil, 19f, k, FontWeight.Medium)
    }
}

@Composable
private fun Estimation(nom: String, valeur: Double?, unite: String, k: Color, modifier: Modifier) = Column(modifier) {
    Mot(nom, 15f, Tons.gris)
    Nombre(valeur?.let { Textes.nombre(it) } ?: Textes.VIDE, 33, unite, k, interligne = 1.15f)
}

@Composable
private fun Temperature(nom: String, t: String, modifier: Modifier) = Row(modifier) {
    Mot("$nom ", 15f, Tons.gris); Mot(t.replace(" °C", "°"), 15f)
}

/** Un cadran sans aiguille : la gorge, la part en couleur, et le pic en trait blanc. [zones] : l'ambre et le rouge du compte-tours. */
@Composable
private fun Modifier.cadranPic(epais: Dp, part: Double, pic: Double?, k: Color, zones: DrawScope.(Float, Float) -> Unit = { _, _ -> }): Modifier {
    val p = suit(part.toFloat().coerceIn(0f, 1f), nom = "cadran")
    val haut = suit((pic ?: part).toFloat().coerceIn(0f, 1f), nom = "pic")
    return drawBehind {
        val w = epais.toPx(); val r = size.minDimension / 2 - w / 2 - 3.dp.toPx()
        arc(r, Color(0xFF141414), w, 0f, 270f, StrokeCap.Round)
        zones(r, w)
        arc(r, k, w * 0.5f, 0f, 270f * p.value, StrokeCap.Round)
        if (pic != null) rotate(135f + 270f * haut.value) {
            drawLine(Color.White, Offset(center.x + r - w * 0.62f, center.y), Offset(center.x + r + w * 0.62f, center.y), maxOf(3.dp.toPx(), w * 0.16f), StrokeCap.Round)
        }
    }
}

@Composable
private fun CompteTours(v: VueMoteur, modifier: Modifier) {
    val mesure = rememberTextMeasurer()
    val k = when (v.zone) { ZoneRegime.Rouge -> Tons.rouge; else -> Tons.or }
    Box(modifier.cadranPic(24.dp, v.partRegime, v.partPic, k) { r, w ->
        val ambre = v.partAmbre.toFloat(); val rouge = v.partRouge.toFloat()
        arc(r, Tons.or.copy(alpha = 0.30f), w * 0.5f, 270f * ambre, 270f * (rouge - ambre), StrokeCap.Butt)
        arc(r, Tons.rouge.copy(alpha = 0.5f), w * 0.5f, 270f * rouge, 270f * (1 - rouge), StrokeCap.Butt)
    }.drawBehind {
        val w = 24.dp.toPx(); val q = size.minDimension / 2 - w / 2 - 3.dp.toPx() - w * 0.5f - 13.dp.toPx()
        for (n in 0..MILLIERS) {
            val a = Math.toRadians(135.0 + n * 270.0 / MILLIERS)
            val t = mesure.measure("$n", lettres(15f, if (n.toDouble() / MILLIERS > v.partRouge) Color(0xFFEE8888) else Color(0xFF8F897F)))
            drawText(t, topLeft = Offset(center.x + (cos(a) * q).toFloat() - t.size.width / 2f, center.y + (sin(a) * q).toFloat() - t.size.height / 2f))
        }
    })
}

@Composable
private fun PetitCadran(b: BarreMoteur, nom: String, k: Color, d: Dp, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(d).cadranPic(14.dp, b.part, b.pic, k), Alignment.Center) {
            val (n, u) = b.valeur.substringBeforeLast(' ') to b.valeur.substringAfterLast(' ', "")
            Column(Modifier.size(d - 42.dp).bosse(d / 2), Arrangement.Center, Alignment.CenterHorizontally) {
                Chiffre(n, 24, Tons.texte, tabulaire = false)
                if (u.isNotEmpty()) Mot(u, 13f, Tons.gris)
            }
        }
        Mot(nom, 15f, Tons.gris, modifier = Modifier.offset(y = (-7).dp))
    }
}

/** Le chrono du départ : son nom, le temps, et la piste de 0 à 100 km/h. */
@Composable
private fun Chrono(c: ChronoMoteur, vitesse: Double?, modifier: Modifier) {
    Row(modifier.bosse().padding(horizontal = 24.dp), Arrangement.spacedBy(26.dp), Alignment.CenterVertically) {
        Column(Modifier.width(156.dp)) {
            Cap(c.nom)
            Chiffre(c.valeur, 52, Tons.texte, interligne = 1.1f)
            Mot(if (c.enCours) "en cours" else "terminé", 15f, Tons.gris)
        }
        Column(Modifier.weight(1f)) {
            val p = suit(if (c.enCours) ((vitesse ?: 0.0) / 100).toFloat().coerceIn(0f, 1f) else 1f, nom = "piste")
            Box(Modifier.fillMaxWidth().height(22.dp).gorge(11.dp).padding(5.dp).drawBehind {
                val l = size.width * p.value
                if (l > 0f) drawRoundRect(Brush.horizontalGradient(listOf(Tons.or.copy(alpha = 0.4f), Tons.or), endX = l), size = Size(l, size.height), cornerRadius = CornerRadius(minOf(6.dp.toPx(), l / 2)))
            })
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween) { for (k in 0..100 step 20) Mot("$k", 15f, Tons.gris) }
        }
    }
}

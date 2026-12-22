package work.igor.voiture.ecrans.route

import work.igor.voiture.ecrans.relief
import work.igor.theme.creux
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import work.igor.voiture.Trajet
import work.igor.voiture.conduite.Conseil
import work.igor.voiture.conduite.ConsoInstant
import work.igor.voiture.conduite.Consommation
import work.igor.voiture.conduite.Sens
import work.igor.voiture.ecrans.Barlow
import work.igor.voiture.ecrans.RAYON_CARTE
import work.igor.voiture.ecrans.styleChiffre
import work.igor.voiture.ecrans.styleTexte
import work.igor.theme.Lettres
import work.igor.theme.Teintes
import work.igor.theme.verre
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import work.igor.voiture.ecrans.Couleurs
import work.igor.voiture.ecrans.Grand
import work.igor.voiture.ecrans.suit
import work.igor.voiture.ecrans.Texte
import work.igor.voiture.ecrans.Textes
import work.igor.voiture.ecrans.Titre
import work.igor.voiture.guidage.Milieu
import work.igor.voiture.guidage.VueDuMilieu
import work.igor.voiture.guidage.VueItineraires
import work.igor.voiture.guidage.VueMilieu
import work.igor.voiture.guidage.VueMoteur
import work.igor.voiture.guidage.VueRadar
import work.igor.voiture.guidage.ZoneRegime
import java.util.TimeZone
import kotlin.math.cos
import kotlin.reflect.KClass
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Le milieu de l'écran Route (croquis 68, écran 3) : ce que [VueMilieu] choisit, posé. Trois vues automatiques sont
 * dessinées ici : le moteur à l'accélération (compte-tours en arc et son pic, turbo, charge, g, puissance et couple
 * estimés, conseil de rapport, chrono), la consommation en croisière (la vue par défaut : trajet en cours et courbe
 * des 15 dernières minutes) et le radar en grand. Les itinéraires, la jonction et le dernier trajet viennent d'autres
 * lots : ils sont passés en paramètres. Fondu de [VueDuMilieu.fonduMs] quand la vue change de sorte.
 */

/** La vue par défaut : le trajet en cours et sa consommation. */
data class CroisiereVue(
    /** « trajet en cours · conduite souple ». */
    val titre: String,
    /** « parti à 17:36 · 18 min ». */
    val droite: String,
    val distanceKm: Double,
    val eur: Double?,
    /** La note éco sur 100. */
    val eco: Int?,
    /** « consommation · 15 dernières minutes ». */
    val titreConso: String,
    /** Un point toutes les 10 s, en L/100 (0 à 30), du plus ancien au plus récent. */
    val courbe: List<Double>,
    val maintenant: ConsoInstant?,
    val moyenne: Double?,
    val litres: Double,
    val accelerations: Int,
)

/** Ce que la vue moteur montre en plus de [VueMoteur] : le conseil de la conduite, la puissance et le couple estimés. */
data class MoteurEnPlus(val conseil: Conseil? = null, val puissanceCh: Double? = null, val coupleNm: Double? = null)

object VueMilieuRegles {
    /**
     * La vue en croisière du trajet [t]. [milieu] donne la courbe ; [prixLitre] (le carnet, s'il le sait) le coût ;
     * [conso] et [moyenne] viennent de [Consommation].
     */
    fun croisiere(t: Trajet, milieu: VueMilieu, conso: ConsoInstant?, moyenne: Double?, prixLitre: Double?, maintenant: Long, zone: TimeZone): CroisiereVue {
        val style = VueMilieu.styleDeConduite(t.ecoScore.toDouble())
        val minutes = ((maintenant - t.startMs) / 60_000.0).roundToInt().coerceAtLeast(0)
        return CroisiereVue(
            titre = "trajet en cours" + if (style.isNotEmpty()) " · $style" else "",
            droite = if (t.paused) "en pause" else "parti à ${Textes.heure(t.startMs, zone)} · ${Textes.entier(minutes)} min",
            distanceKm = t.distanceKm, eur = prixLitre?.takeIf { it > 0 }?.let { it * t.fuelLitres }, eco = t.ecoScore,
            titreConso = milieu.titreConso(), courbe = milieu.courbeConso, maintenant = conso, moyenne = moyenne,
            litres = t.fuelLitres, accelerations = t.harshAccelerations,
        )
    }

    /** « 1 accélération forte », « 3 accélérations fortes », vide à zéro. */
    fun accelerations(n: Int): String = when { n <= 0 -> ""; n == 1 -> "1 accélération forte"; else -> "$n accélérations fortes" }

    /** « 420 m » → « 420 » et « m » ; « ≈ 1,2 km » → « ≈ 1,2 » et « km » (la même coupe que la colonne de guidage). */
    fun coupeDistance(d: String): Pair<String, String> = work.igor.voiture.ecrans.route.coupeDistance(d)
}

@Composable
internal fun VueMilieuRoute(
    vue: VueDuMilieu,
    croisiere: CroisiereVue?,
    modifier: Modifier = Modifier,
    moteur: MoteurEnPlus = MoteurEnPlus(),
    itineraires: @Composable (VueItineraires, Modifier) -> Unit = { _, _ -> },
    jonction: @Composable (Milieu.Jonction, Modifier) -> Unit = { _, _ -> },
    dernierTrajet: @Composable (Modifier) -> Unit = {},
    radar: @Composable (VueRadar, Modifier) -> Unit = { r, m -> CadreRadar(r, m) },
) {
    // Le fondu ne joue qu'au changement de sorte : la dernière valeur de chaque sorte est gardée pour celle qui s'en va.
    val derniers = remember { mutableMapOf<KClass<out Milieu>, Milieu>() }
    derniers[vue.milieu::class] = vue.milieu
    Crossfade(vue.milieu::class, modifier, animationSpec = tween(vue.fonduMs), label = "milieu") { sorte ->
        val m = vue.milieu.takeIf { it::class == sorte } ?: derniers[sorte] ?: vue.milieu
        val plein = Modifier.fillMaxSize()
        when (m) {
            is Milieu.Itineraires -> itineraires(m.vue, plein)
            is Milieu.Jonction -> jonction(m, plein)
            is Milieu.Radar -> radar(m.vue, plein)
            is Milieu.Moteur -> MoteurSport(m.vue, moteur, plein)
            Milieu.DernierTrajet -> dernierTrajet(plein)
            Milieu.TrajetEnCours -> if (croisiere != null) Croisiere(croisiere, plein) else dernierTrajet(plein)
        }
    }
}

/** Une carte liserée à gauche (l'accent de la vue). */
@Composable
private fun CarteLiseree(k: Color, modifier: Modifier, fond: Color = Couleurs.carte, bord: Color? = null, contenu: @Composable ColumnScope.() -> Unit) {
    // Croquis 172 : du verre comme les autres cartes, sans le trait de couleur à gauche (la couleur est réservée à l'état).
    val forme = RoundedCornerShape(RAYON_CARTE)
    var m = if (fond == Couleurs.carte) modifier.relief(RAYON_CARTE) else modifier.clip(forme).background(fond)
    if (bord != null) m = m.border(2.dp, bord, forme)
    Column(m.padding(horizontal = 17.dp, vertical = 13.dp), content = contenu)
}

// ── Le moteur à l'accélération ──

@Composable
internal fun MoteurSport(v: VueMoteur, plus: MoteurEnPlus, modifier: Modifier = Modifier) {
    CarteLiseree(Couleurs.ambre, modifier) {
        Titre(v.titre, if (v.depuisS > 0) "depuis ${v.depuisS} s" else "", couleurDroite = Couleurs.pale)
        Row(Modifier.fillMaxWidth().weight(1f)) {
            Box(Modifier.weight(0.4f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                CompteTours(v, Modifier.fillMaxSize().padding(4.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v.regime?.let { Textes.entier(it) } ?: Textes.VIDE, maxLines = 1, style = TextStyle(color = Couleurs.texte, fontSize = 40.sp, fontWeight = FontWeight.Light, fontFamily = Barlow, lineHeight = 42.sp))
                    Texte("tr/min", 14, Couleurs.pale, lignes = 1)
                }
            }
            Column(Modifier.weight(0.6f).padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                for (b in v.barres) BarreMesure(b.nom, b.valeur, b.part, b.pic)
                // Deux colonnes : la puissance et le couple estimés, les températures.
                Row(Modifier.fillMaxWidth()) {
                    Duo("puissance", plus.puissanceCh?.let { "≈ " + Textes.nombre(it) + " ch" } ?: Textes.VIDE, Couleurs.vert, Modifier.weight(1.2f))
                    Duo("moteur", v.eau, Couleurs.vert, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth()) {
                    Duo("couple", plus.coupleNm?.let { "≈ " + Textes.nombre(it) + " N·m" } ?: Textes.VIDE, Couleurs.violet, Modifier.weight(1.2f))
                    Duo("admission", v.admission, Couleurs.bleu, Modifier.weight(1f))
                }
                val c = plus.conseil
                if (c != null) {
                    val k = if (c.sens == Sens.Monter) Couleurs.ambre else Couleurs.rouge
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pictogramme(if (c.sens == Sens.Monter) Traces.MONTER else Traces.DESCENDRE, k, 18)
                        Texte(c.texte, 16, k, lignes = 1, modifier = Modifier.padding(start = 4.dp))
                    }
                } else if (v.conseil.isNotEmpty()) Texte(v.conseil, 16, Couleurs.ambre, lignes = 1)
            }
        }
        v.chrono?.let { ch ->
            Box(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).background(Couleurs.teinte(Couleurs.cyan, 0.22f)).padding(horizontal = 12.dp, vertical = 5.dp)) {
                Texte(ch.nom + " · " + (if (ch.enCours) "en cours " else "") + ch.valeur, 17, Couleurs.cyan, lignes = 1)
            }
        }
    }
}

@Composable
private fun Duo(nom: String, valeur: String, k: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Texte(nom, 13, Couleurs.pale, lignes = 1)
        Texte(valeur, 15, k, lignes = 1, modifier = Modifier.padding(start = 5.dp))
    }
}

@Composable
private fun BarreMesure(nom: String, valeur: String, part: Double, pic: Double?) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Texte(nom, 15, Couleurs.pale, lignes = 1, modifier = Modifier.weight(1f))
            Texte(valeur, 15, Couleurs.ambre, lignes = 1)
        }
        // La part et le pic glissent sur la seconde (le pilote les donne une fois par seconde) ; lus dans le dessin seul.
        val p = suit(part.toFloat().coerceIn(0f, 1f), nom = "barre moteur")
        val haut = suit((pic ?: part).toFloat().coerceIn(0f, 1f), nom = "pic")
        Canvas(Modifier.fillMaxWidth().height(10.dp).padding(top = 2.dp)) {
            val r = CornerRadius(4.dp.toPx())
            drawRoundRect(Couleurs.trait, cornerRadius = r)
            drawRoundRect(Couleurs.ambre, size = Size(size.width * p.value, size.height), cornerRadius = r)
            if (pic != null) drawRect(Couleurs.rouge, Offset(size.width * haut.value - 1.5.dp.toPx(), -2.dp.toPx()), Size(3.dp.toPx(), size.height + 4.dp.toPx()))
        }
    }
}

/** Le compte-tours : un arc de 270°, la zone rouge devinée, le régime, et le pic tenu (trait rouge). */
@Composable
private fun CompteTours(v: VueMoteur, modifier: Modifier) {
    val k = when (v.zone) { ZoneRegime.Rouge -> Couleurs.rouge; ZoneRegime.Ambre -> Couleurs.ambre; ZoneRegime.Vert -> Couleurs.vert; ZoneRegime.Inconnu -> Couleurs.pale }
    // L'aiguille (l'arc du régime) et le pic glissent d'une seconde à l'autre au lieu de sauter ; lus dans le dessin seul.
    val regime = suit(v.partRegime.toFloat().coerceIn(0f, 1f), nom = "régime")
    val pic = suit((v.partPic ?: v.partRegime).toFloat().coerceIn(0f, 1f), nom = "pic")
    Canvas(modifier) {
        val e = size.minDimension * 0.085f
        val d = size.minDimension - e
        val coin = Offset((size.width - d) / 2, (size.height - d) / 2)
        val taille = Size(d, d)
        val debut = 135f; val tour = 270f
        drawArc(Couleurs.trait, debut, tour, false, coin, taille, style = Stroke(e, cap = StrokeCap.Butt))
        drawArc(Couleurs.rouge.copy(alpha = 0.35f), debut + tour * v.partRouge.toFloat(), tour * (1 - v.partRouge.toFloat()), false, coin, taille, style = Stroke(e))
        drawArc(Couleurs.ambre.copy(alpha = 0.3f), debut + tour * v.partAmbre.toFloat(), tour * (v.partRouge - v.partAmbre).toFloat(), false, coin, taille, style = Stroke(e))
        drawArc(k, debut, tour * regime.value, false, coin, taille, style = Stroke(e, cap = StrokeCap.Round))
        if (v.partPic != null) {
            val a = Math.toRadians((debut + tour * pic.value).toDouble())
            val c = Offset(size.width / 2, size.height / 2)
            val r1 = d / 2 - e * 0.8f; val r2 = d / 2 + e * 0.8f
            drawLine(Couleurs.rouge, c + Offset((cos(a) * r1).toFloat(), (sin(a) * r1).toFloat()), c + Offset((cos(a) * r2).toFloat(), (sin(a) * r2).toFloat()), strokeWidth = 4.dp.toPx())
        }
    }
}

// ── La consommation en croisière (la vue par défaut) ──

@Composable
internal fun Croisiere(c: CroisiereVue, modifier: Modifier = Modifier) {
    CarteLiseree(Couleurs.vert, modifier) {
        // « .c-tg » du croquis 172 : l'étiquette, trois chiffres (Rubik 38), la courbe dans un creux sombre avec ses
        // deux légendes posées dedans, puis la ligne des totaux.
        Titre(c.titre, c.droite, modifier = Modifier.padding(top = 0.dp))
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(34.dp)) {
            Chiffre("distance", Textes.nombre(c.distanceKm, 1), "km")
            Chiffre("coût", c.eur?.let { Textes.nombre(it, 2) } ?: Textes.VIDE, "€")
            Chiffre("éco", c.eco?.toString() ?: Textes.VIDE, "/100", Couleurs.vert)
        }
        Box(Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp)) {
            Courbe(c.courbe, c.moyenne, Modifier.fillMaxSize())
            Text(c.titreConso, Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 7.dp), maxLines = 1, style = styleTexte(12, Couleurs.sourd).copy(fontSize = 12.5.sp))
            val m = c.maintenant
            if (m != null) Text(
                buildAnnotatedString {
                    append("maintenant ")
                    withStyle(SpanStyle(color = Couleurs.vert, fontFamily = Lettres.rubik, fontSize = 15.sp)) { append(m.texte) }
                    append(" ${m.unite.mot}")
                },
                Modifier.align(Alignment.TopEnd).padding(end = 10.dp, top = 5.dp), maxLines = 1, style = styleTexte(12, Couleurs.pale).copy(fontSize = 12.5.sp),
            )
        }
        Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val st = styleTexte(12, Couleurs.pale).copy(fontSize = 12.5.sp)
            val nombre = SpanStyle(color = Couleurs.texte, fontFamily = Lettres.rubik, fontSize = 13.sp)
            if (c.moyenne != null) Text(buildAnnotatedString {
                withStyle(SpanStyle(color = Couleurs.vert)) { append("- - ") }
                append("moyenne "); withStyle(nombre) { append(Consommation.texte(c.moyenne)) }; append(" L/100")
            }, maxLines = 1, softWrap = false, style = st)
            Text(buildAnnotatedString { withStyle(nombre) { append(Textes.nombre(c.litres, 1)) }; append(" L consommés") }, maxLines = 1, softWrap = false, style = st)
            val a = VueMilieuRegles.accelerations(c.accelerations)
            if (a.isNotEmpty()) Text(buildAnnotatedString {
                val n = a.substringBefore(' ')
                withStyle(nombre) { append(n) }; append(a.removePrefix(n))
            }, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = st)
        }
    }
}

@Composable
private fun Chiffre(nom: String, valeur: String, unite: String, k: Color = Couleurs.texte) {
    Column {
        Texte(nom, 13, Couleurs.pale, lignes = 1, modifier = Modifier.padding(bottom = 4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            work.igor.voiture.ecrans.Chiffre(valeur, 38, k, modifier = Modifier.alignByBaseline(), serre = -0.03f)
            if (unite.isNotEmpty()) Text(unite, Modifier.alignByBaseline().padding(start = 6.dp), maxLines = 1, style = styleTexte(14, Couleurs.pale))
        }
    }
}

/** La courbe des 15 dernières minutes (90 points de 0 à 30 L/100), remplie, la moyenne en pointillé. */
@Composable
private fun Courbe(points: List<Double>, moyenne: Double?, modifier: Modifier) {
    val forme = RoundedCornerShape(10.dp)
    Canvas(modifier.clip(forme).background(Color.Black.copy(alpha = 0.2f)).border(1.dp, Teintes.lisere, forme)) {
        val haut = 30.0
        fun y(v: Double) = size.height * (1 - (v / haut).coerceIn(0.0, 1.0)).toFloat() * 0.94f + size.height * 0.03f
        if (points.size >= 2) {
            val pas = size.width / (maxOf(points.size, 90) - 1)
            val x0 = size.width - pas * (points.size - 1)
            val ligne = Path().apply { points.forEachIndexed { i, v -> if (i == 0) moveTo(x0, y(v)) else lineTo(x0 + pas * i, y(v)) } }
            val aire = Path().apply { addPath(ligne); lineTo(size.width, size.height); lineTo(x0, size.height); close() }
            drawPath(aire, Couleurs.vert.copy(alpha = 0.14f))
            drawPath(ligne, Couleurs.vert, style = Stroke(2.dp.toPx()))
        }
        moyenne?.let { m ->
            drawLine(Couleurs.vert.copy(alpha = 0.6f), Offset(10.dp.toPx(), y(m)), Offset(size.width - 10.dp.toPx(), y(m)), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
        }
    }
}

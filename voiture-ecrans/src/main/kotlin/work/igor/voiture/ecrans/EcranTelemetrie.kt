package work.igor.voiture.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import work.igor.commun.montre.Charge

/**
 * La télémétrie (croquis 201) : le compte-tours et la vitesse, six mesures et leur jauge, les 60 dernières secondes, la
 * courbe du moteur et les chiffres à part. Deux largeurs seulement changent d'un écran à l'autre : la grille et la courbe.
 */
@Composable
internal fun EcranTelemetrie(v: Vue) {
    val e = v.voiture
    val moteur = v.reglages.moteur
    fun part(valeur: Double?, max: Double?): Float = if (max == null || max <= 0) 0f else ((valeur ?: 0.0) / max).toFloat().coerceIn(0f, 1f)
    Column(Modifier.corps(), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().height(298.dp), Arrangement.spacedBy(20.dp)) {
            Box(Modifier.width(312.dp).fillMaxHeight(), Alignment.Center) {
                val regime = Regles.valeur(e, Pids.REGIME)
                Cadran(148.dp, 24.dp, regime?.let { part(it, 5000.0) }, Tons.vert) {
                    Chiffre(Textes.nombre(regime), 62)
                    Mot("tr/min", 17f, Tons.gris)
                    Row(Modifier.padding(top = 9.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Chiffre(Textes.nombre(Regles.valeur(e, Pids.VITESSE)), 30, interligne = 1.185f)
                        Mot("km/h", 15f, Tons.gris)
                    }
                }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
                val turbo = Regles.turboBar(e); val charge = Regles.valeur(e, Pids.CHARGE)
                val puissance = Regles.puissance(e, moteur); val couple = Regles.couple(e, moteur)
                val air = Regles.valeur(e, Pids.DEBIT_AIR); val rampe = Regles.rampeBar(e)
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp)) {
                    val m = Modifier.weight(1f).fillMaxHeight()
                    Mesuree("Turbo", Textes.nombre(turbo, 2), "bar", Regles.partTurbo(turbo), Tons.bleu, m)
                    Mesuree("Charge", Textes.nombre(charge), "%", part(charge, 100.0), Tons.or, m)
                    Mesuree("Puissance ≈", Textes.nombre(puissance), "ch", part(puissance, moteur?.chevaux?.toDouble()), Tons.vert, m)
                }
                Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp)) {
                    val m = Modifier.weight(1f).fillMaxHeight()
                    Mesuree("Couple ≈", Textes.nombre(couple), "Nm", part(couple, moteur?.coupleNm?.toDouble()), Tons.violet, m)
                    Mesuree("Débit d'air", Textes.nombre(air, 1), "g/s", part(air, AIR_MAX), Tons.sarcelle, m)
                    Mesuree("Rampe", Textes.nombre(rampe), "bar", Regles.partRampe(rampe), Tons.blanc, m)
                }
            }
        }
        Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(14.dp)) {
            CarteCourbes(v, Modifier.weight(1f).fillMaxHeight())
            CarteMoteur(v, Modifier.width(302.dp).fillMaxHeight())
            CarteChiffres(v, Modifier.width(288.dp).fillMaxHeight())
        }
    }
}

/** L'échelle de la jauge du débit d'air (g/s), celle du croquis. */
private const val AIR_MAX = 140.0

/** Une mesure : son nom, son chiffre et sa jauge. */
@Composable
private fun Mesuree(nom: String, valeur: String, unite: String, part: Float, c: Color, modifier: Modifier) {
    Column(modifier.bosse().padding(horizontal = 19.dp, vertical = 15.dp), Arrangement.SpaceBetween) {
        Mot(nom, 17f, Tons.gris)
        Nombre(valeur, 42, unite, interligne = 1f)
        Jauge(part, c, Modifier.fillMaxWidth())
    }
}

private class Serie(val nom: String, val cle: Int, val couleur: Color, val max: (MoteurUsine?) -> Double)

/** Les quatre courbes du croquis, et la vitesse, que l'écran montrait déjà. */
private val SERIES = listOf(
    Serie("régime", Pids.REGIME, Tons.rouge) { 5000.0 },
    Serie("vitesse", Pids.VITESSE, Tons.blanc) { 180.0 },
    Serie("charge", Pids.CHARGE, Tons.or) { 100.0 },
    Serie("turbo", HistoriqueMesures.TURBO_BAR, Tons.bleu) { Regles.TURBO_MAX_BAR },
    Serie("puissance", HistoriqueMesures.PUISSANCE, Tons.vert) { (it?.chevaux ?: 200) * 1.1 },
)

@Composable
private fun CarteCourbes(v: Vue, modifier: Modifier) {
    val e = v.voiture; val moteur = v.reglages.moteur
    val lit = Regles.enLecture(e)
    Column(modifier.bosse().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 18.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            // Sans lecture, les courbes sont celles d'avant : le titre le dit.
            Cap(if (lit) "60 dernières secondes" else "dernière lecture", Modifier.weight(1f), lignes = 2)
            for (s in SERIES) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Voyant(s.couleur, petit = true)
                Mot(s.nom, 15f, Tons.gris)
            }
        }
        // Lu à chaque point ajouté : la courbe se redessine.
        val trace = v.etat.trace
        Box(Modifier.padding(top = 8.dp).fillMaxWidth().weight(1f), Alignment.Center) {
            val vide = SERIES.all { v.etat.historique.serie(it.cle).size < 2 }
            Canvas(Modifier.fillMaxSize()) {
                trace.hashCode()
                if (!vide) {
                    val fin = SERIES.mapNotNull { v.etat.historique.serie(it.cle).lastOrNull()?.first }.max()
                    for (s in SERIES) courbe(v.etat.historique.serie(s.cle), fin, s.max(moteur), s.couleur)
                }
            }
            if (vide) Mot(if (lit) "Les courbes arrivent…" else "Pas de lecture : ${Regles.phraseLiaison(e.liaison)}", 18f, Tons.gris)
        }
    }
}

@Composable
private fun CarteMoteur(v: Vue, modifier: Modifier) {
    val e = v.voiture; val moteur = v.reglages.moteur
    Column(modifier.bosse().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp)) {
        Cap("Courbe moteur")
        if (moteur == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { Mot("Chiffres d'usine non renseignés", 16f, Tons.gris) }; return@Column }
        val regime = Regles.valeur(e, Pids.REGIME); val puissance = Regles.puissance(e, moteur)
        Canvas(Modifier.padding(top = 6.dp).fillMaxWidth().weight(1f)) { courbeMoteur(moteur, regime, puissance) }
        // Les chiffres d'usine ; dessous, en petit, le régime où ils sont atteints (l'écran d'avant le disait déjà).
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Column { Mot("${moteur.chevaux} ch", 15f, Tons.vert); Mot("à ${Textes.entier(moteur.regimePuissance)}", 13f, Tons.gris) }
            Column { Mot("${moteur.coupleNm} Nm", 15f, Tons.violet); Mot("dès ${Textes.entier(moteur.regimeCouple)}", 13f, Tons.gris) }
            Column(horizontalAlignment = Alignment.End) { Mot("pied au plancher", 15f, Tons.gris); Mot("tr/min", 13f, Tons.gris) }
        }
    }
}

@Composable
private fun CarteChiffres(v: Vue, modifier: Modifier) {
    val e = v.voiture; val t = e.trajet ?: e.dernierTrajet
    fun chrono(a: Double?, b: Double?) = Regles.chrono(a, b).let { if (it == Textes.VIDE) "pas encore" else it }
    Column(modifier.bosse().padding(horizontal = 20.dp, vertical = 10.dp), Arrangement.SpaceEvenly) {
        val lignes = listOf(
            "80 → 120" to chrono(t?.eightyTo120Seconds, t?.best80to120Seconds),
            "0 → 100" to chrono(t?.zeroTo100Seconds, t?.best0to100Seconds),
            "Eau" to unite(Regles.valeur(e, Pids.EAU), 0, "°C"),
            "Admission" to unite(Regles.valeur(e, Pids.ADMISSION), 0, "°C"),
            "Batterie" to unite(Regles.tension(e), 1, "V"),
            "Turbo, au plus haut" to unite(v.etat.historique.max(HistoriqueMesures.TURBO_BAR), 2, "bar"),
            "Mélange (lambda)" to Textes.nombre(Regles.lambda(e), 2),
        )
        for ((nom, valeur) in lignes) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Mot(nom, 17f, Tons.gris, modifier = Modifier.weight(1f))
            Valeur(valeur)
        }
    }
}

/** Une valeur au bout d'une ligne : Rubik fin de 17 (« font:300 17px Rubik »). */
@Composable
internal fun Valeur(t: String, taille: Int = 17, c: Color = Tons.texte) = Chiffre(t, taille, c, interligne = 1.185f, serre = 0f, tabulaire = false)

private fun unite(v: Double?, decimales: Int, u: String): String = if (v == null) Textes.VIDE else "${Textes.nombre(v, decimales)} $u"

private fun DrawScope.courbe(points: List<Pair<Long, Double>>, fin: Long, max: Double, k: Color) {
    if (points.size < 2) return
    val p = Path()
    points.forEachIndexed { i, (a, valeur) ->
        val x = size.width * (1 - ((fin - a) / 60_000f).coerceIn(0f, 1f))
        val y = size.height * (1 - (valeur / max).coerceIn(0.0, 1.0).toFloat() * 0.94f) - 2.dp.toPx()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    drawPath(p, k, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** La courbe d'usine (couple en violet, puissance en vert, pointillés), et le point où l'on est. */
private fun DrawScope.courbeMoteur(m: MoteurUsine, regime: Double?, puissance: Double?) {
    val regimeMax = m.regimePuissance * 1.15
    val pointille = Stroke(2.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
    val couple = Path()
    val chevaux = Path()
    for (i in 0..40) {
        val r = 800 + (regimeMax - 800) * i / 40
        val x = size.width * (r / regimeMax).toFloat()
        val c = Regles.coupleUsine(m, r)
        val yc = size.height * (1 - (c / (m.coupleNm * 1.1)).toFloat())
        val yp = size.height * (1 - (c * r / 7023 / (m.chevaux * 1.1)).toFloat())
        if (i == 0) { couple.moveTo(x, yc); chevaux.moveTo(x, yp) } else { couple.lineTo(x, yc); chevaux.lineTo(x, yp) }
    }
    drawPath(couple, Tons.violet, style = pointille)
    drawPath(chevaux, Tons.vert, style = pointille)
    if (regime != null && puissance != null && regime > 0) {
        val x = size.width * (regime / regimeMax).toFloat().coerceIn(0f, 1f)
        val y = size.height * (1 - (puissance / (m.chevaux * 1.1)).toFloat().coerceIn(0f, 1f))
        drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
    }
}

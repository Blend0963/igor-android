package work.igor.voiture.ecrans

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Croquis 57, planche 2 : huit mesures, les 60 dernières secondes, la courbe du moteur, quatre petits tableaux. */
@Composable
internal fun EcranTelemetrie(v: Vue) {
    val e = v.voiture
    val moteur = v.reglages.moteur
    Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().height(82.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            Compteur("Régime", Textes.nombre(Regles.valeur(e, Pids.REGIME)), "tr/min", Couleurs.rouge, m)
            Compteur("Vitesse", Textes.nombre(Regles.valeur(e, Pids.VITESSE)), "km/h", Couleurs.texte, m)
            Compteur("Charge", Textes.nombre(Regles.valeur(e, Pids.CHARGE)), "%", Couleurs.ambre, m)
            Compteur("Turbo", Textes.nombre(Regles.turboBar(e), 2), "bar", Couleurs.bleu, m, part = Regles.partTurbo(Regles.turboBar(e)))
            Compteur("Débit d'air", Textes.nombre(Regles.valeur(e, Pids.DEBIT_AIR), 1), "g/s", Couleurs.cyan, m)
            Compteur("Puissance ≈", Textes.nombre(Regles.puissance(e, moteur)), "ch", Couleurs.vert, m)
            Compteur("Couple ≈", Textes.nombre(Regles.couple(e, moteur)), "N·m", Couleurs.violet, m)
            Compteur("Rampe", Textes.nombre(Regles.rampeBar(e)), "bar", Couleurs.pale, m, part = Regles.partRampe(Regles.rampeBar(e)))
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Carte(Modifier.weight(5f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Texte("Les 60 dernières secondes", 14, Couleurs.pale, FontWeight.Medium, lignes = 1, modifier = Modifier.weight(1f))
                    for ((nom, k) in SERIES.map { it.nom to it.couleur }) {
                        Pastille(k, modifier = Modifier.padding(start = 10.dp, end = 5.dp))
                        Texte(nom, 13, Couleurs.pale, lignes = 1)
                    }
                }
                // Lu à chaque point ajouté : la courbe se redessine.
                val trace = v.etat.trace
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val vide = SERIES.all { v.etat.historique.serie(it.cle).size < 2 }
                    Canvas(Modifier.fillMaxSize()) {
                        trace.hashCode()
                        for (i in 1..3) drawLine(Couleurs.trait, Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1.dp.toPx())
                        if (!vide) {
                            val fin = SERIES.mapNotNull { v.etat.historique.serie(it.cle).lastOrNull()?.first }.max()
                            for (s in SERIES) courbe(v.etat.historique.serie(s.cle), fin, s.max(moteur), s.couleur)
                        }
                    }
                    if (vide) Texte(if (Regles.enLecture(e)) "Les courbes arrivent…" else "Pas de lecture : ${Regles.phraseLiaison(e.liaison)}", 18, Couleurs.pale)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Texte("il y a 60 s", 13, Couleurs.sourd, lignes = 1)
                    Texte(if (Regles.enLecture(e)) "maintenant" else "dernière lecture", 13, Couleurs.sourd, lignes = 1)
                }
            }
            Carte(Modifier.weight(3f).fillMaxHeight()) {
                Titre("Courbe moteur", "pied au plancher")
                if (moteur == null) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Texte("Chiffres d'usine non renseignés", 16, Couleurs.pale, centre = true) }
                } else {
                    val regime = Regles.valeur(e, Pids.REGIME)
                    val puissance = Regles.puissance(e, moteur)
                    Canvas(Modifier.fillMaxWidth().weight(1f)) { courbeMoteur(moteur, regime, puissance) }
                    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pastille(Couleurs.vert, modifier = Modifier.padding(end = 5.dp))
                        Texte("${moteur.chevaux} ch à ${Textes.entier(moteur.regimePuissance)}", 13, Couleurs.pale, lignes = 1)
                        Pastille(Couleurs.violet, modifier = Modifier.padding(start = 10.dp, end = 5.dp))
                        Texte("${moteur.coupleNm} N·m dès ${Textes.entier(moteur.regimeCouple)}", 13, Couleurs.pale, lignes = 1)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(128.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            val t = e.trajet ?: e.dernierTrajet
            Tableau(
                "Chronos", m, "0 → 100" to Regles.chrono(t?.zeroTo100Seconds, t?.best0to100Seconds),
                "80 → 120" to Regles.chrono(t?.eightyTo120Seconds, t?.best80to120Seconds),
            )
            Tableau("Températures", m, "eau" to unite(Regles.valeur(e, Pids.EAU), 0, "°C"), "admission" to unite(Regles.valeur(e, Pids.ADMISSION), 0, "°C"))
            Tableau("Turbo", m, "maintenant" to unite(Regles.turboBar(e), 2, "bar"), "max sur 60 s" to unite(v.etat.historique.max(HistoriqueMesures.TURBO_BAR), 2, "bar"))
            Tableau("Électricité · mélange", m, "batterie" to unite(Regles.tension(e), 1, "V"), "lambda" to Textes.nombre(Regles.lambda(e), 2))
        }
    }
}

private fun unite(v: Double?, decimales: Int, u: String): String = if (v == null) Textes.VIDE else "${Textes.nombre(v, decimales)} $u"

private class Serie(val nom: String, val cle: Int, val couleur: Color, val max: (MoteurUsine?) -> Double)

private val SERIES = listOf(
    Serie("régime", Pids.REGIME, Couleurs.rouge) { 5000.0 },
    Serie("vitesse", Pids.VITESSE, Couleurs.texte) { 180.0 },
    Serie("charge", Pids.CHARGE, Couleurs.ambre) { 100.0 },
    Serie("turbo", HistoriqueMesures.TURBO_BAR, Couleurs.bleu) { Regles.TURBO_MAX_BAR },
    Serie("puissance", HistoriqueMesures.PUISSANCE, Couleurs.vert) { (it?.chevaux ?: 200) * 1.1 },
)

@Composable
private fun Compteur(nom: String, valeur: String, unite: String, k: Color, modifier: Modifier, part: Float? = null) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Couleurs.carte).padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.SpaceBetween) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Texte(nom, 14, Couleurs.pale, FontWeight.Medium, lignes = 1, modifier = Modifier.weight(1f))
            Texte(unite, 13, Couleurs.sourd, lignes = 1)
        }
        Grand(valeur, "", 28)
        if (part == null) Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(k))
        else Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(Couleurs.trait)) {
            // La jauge : la part de l'échelle (turbo sur 2 bar, rampe sur 1 800 bar)
            Box(Modifier.fillMaxWidth(part).fillMaxHeight().background(k))
        }
    }
}

@Composable
private fun Tableau(titre: String, modifier: Modifier, vararg lignes: Pair<String, String>) {
    Carte(modifier) {
        Titre(titre)
        lignes.forEachIndexed { i, (a, b) ->
            if (i > 0) Filet()
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Texte(a, 16, lignes = 1)
                Texte(b, 16, Couleurs.pale, lignes = 1)
            }
        }
    }
}

private fun DrawScope.courbe(points: List<Pair<Long, Double>>, fin: Long, max: Double, k: Color) {
    if (points.size < 2) return
    val p = Path()
    points.forEachIndexed { i, (a, valeur) ->
        val x = size.width * (1 - ((fin - a) / 60_000f).coerceIn(0f, 1f))
        val y = size.height * (1 - (valeur / max).coerceIn(0.0, 1.0).toFloat() * 0.94f) - 2.dp.toPx()
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    drawPath(p, k, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** La courbe d'usine (couple en violet, puissance en vert, pointillés), et le point où l'on est. */
private fun DrawScope.courbeMoteur(m: MoteurUsine, regime: Double?, puissance: Double?) {
    val regimeMax = m.regimePuissance * 1.15
    val pointille = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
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
    drawPath(couple, Couleurs.violet, style = pointille)
    drawPath(chevaux, Couleurs.vert, style = pointille)
    if (regime != null && puissance != null && regime > 0) {
        val x = size.width * (regime / regimeMax).toFloat().coerceIn(0f, 1f)
        val y = size.height * (1 - (puissance / (m.chevaux * 1.1)).toFloat().coerceIn(0f, 1f))
        drawCircle(Couleurs.texte, 5.dp.toPx(), Offset(x, y))
    }
}

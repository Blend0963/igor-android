package work.igor.voiture.ecrans

import work.igor.theme.Matiere
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.Text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import work.igor.theme.Lettres
import work.igor.theme.verre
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
import work.igor.theme.Teintes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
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
    // Croquis 172, planche D (« .d-tele ») : 12 autour, 10 entre les rangées, 8 entre les huit mesures.
    Column(Modifier.fillMaxSize().padding(MARGE_ECRAN), verticalArrangement = Arrangement.spacedBy(ECART_CARTES)) {
        // « .d-m8 » : huit tuiles de 91 de haut.
        Row(Modifier.fillMaxWidth().height(91.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val m = Modifier.weight(1f).fillMaxHeight()
            // Le filet de chaque mesure : sa part de l'échelle des courbes (régime sur 5 000, vitesse sur 180…), quand
            // l'écran a une échelle ; sinon le filet entier.
            fun part(v: Double?, max: Double?): Float? = if (max == null || max <= 0) null else ((v ?: 0.0) / max).toFloat().coerceIn(0f, 1f)
            Compteur("Régime", Textes.nombre(Regles.valeur(e, Pids.REGIME)), "tr/min", Couleurs.ambre, m, part(Regles.valeur(e, Pids.REGIME), 5000.0))
            Compteur("Vitesse", Textes.nombre(Regles.valeur(e, Pids.VITESSE)), "km/h", Couleurs.texte, m, part(Regles.valeur(e, Pids.VITESSE), 180.0))
            Compteur("Charge", Textes.nombre(Regles.valeur(e, Pids.CHARGE)), "%", Couleurs.cyan, m, part(Regles.valeur(e, Pids.CHARGE), 100.0))
            Compteur("Turbo", Textes.nombre(Regles.turboBar(e), 2), "bar", Couleurs.bleu, m, part = Regles.partTurbo(Regles.turboBar(e)))
            Compteur("Débit d'air", Textes.nombre(Regles.valeur(e, Pids.DEBIT_AIR), 1), "g/s", GRIS_MESURE, m)
            Compteur("Puissance ≈", Textes.nombre(Regles.puissance(e, moteur)), "ch", Couleurs.vert, m, part(Regles.puissance(e, moteur), moteur?.chevaux?.toDouble()))
            Compteur("Couple ≈", Textes.nombre(Regles.couple(e, moteur)), "N·m", Couleurs.violet, m, part(Regles.couple(e, moteur), moteur?.coupleNm?.toDouble()))
            Compteur("Rampe", Textes.nombre(Regles.rampeBar(e)), "bar", GRIS_MESURE, m, part = Regles.partRampe(Regles.rampeBar(e)))
        }
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Carte(Modifier.weight(1.62f).fillMaxHeight()) {
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Etiquette("Les 60 dernières secondes", modifier = Modifier.weight(1f))
                    for ((nom, k) in SERIES.map { it.nom to it.couleur }) {
                        // « .d-eb .d » : 6 entre deux séries, 6 entre la pastille et son nom.
                        Pastille(k, 7.dp, modifier = Modifier.padding(start = 6.dp, end = 6.dp))
                        Text(nom, maxLines = 1, softWrap = false, style = styleTexte(13, Couleurs.pale).copy(fontSize = 13.5.sp, letterSpacing = 0.135.sp))
                    }
                }
                // Lu à chaque point ajouté : la courbe se redessine.
                val trace = v.etat.trace
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val vide = SERIES.all { v.etat.historique.serie(it.cle).size < 2 }
                    Canvas(Modifier.fillMaxSize()) {
                        trace.hashCode()
                        for (i in 1..3) drawLine(Color.White.copy(alpha = 0.07f), Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1.dp.toPx())
                        if (!vide) {
                            val fin = SERIES.mapNotNull { v.etat.historique.serie(it.cle).lastOrNull()?.first }.max()
                            for (s in SERIES) courbe(v.etat.historique.serie(s.cle), fin, s.max(moteur), s.couleur)
                        }
                    }
                    if (vide) Texte(if (Regles.enLecture(e)) "Les courbes arrivent…" else "Pas de lecture : ${Regles.phraseLiaison(e.liaison)}", 18, Couleurs.pale)
                }
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val axe = styleTexte(12, Couleurs.sourd).copy(fontSize = 12.5.sp)
                    Text("il y a 60 s", maxLines = 1, style = axe)
                    Text(if (Regles.enLecture(e)) "maintenant" else "dernière lecture", maxLines = 1, style = axe)
                }
            }
            Carte(Modifier.weight(1f).fillMaxHeight()) {
                Titre("Courbe moteur", "pied au plancher")
                if (moteur == null) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { Texte("Chiffres d'usine non renseignés", 16, Couleurs.pale, centre = true) }
                } else {
                    val regime = Regles.valeur(e, Pids.REGIME)
                    val puissance = Regles.puissance(e, moteur)
                    Canvas(Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp)) { courbeMoteur(moteur, regime, puissance) }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val st = styleTexte(13, Couleurs.pale).copy(fontSize = 12.5.sp, lineHeight = 15.625.sp)
                        Pastille(Couleurs.vert, 7.dp, modifier = Modifier.padding(end = 6.dp))
                        Text(habilleNombres("${moteur.chevaux} ch à ${Textes.entier(moteur.regimePuissance)}", tabulaire = true, couleur = Couleurs.texte, taille = 12.5f), maxLines = 1, softWrap = false, style = st)
                        Pastille(Couleurs.violet, 7.dp, modifier = Modifier.padding(start = 14.dp, end = 6.dp))
                        Text(habilleNombres("${moteur.coupleNm} N·m dès ${Textes.entier(moteur.regimeCouple)}", tabulaire = true, couleur = Couleurs.texte, taille = 12.5f), maxLines = 1, softWrap = false, style = st)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val m = Modifier.weight(1f)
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
    Serie("régime", Pids.REGIME, Couleurs.ambre) { 5000.0 },
    Serie("vitesse", Pids.VITESSE, Couleurs.texte) { 180.0 },
    Serie("charge", Pids.CHARGE, Couleurs.cyan) { 100.0 },
    Serie("turbo", HistoriqueMesures.TURBO_BAR, Couleurs.bleu) { Regles.TURBO_MAX_BAR },
    Serie("puissance", HistoriqueMesures.PUISSANCE, Couleurs.vert) { (it?.chevaux ?: 200) * 1.1 },
)

/** Le gris d'une mesure sans couleur d'état (débit d'air, rampe). */
private val GRIS_MESURE = Color(0xFF8D877E)

/** Une des huit mesures (« .d-m8 .d-k ») : le nom et l'unité, le chiffre (Rubik 31), le filet de couleur de 3. */
@Composable
private fun Compteur(nom: String, valeur: String, unite: String, k: Color, modifier: Modifier, part: Float? = null) {
    Column(modifier.relief(15.dp).padding(start = 13.dp, end = 13.dp, top = 11.dp, bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(nom, Modifier.weight(1f).alignByBaseline(), maxLines = 1, softWrap = false, style = styleTexte(13, Couleurs.texte, FontWeight.Medium).copy(fontSize = 13.5.sp))
            Text(unite, Modifier.alignByBaseline(), maxLines = 1, softWrap = false, style = styleTexte(12, Couleurs.sourd))
        }
        Chiffre(valeur, 31, modifier = Modifier.padding(top = 7.dp, bottom = 9.dp))
        val fond = Matiere.Igor.creux
        if (part == null) Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(k))
        // La jauge : la part de l'échelle (turbo sur 2 bar, rampe sur 1 800 bar), qui glisse d'un relevé à l'autre.
        else BarreFluide(part, k, Modifier.fillMaxWidth().height(3.dp), fond = fond, rayonPart = 2.dp, ms = Fluidite.COURT_MS)
    }
}

/** Un petit tableau du bas (« .d-b4 .d-k ») : l'étiquette, puis des lignes de 38, la valeur en Rubik et son unité en petit. */
@Composable
private fun Tableau(titre: String, modifier: Modifier, vararg lignes: Pair<String, String>) {
    Column(modifier.relief(RAYON_CARTE).padding(start = 17.dp, end = 17.dp, top = 13.dp, bottom = 7.dp)) {
        Box(Modifier.height(14.dp), contentAlignment = Alignment.CenterStart) { Etiquette(titre) }
        lignes.forEachIndexed { i, (a, b) ->
            // « .d-ln + .d-ln » : le filet est pris sur le haut de la ligne (38 tout compris).
            val filet = if (i > 0) Modifier.drawBehind { drawRect(Teintes.lisere, size = Size(size.width, 1.dp.toPx())) } else Modifier
            Row(Modifier.fillMaxWidth().height(38.dp).then(filet), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Texte(a, 16, lignes = 1)
                val valeur = b.substringBeforeLast(' ', b)
                val unite = if (' ' in b) b.substringAfterLast(' ') else ""
                Text(
                    buildAnnotatedString {
                        append(valeur)
                        if (unite.isNotEmpty()) withStyle(SpanStyle(color = Couleurs.pale, fontSize = 13.sp, fontFamily = Lettres.barlow)) { append(" $unite") }
                    },
                    maxLines = 1, softWrap = false, style = styleChiffre(18, Couleurs.texte, FontWeight.Normal, tabulaire = false).copy(letterSpacing = 0.sp),
                )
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
    drawPath(p, k, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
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
        drawCircle(Couleurs.texte.copy(alpha = 0.18f), 9.5.dp.toPx(), Offset(x, y))
        drawCircle(Couleurs.texte, 5.5.dp.toPx(), Offset(x, y))
    }
}

package work.igor.explorer.ecrans.sport.appli

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import work.igor.commun.montre.Categorie
import work.igor.commun.montre.Coloration
import work.igor.commun.montre.Formats
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.Zones
import work.igor.commun.montre.distances
import work.igor.commun.montre.pentes
import work.igor.commun.montre.vitesses
import work.igor.commun.sport.MiniTrace
import java.util.Locale

/*
 * Les courbes d'une séance et son renommage, en pleine page dans Igor Sport (repris de l'ancien onglet Sport, demande du
 * 20 décembre 2026) : allure, pouls, altitude, cadence sous un curseur commun ; le temps par zone ; la sortie rejouée.
 */

/** Une courbe lissée pour l'écran : moyenne glissante, 400 points au plus. */
internal fun lisseCourbe(v: List<Double?>, n: Int = 400, fenetre: Int = 5): List<Float?> {
    if (v.isEmpty()) return emptyList()
    val pas = maxOf(1, v.size / n)
    return (v.indices step pas).map { i ->
        val autour = (maxOf(0, i - fenetre * pas) until minOf(v.size, i + fenetre * pas + 1)).mapNotNull { v[it] }
        if (autour.isEmpty()) null else autour.average().toFloat()
    }
}

@Composable
internal fun PageCourbes(appli: EtatAppliSport, o: SeanceOuverte) {
    val d = o.detail ?: run { appli.vueSeance.value = VueSeance.FICHE; return }
    Courbes(d, o.points) { appli.vueSeance.value = VueSeance.FICHE }
}

@Composable
internal fun Courbes(d: SeanceDetail, points: List<work.igor.commun.explorer.PointGeo>, onRetour: () -> Unit) {
    val s = d.seance
    val f = s.flux
    var curseur by remember(s) { mutableFloatStateOf(0f) }
    var lecture by remember { mutableStateOf(false) }
    var vitesse by remember { mutableIntStateOf(60) }
    val dist = remember(s) { distances(f) }
    val vit = remember(s) { vitesses(f) }
    val pen = remember(s) { pentes(f) }
    val mini = remember(points) { MiniTrace.de(points) }
    val n = f.t.size
    val i = if (n == 0) 0 else (curseur * (n - 1)).toInt().coerceIn(0, n - 1)
    val vitesseActuelle by rememberUpdatedState(vitesse)
    LaunchedEffect(lecture, s) {
        val duree = f.t.lastOrNull()?.takeIf { it > 0 } ?: return@LaunchedEffect
        while (lecture) {
            delay(100)
            curseur = (curseur + 0.1f * vitesseActuelle / duree).let { if (it >= 1f) { lecture = false; 1f } else it }
        }
    }
    val tS = f.t.getOrElse(i) { 0 }
    val km = dist.getOrNull(i)?.let { it / 1000 }
    val bpm = f.bpm.getOrNull(i)
    val alt = f.alt.getOrNull(i)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onRetour).padding(end = 12.dp, top = 4.dp, bottom = 4.dp)) {
                    TexteSport("‹", TeintesAppli.texte, 34.sp)
                }
                TexteSport("COURBES", TeintesAppli.texte, 36.sp, Modifier.weight(1f), lignes = 1)
                TexteSport(listOfNotNull(km?.let { "${Formats.km(it * 1000)} KM" }, Formats.duree(tS)).joinToString(" · "), TeintesAppli.or, 16.sp, lignes = 1)
            }
            // Le tracé et le point qui avance avec le curseur.
            if (mini.size >= 2) Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).background(TeintesAppli.nuit)) {
                val ou = if (points.size < 2) 0 else (curseur * (mini.size - 1)).toInt().coerceIn(0, mini.size - 1)
                Canvas(Modifier.fillMaxSize().padding(12.dp)) {
                    val c = minOf(size.width, size.height)
                    val ox = (size.width - c) / 2; val oy = (size.height - c) / 2
                    fun p(k: Int) = Offset(ox + mini[k].first * c, oy + mini[k].second * c)
                    val chemin = Path().apply { moveTo(p(0).x, p(0).y); for (k in 1 until mini.size) lineTo(p(k).x, p(k).y) }
                    drawPath(chemin, TeintesAppli.orange.copy(alpha = 0.45f), style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
                    val fait = Path().apply { moveTo(p(0).x, p(0).y); for (k in 1..ou) lineTo(p(k).x, p(k).y) }
                    drawPath(fait, TeintesAppli.orange, style = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round))
                    drawCircle(Color.White, 7.dp.toPx(), p(ou))
                    drawCircle(TeintesAppli.menthe, 4.5.dp.toPx(), p(ou))
                }
                Column(Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(TeintesAppli.fond.copy(alpha = 0.85f)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    TexteCourant(Formats.duree(tS), TeintesAppli.texte, 13.sp)
                    listOfNotNull(bpm?.let { "♥ $it" }, alt?.let { "${it.toInt()} m" }).takeIf { it.isNotEmpty() }?.let { TexteCourant(it.joinToString(" · "), TeintesAppli.texte, 13.sp) }
                    pen.getOrNull(i)?.let { TexteCourant("pente ${String.format(Locale.FRANCE, "%.1f", it * 100)} %", TeintesAppli.pale, 13.sp) }
                }
            }
            // Les courbes : un doigt les parcourt toutes à la fois.
            Column(Modifier.pointerInput(n) { detectTapGestures { p -> curseur = (p.x / size.width).coerceIn(0f, 1f) } }
                .pointerInput(n) { detectHorizontalDragGestures { ch, _ -> curseur = (ch.position.x / size.width).coerceIn(0f, 1f) } }) {
                if (vit.any { it != null }) LigneCourbe("ALLURE", Formats.allureDe(vit.getOrNull(i))?.let { "$it /km" }, lisseCourbe(vit), TeintesAppli.glace, curseur, ecartMin = 0.8f)
                if (f.bpm.any { it != null }) LigneCourbe("POULS", bpm?.let { "$it bpm" }, lisseCourbe(f.bpm.map { it?.toDouble() }), TeintesAppli.rose, curseur, remplir = true, ecartMin = 30f)
                if (f.alt.any { it != null }) LigneCourbe("ALTITUDE", alt?.let { "${it.toInt()} m" }, lisseCourbe(f.alt, fenetre = 2), TeintesAppli.orange, curseur, remplir = true, ecartMin = 40f)
                if (f.cadence.any { it != null }) LigneCourbe("CADENCE", f.cadence.getOrNull(i)?.let { "$it pas/min" }, lisseCourbe(f.cadence.map { it?.toDouble() }), TeintesAppli.menthe, curseur, ecartMin = 30f)
            }
            if (s.tours.size >= 2) TexteCourant("Tours : " + s.tours.joinToString(" · ") { t -> Formats.allure(t.distanceM, t.dureeS) ?: Formats.duree(t.dureeS) },
                TeintesAppli.pale, 13.sp, Modifier.padding(top = 10.dp), lignes = 2)
            // Le temps par zone est compté par le cœur (zonesS) : il n'est pas recalculé ici.
            val parZone = d.resume.zonesS
            if (parZone.size == 5 && parZone.sum() > 0) {
                Section("Temps par zone")
                val m = parZone.max().coerceAtLeast(1)
                parZone.forEachIndexed { z, sec ->
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TexteCourant(Zones.NOMS[z], TeintesAppli.pale, 13.sp, Modifier.width(70.dp), lignes = 1)
                        Box(Modifier.weight(1f)) {
                            Box(Modifier.fillMaxWidth(maxOf(0.02f, sec.toFloat() / m)).height(12.dp).clip(RoundedCornerShape(6.dp)).background(Color(Coloration.PALETTE[z])))
                        }
                        TexteCourant("${(sec + 30) / 60} min", TeintesAppli.pale, 13.sp, Modifier.width(60.dp).padding(start = 8.dp), lignes = 1)
                    }
                }
            }
            // Rejouer la sortie.
            Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(TeintesAppli.orange).clickable(role = Role.Button) {
                    if (!lecture && curseur >= 1f) curseur = 0f
                    lecture = !lecture
                }, contentAlignment = Alignment.Center) { TexteSport(if (lecture) "❚❚" else "▶", TeintesAppli.texte, 20.sp) }
                for (v in listOf(10, 60, 300)) Box(Modifier.padding(start = 8.dp)) { PuceSport("×$v", v == vitesse) { vitesse = v } }
                Box(Modifier.weight(1f))
                TexteCourant("rejouer la sortie", TeintesAppli.sourd, 13.sp, lignes = 1)
            }
        }
    }
}

@Composable
private fun LigneCourbe(titre: String, valeur: String?, v: List<Float?>, c: Color, curseur: Float, remplir: Boolean = false, ecartMin: Float = 0f) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        TexteSport(titre, TeintesAppli.pale, 14.sp, Modifier.weight(1f))
        valeur?.let { TexteSport(it, c, 14.sp) }
    }
    Canvas(Modifier.fillMaxWidth().height(62.dp).padding(top = 2.dp)) {
        val vals = v.filterNotNull()
        if (vals.size < 2) return@Canvas
        val mi = vals.min(); val ma = maxOf(vals.max(), mi + ecartMin)
        val h = (ma - mi).coerceAtLeast(1e-3f)
        fun x(k: Int) = size.width * k / (v.size - 1).coerceAtLeast(1)
        fun y(a: Float) = size.height * (1 - (a - mi) / h)
        val ligne = Path(); var premier = true; var dernierX = 0f; var premierX = 0f
        v.forEachIndexed { k, a ->
            if (a == null) return@forEachIndexed
            if (premier) { ligne.moveTo(x(k), y(a)); premierX = x(k); premier = false } else ligne.lineTo(x(k), y(a))
            dernierX = x(k)
        }
        if (remplir) {
            val plein = Path().apply { addPath(ligne); lineTo(dernierX, size.height); lineTo(premierX, size.height); close() }
            drawPath(plein, Brush.verticalGradient(listOf(c.copy(alpha = 0.4f), Color.Transparent)))
        }
        drawPath(ligne, c, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        val cx = size.width * curseur
        drawLine(Color.White, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 1.5.dp.toPx())
    }
}

/** Renommer et ranger la séance : un nom (vide, le titre redevient celui du sport) et une catégorie de la liste fixe. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PageRenommer(appli: EtatAppliSport, moteur: MoteurAppliSport, o: SeanceOuverte) {
    val r = o.resume
    var nom by remember(r.id) { mutableStateOf(r.nom.orEmpty()) }
    var categorie by remember(r.id) { mutableStateOf(r.categorie) }
    var probleme by remember(r.id) { mutableStateOf<String?>(null) }
    var enCours by remember(r.id) { mutableStateOf(false) }
    val portee = rememberCoroutineScope()
    val sport = nomSport(r.sport, r.activite)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { appli.vueSeance.value = VueSeance.FICHE }.padding(end = 12.dp, top = 4.dp, bottom = 4.dp)) {
                    TexteSport("‹", TeintesAppli.texte, 34.sp)
                }
                TexteSport("RENOMMER", TeintesAppli.texte, 36.sp, Modifier.weight(1f), lignes = 1)
            }
            Section("Nom")
            val forme = RoundedCornerShape(14.dp)
            Box(Modifier.fillMaxWidth().clip(forme).background(TeintesAppli.panneau).border(1.5.dp, if (nom.isNotEmpty()) TeintesAppli.orange else TeintesAppli.trait, forme)
                .padding(horizontal = 14.dp, vertical = 12.dp)) {
                BasicTextField(nom, { v -> nom = if (v.codePointCount(0, v.length) > Categorie.NOM_MAX) v.substring(0, v.offsetByCodePoints(0, Categorie.NOM_MAX)) else v },
                    Modifier.fillMaxWidth(), singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 17.sp), cursorBrush = SolidColor(TeintesAppli.orange))
                if (nom.isEmpty()) TexteCourant(sport, TeintesAppli.sourd, 17.sp)
            }
            TexteCourant("Laissez vide pour reprendre « $sport ». ${Categorie.NOM_MAX} caractères au plus.", TeintesAppli.sourd, 13.sp, Modifier.padding(top = 6.dp))
            Section("Catégorie")
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in Categorie.entries) PuceSport(c.nom, c == categorie) { categorie = c }
            }
            probleme?.let { TexteCourant(it, TeintesAppli.rose, 14.sp, Modifier.padding(top = 12.dp)) }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BoutonSport("Annuler", Modifier.weight(1f)) { appli.vueSeance.value = VueSeance.FICHE }
                BoutonSport(if (enCours) "Envoi…" else "Garder", Modifier.weight(1f), principal = true, actif = !enCours) {
                    enCours = true
                    portee.launch { probleme = moteur.renomme(Categorie.nettoyerNom(nom), categorie); enCours = false }
                }
            }
        }
    }
}


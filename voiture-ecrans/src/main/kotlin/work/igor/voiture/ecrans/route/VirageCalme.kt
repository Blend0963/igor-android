package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import work.igor.voiture.ecrans.ImagesVoiture
import work.igor.voiture.ecrans.Mot
import work.igor.voiture.ecrans.TourVoiture
import work.igor.voiture.ecrans.contour
import work.igor.voiture.ecrans.degradeCss
import work.igor.voiture.ecrans.imageVoiture
import work.igor.voiture.ecrans.ombreCss
import work.igor.voiture.guidage.AvanceeCalme
import work.igor.voiture.guidage.PanneauJonction
import work.igor.voiture.guidage.PlanVirage
import work.igor.voiture.guidage.Pt
import work.igor.voiture.guidage.RouteCalme

/*
 * Le virage vu de derrière la voiture (croquis 206, « voiture calme ») : la voiture reste droite, vue de dos, une seule
 * image fixe ; seule la route avance et tourne, doucement. Tout est préparé une fois par virage ([RouteCalme]) ; à chaque
 * image on projette seulement les bords. Trente images par seconde au plus, aucune quand rien ne bouge, aucun flou.
 */

/** Les couleurs du tracé (croquis 206) : turquoise vers l'arrivée, violet vers une étape, ambre sans téléphone. */
data class TeintesTrace(val vif: Color, val fonce: Color, val lueur: Color)

object TracesVirage {
    val arrivee = TeintesTrace(CouleursRoute.arrivee, Color(0xFF4AA9BB), CouleursRoute.arrivee)
    val etape = TeintesTrace(CouleursRoute.etape, Color(0xFF7F5CAD), CouleursRoute.etape)
    val degrade = TeintesTrace(Color(0xFFECB052), Color(0xFFA9762B), Color(0xFFECB052))
}

/** Un bord de la route, préparé : les deux côtés du ruban, point par point (x, y, x, y…). */
internal class Ruban(l: List<Pt>, largeur: Double) {
    val n = l.size
    val gauche = FloatArray(2 * n)
    val droite = FloatArray(2 * n)

    init {
        for (i in 0 until n) {
            val a = l[max(0, i - 1)]; val b = l[min(n - 1, i + 1)]; val d = hypot(b.x - a.x, b.z - a.z).let { if (it == 0.0) 1.0 else it }
            val nx = -(b.z - a.z) / d * largeur / 2; val ny = (b.x - a.x) / d * largeur / 2
            gauche[2 * i] = (l[i].x + nx).toFloat(); gauche[2 * i + 1] = (l[i].z + ny).toFloat()
            droite[2 * i] = (l[i].x - nx).toFloat(); droite[2 * i + 1] = (l[i].z - ny).toFloat()
        }
    }
}

/** Le plan [plan] prêt pour l'écran : ses rubans, une fois pour tout le virage. */
class DessinVirage(plan: PlanVirage) {
    val route = RouteCalme(plan)
    internal val amorcesBord = route.amorces.map { Ruban(it.axe, it.largeur + BORD) }
    internal val amorces = route.amorces.map { Ruban(it.axe, it.largeur) }
    internal val ruesBord = route.rues.map { Ruban(it.axe, it.largeur + BORD) }
    internal val rues = route.rues.map { Ruban(it.axe, it.largeur) }
    /** Une maille sur trois : les tirets. */
    internal val tirets = route.tirets.flatMap { l -> (0 until l.size - 1 step 3).map { Ruban(listOf(l[it], l[it + 1]), 0.045) } }
    internal val lueurs = (0 until COUCHES).map { Ruban(route.trace, LUEUR_LARGE - (LUEUR_LARGE - LUEUR_FINE) * it / (COUCHES - 1)) }
    internal val traceBord = Ruban(route.trace, 0.44)
    internal val traceCoeur = Ruban(route.trace, 0.36)

    companion object {
        private const val BORD = 0.16
        /** Les couches de la lueur du tracé : assez pour ne voir aucune marche, trop peu pour peser. */
        const val COUCHES = 8
        private const val LUEUR_LARGE = 1.15
        private const val LUEUR_FINE = 0.40
        const val LUEUR = 0.45f
    }
}

/** La vue derrière la voiture : fixe, la même pour tous les virages. La voiture est toujours au même endroit de l'écran. */
internal object CameraCalme {
    const val RECUL = 3.5
    const val HAUT = 2.75
    val SP = sin(0.50); val CP = cos(0.50)
    /** De quoi à quoi la route se dessine devant l'œil. */
    const val PRES = 0.34f
    const val LOIN = 15f
    fun foyer(h: Float) = h * 1.02f
    fun horizon(h: Float) = h * 0.36f
    /** Le pied de la voiture (y), et la largeur de son image. */
    fun pied(h: Float): Float = (horizon(h) - foyer(h) * (RECUL * SP - HAUT * CP) / (RECUL * CP + HAUT * SP)).toFloat()
    fun largeurVoiture(h: Float): Float = (foyer(h) * 0.52 / (RECUL * CP + HAUT * SP) * 4.1).toFloat()
}

/** Une image sur deux d'un écran ordinaire : l'allure quand l'autoradio ne tient pas toutes les images. */
internal const val PAS_DESSIN_MS = 33L

/**
 * L'allure du dessin : toutes les images de l'écran tant que l'autoradio les tient ; s'il en manque trop, une sur deux, mais
 * régulières (l'œil voit une cadence qui change, pas une cadence plus basse). Une fois ralentie, elle le reste pour ce virage.
 */
internal class Cadence {
    private var avant = 0L; private var vues = 0; private var tard = 0
    var ralentie = false; private set

    /** L'écran donne une image à [t] (ms) ; [suivies] : la précédente a été dessinée, l'écart entre les deux compte. */
    fun image(t: Long, suivies: Boolean) {
        if (suivies && avant > 0) { vues++; if (t - avant > TARD_MS) tard++ }
        avant = t
        if (vues == FENETRE) { if (tard >= TROP) ralentie = true; vues = 0; tard = 0 }
    }

    /** Dessine-t-on cette image, [ecart] ms après la dernière dessinée ? */
    fun dessine(ecart: Long): Boolean = !ralentie || ecart >= PAS_DESSIN_MS - 2

    companion object { const val TARD_MS = 25L; const val FENETRE = 60; const val TROP = 12 }
}

/** Le rapprochement doux entre deux positions, pour un pas de [ms] (le croquis : 12 % de l'écart à 60 images par seconde). */
internal fun approche(u: Double, but: Double, ms: Long): Double {
    val e = but - u
    return if (abs(e) < 1e-4) u else u + e * (1 - 0.88.pow(ms / 16.7))
}

/**
 * Le dessin. [distance] : les mètres jusqu'à la jonction, lus à chaque image dans le décompte de la colonne, pour que la
 * route avance avec le chiffre ; [figee] : ils ne bougeront plus avant la prochaine position. [fige] : une avancée donnée.
 */
@Composable
fun VirageCalme(dessin: DessinVirage, modele: String, distance: () -> Double, figee: () -> Boolean, teintes: TeintesTrace, modifier: Modifier = Modifier, fige: Double? = null) {
    val metres by rememberUpdatedState(distance); val arret by rememberUpdatedState(figee)
    val avancee = remember(dessin) {
        val d = distance()
        // La vue s'ouvre plus près (le téléphone l'annonce à 150 ou 250 m en ville) : le dessin part de là.
        AvanceeCalme(dessin.route, AvanceeCalme.depuis(modele).let { r -> if (d.isNaN()) r else d.coerceIn(0.0, r) }, AvanceeCalme.parMetre(modele))
    }
    val montre = remember(dessin) { mutableFloatStateOf((fige ?: avancee.vise(distance())).toFloat()) }
    if (fige == null) LaunchedEffect(dessin) {
        var avant = 0L; var u = montre.floatValue.toDouble(); val cadence = Cadence()
        while (isActive) {
            var but = avancee.vise(metres())
            // Arrêtée et rejointe : on ne réveille plus l'écran.
            if (abs(but - u) < 1e-4 && arret()) { avant = 0L; delay(200); continue }
            withFrameMillis { t ->
                cadence.image(t, avant > 0)
                if (avant == 0L) avant = t - 16
                if (cadence.dessine(t - avant)) { but = avancee.vise(metres()); u = approche(u, but, (t - avant).coerceAtMost(100)); avant = t; if (abs(u - montre.floatValue) > 1e-5) montre.floatValue = u.toFloat() }
            }
        }
    }
    val res = LocalContext.current.resources
    Box(modifier.semantics { contentDescription = "La route devant vous" }) {
        // La route, dans sa couche : ses quatre bords s'y fondent, elle ne se coupe jamais net.
        Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            route(dessin, dessin.route.s(montre.floatValue.toDouble()), teintes)
            drawRect(FONDU_V, blendMode = BlendMode.DstIn); drawRect(FONDU_H, blendMode = BlendMode.DstIn)
        })
        // La voiture : une image, une place. Elle ne dépend pas de l'avancée, et n'est donc pas redessinée avec la route.
        Box(Modifier.fillMaxSize().drawBehind {
            val l = CameraCalme.largeurVoiture(size.height); val y = CameraCalme.pied(size.height); val cx = size.width / 2
            translate(cx, y + l * 0.035f) { scale(l * 0.24f, l * 0.24f * 0.42f, Offset.Zero) { drawCircle(OMBRE_DOS, 1f, Offset.Zero) } }
            ImagesVoiture.lis(res, ImagesVoiture.vue(TourVoiture.DOS), l.roundToInt())?.let { imageVoiture(it, Offset(cx - l / 2, y - l * 0.295f), l) }
        })
    }
}

private val FONDU_V = Brush.verticalGradient(0f to Color.Transparent, 0.09f to Color.Transparent, 0.36f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent)
private val FONDU_H = Brush.horizontalGradient(0f to Color.Transparent, 0.16f to Color.Black, 0.84f to Color.Black, 1f to Color.Transparent)
private val OMBRE_DOS = Brush.radialGradient(0f to Color(0xEE000000), 0.6f to Color(0x99000000), 1f to Color.Transparent, center = Offset.Zero, radius = 1f)

/** Le projecteur : du plan à l'écran, sans rien créer d'une image à l'autre. */
private class Projecteur {
    private var ax = 0f; private var ay = 0f; private var c = 1f; private var s = 0f
    private var cx = 0f; private var fo = 0f; private var cy = 0f
    val chemin = Path()
    private val cp = CameraCalme.CP.toFloat(); private val sp = CameraCalme.SP.toFloat(); private val haut = CameraCalme.HAUT.toFloat(); private val rec = CameraCalme.RECUL.toFloat()

    fun pose(ici: Pt, cap: Double, t: Size) {
        ax = ici.x.toFloat(); ay = ici.z.toFloat(); c = cos(cap).toFloat(); s = sin(cap).toFloat()
        cx = t.width / 2; fo = CameraCalme.foyer(t.height); cy = CameraCalme.horizon(t.height)
    }
    private fun devant(x: Float, y: Float) = (x - ax) * s + (y - ay) * c + rec
    private fun ex(x: Float, y: Float): Float = cx + fo * ((x - ax) * c - (y - ay) * s) / (devant(x, y) * cp + haut * sp)
    private fun ey(x: Float, y: Float): Float { val d = devant(x, y); return cy - fo * (d * sp - haut * cp) / (d * cp + haut * sp) }
    private fun visible(r: Ruban, i: Int): Boolean {
        val g = devant(r.gauche[2 * i], r.gauche[2 * i + 1]); val d = devant(r.droite[2 * i], r.droite[2 * i + 1])
        return g >= CameraCalme.PRES && g <= CameraCalme.LOIN && d >= CameraCalme.PRES && d <= CameraCalme.LOIN
    }

    /** Ajoute au chemin ce qui se voit du ruban, à partir du point [de] : une seule forme par morceau visible. */
    fun ruban(r: Ruban, de: Int = 0, debut: FloatArray? = null) {
        var i = de
        while (i < r.n) {
            if (!visible(r, i)) { i++; continue }
            var j = i
            while (j + 1 < r.n && visible(r, j + 1)) j++
            if (j > i || (debut != null && i == de)) {
                val avec = debut != null && i == de
                if (avec) { chemin.moveTo(ex(debut!![0], debut[1]), ey(debut[0], debut[1])) }
                for (k in i..j) { val x = r.gauche[2 * k]; val y = r.gauche[2 * k + 1]; if (k == i && !avec) chemin.moveTo(ex(x, y), ey(x, y)) else chemin.lineTo(ex(x, y), ey(x, y)) }
                for (k in j downTo i) { val x = r.droite[2 * k]; val y = r.droite[2 * k + 1]; chemin.lineTo(ex(x, y), ey(x, y)) }
                if (avec) chemin.lineTo(ex(debut!![2], debut[3]), ey(debut[2], debut[3]))
                chemin.close()
            }
            i = j + 1
        }
    }

    /** L'îlot du rond-point, levé de [leve] ; rien si un bout passe derrière l'œil. */
    fun forme(l: List<Pt>, leve: Float): Boolean {
        if (l.any { devant(it.x.toFloat(), it.z.toFloat()) <= CameraCalme.PRES }) return false
        chemin.rewind()
        l.forEachIndexed { i, p ->
            val x = p.x.toFloat(); val y = p.z.toFloat(); val b = ey(x, y) - fo * leve / (devant(x, y) * cp + haut * sp)
            if (i == 0) chemin.moveTo(ex(x, y), b) else chemin.lineTo(ex(x, y), b)
        }
        chemin.close(); return true
    }
}

private val PROJECTEUR = ThreadLocal.withInitial { Projecteur() }
private val DEBUT = ThreadLocal.withInitial { FloatArray(4) }

private fun DrawScope.route(d: DessinVirage, s: Double, t: TeintesTrace) {
    val p = PROJECTEUR.get(); val r = d.route
    p.pose(r.ou(s), r.cap(s), size)
    fun rubans(l: List<Ruban>, c: Color) { if (l.isEmpty()) return; p.chemin.rewind(); for (x in l) p.ruban(x); drawPath(p.chemin, c) }
    rubans(d.amorcesBord, Color(0xFF3C3C3C)); rubans(d.ruesBord, Color(0xFF4A4A4A))
    rubans(d.amorces, Color(0xFF171717)); rubans(d.rues, Color(0xFF151515))
    r.ilot?.let { if (p.forme(it, 0f)) { drawPath(p.chemin, Color(0xFF4A4A4A)); p.forme(it, 0.13f); drawPath(p.chemin, Color(0xFF2B2B2B)) } }
    rubans(d.tirets, Color(0xFF8B877F))
    // Le tracé devant la voiture : les couches larges de la lueur commencent plus loin, elle naît en douceur.
    fun trace(b: Ruban, de: Double, largeur: Double, c: Color) {
        val a = min(de, r.fin - 0.1); val i = r.rang(a); val q = r.ou(a); val n = r.trace[i]; val m = r.trace[i - 1]
        val l = hypot(n.x - m.x, n.z - m.z).let { if (it == 0.0) 1.0 else it }; val nx = -(n.z - m.z) / l * largeur / 2; val ny = (n.x - m.x) / l * largeur / 2
        val f = DEBUT.get(); f[0] = (q.x + nx).toFloat(); f[1] = (q.z + ny).toFloat(); f[2] = (q.x - nx).toFloat(); f[3] = (q.z - ny).toFloat()
        p.chemin.rewind(); p.ruban(b, i, f); drawPath(p.chemin, c)
    }
    val k = d.lueurs.size - 1
    d.lueurs.forEachIndexed { i, b -> trace(b, s + 0.25 + 0.95 * (1 - i / k.toDouble()), 1.15 - 0.75 * i / k, t.lueur.copy(alpha = DessinVirage.LUEUR / d.lueurs.size)) }
    trace(d.traceBord, s + 0.25, 0.44, t.fonce)
    trace(d.traceCoeur, s + 0.25, 0.36, t.vif)
}

/** Les panneaux de la jonction (« 17 Saint-Imaginaire »), en haut de la route : celui que l'on suit est vif et cerclé de blanc. */
@Composable
fun PanneauxVirage(l: List<PanneauJonction>, modifier: Modifier = Modifier) {
    if (l.isEmpty()) return
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        for (p in l) Row(
            Modifier.weight(1f, fill = false).alpha(if (p.actif) 1f else 0.8f).drawBehind { ombreCss(Color(0x99000000), 12.dp.toPx(), 5.dp.toPx(), 7.dp.toPx(), 16.dp.toPx()) }.clip(RoundedCornerShape(12.dp))
                .drawBehind { if (p.actif) drawRect(BLEU_PANNEAU) else drawRect(Color(0xFF23416F)); contour(if (p.actif) Color.White else Color(0x66FFFFFF), 12.dp.toPx(), 2.dp.toPx()) }
                .padding(horizontal = 15.dp, vertical = 9.dp),
            Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            if (p.sortie.isNotEmpty()) EtiquettePanneau(p.sortie, Color.White, Color(0xFF111111))
            for (n in p.numeros) couleursEcusson(n).let { (f, e) -> EtiquettePanneau(n, if (f == Color(0xFFC8102E)) Color(0xFFC9242E) else f, e) }
            Mot(p.textes.joinToString(" · "), 18f, Color.White, FontWeight.SemiBold, Modifier.weight(1f, fill = false))
        }
    }
}

private val BLEU_PANNEAU = degradeCss(170f, listOf(Color(0xFF2A6FD0), Color(0xFF1C52A6)))

@Composable
private fun EtiquettePanneau(t: String, fond: Color, encre: Color) = Box(Modifier.clip(RoundedCornerShape(4.dp)).drawBehind { drawRect(fond) }.padding(horizontal = 7.dp)) { Mot(t, 15f, encre, FontWeight.SemiBold) }

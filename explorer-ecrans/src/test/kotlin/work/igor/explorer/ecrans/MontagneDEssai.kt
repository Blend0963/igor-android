package work.igor.explorer.ecrans

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import work.igor.commun.explorer.DepartCourse
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.SportCourse
import work.igor.commun.sport.montagne.CameraMontagne
import work.igor.commun.sport.montagne.Emprise
import work.igor.commun.sport.montagne.ImageMontagne
import work.igor.commun.sport.montagne.Relief
import work.igor.commun.sport.montagne.Terrain
import work.igor.explorer.ecrans.sport.montagne.LocalMontagneFigee
import work.igor.explorer.ecrans.sport.montagne.MontagneFigee
import kotlin.math.exp
import kotlin.math.sin

/**
 * Une montagne inventée pour les captures : les essais n'ont ni réseau ni OpenGL. Son dessin est un simple ombrage par
 * facettes ; il sert à voir la mise en page et la place des épingles, pas le rendu de la vraie montagne (essayé à part).
 */
object MontagneDEssai {
    private const val N = 111
    private val centre = PointGeo(45.1, 5.8)
    val terrain by lazy {
        Terrain(Relief(Emprise(centre, 11.0), N, FloatArray(N * N) { k ->
            val x = (k % N) / (N - 1f) - .5f; val y = (k / N) / (N - 1f) - .5f
            fun bosse(a: Float, b: Float, h: Float, l: Float) = h * exp(-((x - a) * (x - a) + (y - b) * (y - b)) / l)
            700f + bosse(.02f, -.06f, 1000f, .016f) + bosse(.24f, .18f, 800f, .01f) + bosse(-.27f, .14f, 700f, .013f) + bosse(-.18f, -.3f, 900f, .02f) + bosse(.3f, -.3f, 750f, .015f) +
                55f * sin(x * 34 + sin(y * 19) * 2) * sin(y * 29) + 22f * sin(x * 90 + y * 40)
        }))
    }
    val departs = listOf(
        DepartCourse("osm-r12", "Les Crêtes", SportCourse.TRAIL, 14.2, 1120.0, false, true, PointGeo(45.1, 5.8), 4.2, 125, "Balisage jaune", "osm"),
        DepartCourse("osm-r13", "Tour du Lac", SportCourse.RANDONNEE, 9.4, 320.0, true, true, PointGeo(45.118, 5.815), 6.0, 70, null, "osm"),
        DepartCourse("osm-r14", "Le Belvédère", SportCourse.RANDONNEE, 21.0, 1640.0, false, true, PointGeo(45.088, 5.775), 9.5, 190, null, "osm"),
        DepartCourse("osm-r15", "La Voie du Ruisseau", SportCourse.VTT, 18.3, 410.0, true, true, PointGeo(45.108, 5.77), 7.1, 95, null, "osm"),
    )

    private fun peint(i: ImageMontagne, l: Int, h: Int): androidx.compose.ui.graphics.ImageBitmap {
        val t = i.terrain; val km = t.km; val c = CameraMontagne(t, i.vue, l.toFloat(), h.toFloat())
        val b = android.graphics.Bitmap.createBitmap(l * 2, h * 2, android.graphics.Bitmap.Config.ARGB_8888); val toile = android.graphics.Canvas(b).apply { scale(2f, 2f) }
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG); val n = 72; val v = i.vue; val pas = 2 * v.demi / n
        fun z(x: Float, y: Float) = t.hauteur(x.coerceIn(0f, km), y.coerceIn(0f, km))
        // Du plus loin au plus près de l'œil, facette par facette.
        val cases = (0 until n * n).map { k -> val x = v.x - v.demi + (k % n) * pas; val y = v.y - v.demi + (k / n) * pas; x to y }
        for ((x, y) in cases.sortedBy { (x, y) -> val e = c.ecran(x, y); e.y + z(x, y) * 40 }) {
            val s = floatArrayOf(x, y, x + pas, y, x + pas, y + pas, x, y + pas)
            val ch = android.graphics.Path(); for (j in 0..3) { val e = c.ecran(s[2 * j], s[2 * j + 1]); if (j == 0) ch.moveTo(e.x, e.y) else ch.lineTo(e.x, e.y) }; ch.close()
            val jour = (.5f + (z(x + pas, y + pas) - z(x, y)) / pas * .28f).coerceIn(0f, 1f)
            p.color = android.graphics.Color.rgb((22 + 62 * jour).toInt(), (32 + 74 * jour).toInt(), (54 + 98 * jour).toInt()); p.style = android.graphics.Paint.Style.FILL_AND_STROKE; p.strokeWidth = .4f
            toile.drawPath(ch, p)
        }
        for ((s, _) in i.autres) {
            val ch = android.graphics.Path(); for (k in 0..240) { val (x, y) = s.trace.point(k / 240f); val e = c.ecran(x, y); if (k == 0) ch.moveTo(e.x, e.y) else ch.lineTo(e.x, e.y) }
            p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 3f; p.color = android.graphics.Color.rgb(93, 107, 140); toile.drawPath(ch, p)
        }
        i.trace?.let { s ->
            val ch = android.graphics.Path(); for (k in 0..240) { val (x, y) = s.trace.point(k / 240f); val e = c.ecran(x, y); if (k == 0) ch.moveTo(e.x, e.y) else ch.lineTo(e.x, e.y) }
            p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 3.4f; p.color = android.graphics.Color.rgb(255, 107, 44); toile.drawPath(ch, p)
        }
        return b.asImageBitmap()
    }

    @Composable
    fun Avec(contenu: @Composable () -> Unit) {
        val e = androidx.compose.ui.platform.LocalConfiguration.current
        CompositionLocalProvider(LocalMontagneFigee provides MontagneFigee(terrain, departs) { peint(it, e.screenWidthDp, e.screenHeightDp) }, content = contenu)
    }
}

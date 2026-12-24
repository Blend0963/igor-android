package work.igor.voiture.ecrans.route

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.guidage.VirageTrame
import work.igor.fleches.DistanceTenue
import work.igor.commun.explorer.guidage.DistanceVive
import work.igor.voiture.ecrans.ECRAN_1024
import work.igor.voiture.ecrans.ECRAN_1280
import work.igor.voiture.ecrans.Garde
import work.igor.voiture.ecrans.ImagesVoiture
import work.igor.voiture.ecrans.JeuRoute
import work.igor.voiture.ecrans.Planche
import work.igor.voiture.ecrans.TourVoiture
import work.igor.voiture.ecrans.clarte
import work.igor.voiture.ecrans.ecart
import work.igor.voiture.ecrans.joue
import work.igor.voiture.guidage.AvanceeCalme
import work.igor.voiture.guidage.PlanVirage
import work.igor.voiture.guidage.PlansVirage
import work.igor.voiture.guidage.RouteCalme
import java.awt.image.BufferedImage
import kotlin.math.abs

/** Les trente cas du croquis 202 (les mêmes que l'essai de la géométrie). */
private val TRENTE: List<PlanVirage> = with(PlansVirage) {
    listOf(
        virage(90.0), virage(-90.0), virage(35.0), virage(-35.0), virage(135.0), virage(-135.0), demiTour(), fourche(1.0), fourche(-1.0),
        voies(listOf(listOf(0.0), listOf(0.0), listOf(90.0)), 2, 90.0), voies(listOf(listOf(-90.0), listOf(0.0), listOf(0.0)), 0, -90.0), voies(listOf(listOf(-90.0), listOf(0.0), listOf(90.0)), 1, 0.0),
        rondPoint(90.0, 1), rondPoint(0.0, 2), rondPoint(-90.0, 3), rondPoint(-125.0, 4), rondPoint(55.0, 2), rondPoint(180.0, 4),
        sortie(), sortie(c = -1.0), sortie(m = 2), sortie(suite = -1), sortie(suite = 1), bifurcation(c = 1.0), bifurcation(c = -1.0), insertion(2), insertion(3), peage(), arrivee(), arrivee(),
    )
}

/** « La voiture calme » : une image, une place ; la route tourne doucement, ses bords se fondent, et rien ne bouge au repos. */
abstract class VirageCalmeEssais(config: DeviceConfig, private val l: Int, private val h: Int) {
    private val garde = Garde()
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, snapshotHandler = garde)
    private val large = l - 652; private val haut = h - 172 - 186

    private fun vue(d: DessinVirage, u: Double): BufferedImage {
        garde.vide()
        paparazzi.snapshot {
            Planche { Box(Modifier.offset(326.dp, 140.dp).size(large.dp, haut.dp)) { VirageCalme(d, "carrefour", { 0.0 }, { true }, TracesVirage.arrivee, Modifier.matchParentSize(), fige = u) } }
        }
        return garde.images.last()
    }

    private val dos by lazy { android.graphics.BitmapFactory.decodeResource(paparazzi.context.resources, ImagesVoiture.vue(TourVoiture.DOS), android.graphics.BitmapFactory.Options().apply { inScaled = false }) }
    /** Ce point de la voiture et ses voisins sont opaques ([x], [y] : en parts de la largeur). */
    private fun opaque(x: Float, y: Float): Boolean = (-3..3 step 3).all { a -> (-3..3 step 3).all { b -> (dos.getPixel((x * dos.width).toInt() + a, (y * dos.width).toInt() + b) ushr 24) == 255 } }

    @Test fun `la voiture est la meme image au meme endroit dans les trente cas, et la route se fond a ses bords`() {
        assertEquals(36, TourVoiture.DOS)
        var premiere: BufferedImage? = null
        for ((n, p) in TRENTE.withIndex()) {
            val d = DessinVirage(p)
            for (u in listOf(0.1, 0.5, 0.9)) {
                val i = vue(d, u); val k = i.height / h.toFloat()
                val lv = CameraCalme.largeurVoiture(haut.toFloat()); val pied = 140 + CameraCalme.pied(haut.toFloat()); val cx = l / 2f
                val ref = premiere ?: i.also { premiere = i }
                // Le corps de la voiture, là où son image est opaque : pas un point ne change.
                for (y in ((pied - lv * 0.16f) * k).toInt()..((pied - lv * 0.02f) * k).toInt()) for (x in ((cx - lv * 0.13f) * k).toInt()..((cx + lv * 0.13f) * k).toInt()) if (opaque((x / k - cx) / lv + 0.5f, (y / k - pied) / lv + 0.295f))
                    assertTrue("cas $n, avancée $u, point $x,$y", ecart(ref.getRGB(x, y), i.getRGB(x, y)) <= 2)
                // Les quatre bords de la place, à deux points près : presque le fond nu (le fondu y monte de 2 niveaux et demi par point), jamais une route coupée net.
                val g = (327 * k).toInt(); val dr = ((326 + large - 1) * k).toInt(); val b = ((140 + haut - 1) * k).toInt(); val ha = (141 * k).toInt()
                for (y in ha..b step 3) for ((bord, dehors) in listOf(g to g - 6, dr to dr + 6)) assertTrue("cas $n, avancée $u, côté $bord, y=$y : ${i.clarte(bord, y)} et ${i.clarte(dehors, y)}", abs(i.clarte(bord, y) - i.clarte(dehors, y)) <= 6)
                for (x in g..dr step 3) for ((bord, dehors) in listOf(ha to ha - 6, b to b + 6)) assertTrue("cas $n, haut ou bas, x=$x", abs(i.clarte(x, bord) - i.clarte(x, dehors)) <= 4)
            }
        }
    }

    @Test fun `la voiture laisse la place aux panneaux et a la rue`() {
        // Le haut du toit et le bas des roues, lus dans l'image elle-même.
        val b = dos
        fun pleine(y: Int) = (0 until b.width step 2).any { (b.getPixel(it, y) ushr 24) > 40 }
        val toit = (0 until b.height).first(::pleine) / b.width.toFloat(); val roues = (0 until b.height).last(::pleine) / b.width.toFloat()
        val lv = CameraCalme.largeurVoiture(haut.toFloat()); val y0 = CameraCalme.pied(haut.toFloat()) - lv * 0.295f
        // Les panneaux : 10 sous les boutons, 46 de haut au plus ; la rue est sous la place du dessin.
        assertTrue("toit à ${y0 + toit * lv}", y0 + toit * lv > 70); assertTrue("roues à ${y0 + roues * lv} sur $haut", y0 + roues * lv < haut)
    }

    @Test fun `les 48 vues ne tiennent jamais toutes en memoire, et la vue montree n'est pas relue`() {
        val r = paparazzi.context.resources
        for (i in 0 until 48) assertNotNull(ImagesVoiture.lis(r, ImagesVoiture.vue(i), 400))
        assertTrue("${ImagesVoiture.enMemoire} images", ImagesVoiture.enMemoire <= 6)
        val avant = ImagesVoiture.lues; ImagesVoiture.lis(r, ImagesVoiture.vue(47), 400); assertEquals(avant, ImagesVoiture.lues)
    }

    @Test fun `la route avance en douceur, a chaque image de l'ecran, puis plus rien`() {
        val d = DessinVirage(PlansVirage.virage(90.0))
        garde.vide()
        paparazzi.joue(garde, 4000, fps = 60) {
            val m = remember { mutableDoubleStateOf(300.0) }
            // Deux secondes de route à 90 km/h, avec une trame en retard qui recule de 20 m ; puis l'arrêt.
            LaunchedEffect(Unit) { val t0 = withFrameMillis { it }; var t = 0L; while (t < 2000) { t = withFrameMillis { it } - t0; m.doubleValue = 300.0 - 25.0 * t.coerceAtMost(2000) / 1000 + if (t in 900..1100) 20.0 else 0.0 } }
            val fini = { m.doubleValue <= 250.0 }
            Planche { Box(Modifier.offset(326.dp, 140.dp).size(large.dp, haut.dp)) { VirageCalme(d, "carrefour", { m.doubleValue }, fini, TracesVirage.arrivee, Modifier.matchParentSize()) } }
        }
        val dessins = garde.empreintes.take(120).zipWithNext().count { (a, b) -> a != b }
        assertTrue("$dessins dessins en deux secondes ; ${garde.empreintes.size} images, ${garde.empreintes.toSet().size} différentes, ${garde.demandes.last()} demandes", dessins in 60..122)
        // Une seconde et demie après l'arrêt : la même image, et aucune autre demandée.
        assertTrue(garde.empreintes.takeLast(30).toSet().size == 1)
        assertEquals(garde.demandes[garde.demandes.size - 30], garde.demandes.last())
    }
}
class VirageCalmeEssais1024 : VirageCalmeEssais(ECRAN_1024, 1190, 698)
class VirageCalmeEssais1280 : VirageCalmeEssais(ECRAN_1280, 1280, 720)

/** Ce que la route suit, sans écran. */
class SuiviVirageTest {
    @Test fun `toutes les images tant que l'autoradio les tient, sinon une sur deux, regulieres`() {
        val bon = Cadence(); for (i in 1..300) bon.image(i * 16L + if (i % 40 == 0) 12 else 0, true)
        assertFalse(bon.ralentie); assertTrue(bon.dessine(16))
        val lent = Cadence(); var t = 0L; for (i in 1..60 + 1) { t += if (i % 3 == 0) 33 else 17; lent.image(t, true) }
        assertTrue(lent.ralentie); assertFalse(lent.dessine(17)); assertTrue(lent.dessine(33))
    }

    @Test fun `la vue tourne doucement d'une image a l'autre, et ne revient jamais en arriere`() {
        for ((n, p) in TRENTE.withIndex()) {
            val r = RouteCalme(p); val a = AvanceeCalme(r, 200.0); var u = a.vise(400.0); var cap = r.cap(r.s(u)); var m = 400.0; var pire = 0.0; val dec = work.igor.commun.explorer.guidage.Decompte()
            // À 25 km/h, l'allure d'un virage en ville, une position par seconde avec un écart de GPS de plus ou moins 3 m, prolongée par le décompte de la colonne.
            for (i in 1..2000) {
                m -= 25 / 3.6 * PAS_DESSIN_MS / 1000; val bruit = if ((i / 30) % 2 == 0) 3 else -3
                val t = i * PAS_DESSIN_MS; if (i % 30 == 1) dec.releve("v", m + bruit, 25 / 3.6, t)
                val v = approche(u, a.vise(dec.prolongee(t)), PAS_DESSIN_MS)
                assertTrue("cas $n : recul", v >= u); u = v
                val c = r.cap(r.s(u)); pire = maxOf(pire, abs(c - cap)); cap = c
            }
            assertTrue("cas $n : ${Math.toDegrees(pire)}° d'une image à l'autre", Math.toDegrees(pire) < 4.0)
        }
    }

    private fun guidee(m: Int, picto: String, voies: String? = null) = JeuRoute.GUIDEE.copy(jonction = null, virage = VirageTrame(picto, m, "Au péage"), devant = emptyList())

    @Test fun `le peage et l'arrivee se deduisent du pictogramme, a leur distance`() {
        fun s(picto: String, m: Int) = VirageRoute.sujet(JeuRoute.route(guidee(m, picto)))
        assertEquals("peage", s("peage", 600)?.modele); assertNull(s("peage", 900))
        assertEquals("arrivee", s("arrivee", 250)?.modele); assertNull(s("arrivee", 450))
        // Un virage que le téléphone ne décrit pas : la flèche de la colonne suffit, rien n'est inventé au milieu.
        assertNull(s("arrow-right-top", 200))
    }

    @Test fun `le meme virage garde son dessin quand la distance descend, le suivant en a un neuf`() {
        val suivi = SuiviVirage()
        val a = suivi.vu(JeuRoute.route(guidee(600, "peage")))!!; val b = suivi.vu(JeuRoute.route(guidee(420, "peage")))!!
        assertSame(a.dessin, b.dessin); assertEquals(a.cle, b.cle)
        val c = suivi.vu(JeuRoute.route(guidee(650, "peage")))!!
        assertNotSame(a.dessin, c.dessin); assertTrue(a.cle != c.cle)
        assertNull(suivi.vu(JeuRoute.route())); assertNotNull(suivi.vu(JeuRoute.route(JeuRoute.JONCTION)))
    }

    @Test fun `la route avance avec le chiffre de la colonne`() {
        val r = JeuRoute.route(guidee(420, "peage")); val v = SuiviVirage().vu(r)!!
        val t = DistanceTenue(distanceVive(r.guidage.virage))
        assertEquals(t.metres(), v.metres(t), 1.0)
        // La colonne montre déjà une autre manœuvre : la distance du pilote.
        assertEquals(420.0, v.metres(DistanceTenue(DistanceVive("autre", 90.0, null))), 0.0)
    }

    @Test fun `une manoeuvre garde sa cle quand seuls les metres changent - son animation ne se joue qu'une fois`() {
        val v = JeuRoute.route(guidee(420, "peage")).guidage.virage!!
        assertEquals(cleManoeuvre(v), cleManoeuvre(v.copy(metres = 80, distance = "80 m")))
        assertTrue(cleManoeuvre(v) != cleManoeuvre(v.copy(picto = "arrow-right-top")))
    }

}

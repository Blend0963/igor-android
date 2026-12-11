package work.igor.explorer.ecrans

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.montre.SeanceDetail
import work.igor.commun.montre.SeanceResume
import work.igor.commun.sport.Mesure
import work.igor.commun.sport.OptionsCarteSport
import work.igor.commun.sport.PeriodePassages
import work.igor.commun.sport.PhotoSeance
import work.igor.commun.sport.PhotosSeance
import work.igor.commun.sport.SortieSport
import work.igor.connect.contrat.Flux
import work.igor.connect.contrat.Seance
import work.igor.explorer.ecrans.sport.ActionsCarteSport
import work.igor.explorer.ecrans.sport.EcranCarteSport
import work.igor.explorer.ecrans.sport.EtatCarteSport
import work.igor.explorer.ecrans.sport.FeuilleSport
import work.igor.explorer.ecrans.sport.FondUniSport
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

/** Une boucle inventée de 5 km (un point par seconde), avec une bosse, du pouls et de la puissance. Lieu inventé. */
internal object SortieInventee {
    fun seance(sport: String = "course"): Seance {
        val n = 1500
        val t = (0 until n).toList()
        val r = 800.0 / 111_195
        val lat = t.map { 45.0 + r * sin(2 * Math.PI * it / n) }
        val lon = t.map { 5.0 + r * (1 - cos(2 * Math.PI * it / n)) / cos(Math.toRadians(45.0)) }
        return Seance(
            id = "s-1-1000", sport = sport, debut = 1_765_000_000_000, dureeS = n, distanceM = 5_000.0, dPlus = 62.0,
            poulsMoy = 148, poulsMax = 178,
            flux = Flux(t = t, lat = lat, lon = lon, alt = t.map { 800.0 + 60 * sin(Math.PI * it / n) }, bpm = t.map { 120 + it / 30 },
                vitesse = t.map { 3.0 + sin(it / 90.0) }, puissance = t.map { 180 + it / 20 }),
        )
    }

    fun etat(sport: String = "course", options: OptionsCarteSport = OptionsCarteSport()) =
        EtatCarteSport(SortieSport(SeanceDetail(seance(sport), SeanceResume("s-1-1000", sport, 1_765_000_000_000, 1500, nom = "Boucle des crêtes")), 185),
            options, ZoneId.of("Europe/Paris"))
}

class EtatCarteSportTest {
    @Test fun `la couleur suit le sport, et le choix a la main est retenu pour ce sport`() {
        assertEquals(Mesure.Allure, SortieInventee.etat("course").mesure)
        assertEquals(Mesure.Pouls, SortieInventee.etat("velo").mesure)
        val e = SortieInventee.etat("course")
        e.choisisMesure(Mesure.Puissance)
        assertEquals(Mesure.Puissance, e.mesure)
        assertEquals(Mesure.Puissance, e.options.mesurePour("course"))
        assertEquals(Mesure.Pouls, e.options.mesurePour("velo"))
        assertTrue(e.arrets.size >= 2)
    }

    @Test fun `toucher le profil place le repere sur la carte, toucher la carte le place sur le profil`() {
        val e = SortieInventee.etat()
        e.toucheProfil(0.5)
        val p = e.pointRepere!!
        assertNotNull(e.bulle)
        e.effaceRepere()
        e.toucheCarte(p.lat, p.lon)
        assertEquals(e.profil!!.total / 2, e.repere!!, 5.0)
    }

    @Test fun `le survol avance au rythme de la seance, accelere`() {
        val e = SortieInventee.etat()
        e.lanceSurvol()
        e.vitesseSurvol = 30
        e.avance(10_000) // 10 s à ×30 : 300 s de séance sur 1 500
        assertEquals(300.0, e.tempsSurvolS.toDouble(), 2.0)
        e.survolPause = true
        e.avance(10_000)
        assertEquals(300.0, e.tempsSurvolS.toDouble(), 2.0)
        assertTrue(e.retour())
        assertFalse(e.survolActif)
    }

    @Test fun `les photos sont placees, et Retour ferme d'abord la photo`() = runTest {
        val e = SortieInventee.etat()
        val source = object : PhotosSeance {
            var liste = false
            override suspend fun liste(seanceId: String) = listOf(
                PhotoSeance("p1", 1_765_000_600_000, null, null), PhotoSeance("p2", null, null, null),
            ).also { liste = true }
            override suspend fun octets(id: String): ByteArray? { assertTrue("liste() d'abord", liste); return null }
        }
        e.chargePhotos(source) { null }
        assertEquals(listOf("p1"), e.photos.map { it.photo.id })
        e.photoOuverte = "p1"
        e.feuille = FeuilleSport.Options
        assertTrue(e.retour()); assertNull(e.photoOuverte)
        assertTrue(e.retour()); assertEquals(FeuilleSport.Aucune, e.feuille)
        assertFalse(e.retour())
    }

    @Test fun `Tous mes passages lit le site et dit quand il ne repond pas`() = runTest {
        val e = SortieInventee.etat()
        e.ouvrePassages("course", PeriodePassages.TroisMois) { s, j ->
            assertEquals("course", s); assertEquals(90, j)
            listOf(listOf(PointGeo(45.0, 5.0), PointGeo(45.001, 5.001)))
        }
        assertEquals(1, e.passages!!.traces!!.size)
        assertTrue(e.passages!!.cases.isNotEmpty())
        e.ouvrePassages("velo") { _, _ -> error("hors ligne") }
        assertNotNull(e.passages!!.probleme)
        assertEquals("velo", e.passages!!.sport)
    }

    @Test fun `le sous-titre dit le sport, le jour et l'heure`() {
        assertEquals("Course · samedi 6 déc. · 06:46", SortieInventee.etat().sousTitre)
    }
}

/** Les captures de la carte Sport (croquis 95) sur le fond uni : la carte Mapbox n'est pas dessinée ici. */
class CarteSportShots {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private fun prend(e: EtatCarteSport) = paparazzi.snapshot {
        Box(Modifier.fillMaxSize()) { EcranCarteSport(e, ActionsCarteSport()) { m -> FondUniSport(e, m) } }
    }

    @Test fun sortie() = prend(SortieInventee.etat().also { it.toucheProfil(0.3) })
    @Test fun options() = prend(SortieInventee.etat().also { it.feuille = FeuilleSport.Options })
    @Test fun portions() = prend(SortieInventee.etat().also { it.feuille = FeuilleSport.Portions })
    @Test fun survol() = prend(SortieInventee.etat().also { it.lanceSurvol(); it.avanceSurvol = 0.6; it.survolPause = true })
    @Test fun passages() {
        val e = SortieInventee.etat()
        kotlinx.coroutines.runBlocking { e.ouvrePassages("course") { _, _ ->
            (0 until 12).map { k -> SortieInventee.seance().flux.let { f -> f.t.map { i -> PointGeo(f.lat[i]!! + k * 0.0004, f.lon[i]!! + (k % 3) * 0.0005) } } }
        } }
        prend(e)
    }
    @Test fun sansFond() = prend(SortieInventee.etat("velo").also { it.sansFond = true })
}

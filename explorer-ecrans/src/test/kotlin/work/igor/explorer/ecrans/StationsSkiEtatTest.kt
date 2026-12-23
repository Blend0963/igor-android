package work.igor.explorer.ecrans

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.ClientCarteSport
import work.igor.commun.explorer.FamilleSport
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.ModeCarte
import work.igor.commun.explorer.Piste
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.ReglagesCarte
import work.igor.explorer.ecrans.carte.CameraCarte
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonTrajets
import work.igor.explorer.ecrans.etat.MemoireChercher
import work.igor.explorer.ecrans.etat.MemoireEnRam
import work.igor.explorer.ecrans.etat.MoteurIgorSport
import work.igor.explorer.ecrans.etat.Touche

/** Croquis 188 : le ski, une station à la fois. Tout est inventé, sans réseau. */
@OptIn(ExperimentalCoroutinesApi::class)
class StationsSkiEtatTest {
    private class GeoSki(val connait: Boolean = true, var attentes: Int = 0) : Geo {
        override val base = "https://exemple.invalid/site/app/geo/"
        val appels = mutableListOf<String>()
        override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement {
            appels += chemin
            val attend = (chemin == "stations" || chemin == "station") && attentes-- > 0
            return Json.parseToJsonElement(when {
                chemin == "stations" && !connait -> """{"ok":false,"error":"inconnu"}"""
                chemin == "stations" && attend -> """{"ok":true,"pending":true,"stations":[]}"""
                chemin == "stations" -> """{"ok":true,"stations":[{"id":"w1","nom":"Val des Crêtes","lat":45.1,"lon":6.0,"alpin":2,"fond":0,"boite":[5.9,45.0,6.1,45.2]},
                    {"id":"w2","nom":"Plateau Blanc","lat":45.12,"lon":6.02,"alpin":0,"fond":3,"boite":[6.0,45.1,6.1,45.2]}]}"""
                chemin == "station" -> """{"ok":true,"geojson":{"type":"FeatureCollection","features":[
                    {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.0,45.11],[6.0,45.10]]]},"properties":{"id":"w10","sorte":"alpin","niveau":"rouge","nom":"Le Couloir"}},
                    {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.02,45.11],[6.02,45.10]]]},"properties":{"id":"w11","sorte":"alpin","niveau":"bleu","nom":"Le Lac"}},
                    {"type":"Feature","geometry":{"type":"MultiLineString","coordinates":[[[6.01,45.10],[6.0,45.111]]]},"properties":{"id":"w12","sorte":"remontee","remontee":"telesiege","niveau":"","nom":"Crêtes"}}]}}"""
                else -> "{}"
            })
        }
        override suspend fun post(chemin: String, corps: JsonElement): JsonElement = Json.parseToJsonElement("""{"ok":true,"z":[2000,1700,1500],"up":0,"down":500}""")
        override suspend fun appel(service: String, donnees: JsonObject): JsonObject = throw UnsupportedOperationException()
        override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
        override fun entetes(methode: String, url: String): Map<String, String>? = null
    }

    private class Banc(val e: ExplorerEtat, val f: CarteFactice, val g: GeoSki, val m: MemoireEnRam) { val ski get() = e.sport.ski; val vue get() = f.departsSport!! }

    private fun TestScope.enSki(g: GeoSki = GeoSki(), m: MemoireEnRam = MemoireEnRam()): Banc {
        val e = ExplorerEtat(ReglagesCarte(mode = ModeCarte.SPORT)); val f = CarteFactice()
        backgroundScope.launch { MoteurIgorSport(e, ClientCarteSport(g), null, f, garde = m).suis() }
        backgroundScope.launch { LiaisonTrajets(e, g, f).suis() }
        e.carte.cameraBougee(CameraCarte(PointGeo(45.1, 6.0), 13.0, 0.0, 0.0), parLeDoigt = false); runCurrent()
        e.sport.filtre(FamilleSport.SKI); advanceTimeBy(100); runCurrent()
        return Banc(e, f, g, m)
    }

    @Test fun `le filtre Ski montre les stations, plus les departs`() = runTest {
        val b = enSki()
        assertTrue("Val des Crêtes" in b.vue.ski!!.stations); assertTrue("Plateau Blanc" in b.vue.ski!!.stations)
        b.ski.fond.value = true; runCurrent()
        assertFalse("Val des Crêtes" in b.vue.ski!!.stations)
        b.e.sport.filtre(FamilleSport.RANDO); runCurrent()
        assertNull("un autre sport : ses départs", b.vue.ski)
    }

    @Test fun `la premiere fois, la liste se prepare, puis vient`() = runTest {
        val b = enSki(GeoSki(attentes = 1))
        assertTrue(b.ski.attend.value); assertNull("les départs en attendant", b.vue.ski)
        advanceTimeBy(15_100); runCurrent()
        assertFalse(b.ski.attend.value); assertNotNull(b.vue.ski)
    }

    @Test fun `au lancement suivant, les stations sont la avant la reponse d'igor-geo`() = runTest {
        val m = enSki().m
        val b = enSki(GeoSki(attentes = 99), m)
        assertTrue("Val des Crêtes" in b.vue.ski!!.stations); assertFalse("rien ne se prépare à l'écran", b.ski.attend.value)
    }

    @Test fun `un igor-geo d'avant - la carte fait comme avant, sans rien redemander`() = runTest {
        val b = enSki(GeoSki(connait = false))
        advanceTimeBy(60_000); runCurrent()
        assertNull(b.vue.ski); assertEquals(1, b.g.appels.count { it == "stations" }); assertTrue("pistes" in b.g.appels)
    }

    @Test fun `une station touchee - son domaine seul, retenue comme la mienne, puis tout revient`() = runTest {
        val b = enSki()
        b.e.touche(Touche.Station("w1")); runCurrent()
        assertEquals("w1", b.ski.choisie.value?.id); assertEquals("w1", b.m.lis(MemoireChercher.STATION_SKI))
        assertEquals("""{"type":"FeatureCollection","features":[]}""", b.vue.ski!!.stations)
        assertTrue("Le Couloir" in b.vue.ski!!.domaine)
        assertTrue("les sentiers se taisent", b.f.lignes[Couche.SENTIERS].orEmpty().isEmpty()); assertFalse("pistes" in b.g.appels)
        assertTrue(b.e.retour()); runCurrent()
        assertNull(b.ski.choisie.value); assertTrue("Val des Crêtes" in b.vue.ski!!.stations); assertEquals("w1", b.ski.maStation()?.id)
        // Au prochain lancement, « Ma station » est encore là.
        assertEquals("w1", enSki(m = b.m).ski.maStation()?.id)
    }

    @Test fun `une piste touchee reste seule, avec sa pente, et la station revient`() = runTest {
        val b = enSki()
        b.e.touche(Touche.Station("w1")); runCurrent()
        b.e.touche(Touche.Carte(PointGeo(45.105, 6.0))); advanceTimeBy(1_200); runCurrent()
        assertEquals("piste:w10", b.e.sport.choix.value?.id); assertEquals(listOf(2000.0, 1700.0, 1500.0), b.e.sport.altitudesPiste.value)
        assertFalse("Le Lac" in b.vue.ski!!.domaine); assertEquals("#D7372F", b.vue.choisi!!.trace!!.couleur)
        assertTrue(b.e.retour()); runCurrent()
        assertNull(b.e.sport.choix.value); assertEquals("w1", b.ski.choisie.value?.id); assertTrue("Le Lac" in b.vue.ski!!.domaine)
    }

    @Test fun `une piste cachee par le tri ne se touche pas`() = runTest {
        val b = enSki()
        b.e.touche(Touche.Station("w1")); runCurrent()
        b.ski.bascule(Piste.Niveau.BLEU); runCurrent()
        b.e.touche(Touche.Carte(PointGeo(45.105, 6.0))); runCurrent()
        assertNull(b.e.sport.choix.value)
        b.ski.bascule(Piste.Niveau.BLEU); assertTrue(b.ski.couleurs.value.isEmpty())
    }

    @Test fun `changer de sport ou chercher une station par son nom`() = runTest {
        val b = enSki()
        val m = MoteurIgorSport(b.e, ClientCarteSport(b.g), null, b.f)
        m.cherche("cretes")
        assertEquals(listOf("Val des Crêtes · 2 pistes"), b.e.sport.recherche.value.map { it.first })
        b.e.touche(Touche.Station("w1")); runCurrent()
        b.e.sport.filtre(null); runCurrent()
        assertNull(b.ski.choisie.value)
    }

    @Test fun `le retour ferme d'abord la legende`() = runTest {
        val b = enSki()
        b.e.touche(Touche.Station("w1")); runCurrent(); b.e.sport.legende.value = true
        assertTrue(b.e.retour()); assertFalse(b.e.sport.legende.value); assertEquals("w1", b.ski.choisie.value?.id)
    }
}

package work.igor.commun.explorer

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SocleTest {
    @get:Rule val dossier = TemporaryFolder()
    private val MIN = 60_000L

    // --- le déclenchement : la charge ET le Bluetooth de la voiture ---
    @Test fun `in the car - its Bluetooth, or a wireless charger while the site says the car runs (if allowed)`() {
        assertTrue(Socle.dansLaVoiture(bluetooth = true, sansFil = false, voitureEnMarche = false, sansFilVoulu = false))
        assertTrue(Socle.dansLaVoiture(bluetooth = false, sansFil = true, voitureEnMarche = true, sansFilVoulu = true))
        assertFalse(Socle.dansLaVoiture(bluetooth = false, sansFil = true, voitureEnMarche = true, sansFilVoulu = false))
        assertFalse(Socle.dansLaVoiture(bluetooth = false, sansFil = true, voitureEnMarche = false, sansFilVoulu = true))
        assertFalse(Socle.dansLaVoiture(bluetooth = false, sansFil = false, voitureEnMarche = true, sansFilVoulu = true))
    }

    @Test fun `a wireless charger while the car runs starts a trip, the car stopped ends it after the grace`() {
        val d = DetecteurSocle()
        fun sur(marche: Boolean) = Socle.dansLaVoiture(bluetooth = false, sansFil = true, voitureEnMarche = marche, sansFilVoulu = true)
        assertNull(d.etat(charge = true, voiture = sur(false), t = 0))
        assertEquals(EvenementSocle.Commence(1_000), d.etat(charge = true, voiture = sur(true), t = 1_000))
        assertNull(d.etat(charge = true, voiture = sur(false), t = 2_000))
        assertNull(d.tic(2_000 + DetecteurSocle.GRACE_MS - 1))
        assertEquals(EvenementSocle.Termine(2_000), d.tic(2_000 + DetecteurSocle.GRACE_MS))
    }

    @Test fun `the chosen Bluetooth device is shown with its name and its address`() {
        assertEquals("« Ma voiture » (AA:BB:CC:DD:EE:FF)", Socle.appareil("Ma voiture", "aa:bb:cc:dd:ee:ff"))
        assertEquals("AA:BB:CC:DD:EE:FF", Socle.appareil(null, "aa:bb:cc:dd:ee:ff"))
        assertEquals("AA:BB:CC:DD:EE:FF", Socle.appareil(" ", "AA:BB:CC:DD:EE:FF"))
        assertNull(Socle.appareil("Ma voiture", null))
    }

    @Test fun `the dock needs both the charge and the car's Bluetooth`() {
        val d = DetecteurSocle()
        assertNull(d.etat(charge = true, voiture = false, t = 0))
        assertNull(d.etat(charge = false, voiture = true, t = 1_000))
        assertEquals(EvenementSocle.Commence(2_000), d.etat(charge = true, voiture = true, t = 2_000))
        assertTrue(d.enTrajet)
    }

    @Test fun `lost less than 3 minutes, the same trip goes on (fuel, toll)`() {
        val d = DetecteurSocle()
        d.etat(true, true, 0)
        assertNull(d.etat(false, true, 10 * MIN))
        assertNull(d.tic(12 * MIN))
        assertEquals(EvenementSocle.Reprend(12 * MIN + 1), d.etat(true, true, 12 * MIN + 1))
        assertNull(d.tic(30 * MIN))
        assertTrue(d.enTrajet)
    }

    @Test fun `lost more than 3 minutes, the trip ends when it was lost`() {
        val d = DetecteurSocle()
        d.etat(true, true, 0)
        d.etat(true, false, 20 * MIN)
        assertNull(d.tic(22 * MIN))
        assertEquals(EvenementSocle.Termine(20 * MIN), d.tic(23 * MIN))
        assertFalse(d.enTrajet)
        assertNull(d.tic(30 * MIN))
        assertEquals(EvenementSocle.Commence(31 * MIN), d.etat(true, true, 31 * MIN))
    }

    @Test fun `ended by hand, a new trip waits for the dock to be left and found again`() {
        val d = DetecteurSocle()
        d.etat(true, true, 0)
        assertEquals(EvenementSocle.Termine(5 * MIN), d.termine(5 * MIN))
        assertNull(d.etat(true, true, 6 * MIN))
        assertNull(d.etat(false, true, 7 * MIN))
        assertEquals(EvenementSocle.Commence(8 * MIN), d.etat(true, true, 8 * MIN))
        assertNull(DetecteurSocle().termine(0))
    }

    // --- l'enregistrement : un point par seconde au plus, tous les 5 m au plus ---
    @Test fun `a point a second at most, 5 m apart at least, a poor fix left out`() {
        val e = Enregistreur(0)
        assertTrue(e.ajoute(PointTrajet(0, 45.0, 6.0, 10.0, 5.0)))
        assertFalse(e.ajoute(PointTrajet(500, 45.0002, 6.0, 10.0, 5.0))) // moins d'une seconde
        assertFalse(e.ajoute(PointTrajet(1_000, 45.00002, 6.0, 0.0, 5.0))) // 2 m : à l'arrêt
        assertFalse(e.ajoute(PointTrajet(2_000, 45.001, 6.0, 10.0, 80.0))) // précision 80 m
        assertTrue(e.ajoute(PointTrajet(3_000, 45.0001, 6.0, 10.0, 5.0)))
        assertEquals(2, e.points.size)
        assertEquals(11.1, e.distanceM, 0.3)
    }

    @Test fun `simplified on closing, without visible loss`() {
        // Une ligne droite de 200 points (un tous les 5,5 m), puis un virage.
        val droite = (0 until 200).map { PointTrajet(it * 1000L, 45.0 + it * 0.00005, 6.0, 10.0, 5.0) }
        val virage = (1..50).map { PointTrajet(200_000L + it * 1000, 45.01, 6.0 + it * 0.00007, 10.0, 5.0) }
        val s = Simplification.simplifie(droite + virage)
        assertTrue("${s.size}", s.size <= 6)
        assertEquals(droite.first(), s.first()); assertEquals(virage.last(), s.last())
        assertTrue(s.any { Math.abs(it.lat - 45.01) < 0.0001 && Math.abs(it.lon - 6.0) < 0.0001 }) // le coin gardé
        assertEquals(2, Simplification.simplifie(droite.take(2)).size)
    }

    @Test fun `the body sent to igor-geo, as trips_py checks it`() {
        val t = TrajetFerme("t1765000000000-abc", 1_000, 61_000, listOf(PointTrajet(1_000, 45.0, 6.0, 12.34, 5.0), PointTrajet(61_000, 45.01, 6.01, null, 5.0)))
        val c = t.corps()
        assertEquals("t1765000000000-abc", (c["id"] as JsonPrimitive).content)
        assertEquals(1_000L, c["started_at"]!!.jsonPrimitive.long)
        val pts = c["points"]!!.jsonArray
        assertEquals(4, (pts[0] as JsonArray).size); assertEquals(3, (pts[1] as JsonArray).size)
        assertEquals(12.3, (pts[0] as JsonArray)[3].jsonPrimitive.content.toDouble(), 0.0)
        assertTrue(TrajetFerme.ID.matches(TrajetFerme.nouvelId(1_765_000_000_000)))
    }

    @Test fun `too short a trip is not kept`() {
        assertNull(TrajetFerme.de("t1", 0, 1_000, listOf(PointTrajet(0, 45.0, 6.0, null, 5.0))))
        assertNotNull(TrajetFerme.de("t1", 0, 60_000, listOf(PointTrajet(0, 45.0, 6.0, null, 5.0), PointTrajet(60_000, 45.01, 6.0, null, 5.0))))
    }

    // --- la file d'envoi ---
    private fun ligne(n: Int, t0: Long = 0) = (0 until n).map { PointTrajet(t0 + it * 1000L, 45.0 + it * 0.0001, 6.0 + (it % 7) * 0.00003, 10.0, 5.0) }

    @Test fun `the trip in progress is written as it goes, and found again after a restart`() {
        var maintenant = 0L
        val f = FileTrajets(dossier.root) { maintenant }
        f.ouvre("t1", 0)
        ligne(30).forEach { f.ajoute(it) }
        val relu = FileTrajets(dossier.root) { maintenant }.enCours()!!
        assertEquals("t1", relu.id); assertEquals(30, relu.points.size)
        maintenant = 40_000
        val ferme = f.ferme(35_000)!!
        assertEquals("t1", ferme.id)
        assertNull(f.enCours())
        assertEquals(listOf("t1"), f.enAttente().map { it.id })
    }

    @Test fun `kept until igor-geo says received, then 30 days`() = runTest {
        var maintenant = 1_000_000L
        val f = FileTrajets(dossier.root) { maintenant }
        f.ouvre("t1", 0); ligne(20).forEach { f.ajoute(it) }; f.ferme(25_000)
        f.ouvre("t2", 30_000); ligne(20, 30_000).forEach { f.ajoute(it) }; f.ferme(55_000)
        val envoyes = mutableListOf<String>()
        // Le réseau manque : rien ne part, tout reste.
        val b1 = f.envoie { throw java.io.IOException("pas de réseau") }
        assertTrue(b1.horsLigne); assertEquals(2, f.enAttente().size)
        // Le même manque, tel que la porte le rapporte maintenant (GeoException « connexion ») : toujours hors ligne.
        val b1b = f.envoie { throw RaisonGeo.echec(java.net.UnknownHostException("site")) }
        assertTrue(b1b.horsLigne); assertEquals(2, f.enAttente().size)
        // Le réseau revient : « reçu ».
        val b2 = f.envoie { corps -> envoyes += (corps["id"] as JsonPrimitive).content; buildJsonObject { put("ok", true); put("stored", true) } }
        assertFalse(b2.horsLigne); assertEquals(2, b2.envoyes)
        assertEquals(listOf("t1", "t2"), envoyes)
        assertEquals(0, f.enAttente().size)
        assertEquals(2, f.envoyes().size)
        maintenant += 29L * 86_400_000
        f.purge(); assertEquals(2, f.envoyes().size)
        maintenant += 2L * 86_400_000
        f.purge(); assertEquals(0, f.envoyes().size)
    }

    @Test fun `a trip refused for good (400) is not sent again, a 429 waits`() = runTest {
        val f = FileTrajets(dossier.root) { 0L }
        f.ouvre("t1", 0); ligne(10).forEach { f.ajoute(it) }; f.ferme(9_000)
        f.envoie { throw GeoException(429, "trop") }
        assertEquals(1, f.enAttente().size)
        f.envoie { throw GeoException(400, "trajet refusé : heures") }
        assertEquals(0, f.enAttente().size)
        var appele = false
        f.envoie { appele = true; JsonObject(emptyMap()) }
        assertFalse(appele)
    }

    @Test fun `a broken file in the queue is set aside, never a crash`() = runTest {
        val f = FileTrajets(dossier.root) { 0L }
        java.io.File(dossier.root, "attente-tx.json").writeText("{pas du json")
        assertEquals(0, f.enAttente().size)
        f.envoie { JsonObject(emptyMap()) }
    }

    @Test fun `the notification's words`() {
        assertEquals("Trajet en cours · 12,4 km · 18 min", Socle.notification(12_400.0, 18 * MIN))
        assertEquals("Trajet en cours · 0 m · moins d'une minute", Socle.notification(0.0, 10_000))
    }
}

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
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.explorer.Geo
import work.igor.commun.explorer.Lieu
import work.igor.commun.explorer.ModeDeplacement
import work.igor.commun.explorer.PointGeo
import work.igor.commun.explorer.guidage.ModeTrajet
import work.igor.explorer.ecrans.carte.CarteFactice
import work.igor.explorer.ecrans.carte.Couche
import work.igor.explorer.ecrans.carte.PositionCarte
import work.igor.explorer.ecrans.etat.ExplorerEtat
import work.igor.explorer.ecrans.etat.LiaisonCarte
import work.igor.explorer.ecrans.etat.Memoire
import work.igor.explorer.ecrans.etat.Navigation
import work.igor.explorer.ecrans.etat.Panneau
import work.igor.explorer.ecrans.etat.Parleur
import work.igor.explorer.ecrans.etat.allerVers
import work.igor.explorer.ecrans.etat.choisisMode
import work.igor.explorer.ecrans.etat.choisisModeTrajet
import java.time.OffsetDateTime

/** Un igor-geo factice pour les transports : le service route répond [route] ; il note les appels. */
private class GeoTransports(var route: String) : Geo {
    override val base = "https://exemple.invalid/site/app/geo/"
    val appels = mutableListOf<Pair<String, JsonObject>>()
    override suspend fun get(chemin: String, parametres: Map<String, String>): JsonElement = Json.parseToJsonElement(if (chemin == "car/parked") """{"ok":false}""" else "{}")
    override suspend fun post(chemin: String, corps: JsonElement): JsonElement = JsonObject(emptyMap())
    override suspend fun octets(chemin: String, parametres: Map<String, String>): ByteArray? = null
    override fun entetes(methode: String, url: String): Map<String, String>? = null
    override suspend fun appel(service: String, donnees: JsonObject): JsonObject {
        appels += service to donnees
        return Json.parseToJsonElement(if (service == "route") route else """{"ok":false}""").jsonObject
    }
}

private class MemoireT : Memoire {
    val m = mutableMapOf<String, String>()
    override fun lis(cle: String) = m[cle]
    override fun ecris(cle: String, valeur: String) { m[cle] = valeur }
}

/** Les itinéraires en transports dans Explorer (croquis 122) : le mode suivi, la liste, le détail sur la carte, en route. */
@OptIn(ExperimentalCoroutinesApi::class)
class TransportsNavigationTest {
    private class Banc(val etat: ExplorerEtat, val geo: GeoTransports, val carte: CarteFactice, val dit: MutableList<String>, val memoire: MemoireT)

    private fun TestScope.banc(route: String = TrajetExemple.reponse(TrajetExemple.option(), TrajetExemple.BUS).toString(), memoire: MemoireT = MemoireT()): Banc {
        val etat = ExplorerEtat()
        val geo = GeoTransports(route)
        val carte = CarteFactice()
        val dit = mutableListOf<String>()
        backgroundScope.launch { LiaisonCarte(etat, carte, heureLocale = { 14 }).suis() }
        backgroundScope.launch {
            Navigation(etat, geo, carte, Parleur { dit += it }, memoire, horloge = { testScheduler.currentTime + T0 }, heure = { "14:02" }, prochainDepart = null).suis()
        }
        runCurrent()
        return Banc(etat, geo, carte, dit, memoire)
    }

    private fun TestScope.ici(b: Banc, a: TrajetExemple.A) {
        b.carte.recoit(PositionCarte(PointGeo(a.lat!!, a.lon!!), null, 1.2, 8.0, T0 + testScheduler.currentTime))
        runCurrent()
    }

    private fun TestScope.versLeTravail(b: Banc) {
        ici(b, TrajetExemple.MAISON)
        b.etat.itineraires.changeMode(ModeTrajet.TRANSPORTS)
        b.etat.itineraires.allerVers(PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "Travail")
        runCurrent()
    }

    @Test fun `in transit - the options come with their detail, nothing leaves on its own`() = runTest {
        val b = banc()
        versLeTravail(b)
        val corps = b.geo.appels.last { it.first == "route" }.second
        assertEquals("transit", corps["mode"]!!.jsonPrimitive.content)
        val choix = b.etat.itineraires.choix.value
        assertEquals(2, choix.size)
        assertNotNull(choix[0].option.route.transports)
        // Pas de départ compté en transports : on regarde les options, on choisit, on démarre.
        assertNull(b.etat.itineraires.departDans.value)
        advanceTimeBy(15_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
    }

    @Test fun `on the map - the chosen trip in the colours of its lines, its stations in pins, the walk dotted`() = runTest {
        val b = banc()
        versLeTravail(b)
        val traits = b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!
        assertEquals(7, traits.size)
        assertEquals("#F3A4BA", traits[1].couleur)
        assertTrue(traits[0].pointillee)
        assertNotNull(traits[1].lisere)
        assertEquals(11, b.carte.points[Couche.ARRETS_TRAJET]!!.size)
        assertTrue(b.carte.points[Couche.ARRETS_TRAJET]!!.all { it.forme == work.igor.commun.explorer.Famille.TRANSPORT })
        // Le tracé bleu de la voiture n'est pas là ; l'autre option, en gris dessous.
        assertTrue(b.carte.lignes[Couche.ITINERAIRE].orEmpty().isEmpty())
        assertEquals(1, b.carte.lignes[Couche.ITINERAIRES_AUTRES]!!.size)
        // Choisir l'autre : le bus 56 en couleur.
        b.etat.itineraires.choisis(1); runCurrent()
        assertEquals(3, b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!.size)
        assertEquals("#8D653D", b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!![1].couleur)
    }

    @Test fun `the detail of an option - the camera frames it, back returns to the list`() = runTest {
        val b = banc()
        versLeTravail(b)
        val avant = b.carte.journal.count { it.startsWith("cadre") }
        b.etat.itineraires.voirDetail(0); runCurrent()
        assertEquals(0, b.etat.itineraires.detail.value)
        assertEquals(avant + 1, b.carte.journal.count { it.startsWith("cadre") })
        assertTrue(b.etat.retour())
        assertNull(b.etat.itineraires.detail.value)
        assertEquals(Panneau.ITINERAIRES, b.etat.panneaux.ouvert.value)
        assertEquals(2, b.etat.itineraires.choix.value.size)
    }

    @Test fun `on the way - no car banner, Igor says where to board, where to get off, and the end clears the map`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.voirDetail(0); runCurrent()
        b.etat.itineraires.partir(); runCurrent()
        assertTrue(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.bandeau.value)
        assertEquals("repere point", b.carte.journal.last { it.startsWith("repere") })
        ici(b, TrajetExemple.MAISON)
        assertEquals("Marchez jusqu'à Porte de la Villette", b.etat.guidage.transports.value!!.consigne)
        ici(b, TrajetExemple.VILLETTE)
        assertEquals("Montez dans la ligne 7", b.etat.guidage.transports.value!!.consigne)
        assertTrue(b.dit.toString(), b.dit.contains("Montez dans la ligne 7, direction Mairie d'Ivry."))
        assertNull(b.etat.guidage.bandeau.value)
        // Pas de recalcul en transports : le service route n'est pas redemandé.
        assertEquals(1, b.geo.appels.count { it.first == "route" })
        // Toujours dessiné en couleurs pendant le trajet.
        assertEquals(7, b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS]!!.size)
        b.etat.itineraires.arreter(); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.transports.value)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS].orEmpty().isEmpty())
        assertTrue(b.carte.points[Couche.ARRETS_TRAJET].orEmpty().isEmpty())
    }

    @Test fun `arriving ends the trip after a few seconds`() = runTest {
        val b = banc()
        versLeTravail(b)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.GARE_LYON)
        ici(b, TrajetExemple.TRAVAIL)
        assertTrue("${b.etat.guidage.transports.value}", b.etat.guidage.transports.value!!.arrive)
        assertTrue(b.dit.toString(), b.dit.contains("Vous êtes arrivé, Travail."))
        advanceTimeBy(5_000); runCurrent()
        assertFalse(b.etat.guidage.actif.value)
    }

    @Test fun `an old igor-geo - transit as before (no detail, no transit screen)`() = runTest {
        val b = banc(route = TrajetExemple.ANCIENNE.toString())
        versLeTravail(b)
        assertNull(b.etat.itineraires.choix.value.single().option.route.transports)
        assertTrue(b.carte.lignes[Couche.ITINERAIRE_TRANSPORTS].orEmpty().isEmpty())
        assertEquals(1, b.carte.lignes[Couche.ITINERAIRE]!!.size)
        b.etat.itineraires.partir(); runCurrent()
        ici(b, TrajetExemple.VILLETTE)
        assertTrue(b.etat.guidage.actif.value)
        assertNull(b.etat.guidage.transports.value)
    }

    @Test fun `Go there follows the chosen mode, kept, and an imposed mode does not replace it`() = runTest {
        val m = MemoireT()
        val b = banc(memoire = m)
        ici(b, TrajetExemple.MAISON)
        // Choisi sur la fiche : retenu, et la recherche le suit.
        b.etat.choisisModeTrajet(ModeTrajet.TRANSPORTS); runCurrent()
        assertEquals("transit", m.m["mode"])
        assertEquals(ModeDeplacement.TRANSPORTS, b.etat.recherche.mode.value)
        val travail = Lieu("t", PointGeo(TrajetExemple.TRAVAIL.lat!!, TrajetExemple.TRAVAIL.lon!!), "office", "office", "Travail", 5)
        b.etat.allerVers(travail); runCurrent()
        assertEquals(ModeTrajet.TRANSPORTS, b.etat.itineraires.mode.value)
        assertEquals("transit", b.geo.appels.last { it.first == "route" }.second["mode"]!!.jsonPrimitive.content)
        b.etat.retour(); runCurrent()
        // Un mode imposé (à pied vers la voiture) : pour ce trajet seulement.
        b.etat.itineraires.allerVers(PointGeo(48.9, 2.39), "Votre voiture", ModeTrajet.A_PIED); runCurrent()
        assertEquals(ModeTrajet.A_PIED, b.etat.itineraires.mode.value)
        assertEquals("transit", m.m["mode"])
        b.etat.retour(); runCurrent()
        assertEquals(ModeTrajet.TRANSPORTS, b.etat.itineraires.mode.value)
        // Choisi dans la recherche : retenu aussi.
        b.etat.choisisMode(ModeDeplacement.VELO); runCurrent()
        assertEquals(ModeTrajet.VELO, b.etat.itineraires.prefere.value)
        assertEquals("bicycle", m.m["mode"])
        // Et relu au prochain lancement.
        val c = banc(memoire = m)
        assertEquals(ModeTrajet.VELO, c.etat.itineraires.mode.value)
    }

    private companion object {
        /** Le 12 décembre 2026, 14 h 02 à Paris. */
        val T0: Long = OffsetDateTime.parse("2026-12-12T14:02:00+01:00").toInstant().toEpochMilli()
    }
}

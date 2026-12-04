package work.igor.voiture.envoi

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.SiteException

/** Le client de la voiture sur une fausse porte : le direct, jamais gardé ; le carnet, décodé strictement. */
class ClientVoitureTest {
    private val corps = """{"v":1}""".toByteArray()

    @Test fun `the live post, relayed or not`() = runTest {
        val p = FaussePorte(Answer(200, """{"ok":true,"relaye":true}"""), Answer(200, """{"ok":true,"relaye":false}"""), Answer(200, "pas du json"))
        val c = ClientVoiture(p)
        assertEquals(Envoi.Fait, c.direct(corps))
        assertEquals(Envoi.NonRelaye, c.direct(corps))
        assertEquals(Envoi.NonRelaye, c.direct(corps))
        assertEquals(Triple("POST", "/site/app/voiture/mesures", """{"v":1}"""), p.appels[0])
    }

    @Test fun `the live post is never kept nor retried`() = runTest {
        val p = FaussePorte(null, refus(429, "too soon"), refus(400, "requête refusée"), refus(401, "refused"), refus(403, "not allowed"),
            Answer(413, ""), refus(502, "maison injoignable"), Answer(404, ""))
        val c = ClientVoiture(p)
        assertEquals(Envoi.Echec("hors ligne"), c.direct(corps))
        assertEquals(Envoi.TropTot, c.direct(corps))
        repeat(4) { assertEquals(Envoi.Refuse, c.direct(corps)) }
        assertEquals(Envoi.Echec("le site a répondu 502"), c.direct(corps))
        assertEquals(Envoi.Echec("site trop ancien"), c.direct(corps))
        // Un appel par envoi : aucun n'a été rejoué.
        assertEquals(8, p.appels.size)
    }

    @Test fun `the pace, one post a second, slower after a too soon`() {
        val c = Cadence()
        assertTrue(c.peutEnvoyer(0))
        c.envoye(0)
        assertFalse(c.peutEnvoyer(300))
        assertFalse(c.peutEnvoyer(999))
        assertTrue(c.peutEnvoyer(1_000))
        c.envoye(1_000)
        c.tropTot(1_050)
        assertFalse(c.peutEnvoyer(3_000))
        assertTrue(c.peutEnvoyer(4_050))
        val lente = Cadence(minMs = 5_000).apply { envoye(10) }
        assertFalse(lente.peutEnvoyer(5_009))
        assertTrue(lente.peutEnvoyer(5_010))
    }

    private val carnet = """{ "ok": true, "at": 1765000000000, "km": 233260,
      "echeances": [ { "nom": "Vidange", "reste_km": 8800, "reste_jours": null, "etat": "ok" },
                     { "nom": "Contrôle technique", "reste_km": null, "reste_jours": -3, "etat": "depasse" } ],
      "carburant": { "mois_eur": 0.0, "mois": [ { "mois": "2026-11", "eur": 164.0 } ],
                     "pleins": [ { "date": "2026-11-25", "litres": 59.0, "eur": 117.41 } ] },
      "dernier_trajet": { "fin": 1765000000000, "distance_km": 55.9, "duree_min": 97, "litres": 8.7, "eur": 9.67 },
      "gestes": ["plein","vidange","filtre-gasoil","filtre-air","distribution","controle"] }"""

    @Test fun `the logbook as the contract gives it`() = runTest {
        val p = FaussePorte(Answer(200, carnet))
        val c = ClientVoiture(p).carnet()
        assertEquals(Triple("GET", "/site/app/voiture/carnet", null), p.appels.single())
        assertEquals(1_765_000_000_000, c.a)
        assertEquals(233_260.0, c.km!!, 0.0)
        assertEquals(Echeance("Vidange", 8_800.0, null, EtatEcheance.Ok), c.echeances[0])
        assertEquals(EtatEcheance.Depasse, c.echeances[1].etat)
        assertEquals(Carburant(0.0, listOf(MoisCarburant("2026-11", 164.0)), listOf(Plein("2026-11-25", 59.0, 117.41))), c.carburant)
        assertEquals(DernierTrajet(1_765_000_000_000, 55.9, 97.0, 8.7, 9.67), c.dernierTrajet)
        assertEquals(listOf(Geste.Plein, Geste.Vidange, Geste.FiltreGasoil, Geste.FiltreAir, Geste.Distribution, Geste.Controle), c.gestes)
    }

    @Test fun `absent or unreadable fields are null, nothing is invented`() {
        val c = CarnetWire.lit("""{"ok":true,"at":1765000000000,"km":"233260","echeances":"non",
            "carburant":{"mois_eur":null,"mois":[{"mois":"novembre","eur":1},{"mois":"2026-10","eur":"cher"}],"pleins":[{"date":"hier","litres":1e12}]},
            "dernier_trajet":null}""")!!
        assertNull(c.km)
        assertTrue(c.echeances.isEmpty())
        assertNull(c.carburant.moisEur)
        assertEquals(listOf(MoisCarburant("2026-10", null)), c.carburant.mois)
        assertEquals(listOf(Plein(null, null, null)), c.carburant.pleins)
        assertNull(c.dernierTrajet)
        assertTrue(c.gestes.isEmpty())
        val vide = CarnetWire.lit("""{"ok":true,"at":1}""")!!
        assertEquals(Carburant(null, emptyList(), emptyList()), vide.carburant)
    }

    @Test fun `closed lists and bounds`() {
        val echeances = (1..20).joinToString(",") { """{"nom":"E$it","reste_km":$it,"reste_jours":null,"etat":"ok"}""" }
        val c = CarnetWire.lit("""{"ok":true,"at":1,
            "echeances":[{"nom":"Piège","etat":"rouge"},{"etat":"ok"},{"nom":"${"n".repeat(100)}\u0007","etat":"bientot"},$echeances],
            "carburant":{"mois":[${(1..20).joinToString(",") { """{"mois":"2026-01","eur":$it}""" }}],"pleins":[${(1..20).joinToString(",") { "{}" }}]},
            "gestes":["plein","reprendre","effacer-tout","plein",7]}""")!!
        // Douze lues au plus ; l'état hors liste et l'échéance sans nom sont écartés.
        assertEquals(10, c.echeances.size)
        assertEquals("n".repeat(60), c.echeances[0].nom)
        assertEquals(EtatEcheance.Bientot, c.echeances[0].etat)
        assertEquals(12, c.carburant.mois.size)
        assertEquals(10, c.carburant.pleins.size)
        assertEquals(listOf(Geste.Plein), c.gestes)
    }

    @Test fun `not a logbook`() {
        assertNull(CarnetWire.lit("""{"ok":false,"error":"non réglé"}"""))
        assertNull(CarnetWire.lit("""{"ok":"true","at":1}"""))
        assertNull(CarnetWire.lit("""{"ok":true}"""))
        assertNull(CarnetWire.lit("""[1]"""))
        assertNull(CarnetWire.lit("<html>"))
        assertNull(CarnetWire.lit("""{"ok":true,"at":1,"x":"${"a".repeat(70_000)}"}"""))
    }

    @Test fun `the refusals of the logbook carry the status and the word of the site`() = runTest {
        for ((reponse, mot) in listOf(refus(503, "non réglé") to "non réglé", refus(502, "maison injoignable") to "maison injoignable",
            refus(429, "too soon") to "too soon", refus(403, "not allowed") to "not allowed", Answer(404, "") to null)) {
            try {
                ClientVoiture(FaussePorte(reponse)).carnet()
                fail("devait lever")
            } catch (e: SiteException) {
                assertEquals(reponse.status, e.status)
                assertEquals(mot, e.error)
            }
        }
        try { ClientVoiture(FaussePorte(Answer(200, "{}"))).carnet(); fail("devait lever") } catch (e: SiteException) { assertEquals(200, e.status) }
        try { ClientVoiture(FaussePorte(null)).carnet(); fail("devait lever") } catch (e: SiteException) { assertEquals(0, e.status) }
    }

    @Test fun `the logbook kept for offline, with the hour it was received`() {
        val m = FausseMemoire()
        val garde = CarnetGarde(m)
        assertNull(garde.lit())
        val c = CarnetWire.lit(carnet)!!
        garde.garde(c, 1_765_000_005_000)
        assertEquals(c to 1_765_000_005_000, CarnetGarde(m).lit())
        // Une seule clé, et rien d'autre de la maison.
        assertEquals(setOf("carnet.garde"), m.cles.keys)
        val troue = c.copy(km = null, dernierTrajet = null, carburant = Carburant(null, emptyList(), listOf(Plein(null, null, 3.5))))
        garde.garde(troue, 2)
        assertEquals(troue to 2L, garde.lit())
        m.cles["carnet.garde"] = "{abîmé"
        assertNull(garde.lit())
        garde.oublie()
        assertTrue(m.cles.isEmpty())
    }
}

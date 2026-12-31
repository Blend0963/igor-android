package work.igor.voiture.envoi

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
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

    private val carnet = """{ "ok": true, "at": 1765000000000, "km": 123456,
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
        assertEquals(123_456.0, c.km!!, 0.0)
        assertEquals(Echeance("Vidange", 8_800.0, null, EtatEcheance.Ok), c.echeances[0])
        assertEquals(EtatEcheance.Depasse, c.echeances[1].etat)
        assertEquals(Carburant(0.0, listOf(MoisCarburant("2026-11", 164.0)), listOf(Plein("2026-11-25", 59.0, 117.41))), c.carburant)
        assertEquals(DernierTrajet(1_765_000_000_000, 55.9, 97.0, 8.7, 9.67), c.dernierTrajet)
        assertEquals(listOf(Geste.Plein, Geste.Vidange, Geste.FiltreGasoil, Geste.FiltreAir, Geste.Distribution, Geste.Controle), c.gestes)
    }

    @Test fun `absent or unreadable fields are null, nothing is invented`() {
        val c = CarnetWire.lit("""{"ok":true,"at":1765000000000,"km":"123456","echeances":"non",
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

    @Test fun `la meteo et le vehicule du carnet, tels que le site les rend`() {
        val c = CarnetWire.lit("""{"ok":true,"at":1765000000000,
            "meteo":{"temp":12,"condition":"cloudy","bientot":"pluie vers 15 h"},
            "vehicule":{"nom":"La Brouette","chevaux":90,"regime_puissance":5000,"couple_nm":150,"regime_couple":2500}}""")!!
        assertEquals(Meteo(12, "cloudy", "pluie vers 15 h"), c.meteo)
        assertEquals(Vehicule("La Brouette", 90, 5000, 150, 2500), c.vehicule)
        // Chaque clé du véhicule est facultative ; la météo peut n'avoir que l'un des deux, et « bientôt » être vide.
        val partiel = CarnetWire.lit("""{"ok":true,"at":1,"meteo":{"temp":null,"condition":"snowy-rainy","bientot":""},"vehicule":{"chevaux":90}}""")!!
        assertEquals(Meteo(null, "snowy-rainy", ""), partiel.meteo)
        assertEquals(Vehicule(null, 90, null, null, null), partiel.vehicule)
        assertEquals(Meteo(-3, null, ""), CarnetWire.lit("""{"ok":true,"at":1,"meteo":{"temp":-3,"condition":null}}""")!!.meteo)
    }

    @Test fun `un site plus ancien ou un null - ni meteo ni vehicule, et le carnet reste lu`() {
        val ancien = CarnetWire.lit(carnet)!!
        assertNull(ancien.meteo)
        assertNull(ancien.vehicule)
        assertEquals(123_456.0, ancien.km!!, 0.0)
        val nuls = CarnetWire.lit("""{"ok":true,"at":1,"meteo":null,"vehicule":null}""")!!
        assertNull(nuls.meteo)
        assertNull(nuls.vehicule)
    }

    @Test fun `la meteo et le vehicule sont lus strictement, rien n'est rendu tel quel`() {
        fun meteo(json: String) = CarnetWire.lit("""{"ok":true,"at":1,"meteo":$json}""")!!.meteo
        fun vehicule(json: String) = CarnetWire.lit("""{"ok":true,"at":1,"vehicule":$json}""")!!.vehicule
        // Ni température ni condition lisibles : pas de météo, même avec un « bientôt ».
        assertNull(meteo("""{"temp":"12","condition":"Cloudy","bientot":"pluie vers 15 h"}"""))
        assertNull(meteo("""{"temp":200,"condition":"un mot avec des espaces"}"""))
        assertNull(meteo(""""cloudy""""))
        assertNull(meteo("""[12]"""))
        // Une température hors du vraisemblable ou pas entière est écartée ; la condition reste.
        assertEquals(Meteo(null, "rainy", ""), meteo("""{"temp":-91,"condition":"rainy","bientot":""}"""))
        assertEquals(Meteo(null, "rainy", ""), meteo("""{"temp":12.5,"condition":"rainy"}"""))
        // Un « bientôt » trop long, avec un caractère de commande, ou qui n'est pas un texte : vide.
        assertEquals(Meteo(12, null, ""), meteo("""{"temp":12,"condition":null,"bientot":"${"p".repeat(61)}"}"""))
        assertEquals(Meteo(12, null, ""), meteo("""{"temp":12,"bientot":"pluie\u0007"}"""))
        assertEquals(Meteo(12, null, ""), meteo("""{"temp":12,"bientot":15}"""))
        assertEquals(Meteo(12, null, "p".repeat(60)), meteo("""{"temp":12,"bientot":"${"p".repeat(60)}"}"""))
        // Le véhicule : les bornes du site ; un chiffre hors bornes, à virgule ou en texte est absent.
        assertEquals(Vehicule("La Brouette", null, null, 150, null),
            vehicule("""{"nom":"  La Brouette ","chevaux":0,"regime_puissance":99,"couple_nm":150,"regime_couple":"2500"}"""))
        assertEquals(Vehicule(null, 2000, 20000, 5000, 100),
            vehicule("""{"nom":"${"n".repeat(61)}","chevaux":2000,"regime_puissance":20000,"couple_nm":5000,"regime_couple":100}"""))
        assertEquals(Vehicule(null, null, null, null, 2500), vehicule("""{"nom":"a\u0000b","chevaux":90.5,"couple_nm":5001,"regime_couple":2500}"""))
        // Rien de lisible : pas de véhicule.
        assertNull(vehicule("""{}"""))
        assertNull(vehicule("""{"nom":"   ","chevaux":-1}"""))
        assertNull(vehicule(""""La Brouette""""))
    }

    @Test fun `le carnet garde hors ligne garde aussi la meteo et le vehicule`() {
        val m = FausseMemoire()
        val garde = CarnetGarde(m)
        val c = CarnetWire.lit(carnet)!!.copy(meteo = Meteo(12, "cloudy", "pluie vers 15 h"), vehicule = Vehicule("La Brouette", 90, 5000, 150, 2500))
        garde.garde(c, 1_765_000_005_000)
        assertEquals(c to 1_765_000_005_000, CarnetGarde(m).lit())
        val partiel = c.copy(meteo = Meteo(null, "fog", ""), vehicule = Vehicule(null, null, null, 150, null))
        garde.garde(partiel, 3)
        assertEquals(partiel to 3L, garde.lit())
        // Les clés absentes du véhicule ne sont pas écrites en null : la forme du site.
        assertEquals(setOf("couple_nm"), CarnetWire.ecrit(partiel)["vehicule"]!!.jsonObject.keys)
        val sans = c.copy(meteo = null, vehicule = null)
        garde.garde(sans, 4)
        assertEquals(sans to 4L, garde.lit())
        assertEquals(JsonNull, CarnetWire.ecrit(sans)["meteo"])
        assertEquals(JsonNull, CarnetWire.ecrit(sans)["vehicule"])
    }

    @Test fun `la correction de la consommation, bornee, et gardee hors ligne`() {
        fun lu(v: String) = CarnetWire.lit("""{"ok":true,"at":1,"correction":$v}""")!!.correction
        assertEquals(0.75, lu("0.75")!!, 0.0)
        for (v in listOf("null", "0", "0.29", "3.01", "-1", "\"0.8\"", "true", "{}")) assertNull(v, lu(v))
        assertNull(CarnetWire.lit("""{"ok":true,"at":1}""")!!.correction)
        val m = FausseMemoire()
        CarnetGarde(m).garde(CarnetWire.lit("""{"ok":true,"at":1,"correction":0.75}""")!!, 5L)
        assertEquals(0.75, CarnetGarde(m).lit()!!.first.correction!!, 0.0)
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

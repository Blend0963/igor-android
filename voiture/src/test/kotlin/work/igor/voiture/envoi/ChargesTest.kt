package work.igor.voiture.envoi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.CodeDefaut
import work.igor.voiture.Effacement
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Mesure
import work.igor.voiture.Moniteur
import work.igor.voiture.OrdreObd

/** Les charges envoyées au site : égales, champ pour champ, à celles d'obd2mqtt (WebhookTest, DiagnosticsWebhookTest portés). */
class ChargesTest {
    private fun etat(vararg mesures: Pair<Int, Double>) = EtatVoiture.ARRET.copy(
        liaison = EtatLiaison.Lecture, mesures = mesures.associate { it.first to Mesure(it.first, it.second, 0) },
    )
    private fun texte(o: ByteArray) = o.decodeToString()
    private fun objet(o: ByteArray) = Json.parseToJsonElement(texte(o)).jsonObject

    @Test fun `readings carry sorted hex pids and an escaped device, as obd2mqtt`() {
        val json = texte(Charges.mesures(etat(0x0D to 42.0, 0x0C to 850.5, 0x05 to Double.NaN), "Test \"Car\"", 1000L))
        // obd2mqtt : {"available":true,"ts":1000,"device":"Test \"Car\"","pids":{"0C":850.5,"0D":42}} ; ici `v` et `at` à la place de `ts`.
        assertEquals("{\"v\":1,\"at\":1000,\"available\":true,\"device\":\"Test \\\"Car\\\"\",\"pids\":{\"0C\":850.5,\"0D\":42}}", json)
    }

    @Test fun `the adapter voltage goes under its pseudo pid`() {
        assertTrue(texte(Charges.mesures(etat(0x100 to 14.1), "Car", 1L)).contains("\"pids\":{\"100\":14.1}"))
    }

    @Test fun `out of reading, unavailable with empty pids, faults and trip kept`() {
        val json = texte(Charges.mesures(etat(0x0C to 800.0).copy(liaison = EtatLiaison.Coupee, defauts = DEFAUTS, dernierTrajet = trajetFini(7)), "Car", 5L))
        assertTrue(json.startsWith("{\"v\":1,\"at\":5,\"available\":false,\"device\":\"Car\",\"pids\":{}"))
        assertTrue(json.contains("\"P0301\""))
        assertTrue(json.contains("\"trip\":{\"id\":7,\"active\":false"))
    }

    @Test fun `the trip is the one of obd2mqtt`() {
        val json = texte(Charges.mesures(etat(0x0D to 50.0).copy(trajet = TRAJET), "Car", 5L))
        assertTrue(json.contains("\"trip\":{\"id\":1000,\"active\":true"))
        assertTrue(json.contains("\"distance_km\":5.23"))
        assertTrue(json.contains("\"duration_min\":10,"))
        assertTrue(json.contains("\"crank_v\":10.4"))
        assertTrue(json.contains("\"t0_100\":null"))
        assertEquals(
            "{\"id\":1000,\"active\":true,\"start\":1000,\"end\":601000,\"distance_km\":5.23,\"duration_min\":10,\"driving_min\":9," +
                "\"idle_min\":1,\"engine_min\":10,\"paused\":false,\"avg_kmh\":34.9,\"max_kmh\":72,\"max_rpm\":3100,\"max_coolant\":88," +
                "\"fuel_l\":0.31,\"l100\":5.9,\"fuel_lh\":2.1,\"fuel_l100_now\":4.2,\"eco_score\":94,\"harsh_accel\":1,\"harsh_brake\":0," +
                "\"over_rev\":0,\"cold_over_rev\":0,\"crank_v\":10.4,\"t0_100\":null,\"t80_120\":null}",
            Charges.trajet(TRAJET),
        )
        // Ce que le site accepte : 32 clés au plus, en minuscules.
        val cles = Json.parseToJsonElement(Charges.trajet(TRAJET)).jsonObject.keys
        assertTrue(cles.size <= 32 && cles.all { Regex("^[a-z][a-z0-9_]{0,23}$").matches(it) })
    }

    @Test fun `les litres envoyes a la maison restent bruts, meme avec une correction`() {
        val t = work.igor.voiture.Trajet(
            id = 1_790_000_000_000, active = false, startMs = 1_790_000_000_000, endMs = 1_790_000_600_000, distanceKm = 10.0, drivingSeconds = 600.0, idleSeconds = 0.0,
            maxSpeedKmh = 90.0, maxRpm = 2500.0, maxCoolantC = 88.0, fuelLitres = 0.8, harshAccelerations = 0, harshBrakings = 0, overRevs = 0, coldOverRevs = 0,
            crankVoltage = null, zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = 4.0, fuelL100 = 8.0,
        )
        val conso = work.igor.voiture.conduite.Consommation(null, 0.75).apply { trajetFini(t) }
        assertEquals(0.6, conso.corrige(t)!!.fuelLitres, 1e-9)
        val envoye = Charges.trajet(t)
        assertTrue(envoye, "\"fuel_l\":0.8" in envoye && "\"l100\":8" in envoye && "\"fuel_lh\":4" in envoye && "\"fuel_l100_now\":8" in envoye)
    }

    @Test fun `an unreadable number of a trip is null`() {
        assertTrue(Charges.trajet(TRAJET.copy(fuelRateLh = Double.NaN, maxCoolantC = Double.POSITIVE_INFINITY)).contains("\"max_coolant\":null"))
    }

    @Test fun `faults json carries codes with descriptions, as obd2mqtt`() {
        assertEquals(
            "{\"mil\":true,\"codes\":[{\"code\":\"P0301\",\"description\":\"Ratés d'allumage cylindre 1\"}]" +
                ",\"pending\":[{\"code\":\"P0420\",\"description\":\"Efficacité du catalyseur sous le seuil (banc 1)\"}]" +
                ",\"incomplete_monitors\":[\"Catalyseur\"]" +
                ",\"monitors\":[{\"name\":\"Catalyseur\",\"complete\":false},{\"name\":\"Sonde lambda\",\"complete\":true}]" +
                ",\"ts\":42,\"last_clear\":{\"success\":true,\"message\":\"Défauts effacés\",\"ts\":40}}",
            Charges.defauts(DEFAUTS),
        )
    }

    @Test fun `readings embed the faults when known, an unknown light is null`() {
        assertTrue(texte(Charges.mesures(etat(0x0C to 800.0).copy(defauts = DEFAUTS), "Car", 1L)).contains(",\"diag\":{\"mil\":true"))
        assertFalse(texte(Charges.mesures(etat(0x0C to 800.0), "Car", 1L)).contains("diag"))
        assertTrue(Charges.defauts(DEFAUTS.copy(voyant = null)).startsWith("{\"mil\":null"))
    }

    @Test fun `the bounds of the site are applied before sending`() {
        val trop = (0 until 200).map { it to it.toDouble() } + (0x10000 to 1.0) + (0xFE to 2e7) + (0xFD to -2e7)
        val o = objet(Charges.mesures(etat(*trop.toTypedArray()), "  \u0007" + "é".repeat(60), 1L))
        val pids = o["pids"]!!.jsonObject
        assertEquals(96, pids.size)
        assertTrue(pids.keys.all { Regex("^[0-9A-F]{2,4}$").matches(it) })
        assertEquals("é".repeat(40), o["device"]!!.jsonPrimitive.content)
        assertEquals("Voiture", objet(Charges.mesures(etat(), " \n ", 1L))["device"]!!.jsonPrimitive.content)
    }

    @Test fun `badly formed codes do not leave, lists and texts are cut`() {
        val d = DEFAUTS.copy(
            codes = (0 until 60).map { CodeDefaut("P%04X".format(it), "x".repeat(300)) } + CodeDefaut("p0301", "minuscule") + CodeDefaut("P03011", "long"),
            moniteurs = (0 until 30).map { Moniteur("m".repeat(100) + it, false) },
            effacement = Effacement(false, "z".repeat(500), 1),
        )
        val o = Json.parseToJsonElement(Charges.defauts(d)).jsonObject
        assertEquals(40, o["codes"]!!.jsonArray.size)
        assertEquals(200, o["codes"]!!.jsonArray[0].jsonObject["description"]!!.jsonPrimitive.content.length)
        assertEquals(20, o["monitors"]!!.jsonArray.size)
        assertEquals(80, o["monitors"]!!.jsonArray[0].jsonObject["name"]!!.jsonPrimitive.content.length)
        assertEquals(200, o["last_clear"]!!.jsonObject["message"]!!.jsonPrimitive.content.length)
    }

    @Test fun `a body never passes 12 KB, descriptions are shortened first`() {
        val gros = DEFAUTS.copy(
            codes = (0 until 40).map { CodeDefaut("P%04X".format(it), "é".repeat(200)) },
            enAttente = (0 until 40).map { CodeDefaut("C%04X".format(it), "é".repeat(200)) },
            moniteurs = (0 until 20).map { Moniteur("ü".repeat(80), false) },
        )
        val corps = Charges.mesures(etat(*(0 until 96).map { it to 1234.5678 }.toTypedArray()).copy(defauts = gros, trajet = TRAJET), "Car", 1L)
        assertTrue(corps.size <= Charges.CORPS_MAX)
        val o = objet(corps)
        assertEquals(40, o["diag"]!!.jsonObject["codes"]!!.jsonArray.size)
        assertNotNull(o["trip"])
        val e = Elements.defauts(gros, "Car", 1_765_000_000_000)
        assertTrue(Charges.element(e).size <= Charges.CORPS_MAX)
        assertEquals(40, e.donnees["diag"]!!.jsonObject["pending"]!!.jsonArray.size)
    }

    @Test fun `a queue element has the envelope of the contract`() {
        val e = Elements.trajet(trajetFini(1_765_000_000_000), "Car", 1_765_000_100_000)!!
        val json = texte(Charges.element(e))
        assertTrue(Regex("^[0-9a-f]{32}$").matches(e.id))
        assertTrue(json.startsWith("{\"v\":1,\"id\":\"${e.id}\",\"kind\":\"trajet\",\"at\":1765000100000,\"heure_douteuse\":false,\"data\":{\"device\":\"Car\",\"trip\":{\"id\":1765000000000,\"active\":false,"))
        assertEquals(setOf("v", "id", "kind", "at", "heure_douteuse", "data"), objet(Charges.element(e)).keys)
        // Les nombres gardent leur forme (pas de « 5.0 » ni d'exposant).
        assertTrue(json.contains("\"distance_km\":5.23") && json.contains("\"max_rpm\":3100,"))
        assertEquals(e, Charges.lisElement(json))
    }

    @Test fun `a trip still running is not queued, the same trip gives the same id`() {
        assertNull(Elements.trajet(TRAJET, "Car", 1))
        assertEquals(Elements.trajet(trajetFini(5), "Car", 1)!!.id, Elements.trajet(trajetFini(5), "Car", 99)!!.id)
        assertNotEquals(Elements.trajet(trajetFini(5), "Car", 1)!!.id, Elements.trajet(trajetFini(6), "Car", 1)!!.id)
    }

    @Test fun `faults, erasing and gestures`() {
        val d = Elements.defauts(DEFAUTS, "Car", 1_765_000_000_000)
        assertEquals(Sorte.Defauts, d.sorte)
        assertEquals(setOf("device", "diag"), d.donnees.keys)
        // Avec un relevé : il part avec le compte rendu de l'effacement.
        val refus = OrdresObd.refus(1_765_000_000_000)
        val e = Elements.effacement(DEFAUTS, refus, "Car", 1_765_000_000_000)
        val clear = e.donnees["diag"]!!.jsonObject["last_clear"]!!.jsonObject
        assertEquals("false", clear["success"]!!.jsonPrimitive.content)
        assertEquals(1, e.donnees["diag"]!!.jsonObject["codes"]!!.jsonArray.size)
        assertEquals("effacement", objet(Charges.element(e))["kind"]!!.jsonPrimitive.content)
        // Sans relevé : aucun relevé vide n'est inventé (il dirait « 0 code »). Le site note l'effacement sans `diag`.
        val sans = Elements.effacement(null, refus, "Car", 1_765_000_000_000)
        assertEquals("""{"device":"Car"}""", sans.donnees.toString())
        assertEquals(Sorte.Effacement, sans.sorte)
        val enveloppe = objet(Charges.element(sans))
        assertEquals("effacement", enveloppe["kind"]!!.jsonPrimitive.content)
        assertEquals(setOf("device"), enveloppe["data"]!!.jsonObject.keys)
        // Le même effacement, relu ou non, garde son identifiant : le site ne le compte qu'une fois.
        assertEquals(e.id, sans.id)
        val g = Elements.geste(Geste.FiltreGasoil, 1_765_000_000_000)
        assertEquals("{\"geste\":\"filtre-gasoil\"}", g.donnees.toString())
        assertNotEquals(g.id, Elements.geste(Geste.FiltreGasoil, 1_765_000_000_000).id)
        assertEquals(listOf("plein", "vidange", "filtre-gasoil", "filtre-air", "distribution", "controle", "reprendre"), Geste.entries.map { it.mot })
    }

    @Test fun `a doubtful hour is marked`() {
        assertTrue(Heures.douteuse(1_000_000))
        assertFalse(Heures.douteuse(1_765_000_000_000))
        assertTrue(Heures.douteuse(1_765_000_000_000, heureDuSite = 1_765_003_600_000))
        assertFalse(Heures.douteuse(1_765_000_000_000, heureDuSite = 1_765_000_030_000))
        val g = Elements.geste(Geste.Plein, 946_684_800_000)
        assertTrue(g.heureDouteuse)
        assertTrue(texte(Charges.element(g)).contains("\"heure_douteuse\":true"))
    }

    @Test fun `a damaged kept element is not read`() {
        assertNull(Charges.lisElement("{"))
        assertNull(Charges.lisElement("""{"v":1,"id":"court","kind":"geste","at":1,"data":{}}"""))
        assertNull(Charges.lisElement("""{"v":1,"id":"${"a".repeat(32)}","kind":"autre","at":1,"data":{}}"""))
        assertNull(Charges.lisElement("""{"v":1,"id":"${"a".repeat(32)}","kind":"geste","at":"1","data":{}}"""))
        assertNull(Charges.lisElement("""{"v":1,"id":"${"a".repeat(32)}","kind":"geste","at":1,"data":[]}"""))
    }

    @Test fun `the obd order, erase or read again, nothing else`() {
        assertEquals(OrdreObd.Effacer, OrdresObd.lit("obd", "effacer"))
        assertEquals(OrdreObd.Relire, OrdresObd.lit("obd", "relire"))
        assertNull(OrdresObd.lit("obd", "Effacer"))
        assertNull(OrdresObd.lit("obd", null))
        assertNull(OrdresObd.lit("ecran", "effacer"))
        assertTrue(OrdresObd.moteurArrete(null) && OrdresObd.moteurArrete(0.0))
        assertFalse(OrdresObd.moteurArrete(780.0))
        assertFalse(OrdresObd.refus(5).reussi)
    }
}

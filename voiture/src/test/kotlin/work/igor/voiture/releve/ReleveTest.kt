package work.igor.voiture.releve

import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.voiture.CodeVu
import work.igor.commun.voiture.ReleveVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet

/** L'enregistreur du relevé et son envoi (croquis 245). Valeurs inventées. */
class ReleveTest {
    @get:Rule val dossier = TemporaryFolder()
    private val t0 = 1_790_000_000_000L
    private val horloge = object : Horloge {
        var mur = 0L; var passe = 0L
        override fun maintenant() = mur
        override fun ecoule() = passe
    }
    private fun avance(ms: Long) { horloge.mur += ms; horloge.passe += ms }
    private fun neuf() = EnregistreurReleve(dossier.root, horloge) { setOf(0x0C, 0x0D) }
    private fun trajet(id: Long) = Trajet(
        id = id, active = true, startMs = id, endMs = id, distanceKm = 1.0, drivingSeconds = 1.0, idleSeconds = 0.0, maxSpeedKmh = 1.0, maxRpm = 1.0, maxCoolantC = null, fuelLitres = 0.0,
        harshAccelerations = 0, harshBrakings = 0, overRevs = 0, coldOverRevs = 0, crankVoltage = null, zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null,
    )
    private fun mesures(vararg v: Pair<Int, Double>, a: Long = horloge.mur) = v.associate { (p, x) -> p to Mesure(p, x, a) }

    /** [s] secondes de lecture, regardées deux fois chacune. */
    private fun roule(e: EnregistreurReleve, s: Int, id: Long = t0) = repeat(s * 2) {
        e.seconde(trajet(id), null, mesures(0x0C to 1500.0 + it / 2, 0x0D to 50.0)); avance(500)
    }
    init { horloge.mur = t0 }

    @Test fun `une ligne par seconde, et le trajet rendu fait le releve`() {
        val e = neuf()
        roule(e, 30)
        assertTrue(e.enregistre)
        assertTrue(e.finis().isEmpty())
        assertTrue(e.seconde(null, t0, emptyMap()))
        val r = e.lit(t0)!!
        assertEquals(t0, r.debut); assertEquals(30, r.n)
        assertEquals(listOf("0C", "0D"), r.colonnes.keys.toList())
        assertEquals((0 until 30).map { 1500.0 + it }, r.colonnes["0C"])
        assertNotNull(ReleveVoiture.lit(r.gz()))
        assertFalse(e.enregistre)
    }

    @Test fun `seulement les valeurs fraiches, et les PID du releve`() {
        val e = neuf()
        e.seconde(trajet(t0), null, mesures(0x0C to 800.0, 0x05 to 80.0, 0x11 to 12.0, 0x100 to 14.2))
        val vieilles = mesures(0x0C to 800.0, 0x05 to 80.0)
        avance(10_000); e.seconde(trajet(t0), null, vieilles)
        avance(20_000); e.seconde(trajet(t0), null, vieilles)
        e.seconde(null, t0, emptyMap())
        val r = e.lit(t0)!!
        assertEquals(setOf("0C", "05", "100"), r.colonnes.keys)
        // La rapide ne vaut plus rien après 4 s, la lente après 25 s : rien n'est écrit à 30 s
        assertEquals(11, r.n)
        assertNull(r.colonnes["0C"]!![10]); assertEquals(80.0, r.colonnes["05"]!![10]!!, 0.0)
    }

    @Test fun `coupe sans prevenir, vide toutes les 10 s, la ligne abimee est otee et le trajet reprend`() {
        roule(neuf(), 25)
        val f = dossier.root.listFiles()!!.single()
        assertTrue(f.readLines().size >= 20)
        f.appendText("24;0C=17")
        avance(60_000)
        val e = neuf()
        roule(e, 5)
        e.seconde(null, t0, emptyMap())
        val r = e.lit(t0)!!
        assertEquals(90, r.n)
        assertEquals(1500.0, r.colonnes["0C"]!![0]!!, 0.0)
        assertNull(r.colonnes["0C"]!![60])
        assertEquals(1504.0, r.colonnes["0C"]!![89]!!, 0.0)
        assertFalse(f.exists())
    }

    @Test fun `un trajet trop court, que le suivi ne rend pas, s'efface`() {
        val e = neuf()
        roule(e, 12)
        assertFalse(e.seconde(null, t0 - 5_000_000, emptyMap()))
        assertTrue(dossier.root.listFiles()!!.isEmpty())
        // Rendu au lancement suivant (fermé par la coupure) : il se retrouve
        roule(e, 12, id = horloge.mur.also { horloge.mur = it })
        val id = dossier.root.listFiles()!!.single().name.substringBefore('.').toLong()
        assertTrue(neuf().seconde(null, id, emptyMap()))
        assertEquals(listOf(id), neuf().finis())
    }

    @Test fun `une horloge qui saute n'allonge pas le releve et ne le fait pas reculer`() {
        val e = neuf()
        roule(e, 10)
        horloge.mur += 40L * 24 * 3_600_000
        roule(e, 10)
        horloge.mur -= 80L * 24 * 3_600_000
        roule(e, 10)
        e.seconde(null, t0, emptyMap())
        val r = e.lit(t0)!!
        assertTrue("${r.n}", r.n in 28..31)
        assertEquals(1500.0, r.colonnes["0C"]!![0]!!, 0.0)
        assertNotNull(ReleveVoiture.lit(r.gz()))
    }

    @Test fun `une horloge figee compte par le temps ecoule`() {
        val e = neuf()
        repeat(20) { e.seconde(trajet(t0), null, mesures(0x0C to 900.0)); horloge.passe += 500 }
        e.seconde(null, t0, emptyMap())
        assertEquals(10, e.lit(t0)!!.n)
    }

    @Test fun `un trajet dont le debut n'a pas ete vu part de maintenant`() {
        horloge.mur = t0 + 3 * 3_600_000L
        val e = neuf()
        roule(e, 5)
        e.seconde(null, t0, emptyMap())
        val r = e.lit(t0)!!
        assertEquals(t0, r.id); assertEquals(t0 + 3 * 3_600_000L, r.debut); assertEquals(5, r.n)
    }

    private fun code(a: Long, c: String = "P0299", figee: Map<String, Double> = emptyMap()) = CodeVu(a, c, "Suralimentation insuffisante (turbo)", false, figee)

    @Test fun `un code, puis sa trame figee, une seule fois dans le releve, meme apres une coupure`() {
        val e = neuf()
        roule(e, 5)
        e.code(code(horloge.mur)); val a = horloge.mur
        assertTrue(e.connu("P0299"))
        val f = neuf().also { it.seconde(trajet(t0), null, mesures(0x0C to 900.0)) }
        assertTrue(f.connu("P0299"))
        avance(1_000); f.code(code(horloge.mur, figee = mapOf("0C" to 2310.0)))
        f.seconde(null, t0, emptyMap())
        val c = f.lit(t0)!!.codes.single()
        assertEquals(a, c.a); assertEquals(mapOf("0C" to 2310.0), c.figee); assertEquals("P0299", c.code)
    }

    @Test fun `un code lu juste avant le depart entre dans le releve, un ancien non`() {
        val e = neuf()
        e.code(code(horloge.mur, "P0401")); avance(EnregistreurReleve.AVANT_MS + 1)
        e.code(code(horloge.mur)); avance(3_000)
        roule(e, 3, id = horloge.mur)
        val id = dossier.root.listFiles()!!.single().name.substringBefore('.').toLong()
        e.seconde(null, id, emptyMap())
        assertEquals(listOf("P0299"), e.lit(id)!!.codes.map { it.code })
    }

    @Test fun `vingt releves au plus, oublier efface tout`() {
        for (i in 1L..25L) File(dossier.root, "$i.fini").writeText("R1;$i;$i\n0;0C=800\n")
        val e = neuf()
        e.seconde(null, null, emptyMap())
        assertEquals((6L..25L).toList(), e.finis())
        roule(e, 3)
        e.oublie()
        assertTrue(dossier.root.listFiles()!!.isEmpty())
    }

    @Test fun `un disque qui refuse ne leve rien`() {
        val f = File(dossier.root, "fichier").apply { writeText("x") }
        val e = EnregistreurReleve(f, horloge) { emptySet() }
        roule(e, 30)
        e.code(code(horloge.mur)); e.seconde(null, t0, emptyMap()); e.oublie()
        assertTrue(e.finis().isEmpty())
    }

    // ── L'envoi ──

    private class Site(var statut: Int = 200) {
        val corps = ArrayList<String>(); var coupe = false
        val porte = Porte { m, p, b ->
            assertEquals("POST /site/app/voiture/releves", "$m $p")
            if (coupe) throw IOException("hors ligne")
            corps += b!!.decodeToString(); Answer(statut, "{}")
        }
    }
    private fun pret(e: EnregistreurReleve, vararg ids: Long) = ids.forEach { File(dossier.root, "$it.fini").writeText("R1;$it;$it\n0;0C=800\n1;0C=810\n") }.also { e.finis() }

    @Test fun `l'envoi du contrat, puis le releve est efface`() = runTest {
        val e = neuf(); val s = Site()
        val envoi = EnvoiReleves(e, horloge) { "VF3ABC12345678901" }
        assertNull(envoi.envoie(s.porte))
        pret(e, t0, t0 + 10_000)
        assertNull(envoi.envoie(s.porte))
        val o = Json.parseToJsonElement(s.corps[0]).jsonObject
        assertEquals(setOf("v", "id", "gz"), o.keys)
        assertEquals("$t0", o["id"]!!.jsonPrimitive.content)
        val r = ReleveVoiture.lit(o["gz"]!!.jsonPrimitive.content)!!
        assertEquals(listOf(800.0, 810.0), r.colonnes["0C"]); assertEquals("VF3ABC12345678901", r.serie)
        assertEquals(2, s.corps.size); assertTrue(e.finis().isEmpty())
    }

    @Test fun `refuse pour sa forme, efface`() = runTest {
        val e = neuf(); pret(e, t0)
        assertNull(EnvoiReleves(e, horloge).envoie(Site(400).porte)); assertTrue(e.finis().isEmpty())
    }

    @Test fun `autoradio non reconnu, ou borne d'un site ancien, garde`() = runTest {
        for (st in listOf(403, 413)) {
            val e = neuf(); pret(e, t0, t0 + 10_000); val s = Site(st)
            assertEquals(EnvoiReleves.JOUR_MS, EnvoiReleves(e, horloge).envoie(s.porte))
            assertEquals("$st", 2, e.finis().size); assertEquals(1, s.corps.size)
            e.finis().forEach(e::efface)
        }
    }

    @Test fun `un site trop ancien, garde, une fois par demarrage`() = runTest {
        val e = neuf(); pret(e, t0); val s = Site(404); val envoi = EnvoiReleves(e, horloge)
        assertEquals(EnvoiReleves.JOUR_MS, envoi.envoie(s.porte))
        avance(3_600_000); assertTrue(envoi.envoie(s.porte)!! > 0)
        assertEquals(1, s.corps.size); assertEquals(1, e.finis().size)
        EnvoiReleves(e, horloge).envoie(s.porte); assertEquals(2, s.corps.size)
    }

    @Test fun `hors ligne ou site charge, le delai grandit et rien ne se perd`() = runTest {
        val e = neuf(); pret(e, t0); val s = Site().apply { coupe = true }; val envoi = EnvoiReleves(e, horloge)
        val delais = List(6) { envoi.envoie(s.porte)!! }
        assertEquals(delais.sorted(), delais); assertTrue(delais.first() < delais.last())
        // Le réseau revient : tout de suite
        s.coupe = false; s.statut = 429
        val d = envoi.envoie(s.porte)!!
        // Le site a dit d'attendre : le retour du réseau n'y change rien
        avance(1_000); assertEquals(d - 1_000, envoi.envoie(s.porte)); assertEquals(1, s.corps.size)
        avance(d); s.statut = 200
        assertNull(envoi.envoie(s.porte)); assertTrue(e.finis().isEmpty())
        // Non appairé : gardé
        pret(e, t0); assertNotNull(envoi.envoie(null)); assertEquals(1, e.finis().size)
    }

    @Test fun `un tres long trajet tient dans la borne du site`() {
        val h = java.util.Random(1)
        val r = ReleveVoiture(t0, t0, 43_200, EnregistreurReleve.PIDS.associate { "%02X".format(it) to List<Double?>(43_200) { Math.round(h.nextDouble() * 40_000) / 10.0 } })
        val c = EnvoiReleves.corps(r)
        assertTrue("${c.size}", c.size <= 512 * 1024)
    }
}

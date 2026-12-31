package work.igor.commun.voiture

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.GarePeage
import work.igor.commun.explorer.PointGeo

/** Croquis 244 ; lieux et sommes inventés. */
class PeagesTrajetTest {
    private val T0 = 1_790_000_000_000L
    /** Roule plein nord depuis [de] : [km] à [kmh], une position par seconde. Rend l'heure et la latitude finales. */
    private fun roule(p: PartGuidee, de: Double, t0: Long, km: Double, kmh: Double, chaque: (Long) -> Unit = {}): Pair<Long, Double> {
        val pas = kmh / 3.6; val n = (km * 1000 / pas).toInt()
        for (i in 1..n) { p.position(PointGeo(de + i * pas / 111_195, 2.0), t0 + i * 1000L); chaque(t0 + i * 1000L) }
        return t0 + n * 1000L to de + n * pas / 111_195
    }

    @Test fun `apres une barriere une seule demande, et le peage a l heure du passage`() {
        val p = PartGuidee(null); p.position(PointGeo(45.0, 2.0), T0)
        val d = ArrayList<SuiviPeages.Demande>()
        val note: (Long) -> Unit = { t -> p.suivi.demande(t)?.let { d += it; p.suivi.recoit(it, Peages.Reponse(6.3, listOf(GarePeage(6.3, PointGeo(45.18, 2.001), "Belle-Rive"), GarePeage(9.9, PointGeo(47.0, 2.0), "Ailleurs")))) } }
        var (t, lat) = roule(p, 45.0, T0, 20.0, 125.0, note)
        assertTrue(d.isEmpty())
        roule(p, lat, t, 0.4, 25.0, note).let { t = it.first; lat = it.second }
        roule(p, lat, t, 5.0, 125.0, note).let { t = it.first; lat = it.second }
        assertEquals(1, d.size)
        val x = p.peages.single()
        assertEquals("Belle-Rive", x.nom); assertEquals(6.3, x.eur, 0.0); assertFalse(x.paye)
        assertTrue(x.a in T0 + 560_000..T0 + 620_000)
        val part = p.termine(t, false)!!
        assertEquals(6.3, part.peagesEur!!, 0.0); assertEquals(1, part.peages.size); assertTrue(part.peagesADemander)
        assertTrue(part.json()!!.endsWith(",\"peages\":[{\"eur\":6.3,\"a\":${x.a},\"nom\":\"Belle-Rive\"}]}"))
    }

    @Test fun `en ville aucune demande, en flux libre une tous les 40 km, sans reponse elle revient`() {
        val ville = PartGuidee(null); ville.position(PointGeo(45.0, 2.0), T0)
        roule(ville, 45.0, T0, 30.0, 48.0) { assertNull(ville.suivi.demande(it)) }
        assertFalse(ville.suivi.reste)
        val p = PartGuidee(null); p.position(PointGeo(45.0, 2.0), T0)
        var n = 0
        roule(p, 45.0, T0, 90.0, 125.0) { t -> p.suivi.demande(t)?.let { n++; p.suivi.recoit(it, Peages.Reponse(0.0, emptyList())) } }
        assertEquals(2, n)
        val q = PartGuidee(null); q.position(PointGeo(45.0, 2.0), T0)
        var m = 0
        roule(q, 45.0, T0, 400.0, 125.0) { t -> q.suivi.demande(t)?.let { m++; q.suivi.recoit(it, null) } }
        assertEquals(SuiviPeages.DEMANDES_MAX, m)
    }

    @Test fun `la somme payee remplace l estimation, et survit a la reponse suivante`() {
        val l = listOf(Peage("Belle-Rive", 6.1, T0), Peage("Val-Songe", 12.4, T0 + 3_600_000))
        assertEquals(listOf(Peage("Belle-Rive", 6.3, T0, true), l[1]), Peages.avecPaiement(l, 6.3, T0 + 60_000))
        assertEquals(3, Peages.avecPaiement(l, 2.0, T0 + 60_000).size)
        val s = SuiviPeages()
        for (i in 0..60) s.position(PointGeo(45.0 + i * 0.008, 2.0), 30.0, 890.0, T0 + i * 30_000L)
        s.paye(6.3, T0 + 600_000)
        val d = s.demande(T0 + 1_800_000)!!
        assertTrue(s.recoit(d, Peages.Reponse(6.1, listOf(GarePeage(6.1, PointGeo(45.16, 2.0), "Belle-Rive")))))
        assertEquals(listOf(Peage("Belle-Rive", 6.3, T0 + 600_000, true)), s.peages)
    }

    private fun roulant() = SuiviPeages().also { s -> for (i in 0..60) s.position(PointGeo(45.0 + i * 0.008, 2.0), 30.0, 890.0, T0 + i * 30_000L) }
    private val gare = GarePeage(12.4, PointGeo(45.47, 2.0), "Val-Songe")

    @Test fun `paye pendant que la reponse est en route, un seul peage`() {
        val s = roulant(); val d = s.demande(T0 + 1_800_000)!!
        s.paye(12.4, T0 + 1_860_000)
        s.recoit(d, Peages.Reponse(12.4, listOf(gare)))
        assertEquals("Val-Songe", s.peages.single().nom); assertTrue(s.peages.single().paye)
        // La gare de l'itinéraire, dite après le paiement.
        val g = SuiviPeages(); g.paye(12.4, T0 + 5_000); g.gare(gare, T0)
        assertEquals(listOf(Peage("Val-Songe", 12.4, T0, true)), g.peages)
    }

    @Test fun `une somme sans gare ne part pas dans l estimation, le site la place lui-meme`() {
        val p = PartGuidee(null); p.position(PointGeo(45.0, 2.0), T0); roule(p, 45.0, T0, 10.0, 80.0)
        p.suivi.paye(12.4, T0 + 60_000)
        val x = p.termine(T0 + 450_000, false)!!
        assertEquals(12.4, x.peagesEur!!, 0.0)
        assertFalse(x.json()!!, "peages" in x.json()!!)
        val y = x.copy(peagesEur = 18.7, peages = x.peages + Peage("Belle-Rive", 6.3, T0, true)).json()!!
        assertTrue(y, "\"peagesEur\":6.3," in y && "12.4" !in y)
    }

    @Test fun `la fin du trajet donne la somme a la bonne gare, et un trajet repris redemande son peage`() {
        val part = PartTelephone("00000000-0000-4000-8000-000000000001", T0, T0 + 3_600_000, 111_000.0, listOf(PointGeo(45.0, 2.0), PointGeo(45.5, 2.0), PointGeo(46.0, 2.0)), peagesEur = 12.4, peages = listOf(Peage(null, 12.4, T0 + 3_000_000, true, seul = true)), peagesADemander = true)
        val c = Peages.complete(part, Peages.Reponse(18.5, listOf(GarePeage(6.1, PointGeo(45.2, 2.0), "Belle-Rive"), GarePeage(12.4, PointGeo(45.95, 2.0), "Val-Songe"))))
        assertEquals(listOf("Belle-Rive" to false, "Val-Songe" to true), c.peages.map { it.nom to it.paye }); assertEquals(18.5, c.peagesEur!!, 0.001)
        val p = PartGuidee(null); p.reprend(part); p.position(PointGeo(46.0, 2.0), T0 + 3_700_000); roule(p, 46.0, T0 + 3_700_000, 3.0, 45.0)
        assertTrue(p.termine(T0 + 4_000_000, false)!!.peagesADemander)
    }

    @Test fun `le premier kilometre et la fin du trajet ne partent pas`() {
        val l = List(101) { PointGeo(45.0 + it * 0.001, 2.0) }
        val route = Peages.sansLesBouts(l, finie = false); val tout = Peages.sansLesBouts(l, finie = true)
        assertTrue(route.first().lat >= 45.0089); assertEquals(l.last(), route.last()); assertTrue(tout.last().lat <= 45.0956)
        assertTrue(Peages.sansLesBouts(l.take(5), false).isEmpty())
    }

    @Test fun `un refus espace les envois`() {
        val r = Reessai(); assertTrue(r.prete(0)); r.echec(0, 502); assertFalse(r.prete(20_000)); assertTrue(r.prete(30_000))
        r.echec(30_000, null); assertFalse(r.prete(80_000)); assertTrue(r.prete(90_000))
        r.echec(90_000, 404); assertFalse(r.prete(3_000_000)); assertTrue(r.prete(3_690_000)); r.reussi(); assertTrue(r.prete(0))
    }

    @Test fun `avec guidage, la gare passee compte tout de suite`() {
        val p = PartGuidee("Val-Songe", 12.4, listOf(GarePeage(12.4, PointGeo(45.1, 2.0), "Val-Songe")))
        p.position(PointGeo(45.0, 2.0), T0)
        roule(p, 45.0, T0, 10.0, 125.0); assertTrue(p.peages.isEmpty())
        roule(p, 45.0 + 10_000 / 111_195.0, T0 + 288_000, 3.0, 125.0); assertEquals("Val-Songe", p.peages.single().nom)
    }

    @Test fun `la gare plus loin que la bretelle est demandee une seconde fois, et le trajet fini se complete`() {
        val p = PartGuidee(null); p.position(PointGeo(45.0, 2.0), T0)
        var n = 0
        val note: (Long) -> Unit = { t -> p.suivi.demande(t)?.let { n++; p.suivi.recoit(it, Peages.Reponse(0.0, emptyList())) } }
        var (t, lat) = roule(p, 45.0, T0, 20.0, 125.0, note)
        roule(p, lat, t, 12.0, 45.0, note).let { t = it.first; lat = it.second }
        assertEquals(2, n)
        val part = PartTelephone("00000000-0000-4000-8000-000000000001", T0, T0 + 3_600_000, 111_000.0, listOf(PointGeo(45.0, 2.0), PointGeo(45.5, 2.0), PointGeo(46.0, 2.0)), peagesEur = 6.3, peagesEstime = false, peages = listOf(Peage("Belle-Rive", 6.3, T0 + 5, true)))
        val r = Peages.Reponse(18.5, listOf(GarePeage(6.1, PointGeo(45.2, 2.0), "Belle-Rive"), GarePeage(12.4, PointGeo(45.95, 2.0), "Val-Songe")))
        val c = Peages.complete(part, r)
        assertEquals(18.7, c.peagesEur!!, 0.001); assertEquals(true, c.peagesEstime); assertEquals(listOf(true, false), c.peages.map { it.paye })
        assertEquals(part, Peages.complete(part, null)); assertEquals(part, Peages.complete(part, Peages.Reponse(0.0, emptyList())))
    }

    @Test fun `le titre d une gare`() {
        assertEquals("Péage de Val-Songe", Peages.titre("Val-Songe")); assertEquals("Péage des Ormes", Peages.titre("Les Ormes"))
        assertEquals("Péage d'Orbelune", Peages.titre("Orbelune")); assertEquals("Péage", Peages.titre(null)); assertEquals("Péage du Tilleul", Peages.titre("Péage du Tilleul"))
    }

    @Test fun `la notification du badge, au moindre doute rien`() {
        fun lit(titre: String, texte: String, app: String = "Ulys", paquet: String = "x.y") = PaiementPeage.lit(paquet, app, titre, texte)
        assertEquals(12.4, lit("Passage au péage", "Val-Songe : 12,40 €")!!, 0.0)
        assertEquals(6.3, lit("Bonne route", "Vous avez payé 6.30 EUR à Belle-Rive", "Autre", "com.sii.asf")!!, 0.0)
        assertNull(lit("Votre facture", "63,50 € seront prélevés"))
        assertNull(lit("Passage", "12,40 € · déjà 61,20 € ce trajet"))
        assertNull(lit("Passage", "12,40 €", "Messages"))
        assertNull(lit("Passage", "12,40 €", "Ulysse")); assertNull(lit("Ulys", "L'assistance à 2 € par mois sur tous vos trajets")); assertNull(lit("Ulys", "Le café à 2 €")); assertNull(lit("Parking", "4,50 €")); assertNull(lit("Passage", "Bonne route")); assertNull(lit("Passage", "1 240,00 €"))
    }

    @Test fun `les reponses du site et d igor-geo`() = runBlocking {
        assertNull(Peages.lit(Json.parseToJsonElement("""{"enabled":true,"ok":false}""") as JsonObject))
        assertEquals(1, Peages.lit(Json.parseToJsonElement("""{"ok":true,"eur":6.3,"gares":[{"eur":6.3,"lat":46.2,"lon":2,"nom":"Belle-Rive"},{"eur":"x"}]}""") as JsonObject)!!.gares.size)
        val vus = ArrayList<String>()
        fun site(status: Int, corps: String) = ClientDepenses(object : Porte { override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { vus += "$method $path ${body?.decodeToString()}"; return Answer(status, corps) } })
        assertEquals(listOf(MoisDepenses("2026-12", 61.2, 127.22)), site(200, """{"ok":true,"mois":[{"mois":"2026-12","peagesEur":61.2,"carburantEur":127.22}]}""").mois())
        assertNull(site(404, "").mois())
        assertEquals(CoutTrajet(listOf(Peage("Belle-Rive", 6.3, 5, true)), 1.6), site(200, """{"trajet":{"debut":1,"peages":[{"nom":"Belle-Rive","eur":6.3,"a":5,"paye":true}]},"prixLitre":1.6}""").cout())
        assertEquals(200, site(200, "").donne(1, listOf(Peage(null, 6.3, 5))))
        assertEquals("""POST /site/app/voiture/cout {"v":1,"debut":1,"peages":[{"eur":6.3,"a":5,"paye":false}]}""", vus.last())
        assertFalse(site(502, "").paye(PaiementAuBadge("a".repeat(32), 6.3, 5)))
        assertEquals("""POST /site/app/voiture/peages {"v":1,"id":"${"a".repeat(32)}","eur":6.30,"a":5}""", vus.last())
    }

    @Test fun `un site d avant recoit la part sans le detail`() = runBlocking {
        val corps = ArrayList<String>()
        val c = ClientTrajets(object : Porte { override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { corps += body!!.decodeToString(); return if (corps.size == 1) Answer(400, """{"ok":false,"error":"requête refusée"}""") else Answer(200, """{"ok":true}""") } })
        val part = PartTelephone("00000000-0000-4000-8000-000000000001", 0, 600_000, 12_000.0, listOf(PointGeo(45.0, 4.0), PointGeo(45.1, 4.1)), peagesEur = 6.3, peagesEstime = true, peages = listOf(Peage("Belle-Rive", 6.3, 5)))
        assertEquals(Envoi.Fait, c.envoie(part)); assertEquals(2, corps.size)
        assertFalse("peages\"" in corps[1]); assertNotNull(Json.parseToJsonElement(corps[1]))
        assertTrue("peagesEur" in corps[1])
    }
}

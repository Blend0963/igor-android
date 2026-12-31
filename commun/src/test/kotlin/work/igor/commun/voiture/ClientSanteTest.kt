package work.igor.commun.voiture

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

class ClientSanteTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val t = ZonedDateTime.of(2026, 12, 28, 16, 36, 0, 0, zone).toInstant().toEpochMilli()
    private val appels = mutableListOf<Triple<String, String, String?>>()
    private fun client(statut: Int, corps: String = "") = ClientSante(object : Porte {
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { appels += Triple(method, path, body?.decodeToString()); return Answer(statut, corps) }
    })
    private val part = ReleveVoiture(t, t, 3, mapOf("0D" to listOf(0.0, 3.0, null)))
    private val corpsReleve get() = """{"ok":true,"debut":$t,"fin":${t + 8_040_000},"eco":86.2,"freinages":1,"ralentiMin":4,"creux":10.4,"resume":{"montee":9,"eauMax":93,"charge":14.1,"turboMax":1.32,"turboRegime":2412,"airMax":null,"fap":110},
        "conso":{"km":212,"brute":6.4,"corrigee":5.9},"codes":[{"a":${t + 5},"code":"P0299","description":"Pression trop basse","attente":false,"figee":{"0C":2310}},{"code":"<x>"}],"moments":[{"id":"ab-1","a":$t,"texte":"vibre en accélérant"},{"id":"../x","a":$t,"texte":"non"}],"parts":["${part.gz()}","illisible"]}"""

    @Test fun releveLu() = runTest {
        val r = client(200, corpsReleve).releve("v-12")!!
        assertEquals(Triple("GET", "/site/app/voiture/releves/v-12", null), appels.single())
        assertEquals(1, r.parts.size); assertEquals(1, r.codes.size); assertEquals(listOf("ab-1"), r.moments.map { it.id })
        assertNull(r.resume!!.airMax); assertEquals(5.9, r.conso!!.corrigee, 1e-9)
        client(200, corpsReleve).releve("v-12", courbes = false)
        assertEquals("/site/app/voiture/releves/v-12?courbes=0", appels.last().second)
        assertEquals(listOf("Conduite", "Eau", "Batterie", "Turbo", "Filtre à particules"), MotsSante.lignes(r).map { it.nom })
        assertEquals(LigneVoiture("conduite", "Conduite", "1 freinage brusque · 4 min au ralenti", "éco 86", Ton.BON), MotsSante.lignes(r)[0])
        assertEquals("1 h 50 à plus de 60 km/h, moteur chaud", MotsSante.lignes(r)[4].detail)
        assertEquals("au plus haut, vers 2\u202f400 tr/min", MotsSante.lignes(r)[3].detail)
    }

    @Test fun `un site plus ancien ou un trajet sans releve ne montre rien, un vrai refus se dit`() = runTest {
        assertNull(client(404).releve("t-1")); assertNull(client(404).sante()); assertFalse(client(404).effaceMoment("m1"))
        assertNull(client(200).releve("../autre")); assertEquals(3, appels.size)
        for (c in listOf(client(503), client(200, "[]"), client(200, "{\"ok\":false}"))) assertTrue(runCatching { c.sante() }.exceptionOrNull() is SiteException)
    }

    @Test fun `des champs absents laissent des lignes absentes`() = runTest {
        val r = client(200, """{"ok":true,"debut":$t,"resume":null,"conso":null}""").releve("t-1")!!
        assertEquals(emptyList<LigneVoiture>(), MotsSante.lignes(r)); assertNull(r.conso)
        val s = client(200, """{"ok":true,"a":$t}""").sante()!!
        assertEquals(0, s.trajets); assertNull(s.diag); assertEquals("Encore peu de trajets", MotsSante.tete(s).nom)
        assertEquals(emptyList<LigneVoiture>(), MotsSante.avantControle(s, zone))
    }

    @Test fun etalonnage() = runTest {
        assertEquals(0.92, client(200, """{"ok":true,"correction":{"valeur":0.92,"source":"voiture"}}""").etalonne("v-12", 5.9)!!, 1e-9)
        assertEquals(Triple("POST", "/site/app/voiture/etalonnage", """{"v":1,"trajet":"v-12","l100":5.90}"""), appels.single())
        assertEquals(0.92, client(200, """{"ok":true,"correction":0.92}""").etalonne("v-12", 5.9)!!, 1e-9)
        assertEquals("Trajet trop court : 10 km au moins", runCatching { client(400, """{"ok":false,"error":"trajet trop court"}""").etalonne("v-12", 5.9) }.exceptionOrNull()!!.message)
        val avant = appels.size
        for (faux in listOf(1.9, 30.1, Double.NaN)) assertNotNull(runCatching { client(200).etalonne("v-12", faux) }.exceptionOrNull())
        assertEquals(avant, appels.size)
        assertTrue(client(200).effaceMoment("ab-1")); assertEquals(Triple("DELETE", "/site/app/voiture/moments/ab-1", null), appels.last())
    }

    @Test fun santeLueEtDite() = runTest {
        val oct = ZonedDateTime.of(2026, 10, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val s = client(200, """{"ok":true,"a":$t,"trajets":47,"depuis":${t - 92 * 86_400_000L},"km":214380,"vehicule":"Peugeot 407 2.2 HDi","serie":"trop court",
            "tendances":[{"cle":"air","etat":"peu","ecart":null,"reference":null,"valeurs":[{"a":2,"v":118},{"a":1,"v":117}]},{"cle":"inconnue","etat":"stable","valeurs":[{"a":1,"v":1}]},{"cle":"demarrage","etat":"surveiller","ecart":-0.8,"reference":$oct,"valeurs":[{"a":1,"v":9.6}]}],
            "diag":{"a":$t,"voyant":false,"codes":[{"code":"P0299","description":"Pression trop basse","attente":true}],"controles":[{"nom":"Filtre à particules","pret":false},{"nom":"EGR / distribution variable","pret":true}]},
            "efface":${t - 3 * 86_400_000L},"codes":[{"a":${t - 9},"code":"P0299","description":"x","attente":true,"trajet":"v-12"}],"moments":[],"echeances":[{"nom":"Contrôle technique","reste_km":null,"reste_jours":45,"etat":"ok"}],"correction":{"valeur":0.93,"source":"pleins"}}""").sante()!!
        assertNull(s.serie); assertEquals("v-12", s.codes.single().trajet)
        assertEquals(listOf("demarrage", "air"), s.tendances.map { it.cle }); assertEquals(118.0, s.tendances[1].valeurs.last().v, 0.0)
        assertEquals("0,8\u00a0V de moins qu'en octobre", MotsSante.ecart(s.tendances[0], t, zone)); assertEquals("encore peu de trajets", MotsSante.ecart(s.tendances[1], t, zone))
        assertEquals(listOf("P0299 · Pression trop basse", "Batterie, plus faible au démarrage"), MotsSante.points(s))
        assertEquals("2 points à surveiller", MotsSante.tete(s).nom); assertEquals("47 trajets · 3 mois", MotsSante.etendue(s, zone))
        val l = MotsSante.avantControle(s, zone)
        assertEquals(listOf("éteint", "aucun", "1", "1 prêt sur 2", ""), l.map { it.valeur })
        assertEquals("Incomplet : filtre à particules\nCodes effacés le 25 déc.", l[3].detail); assertEquals("dans 45 jours", l[4].detail)
        assertNull(MotsSante.effacement(s.copy(efface = t - 90 * 86_400_000L), zone))
    }

    @Test fun `une tension basse sans derive se dit basse`() {
        fun d(cle: String, ecart: Double, v: Double) = Tendance(cle, EtatTendance.SURVEILLER, ecart, t, listOf(PointTendance(t, v)))
        assertEquals("basse", MotsSante.ecart(d("demarrage", 0.2, 9.4), t, zone)); assertEquals("élevée", MotsSante.ecart(d("charge", 0.0, 15.2), t, zone)); assertEquals("basse", MotsSante.ecart(d("charge", 0.0, 13.0), t, zone))
        assertEquals("0,9\u00a0V de plus qu'en décembre", MotsSante.ecart(d("charge", 0.9, 15.2), t, zone)); assertEquals("0,5\u00a0V de moins qu'en décembre", MotsSante.ecart(d("charge", -0.5, 14.1), t, zone))
    }

    @Test fun nombres() {
        assertEquals("214\u202f380", MotsSante.nombre(214_380.0)); assertEquals("-1\u202f234,5", MotsSante.nombre(-1234.5, 1)); assertEquals("0", MotsSante.nombre(-0.2)); assertEquals("100", MotsSante.nombre(100.0))
        assertEquals("dépassé de 300 km", MotsSante.reste(EcheanceVoiture("x", -300.0, 40.0, "depasse"))); assertEquals("dans 4\u202f200 km ou 1 jour", MotsSante.reste(EcheanceVoiture("x", 4200.0, 1.0, "ok")))
    }
}

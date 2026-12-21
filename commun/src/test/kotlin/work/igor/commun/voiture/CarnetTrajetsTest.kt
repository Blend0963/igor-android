package work.igor.commun.voiture

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.coeur.ClientApisIgor
import work.igor.commun.coeur.OuApi
import work.igor.commun.explorer.PointGeo

private class PorteNotee(val reponse: (String, String) -> Answer) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        return reponse(method, path)
    }
}

class CarnetTrajetsTest {
    private val id = "0f8fad5b-d9cb-469f-a165-70867728950e"
    private val trace = listOf(PointGeo(48.123456, 2.1), PointGeo(48.2, 2.2))

    @Test fun partBornee() {
        val j = PartTelephone(id, 1_000, 61_000, 12_345.67, trace, "Maison", "Bureau", 8.4, true, 12.0).json()!!
        assertTrue(j.startsWith("{\"v\":1,\"id\":\"$id\",\"debut\":1000,\"fin\":61000,\"distanceM\":12345.7,\"trace\":[[48.12346,2.1],[48.2,2.2]]"))
        assertTrue(j.contains("\"depart\":\"Maison\"") && j.contains("\"peagesEur\":8.4") && j.contains("\"peagesEstime\":true") && j.contains("\"carburantEur\":12"))
        assertNull(PartTelephone("pas-un-uuid", 0, 1, 1.0, trace).json())
        assertNull(PartTelephone(id, 0, 3 * 86_400_000L, 1.0, trace).json())
        assertNull(PartTelephone(id, 0, 1, 1.0, trace.take(1)).json())
        // montant hors bornes : retiré, pas refusé ; tracé trop long : échantillonné à 2 000
        val long = PartTelephone(id, 0, 1, 1.0, List(5_000) { PointGeo(48.0 + it * 1e-4, 2.0) }, peagesEur = 5_000.0, peagesEstime = true).json()!!
        assertFalse(long.contains("peages"))
        assertEquals(2_000, Regex("\\[\\d").findAll(long).count())
    }

    @Test fun pleinBorne() {
        val pid = "0123456789abcdef0123456789abcdef"
        assertEquals("{\"v\":1,\"id\":\"$pid\",\"litres\":42.57,\"prix_litre\":1.849,\"km\":123456}", PleinTelephone(pid, 42.57, 1.849, 123_456).json())
        assertEquals("{\"v\":1,\"id\":\"$pid\",\"litres\":40.00,\"km\":0}", PleinTelephone(pid, 40.0, null, 0).json())
        assertNull(PleinTelephone(pid, 0.05, null, 1).json())
        assertNull(PleinTelephone(pid, 40.0, 5.0, 1).json())
        assertNull(PleinTelephone("court", 40.0, null, 1).json())
        assertTrue(PleinTelephone.ID.matches(PleinTelephone.nouvelId()))
    }

    @Test fun lectures() {
        val p = LecturesTrajets.page("""{"trajets":[{"id":"$id","debut":1,"fin":2,"km":312.4,"depart":"A","arrivee":"B","peagesEur":24.6,"peagesEstime":false,"litres":null,"carburantEur":29,"eco":null,"trace":true},{"id":"../x","debut":1,"fin":2}],"suite":1}""")!!
        assertEquals(1, p.trajets.size)
        assertEquals(53.6, p.trajets[0].totalEur!!, 1e-9)
        assertEquals(1L, p.suite)
        val d = LecturesTrajets.detail("""{"trajet":{"id":"v-ab","debut":1,"fin":2,"km":3,"trace":false,"points":[[48,2],[95,2],[48.1,2.1]]}}""")!!
        assertEquals(2, d.points.size)
        assertNull(d.trajet.totalEur)
    }

    @Test fun envois() = runTest {
        var statut = Answer(200, """{"ok":true,"deja":false}""")
        val porte = PorteNotee { _, _ -> statut }
        val c = ClientTrajets(porte)
        assertEquals(Envoi.Fait, c.envoie(PartTelephone(id, 0, 1, 1.0, trace)))
        assertEquals("/site/app/voiture/trajets", porte.appels.last().second)
        statut = Answer(400, """{"ok":false,"error":"non réglé"}""")
        assertTrue(c.plein(PleinTelephone(PleinTelephone.nouvelId(), 40.0, null, 1)) is Envoi.Refuse)
        assertEquals("/site/app/voiture/plein", porte.appels.last().second)
        statut = Answer(502, """{"ok":false,"error":"maison injoignable"}""")
        assertTrue(c.plein(PleinTelephone(PleinTelephone.nouvelId(), 40.0, null, 1)) is Envoi.Plustard)
        // un identifiant hors forme ne part jamais dans l'adresse
        val n = porte.appels.size
        assertNull(c.detail("../../x"))
        assertFalse(c.efface("A B"))
        assertEquals(n, porte.appels.size)
        statut = Answer(404, "{}")
        assertNull(c.detail("v-ab"))
    }

    @Test fun apis() = runTest {
        val corps = """{"v":1,"apis":[{"id":"mistral","nom":"Mistral","ou":"reglages","present":true,"fonctions":[{"nom":"Voix d'Igor","active":true}],"essai":{"ok":true,"ms":120,"detail":"répond","a":5}},{"id":"here","nom":"HERE","ou":"carte","present":false,"fonctions":[],"essai":null},{"id":"x","ou":"ailleurs"}]}"""
        val porte = PorteNotee { _, _ -> Answer(200, corps) }
        val l = ClientApisIgor(porte).essayer()
        assertEquals(listOf("mistral", "here"), l.map { it.id })
        assertEquals(OuApi.Carte, l[1].ou)
        assertEquals(120, l[0].essai!!.ms)
        assertEquals(Triple("POST", "/site/app/api/essai", "{}"), porte.appels.last())
    }

    @Test fun ficheDuTrajetFini() {
        val min = 60_000L
        fun t(id: String, fin: Long) = TrajetVu(id, fin - 30 * min, fin, 20.0, null, null, null, false, null, null, null, false)
        val maintenant = 1_000 * min
        // Le plus récent fini dans les 20 min avant « Fin de trajet » ; un vieux trajet n'est jamais pris pour lui.
        assertEquals("b", ficheFinie(listOf(t("b", maintenant - 3 * min), t("a", maintenant - 60 * min)), maintenant)?.id)
        assertNull(ficheFinie(listOf(t("a", maintenant - 60 * min)), maintenant))
        assertNull(ficheFinie(emptyList(), maintenant))
        assertEquals("c", ficheFinie(listOf(t("c", maintenant + min)), maintenant)?.id)
    }
}

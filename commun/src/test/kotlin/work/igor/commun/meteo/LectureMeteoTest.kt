package work.igor.commun.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** La réponse de `GET /site/app/meteo` (conception météo et widgets, § 4.2), lue strictement et défensivement. */
class LectureMeteoTest {
    private val complete = """
        {"v":1,"lieu":{"id":"maison","nom":"Maison"},"t":1765465200000,"departement":"92","inconnu":{"x":1},
         "maintenant":{"temp":8.4,"ressentie":5.1,"code":61,"jour":true,"humidite":82,"ventKmh":24,"rafalesKmh":60,"ventDir":250,"pression":1008,"uv":1,"visibiliteM":9000,"autre":3},
         "pluie15":[{"t":1765465200000,"mm":0.6},{"t":1765466100000,"mm":0.4}],
         "heures":[{"t":1765468800000,"temp":8,"code":61,"jour":true,"pluieProba":70,"pluieMm":0.8}],
         "jours":[{"date":"2026-12-11","min":3,"max":11,"code":61,"pluieProba":80,"pluieMm":4.2,"uvMax":1.5,"rafalesMax":62,"lever":1765438320000,"coucher":1765468380000}],
         "air":{"indice":2,"aqi":31,"pm25":8,"pm10":14,"o3":40,"no2":12,"dominant":"pm10"},
         "pollens":[{"nom":"aulne","niveau":1,"grains":4},{"nom":"graminees","niveau":0,"grains":0}],
         "vigilance":{"couleur":"orange","risques":[{"nom":"vent violent","couleur":"orange"},{"nom":"pluie-inondation","couleur":"jaune"}],"fin":1765517400000,"source":"ha"},
         "sources":["Météo-France (AROME, ARPEGE) par Open-Meteo","CAMS par Open-Meteo"]}
    """.trimIndent()

    @Test fun `une reponse complete est lue champ par champ, les cles inconnues ignorees`() {
        val m = LectureMeteo.lis(complete)!!
        assertEquals(LieuMeteo("maison", "Maison"), m.lieu)
        assertEquals(1765465200000, m.t)
        assertEquals("92", m.departement)
        assertEquals(8.4, m.maintenant.temp!!, 0.0)
        assertEquals(61, m.maintenant.code)
        assertEquals(true, m.maintenant.jour)
        assertEquals(1008.0, m.maintenant.pression!!, 0.0)
        assertEquals(2, m.pluie15.size)
        assertEquals(70, m.heures.single().pluieProba)
        val j = m.jours.single()
        assertEquals(LocalDate.of(2026, 12, 11), j.date)
        assertEquals(1765438320000, j.lever)
        assertEquals(2, m.air!!.indice)
        assertEquals("pm10", m.air!!.dominant)
        assertEquals(listOf("aulne", "graminees"), m.pollens!!.map { it.nom })
        val v = m.vigilance!!
        assertEquals(CouleurVigilance.ORANGE, v.couleur)
        assertEquals(CouleurVigilance.JAUNE, v.risques[1].couleur)
        assertEquals("ha", v.source)
        assertEquals(2, m.sources.size)
        assertFalse(m.procheMaison)
    }

    @Test fun `procheMaison est lu s il est un vrai booleen, faux sinon`() {
        assertTrue(LectureMeteo.lis(complete.replace("\"v\":1,", "\"v\":1,\"procheMaison\":true,"))!!.procheMaison)
        assertFalse(LectureMeteo.lis(complete.replace("\"v\":1,", "\"v\":1,\"procheMaison\":\"true\","))!!.procheMaison)
    }

    @Test fun `sans version 1, sans lieu, sans instant ou sans maintenant, rien n est lu`() {
        assertNull(LectureMeteo.lis(complete.replace("\"v\":1", "\"v\":2")))
        assertNull(LectureMeteo.lis(complete.replace("\"lieu\":{\"id\":\"maison\",\"nom\":\"Maison\"},", "")))
        assertNull(LectureMeteo.lis(complete.replace("\"id\":\"maison\"", "\"id\":\"../x\"")))
        assertNull(LectureMeteo.lis(complete.replace("\"t\":1765465200000,\"departement\"", "\"departement\"")))
        assertNull(LectureMeteo.lis("""{"v":1,"lieu":{"id":"ici","nom":"Ici"},"t":1}"""))
        assertNull(LectureMeteo.lis("pas du json"))
        assertNull(LectureMeteo.lis("[1,2]"))
        assertNull(LectureMeteo.lis("x".repeat(LectureMeteo.MAX_OCTETS + 1)))
    }

    @Test fun `les valeurs hors bornes deviennent nulles, sans perdre le reste`() {
        val m = LectureMeteo.lis(complete.replace("\"temp\":8.4", "\"temp\":900").replace("\"humidite\":82", "\"humidite\":-4")
            .replace("\"code\":61,\"jour\":true,\"humidite\"", "\"code\":\"61\",\"jour\":true,\"humidite\"").replace("\"ventDir\":250", "\"ventDir\":1e9"))!!
        assertNull(m.maintenant.temp)
        assertNull(m.maintenant.humidite)
        assertNull(m.maintenant.code)
        assertNull(m.maintenant.ventDir)
        assertEquals(5.1, m.maintenant.ressentie!!, 0.0)
    }

    @Test fun `un element de liste illisible est ecarte, les autres restent`() {
        val m = LectureMeteo.lis(complete
            .replace("{\"t\":1765466100000,\"mm\":0.4}", "{\"t\":\"x\",\"mm\":0.4}")
            .replace("\"niveau\":1,\"grains\":4", "\"niveau\":9,\"grains\":4")
            .replace("{\"nom\":\"pluie-inondation\",\"couleur\":\"jaune\"}", "{\"nom\":\"pluie-inondation\",\"couleur\":\"violette\"}"))!!
        assertEquals(1, m.pluie15.size)
        assertEquals(listOf("graminees"), m.pollens!!.map { it.nom })
        assertEquals(1, m.vigilance!!.risques.size)
    }

    @Test fun `les listes sont plafonnees comme le contrat`() {
        val p = (0 until 30).joinToString(",") { """{"t":${1765465200000 + it * 900_000L},"mm":0.1}""" }
        val h = (0 until 60).joinToString(",") { """{"t":${1765465200000 + it * 3_600_000L},"temp":5,"code":3,"jour":true,"pluieProba":10,"pluieMm":0}""" }
        val j = (1..20).joinToString(",") { """{"date":"2026-12-${"%02d".format(it)}","min":1,"max":5,"code":3}""" }
        val s = (0 until 30).joinToString(",") { "\"source $it\"" }
        val m = LectureMeteo.lis(complete.replace(Regex("\"pluie15\":\\[[^]]*]"), "\"pluie15\":[$p]")
            .replace(Regex("\"heures\":\\[[^]]*]"), "\"heures\":[$h]").replace(Regex("\"jours\":\\[[^]]*]"), "\"jours\":[$j]")
            .replace(Regex("\"sources\":\\[[^]]*]"), "\"sources\":[$s]"))!!
        assertEquals(8, m.pluie15.size)
        assertEquals(24, m.heures.size)
        assertEquals(10, m.jours.size)
        assertEquals(LectureMeteo.SOURCES_MAX, m.sources.size)
    }

    @Test fun `air, pollens et vigilance nuls ou illisibles valent null, la reponse reste lue`() {
        val m = LectureMeteo.lis(complete.replace(Regex("\"air\":\\{[^}]*}"), "\"air\":null")
            .replace(Regex("\"vigilance\":\\{.*?\"source\":\"ha\"}"), "\"vigilance\":{\"couleur\":\"mauve\"}")
            .replace(Regex("\"pollens\":\\[[^]]*]"), "\"pollens\":\"beaucoup\""))!!
        assertNull(m.air)
        assertNull(m.vigilance)
        assertNull(m.pollens)
        assertNotNull(m.maintenant.temp)
        assertNull(LectureMeteo.lis(complete.replace("\"indice\":2", "\"indice\":7"))!!.air)
    }

    @Test fun `les textes sont bornes et nettoyes`() {
        val m = LectureMeteo.lis(complete.replace("\"nom\":\"Maison\"", "\"nom\":\"Mai\\nson${"x".repeat(200)}\"").replace("\"departement\":\"92\"", "\"departement\":\"<script>\""))!!
        assertFalse(m.lieu.nom.contains('\n'))
        assertTrue(m.lieu.nom.length <= LectureMeteo.NOM_MAX)
        assertNull(m.departement)
    }

    @Test fun `la liste des lieux et la recherche sont lues, bornees`() {
        val l = LectureMeteo.lieux("""{"lieux":[{"id":"0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f","nom":"Bureau"},{"id":"maison","nom":"x"},{"id":"0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e20"}]}""")!!
        assertEquals(listOf(LieuMeteo("0b6b5a4e-12f3-4c7d-9a1e-3f2b8c9d0e1f", "Bureau")), l)
        val r = LectureMeteo.trouves("""{"ok":true,"lieux":[{"nom":"Lyon","detail":"Auvergne-Rhône-Alpes, France","lat":45.76,"lon":4.83},{"nom":"Nulle part","lat":95,"lon":0}]}""")!!
        assertEquals(listOf(LieuTrouve("Lyon", "Auvergne-Rhône-Alpes, France", 45.76, 4.83)), r)
        assertNull(LectureMeteo.lieux("""{"autre":[]}"""))
    }

    @Test fun `les caracteres invisibles, bidi et C1 sont retires des textes`() {
        assertEquals("Maison", LectureMeteo.propre("Mai\u200Bson\u202E", 60))
        assertEquals("a b", LectureMeteo.propre("a\u0085b\u2066", 60))
        val m = Moments.lis("""{"v":1,"a":1,"liste":[{"id":"x","niveau":"savoir","sujet":"maison","phrase":"Porte\u202e ouverte\u200d.","mot":null,"source":"S\u0091","depuis":1,"actions":[]}]}""")!!.liste.single()
        assertEquals("Porte ouverte.", m.phrase)
        assertEquals("S", m.source)
    }
}

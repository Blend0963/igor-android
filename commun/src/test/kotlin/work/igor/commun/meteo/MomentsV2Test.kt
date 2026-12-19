package work.igor.commun.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le paquet `moment` v2 (conception « widget vivant v2 », contrat figé) : la météo du téléphone et les cases. */
class MomentsV2Test {
    private val moment = """{"id":"m1","niveau":"journee","sujet":"journee","phrase":"Bonjour. 4° et pluie vers 13 h.","mot":"pluie vers 13 h","source":"","depuis":1765435000000,"actions":[]}"""
    private val meteo = """{"t":4.2,"condition":"Couvert","lieu":"maison","heures":[{"h":7,"t":4,"pluie":0},{"h":8,"t":4.5,"pluie":0.2},{"h":13,"t":7,"pluie":1.6}],
        "vent":18,"vigilance":{"couleur":"orange","texte":"Vigilance orange vent · maison · 18 h → 6 h"}}"""
    private val rdv = """{"id":"rdv","type":"rdv","ton":"calme","titre":"10:30","texte":"Prochain rendez-vous","large":false,"apparu":1765435000000,"ouvre":"agenda"}"""
    private val jauge = """{"id":"homelab","type":"jauge","ton":"alerte","titre":"Homelab 84 °C","texte":"Normal 55 °C · ventilateur à fond","large":true,"apparu":1765435100000,"ouvre":"tableau/homelab",
        "jauge":{"valeur":84,"normal":55,"unite":"°C","min":20,"max":100,"courbe":[55,56,58,60,64,70,74,78,80,82,83,84]}}"""
    private val media = """{"id":"tv","type":"media","ton":"loisirs","titre":"Les Carnets du large","texte":"Salon · épisode 4 · encore 25 min","large":true,"apparu":1765435200000,"ouvre":null,"avancement":0.62}"""
    private val piles = """{"id":"piles","type":"piles","ton":"savoir","titre":"15 %","texte":"Pile capteur cave","large":false,"apparu":1765435300000,"ouvre":"tableau/maison"}"""

    private fun paquet(m: String = meteo, vararg cases: String) =
        """{"v":2,"a":1765435400000,"liste":[$moment],"meteo":$m,"cases":[${cases.joinToString(",")}],"inconnu":true}"""

    @Test fun `un paquet v2 est lu avec sa meteo et ses cases dans l ordre du site`() {
        val l = Moments.lis(paquet(meteo, rdv, jauge, piles))!!
        assertEquals(2, l.v)
        assertEquals(listOf("m1"), l.liste.map { it.id })
        val m = l.meteo!!
        assertEquals(4.2, m.t!!, 0.0)
        assertEquals("Couvert", m.condition)
        assertEquals(LieuMeteoMoment.MAISON, m.lieu)
        assertEquals(listOf(7, 8, 13), m.heures.map { it.h })
        assertEquals(1.6, m.heures[2].pluie, 0.0)
        assertEquals(18.0, m.vent!!, 0.0)
        assertEquals(CouleurVigilance.ORANGE, m.vigilance!!.couleur)
        assertEquals(listOf("rdv", "homelab", "piles"), l.cases.map { it.id })
        val c = l.cases[1]
        assertEquals(TypeCase.JAUGE, c.type)
        assertEquals(TonCase.ALERTE, c.ton)
        assertTrue(c.large)
        // `ouvre` d'une case : agenda, meteo ou conversation seulement ; « tableau/… » n'est pas suivi pour l'instant.
        assertNull(c.ouvre)
        assertEquals(84.0, c.jauge!!.valeur, 0.0)
        assertEquals("°C", c.jauge!!.unite)
        assertEquals(12, c.jauge!!.courbe.size)
        assertEquals(OuvreMoment.Agenda, l.cases[0].ouvre)
    }

    @Test fun `un paquet v1 reste lu, sans meteo ni cases meme si elles sont la`() {
        val l = Moments.lis(paquet(meteo, rdv).replace("\"v\":2", "\"v\":1"))!!
        assertEquals(1, l.v)
        assertEquals(1, l.liste.size)
        assertNull(l.meteo)
        assertTrue(l.cases.isEmpty())
    }

    @Test fun `une version inconnue n est pas lue`() {
        assertNull(Moments.lis(paquet(meteo).replace("\"v\":2", "\"v\":3")))
        assertNull(Moments.lis(paquet(meteo).replace("\"v\":2", "\"v\":\"2\"")))
    }

    @Test fun `meteo absente, nulle ou au lieu inconnu`() {
        assertNull(Moments.lis(paquet("null"))!!.meteo)
        assertNull(Moments.lis(paquet(meteo.replace("\"maison\"", "\"bureau\"")))!!.meteo)
        assertNull(Moments.lis("""{"v":2,"a":1,"liste":[]}""")!!.meteo)
        assertTrue(Moments.lis("""{"v":2,"a":1,"liste":[]}""")!!.cases.isEmpty())
        assertEquals(LieuMeteoMoment.ICI, Moments.lis(paquet(meteo.replace("\"maison\"", "\"ici\"")))!!.meteo!!.lieu)
    }

    @Test fun `les valeurs fausses de la meteo deviennent nulles, les heures fausses sont ecartees, 12 au plus`() {
        val faux = """{"t":99,"condition":"${"c".repeat(50)}","lieu":"ici","heures":[{"h":24,"t":4,"pluie":0},{"h":3,"t":4,"pluie":-1},{"h":5,"t":"4","pluie":0},{"h":6,"t":2,"pluie":0},{"h":7.5,"t":2,"pluie":0}],
            "vent":-3,"vigilance":{"couleur":"verte","texte":"x"}}"""
        val m = Moments.lis(paquet(faux))!!.meteo!!
        assertNull(m.t)
        assertEquals(30, m.condition!!.length)
        assertEquals(listOf(6), m.heures.map { it.h })
        assertNull(m.vent)
        assertNull(m.vigilance)
        val beaucoup = (0..20).joinToString(",") { """{"h":${it % 24},"t":3,"pluie":0}""" }
        assertEquals(12, Moments.lis(paquet("""{"t":3,"condition":null,"lieu":"maison","heures":[$beaucoup],"vent":null,"vigilance":null}"""))!!.meteo!!.heures.size)
        val v = Moments.lis(paquet(meteo.replace("Vigilance orange vent · maison · 18 h → 6 h", "v".repeat(100))))!!.meteo!!.vigilance!!
        assertEquals(60, v.texte.length)
    }

    @Test fun `une case illisible est ecartee, quatre au plus, une seule large`() {
        val sansId = rdv.replace("\"id\":\"rdv\"", "\"id\":\"\"")
        val typeInconnu = rdv.replace("\"type\":\"rdv\"", "\"type\":\"porte\"").replace("\"id\":\"rdv\"", "\"id\":\"x1\"")
        val tonInconnu = rdv.replace("\"ton\":\"calme\"", "\"ton\":\"panique\"").replace("\"id\":\"rdv\"", "\"id\":\"x2\"")
        val l = Moments.lis(paquet(meteo, sansId, typeInconnu, tonInconnu, jauge, media, piles, rdv, rdv.replace("\"id\":\"rdv\"", "\"id\":\"x3\"")))!!
        // La seconde large perd sa largeur ; la large compte deux places : trois cases au plus avec elle.
        assertEquals(listOf("homelab", "tv", "piles"), l.cases.map { it.id })
        assertEquals(listOf(true, false, false), l.cases.map { it.large })
    }

    @Test fun `une case large compte deux places, quatre places au plus`() {
        val p1 = piles.replace("\"id\":\"piles\"", "\"id\":\"p1\"")
        val p2 = piles.replace("\"id\":\"piles\"", "\"id\":\"p2\"")
        val p3 = piles.replace("\"id\":\"piles\"", "\"id\":\"p3\"")
        assertEquals(listOf("homelab", "p1", "p2"), Moments.lis(paquet(meteo, jauge, p1, p2, p3))!!.cases.map { it.id })
        assertEquals(listOf("p1", "p2", "homelab"), Moments.lis(paquet(meteo, p1, p2, jauge, p3))!!.cases.map { it.id })
        // Trois petites puis une large : la large ne tient plus, la quatrième petite non plus n'existe pas.
        assertEquals(listOf("p1", "p2", "p3"), Moments.lis(paquet(meteo, p1, p2, p3, jauge))!!.cases.map { it.id })
    }

    @Test fun `deux cases au meme identifiant, la premiere seulement`() {
        val l = Moments.lis(paquet(meteo, rdv, rdv.replace("10:30", "11:00")))!!
        assertEquals(listOf("10:30"), l.cases.map { it.titre })
    }

    @Test fun `textes coupes aux bornes, ouvre hors contrat ignore, avancement et jauge bornes`() {
        val long = rdv.replace("\"titre\":\"10:30\"", "\"titre\":\"${"t".repeat(50)}\"").replace("Prochain rendez-vous", "x".repeat(80)).replace("\"id\":\"rdv\"", "\"id\":\"${"i".repeat(60)}\"")
        val c = Moments.lis(paquet(meteo, long))!!.cases.single()
        assertEquals(24, c.titre.length)
        assertEquals(40, c.texte.length)
        assertEquals(40, c.id.length)
        assertNull(Moments.lis(paquet(meteo, rdv.replace("\"agenda\"", "\"demander\"")))!!.cases.single().ouvre)
        assertNull(Moments.lis(paquet(meteo, rdv.replace("\"agenda\"", "\"tableau/../x\"")))!!.cases.single().ouvre)
        assertEquals(OuvreMoment.Meteo, Moments.lis(paquet(meteo, rdv.replace("\"agenda\"", "\"meteo\"")))!!.cases.single().ouvre)
        assertEquals(OuvreMoment.Conversation, Moments.lis(paquet(meteo, rdv.replace("\"agenda\"", "\"conversation\"")))!!.cases.single().ouvre)
        assertNull(Moments.lis(paquet(meteo, media.replace("0.62", "1.4")))!!.cases.single().avancement)
        assertNull(Moments.lis(paquet(meteo, media.replace("0.62", "-0.1")))!!.cases.single().avancement)
        assertEquals(0.62, Moments.lis(paquet(meteo, media))!!.cases.single().avancement!!, 0.0)
        // Une jauge sans min < max, ou à l'unité trop longue, n'est pas lue ; la case reste (titre et texte).
        val j = Moments.lis(paquet(meteo, jauge.replace("\"min\":20", "\"min\":200")))!!.cases.single()
        assertNull(j.jauge)
        assertEquals("Homelab 84 °C", j.titre)
        assertEquals(6, Moments.lis(paquet(meteo, jauge.replace("\"°C\"", "\"degrésC\"")))!!.cases.single().jauge!!.unite.length)
        val courbe = (1..20).joinToString(",")
        val k = Moments.lis(paquet(meteo, jauge.replace(Regex("\"courbe\":\\[[^]]*]"), "\"courbe\":[$courbe,\"x\",null]")))!!.cases.single()
        assertEquals(12, k.jauge!!.courbe.size)
    }

    @Test fun `une case sans titre ou au large faux type est tout de meme lisible ou ecartee selon le contrat`() {
        assertTrue(Moments.lis(paquet(meteo, rdv.replace("\"titre\":\"10:30\",", "")))!!.cases.isEmpty())
        val c = Moments.lis(paquet(meteo, rdv.replace("\"large\":false", "\"large\":\"oui\"")))!!.cases.single()
        assertFalse(c.large)
    }

    @Test fun `chaque heure porte le ciel (code WMO) et le jour, absents le ciel est inconnu et c est le jour`() {
        val m = """{"t":4,"condition":null,"lieu":"maison","heures":[{"h":7,"t":4,"pluie":0,"code":61,"jour":true},{"h":22,"t":3,"pluie":0,"code":0,"jour":false},
            {"h":8,"t":4,"pluie":0},{"h":9,"t":4,"pluie":0,"code":100,"jour":"non"},{"h":10,"t":4,"pluie":0,"code":2.5,"jour":true}],"vent":null,"vigilance":null}"""
        val l = Moments.lis(paquet(m))!!
        val h = l.meteo!!.heures
        assertEquals(listOf(7, 22, 8, 9, 10), h.map { it.h })
        assertEquals(listOf(61, 0, null, null, null), h.map { it.code })
        assertEquals(listOf(true, false, true, true, true), h.map { it.jour })
        assertEquals(l, Moments.lis(Moments.ecris(l)))
    }

    @Test fun `le paquet v2 reecrit pour le cache se relit a l identique`() {
        val l = Moments.lis(paquet(meteo, rdv, jauge, media))!!
        assertEquals(l, Moments.lis(Moments.ecris(l)))
        val v1 = Moments.lis(paquet(meteo, rdv).replace("\"v\":2", "\"v\":1"))!!
        assertEquals(v1, Moments.lis(Moments.ecris(v1)))
        assertNotNull(Moments.lis(Moments.ecris(l))!!.meteo)
    }

    @Test fun `ouvre d une case - agenda, meteo, conversation ou rien, jamais un tableau`() {
        for (o in listOf("\"tableau/maison\"", "\"tableau/homelab\"", "\"demander\"", "\"x\"", "null"))
            assertNull(o, Moments.lis(paquet(meteo, rdv.replace("\"agenda\"", o)))!!.cases.single().ouvre)
        assertEquals(OuvreMoment.Agenda, Moments.lis(paquet(meteo, rdv))!!.cases.single().ouvre)
    }

    @Test fun `jauge seulement sur une case jauge, avancement seulement sur une case media, courbe bornee`() {
        val jaugeObj = Regex("\"jauge\":\\{.*}}").find(jauge)!!.value.removeSuffix("}")
        // Une jauge portée par une case « piles », un avancement porté par une case « rdv » : ignorés.
        val p = Moments.lis(paquet(meteo, piles.removeSuffix("}") + ",$jaugeObj}"))!!.cases.single()
        assertNull(p.jauge)
        assertNull(Moments.lis(paquet(meteo, rdv.removeSuffix("}") + ",\"avancement\":0.5}"))!!.cases.single().avancement)
        assertNotNull(Moments.lis(paquet(meteo, jauge))!!.cases.single().jauge)
        // Un point de courbe hors de ±1e9 est écarté.
        val k = Moments.lis(paquet(meteo, jauge.replace(Regex("\"courbe\":\\[[^]]*]"), "\"courbe\":[1,1e12,-2e9,3]")))!!.cases.single()
        assertEquals(listOf(1.0, 3.0), k.jauge!!.courbe)
    }
}

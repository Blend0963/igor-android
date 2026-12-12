package work.igor.commun.son

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte

/** Une porte qui répond d'après un script et retient les demandes. */
private class PorteSon(vararg reponses: Pair<Int, String>) : Porte {
    val appels = mutableListOf<Triple<String, String, String?>>()
    private val file = ArrayDeque(reponses.toList())
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += Triple(method, path, body?.decodeToString())
        val (s, t) = file.removeFirst()
        return Answer(s, t)
    }
}

/** Le son de la maison par le site (contrat « son et tablette », § 1 et § 4). */
class SonTest {
    private val complet = """{"v":1,"general":{"volume":35,"muet":false,"sortie":"enceintes"},"tele":{"volume":24},"bluetooth":{"actif":true,"appareil":"Casque du salon"}}"""
    private val sansTele = """{"v":1,"general":{"volume":0,"muet":true,"sortie":"casque"},"tele":{"volume":null},"bluetooth":{"actif":false,"appareil":null}}"""

    @Test fun `l'etat complet est lu champ par champ`() {
        val e = LectureSon.etat(complet)
        assertEquals(EtatSon(35, false, SortieSon.Enceintes, 24, true, "Casque du salon"), e)
    }

    @Test fun `la tele absente et aucun appareil`() {
        val e = LectureSon.etat(sansTele)
        assertEquals(EtatSon(0, true, SortieSon.Casque, null, false, null), e)
    }

    @Test fun `un etat mal forme est refuse`() {
        val mauvais = listOf(
            "", "[]", "{}", """{"v":2,"general":{"volume":35,"muet":false,"sortie":"enceintes"},"tele":{"volume":24},"bluetooth":{"actif":true,"appareil":null}}""",
            complet.replace("\"volume\":35", "\"volume\":101"),
            complet.replace("\"volume\":35", "\"volume\":-1"),
            complet.replace("\"volume\":35", "\"volume\":\"35\""),
            complet.replace("\"volume\":35", "\"volume\":35.5"),
            complet.replace("\"muet\":false", "\"muet\":\"false\""),
            complet.replace("\"enceintes\"", "\"radio\""),
            complet.replace("\"actif\":true", "\"actif\":1"),
            complet.replace("\"volume\":24", "\"volume\":240"),
            complet.replace("\"Casque du salon\"", "\"" + "x".repeat(61) + "\""),
            complet.replace("\"Casque du salon\"", "42"),
        )
        for (m in mauvais) assertNull(m, LectureSon.etatOuNull(m))
    }

    @Test fun `le nom de l'appareil est du texte simple, sans caractere de commande`() {
        val e = LectureSon.etat(complet.replace("Casque du salon", "Cas\\u0007que "))
        assertEquals("Casque", e.appareil)
        val vide = LectureSon.etat(complet.replace("Casque du salon", "  "))
        assertNull(vide.appareil)
    }

    @Test fun `lire le son, un GET signe de la route du site`() = runTest {
        val p = PorteSon(200 to complet)
        val l = ClientSon(p).lis()
        assertEquals(LectureSonSite.Etat(LectureSon.etat(complet)), l)
        assertEquals(Triple("GET", "/site/app/son", null), p.appels.single())
    }

    @Test fun `un site sans le son, un role sans le son, un son non regle, l'ancien chemin`() = runTest {
        for (s in listOf(404, 403, 503)) {
            assertEquals(s.toString(), LectureSonSite.Absent, ClientSon(PorteSon(s to """{"error":"x"}""")).lis())
        }
    }

    @Test fun `un son injoignable, trop de demandes, une reponse illisible, une panne dite`() = runTest {
        assertEquals(LectureSonSite.Panne("Le son de la maison ne répond pas."), ClientSon(PorteSon(502 to """{"error":"son injoignable"}""")).lis())
        assertEquals(LectureSonSite.Panne("Trop de réglages du son : un instant."), ClientSon(PorteSon(429 to "{}")).lis())
        assertEquals(LectureSonSite.Panne("Réponse du site illisible."), ClientSon(PorteSon(200 to "{}")).lis())
        val panne = ClientSon(object : Porte { override suspend fun appel(method: String, path: String, body: ByteArray?): Answer = throw java.io.IOException("x") }).lis()
        assertEquals(LectureSonSite.Panne("Le site ne répond pas."), panne)
    }

    @Test fun `les gestes, chemins et corps du contrat`() = runTest {
        val p = PorteSon(200 to complet, 200 to complet, 200 to complet, 200 to complet, 200 to complet)
        val c = ClientSon(p)
        c.agis(GesteSon.Volume(CibleSon.General, 42))
        c.agis(GesteSon.Volume(CibleSon.Tele, 130))
        c.agis(GesteSon.Muet(true))
        c.agis(GesteSon.Bluetooth(ActionBluetooth.Appairer))
        c.agis(GesteSon.Bluetooth(ActionBluetooth.Eteindre))
        assertEquals(listOf(
            Triple("POST", "/site/app/son/volume", """{"cible":"general","volume":42}"""),
            // Borné avant de partir : jamais au-delà de 100.
            Triple("POST", "/site/app/son/volume", """{"cible":"tele","volume":100}"""),
            Triple("POST", "/site/app/son/muet", """{"muet":true}"""),
            Triple("POST", "/site/app/son/bluetooth", """{"action":"appairer"}"""),
            Triple("POST", "/site/app/son/bluetooth", """{"action":"eteindre"}"""),
        ), p.appels)
    }

    @Test fun `un geste refuse est dit`() = runTest {
        val l = ClientSon(PorteSon(403 to """{"error":"refused"}""")).agis(GesteSon.Muet(false))
        assertEquals(LectureSonSite.Panne("Cet appareil n'a pas le droit de régler le son."), l)
    }

    @Test fun `le chemin, le site des qu'il repond, les entites s'il ne propose pas le son, inchange sur une panne`() {
        val e = LectureSonSite.Etat(LectureSon.etat(complet))
        assertEquals(CheminSon.Site, CheminSon.apres(CheminSon.Inconnu, e))
        assertEquals(CheminSon.Entites, CheminSon.apres(CheminSon.Inconnu, LectureSonSite.Absent))
        assertEquals(CheminSon.Entites, CheminSon.apres(CheminSon.Site, LectureSonSite.Absent))
        assertEquals(CheminSon.Site, CheminSon.apres(CheminSon.Site, LectureSonSite.Panne("x")))
        assertEquals(CheminSon.Inconnu, CheminSon.apres(CheminSon.Inconnu, LectureSonSite.Panne("x")))
        assertEquals(CheminSon.Site, CheminSon.apres(CheminSon.Entites, e))
    }

    @Test fun `ce que la carte dit du son`() {
        val e = LectureSon.etat(complet)
        assertEquals("35 %", VueSon.volume(e.general))
        assertEquals("Connecté : Casque du salon", VueSon.appareil(e))
        assertEquals("Aucun appareil", VueSon.appareil(LectureSon.etat(sansTele)))
        assertEquals("Sortie : enceintes", VueSon.sortie(e.sortie))
        assertEquals("Sortie : casque", VueSon.sortie(SortieSon.Casque))
        assertTrue(VueSon.volume(140).startsWith("100"))
    }
}

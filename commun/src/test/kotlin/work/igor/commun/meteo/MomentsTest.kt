package work.igor.commun.meteo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La liste des « moments » du widget vivant (conception météo et widgets, § 4.3), lue strictement. */
class MomentsTest {
    private val un = """{"id":"veille-porte","niveau":"securite","sujet":"maison","phrase":"La porte d'entrée est ouverte depuis 10 min.","mot":"ouverte","source":"Maison · il y a 4 min","depuis":1765465000000,
        "actions":[{"label":"Voir","ouvre":"tableau/igor-maison"},{"label":"Demander à Igor","ouvre":"demander"}],"inconnu":1}"""
    private val deux = """{"id":"ps5","niveau":"loisirs","sujet":"loisirs","phrase":"Astral Drift sur la PlayStation depuis 1 h 40.","mot":null,"source":"PlayStation","depuis":1765460000000,"actions":[]}"""
    private fun liste(vararg m: String) = """{"v":1,"a":1765465200000,"liste":[${m.joinToString(",")}]}"""

    @Test fun `une liste est lue dans l ordre du site`() {
        val l = Moments.lis(liste(un, deux))!!
        assertEquals(1765465200000, l.a)
        assertEquals(listOf("veille-porte", "ps5"), l.liste.map { it.id })
        val m = l.liste[0]
        assertEquals(NiveauMoment.SECURITE, m.niveau)
        assertEquals("ouverte", m.mot)
        assertEquals(listOf(OuvreMoment.Tableau("igor-maison"), OuvreMoment.Demander), m.actions.map { it.ouvre })
        assertEquals(NiveauMoment.LOISIRS, l.liste[1].niveau)
        assertNull(l.liste[1].mot)
    }

    @Test fun `sans version connue, sans instant ou sans liste, rien n est lu`() {
        assertNull(Moments.lis(liste(un).replace("\"v\":1", "\"v\":3")))
        assertNull(Moments.lis("""{"v":1,"liste":[]}"""))
        assertNull(Moments.lis("""{"v":1,"a":5}"""))
        assertNull(Moments.lis("""{"v":1,"a":-5,"liste":[]}"""))
        assertNull(Moments.lis("[]"))
        assertNull(Moments.lis("{"))
    }

    @Test fun `un moment au niveau inconnu, sans phrase ou a l identifiant vide est ecarte`() {
        val l = Moments.lis(liste(un.replace("\"securite\"", "\"panique\""), deux.replace("\"phrase\":\"Astral Drift sur la PlayStation depuis 1 h 40.\",", ""),
            deux.replace("\"id\":\"ps5\"", "\"id\":\"\""), deux))!!
        assertEquals(listOf("ps5"), l.liste.map { it.id })
    }

    @Test fun `la phrase est coupee a 90, la source a 40, le mot garde seulement s il est dans la phrase`() {
        val long = "a".repeat(200)
        val m = Moments.lis(liste(un.replace("La porte d'entrée est ouverte depuis 10 min.", long).replace("Maison · il y a 4 min", "s".repeat(100))))!!.liste.single()
        assertEquals(90, m.phrase.length)
        assertEquals(40, m.source.length)
        assertNull(m.mot)
        val n = Moments.lis(liste(un.replace("depuis 10 min.", "depuis\\n10 min.")))!!.liste.single()
        assertTrue(!n.phrase.contains('\n'))
    }

    @Test fun `les actions inconnues sont ecartees, deux au plus, libelle de 24 au plus`() {
        val actions = """[{"label":"Appeler","ouvre":"telephone"},{"label":"${"L".repeat(40)}","ouvre":"meteo"},{"label":"Agenda","ouvre":"agenda"},{"label":"Fil","ouvre":"conversation"}]"""
        val m = Moments.lis(liste(un.replace(Regex("\"actions\":\\[.*?]"), "\"actions\":$actions")))!!.liste.single()
        assertEquals(listOf(OuvreMoment.Meteo, OuvreMoment.Agenda), m.actions.map { it.ouvre })
        assertEquals(24, m.actions[0].label.length)
        assertNull(OuvreMoment.lis("tableau/../x"))
        assertEquals(OuvreMoment.Conversation, OuvreMoment.lis("conversation"))
    }

    @Test fun `cinq moments au plus`() {
        val l = Moments.lis(liste(*(1..9).map { deux.replace("\"ps5\"", "\"m$it\"") }.toTypedArray()))!!
        assertEquals(5, l.liste.size)
    }

    @Test fun `le filtre loisirs et homelab garde ces deux sujets seulement`() {
        val l = Moments.lis(liste(un, deux, deux.replace("\"ps5\"", "\"srv\"").replace("\"sujet\":\"loisirs\"", "\"sujet\":\"homelab\"").replace("\"niveau\":\"loisirs\"", "\"niveau\":\"alerte\"")))!!
        assertEquals(listOf("ps5", "srv"), Moments.loisirsEtHomelab(l).liste.map { it.id })
    }

    @Test fun `l objet reecrit pour le cache se relit a l identique`() {
        val l = Moments.lis(liste(un, deux))!!
        assertEquals(l, Moments.lis(Moments.ecris(l)))
    }
}

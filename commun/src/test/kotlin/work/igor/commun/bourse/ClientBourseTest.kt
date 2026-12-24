package work.igor.commun.bourse

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.SiteException

/** La bourse du site 0.95.0 (croquis 138), lue défensivement. */
class ClientBourseTest {
    private val liste = """
        {"ok":true,"valeurs":[
          {"nom":"CAC 40","symbole":"^FCHI","cours":7512.3,"devise":"EUR","variation_pct":-0.42,"ouvert":true,"mini":[1,2,"x",3]},
          {"nom":"","cours":1},
          {"nom":"Or","symbole":"GC=F","cours":"faux"}
        ],"favoris":["CAC 40","AI.PA"],"periodes":[["jour","24 h"],["MAL","x"],["an","1 an"]],
        "plus_suivis":["CAC 40","Nasdaq"],"graphique":"bougies","note":"Cours indicatifs."}
    """.trimIndent()

    @Test fun litLaListe() {
        val l = LectureBourse.liste(liste)!!
        assertEquals(1, l.valeurs.size)
        val c = l.valeurs[0]
        assertEquals("CAC 40", c.nom); assertEquals(-0.42, c.variation!!, 1e-9); assertTrue(c.ouvert)
        assertEquals(listOf(1.0, 2.0, 3.0), c.mini)
        assertEquals(listOf("CAC 40", "AI.PA"), l.favoris)
        assertEquals(listOf("jour" to "24 h", "an" to "1 an"), l.periodes)
        assertTrue(l.bougies)
        assertEquals("Cours indicatifs.", l.note)
    }

    /** Un fonds non coté (site 0.107.1) : le jour de sa valeur au lieu du marché ; la ligne du portefeuille gardée par son code lui revient. */
    @Test fun fondsNonCote() {
        fun lis(du: String) = LectureBourse.liste("""{"valeurs":[{"nom":"Fonds d'essai A1","symbole":"FR0000000010","cours":120.5,"devise":"EUR","variation_pct":0,"ouvert":false,"mini":[120.5,120.5]$du}]}""")!!.valeurs.single()
        val f = lis(""","valeur_du":"2026-06-30"""")
        assertEquals("valeur du 30 juin 2026", f.etat)
        assertTrue(f.est("FR0000000010") && f.est("Fonds d'essai A1") && !f.est("AI.PA"))
        assertEquals("marché fermé", lis("").etat)
        assertEquals("marché fermé", lis(""","valeur_du":"hier"""").etat)
    }

    @Test fun periodesParDefautEtIllisible() {
        assertEquals(LectureBourse.PERIODES, LectureBourse.liste("{}")!!.periodes)
        assertNull(LectureBourse.liste("pas du json"))
        assertNull(LectureBourse.liste("[1]"))
    }

    @Test fun litUneSerie() {
        val s = LectureBourse.serie("""{"nom":"CAC 40","devise":"EUR","cours":7500,"periode":"jour","points":[
            {"t":1,"o":1,"h":2,"l":0.5,"c":1.5},{"t":2,"o":1},{"t":"x","o":1,"h":1,"l":1,"c":1}]}""")!!
        assertEquals(1, s.points.size); assertEquals(1.5, s.points[0].c, 1e-9); assertNull(s.variation)
    }

    @Test fun resultatsEtActus() {
        val r = LectureBourse.trouvees("""{"ok":true,"resultats":[{"valeur":"AI.PA","nom":"Air Liquide","place":"Paris","type":"action"},{"nom":"x"}]}""")!!
        assertEquals(1, r.size); assertEquals("Air Liquide", r[0].nom)
        val a = LectureBourse.actus("""{"actus":[{"titre":"T","source":"S","lien":"https://a.fr/x"},{"titre":"U","lien":"http://b.fr"},{"titre":"","lien":"https://c.fr"}]}""")!!
        assertEquals(1, a.size); assertEquals("https://a.fr/x", a[0].lien)
    }

    @Test fun uniteDesBougies() {
        assertEquals("5 min", LectureBourse.UNITE_BOUGIE["jour"])
        assertEquals("1 semaine", LectureBourse.UNITE_BOUGIE["5ans"])
        LectureBourse.PERIODES.forEach { assertTrue(it.first in LectureBourse.UNITE_BOUGIE) }
    }

    @Test fun cheminsEtEcriture() = runTest {
        val vus = mutableListOf<String>()
        var corps: String? = null
        val c = ClientBourse(Porte { m, p, b ->
            vus += "$m $p"; corps = b?.decodeToString()
            when {
                p.startsWith("/site/app/bourse/chercher") -> Answer(200, """{"resultats":[]}""")
                m == "PUT" -> Answer(200, """{"ok":true,"favoris":["CAC 40"]}""")
                else -> Answer(200, """{"actus":[]}""")
            }
        })
        c.cherche(" air liquide ")
        c.actus("CAC 40")
        assertEquals(listOf("CAC 40"), c.enregistre(listOf("CAC 40")))
        assertEquals("GET /site/app/bourse/chercher?q=air%20liquide", vus[0])
        assertEquals("GET /site/app/bourse/actus?nom=CAC%2040", vus[1])
        assertEquals("PUT /site/app/bourse/valeurs", vus[2])
        assertEquals("""{"valeurs":["CAC 40"]}""", corps)
    }

    @Test fun refusEnFrancais() = runTest {
        val c = ClientBourse(Porte { _, _, _ -> Answer(403, """{"ok":false,"error":"réservé au propriétaire d'Igor"}""") })
        try { c.enregistre(listOf("CAC 40")); fail() } catch (e: SiteException) {
            assertEquals("Seul le propriétaire d'Igor change les valeurs suivies.", e.message)
        }
        try { c.serie("CAC 40", "inconnue"); fail() } catch (e: SiteException) { assertEquals(400, e.status) }
        try { c.enregistre(List(9) { "v$it" }); fail() } catch (e: SiteException) { assertFalse(e.message.isNullOrBlank()) }
    }
}

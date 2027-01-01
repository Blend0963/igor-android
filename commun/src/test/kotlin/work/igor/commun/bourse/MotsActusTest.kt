package work.igor.commun.bourse

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte

/** L'actualité financière (croquis 246) : ce que le site en dit, et les mots de l'écran. */
class MotsActusTest {
    private val z = ZoneId.of("Europe/Paris")
    private fun le(j: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, j, h, m, 0, 0, z).toInstant()
    private val maintenant = le(23, 19, 32).toEpochMilli()
    private fun a(quand: String?, jour: String? = null, n: Int? = null) = ActuBourse("Titre", "Reuters", quand, "https://exemple.fr/a", jour, n)

    @Test fun `l'heure, le jour, la date, et jamais une heure inventee`() {
        assertEquals("Reuters · 17:52", MotsActus.sous(a(le(23, 17, 52).toString()), maintenant, z))
        assertEquals("17:52 · Reuters", MotsActus.sous(a(le(23, 17, 52).toString()), maintenant, z, heureDAbord = true))
        assertEquals("hier 18:05", MotsActus.quand(a(le(22, 18, 5).toString()), maintenant, z))
        assertEquals("vendredi 10:20", MotsActus.quand(a(le(18, 10, 20).toString()), maintenant, z))
        assertEquals("7 déc.", MotsActus.quand(a(le(7, 10).toString()), maintenant, z))
        assertEquals("aujourd'hui", MotsActus.quand(a(null, "2026-12-23"), maintenant, z)); assertEquals("hier", MotsActus.quand(a(null, "2026-12-22"), maintenant, z))
        assertEquals("Reuters", MotsActus.sous(a(null, "illisible"), maintenant, z))
    }

    @Test fun `les sources sont citees`() {
        assertEquals("D'après 4 articles · Reuters, AFP", MotsActus.dApres(ExplicationBourse(listOf("x"), null, 4, listOf("Reuters", "AFP"))))
        assertEquals("D'après 1 article", MotsActus.dApres(ExplicationBourse(listOf("x"), null, 1, emptyList()))); assertNull(MotsActus.dApres(ExplicationBourse(listOf("x"), null, 0, emptyList())))
    }

    @Test fun `la periode a son nom, et un jour ferie, la derniere seance`() {
        assertEquals("Aujourd'hui", MotsActus.periode("jour", maintenant - 1000, maintenant, z)); assertEquals("Dernière séance", MotsActus.periode("jour", le(22, 17).toEpochMilli(), maintenant, z))
        assertEquals("Cette semaine", MotsActus.periode("semaine", null, maintenant, z)); assertEquals("Depuis un mois", MotsActus.periode("mois", null, maintenant, z))
    }

    @Test fun `les numeros se posent a l'heure de la nouvelle`() {
        val pts = listOf(le(21, 9), le(21, 17), le(22, 9), le(22, 17)).map { PointBourse(it.toEpochMilli(), 1.0, 1.0, 1.0, 1.0) }
        val l = listOf(a(le(21, 7).toString(), n = 1), a(le(21, 20).toString(), n = 2), a(le(23, 8).toString(), n = 3), a(null, "2026-12-22", 4), a(le(21, 12).toString()))
        assertEquals(listOf(0 to 1, 2 to 2, 3 to 3), MotsActus.reperes(pts, l)); assertEquals(emptyList<Pair<Int, Int>>(), MotsActus.reperes(emptyList(), l))
    }

    private class Site(val rep: (String) -> Answer) : Porte {
        val vus = mutableListOf<String>()
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { vus += "$method $path"; return rep(path) }
    }

    @Test fun `le client lit, et un site plus ancien ne casse rien`() = runTest {
        val s = Site { p -> Answer(200, when {
            "marches" in p -> """{"ok":true,"actus":[{"titre":"T","source":"AFP","quand":null,"jour":"2026-12-22","lien":"https://x.fr"},{"titre":"Non sûr","lien":"http://x.fr"}]}"""
            "article" in p -> """{"ok":true,"essentiel":"E","comprendre":"","valeurs":["CAC 40"]}"""
            "nom=" in p -> """{"ok":true,"explication":null,"actus":[{"n":1,"titre":"T","source":"S","quand":"2026-12-22T09:20:00.000Z","lien":"https://x.fr"}]}"""
            else -> """{"ok":true,"explication":{"texte":"Un.\nDeux.","quand":"2026-12-23T16:40:00.000Z","articles":2,"sources":["Reuters"]},"mots":{"CAC 40":"freiné par le luxe","Or":3}}"""
        }) }
        val c = ClientBourse(s)
        assertEquals("2026-12-22", c.marches()!!.single().jour)
        val m = c.marchesExpliques()!!
        assertEquals(listOf("Un.", "Deux."), m.explication!!.texte); assertEquals(le(23, 17, 40).toEpochMilli(), m.explication!!.quand); assertEquals(mapOf("CAC 40" to "freiné par le luxe"), m.mots)
        assertEquals(1, c.explique("^FCHI", "semaine")!!.actus.single().n); assertNull(c.explique("^FCHI", "siècle"))
        assertEquals(ArticleExplique("E", null, listOf("CAC 40")), c.article("https://x.fr/a?b=1&c"))
        assertEquals(listOf("GET /site/app/bourse/explique?nom=%5EFCHI&periode=semaine", "GET /site/app/bourse/article?lien=https%3A%2F%2Fx.fr%2Fa%3Fb%3D1%26c"), s.vus.takeLast(2))
        val vieux = ClientBourse(Site { Answer(404, "{}") })
        assertNull(vieux.marches()); assertNull(vieux.marchesExpliques()); assertNull(vieux.explique("^FCHI", "jour")); assertNull(vieux.article("https://x.fr"))
    }
}

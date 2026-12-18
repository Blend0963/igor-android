package work.igor.commun.actualites

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** L'onglet « Actualités » (16 décembre) : la réponse de `GET /site/app/actualites`, lue élément par élément. Pur. */
class ClientActualitesTest {
    @Test fun `les themes et leurs titres sont lus dans l ordre du site`() {
        val l = LectureActualites.themes("""{"ok":true,"themes":[
            {"id":"afp","nom":"AFP","titres":[{"titre":"Un titre","quand":"2026-12-16T09:30:00.000Z","source":"AFP","lien":"https://exemple.fr/a"}]},
            {"id":"sport","nom":"Sport","titres":[{"titre":"But","quand":null,"source":"L'Équipe","lien":null}]}]}""")!!
        assertEquals(listOf("AFP", "Sport"), l.map { it.nom })
        assertEquals(TitreActualite("Un titre", "2026-12-16T09:30:00.000Z", "AFP", "https://exemple.fr/a"), l[0].titres[0])
        assertNull(l[1].titres[0].lien)
    }

    @Test fun `un lien qui n est pas https est oublie, un titre vide ecarte, un theme sans titre ecarte`() {
        val l = LectureActualites.themes("""{"themes":[
            {"id":"a","nom":"A","titres":[{"titre":"x","source":"S","lien":"http://x.fr"},{"titre":"","source":"S","lien":"https://x.fr"},{"titre":"y","source":"S","lien":"javascript:1"}]},
            {"id":"b","nom":"B","titres":[]}, {"nom":"sans id","titres":[{"titre":"z"}]}]}""")!!
        assertEquals(listOf("A"), l.map { it.nom })
        assertEquals(listOf("x", "y"), l[0].titres.map { it.titre })
        assertEquals(listOf(null, null), l[0].titres.map { it.lien })
    }

    @Test fun `une reponse illisible n est pas lue`() {
        assertNull(LectureActualites.themes("<html>"))
        assertEquals(emptyList<ThemeActualites>(), LectureActualites.themes("{}"))
    }
}

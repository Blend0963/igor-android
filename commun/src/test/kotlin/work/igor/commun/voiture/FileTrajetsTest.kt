package work.igor.commun.voiture

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.PointGeo

/** La file des parts du téléphone (croquis 147, B, scénario 10 : sans réseau, rien n'est perdu) et le résumé dit. */
class FileTrajetsTest {
    private val trace = listOf(PointGeo(48.0, 2.0), PointGeo(48.1, 2.1))
    private fun part(i: Int, arrivee: String? = "Lyon", peages: Double? = 24.6) =
        PartTelephone("00000000-0000-4000-8000-%012d".format(i), 1_000L * i, 1_000L * i + 11_100_000, 312_400.0, trace, arrivee = arrivee, peagesEur = peages, peagesEstime = peages?.let { true })

    private class Memoire { var texte: String? = null }
    private class FaussePorte(var statut: Int?) : Porte {
        val appels = mutableListOf<String>()
        override suspend fun appel(methode: String, chemin: String, corps: ByteArray?): Answer {
            appels += "$methode $chemin"
            return Answer(statut ?: throw java.io.IOException("hors ligne"), if (statut == 400) "{\"error\":\"non réglé\"}" else "{\"ok\":true}")
        }
    }

    private fun file(m: Memoire) = FileTrajets({ m.texte }, { m.texte = it })

    @Test fun `the summary says where, how far, how long, and the tolls`() {
        assertEquals("→ Lyon · 312 km · 3 h 05", ResumeTrajet.ligne(part(1)))
        assertEquals("312 km · 3 h 05", ResumeTrajet.ligne(part(1, arrivee = null)))
        assertEquals("Péages ≈ 24,60 €", ResumeTrajet.argent(part(1)))
        assertNull(ResumeTrajet.argent(part(1, peages = null)))
    }

    @Test fun `offline, the parts wait in the file, then all go`() = runTest {
        val m = Memoire()
        val f = file(m)
        val porte = FaussePorte(null)
        f.ajoute(part(1)); f.ajoute(part(2))
        assertEquals(0, f.envoie(porte))
        assertEquals(2, f.enAttente())
        porte.statut = 200
        assertEquals(2, f.envoie(porte))
        assertEquals(0, f.enAttente())
        // Hors ligne, un seul essai (on s'arrête au premier refus passager), puis les deux parts.
        assertEquals(3, porte.appels.size)
    }

    @Test fun `a lasting refusal is dropped, the file never grows past its limit`() = runTest {
        val m = Memoire()
        val f = file(m)
        f.ajoute(part(1))
        assertEquals(0, f.envoie(FaussePorte(400)))
        assertEquals(0, f.enAttente())
        repeat(FileTrajets.MAX + 5) { f.ajoute(part(it + 10)) }
        assertEquals(FileTrajets.MAX, f.enAttente())
    }

    @Test fun `a damaged store is an empty file`() = runTest {
        val m = Memoire().apply { texte = "abîmé" }
        assertEquals(0, file(m).enAttente())
    }

    @Test fun `a resumed trip replaces the old part, dropped if still waiting, else erased on the site first`() = runTest {
        val m = Memoire()
        val f = file(m)
        f.ajoute(part(1))
        f.ajoute(part(2), remplace = part(1).id)
        assertEquals(1, f.enAttente())
        val porte = FaussePorte(200)
        assertEquals(1, f.envoie(porte))
        f.ajoute(part(3), remplace = part(2).id)
        assertEquals(1, f.envoie(porte))
        assertEquals(listOf("POST /site/app/voiture/trajets", "DELETE /site/app/voiture/trajets/${part(2).id}", "POST /site/app/voiture/trajets"), porte.appels)
        assertEquals(0, f.enAttente())
    }
}

// Igor Connect (AGPL-3.0, voir LICENSE) : les essais du journal (des événements, jamais une valeur).
package work.igor.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class JournalTest {
    @get:Rule val dossier = TemporaryFolder()
    private var maintenant = 1_796_500_000_000L

    @Test
    fun `le journal garde les derniers evenements, dans l ordre`() {
        val f = File(dossier.root, "journal.txt")
        val j = Journal(f, { maintenant }, max = 3)
        j.note(Evenement.MontreConnectee)
        maintenant += 1000
        j.note(Evenement.SeanceRecue)
        j.note(Evenement.JourRecu)
        j.note(Evenement.NuitRecue)
        val relu = Journal(f, { maintenant }, max = 3).derniers()
        assertEquals(listOf(Evenement.NuitRecue, Evenement.JourRecu, Evenement.SeanceRecue), relu.map { it.evenement })
        assertEquals(maintenant, relu.first().t)
        assertEquals(Evenement.NuitRecue, j.dernier.value?.evenement)
    }

    @Test
    fun `le fichier ne contient que des heures et des noms d evenements`() {
        val f = File(dossier.root, "journal.txt")
        val j = Journal(f, { maintenant })
        Evenement.entries.forEach { j.note(it) }
        f.readLines().forEach { assertTrue(it, it.matches(Regex("\\d+ [A-Za-z]+"))) }
        j.effacer()
        assertTrue(j.derniers().isEmpty())
    }

    @Test
    fun `un fichier abime ne fait pas tomber le journal`() {
        val f = File(dossier.root, "journal.txt")
        f.writeText("n'importe quoi\n12 Inconnu\n5 SeanceRecue\n")
        assertEquals(listOf(Evenement.SeanceRecue), Journal(f, { maintenant }).derniers().map { it.evenement })
    }
}

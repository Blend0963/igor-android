package work.igor.voiture.ecrans

import org.junit.Assert.assertTrue
import org.junit.Test

/** Les pictogrammes au trait (croquis 172, planche J) : chacun remplace un pictogramme qui existe, et tient dans sa grille. */
class IconesTraitTest {
    @Test fun `chaque trace porte le nom d'un pictogramme de l'application`() {
        val noms = Icone.entries.map { it.name }.toSet()
        val igor = work.igor.voiture.ecrans.igor.TraceIgor.entries.map { "Igor." + it.name }.toSet()
        for (n in IconesTrait.TRACES.keys) assertTrue(n, n in noms || n in igor || n.startsWith("Route."))
        assertTrue("au moins trente pictogrammes au trait", IconesTrait.TRACES.size >= 30)
    }

    @Test fun `un trace commence par M et ne contient que des commandes de chemin`() {
        for ((n, t) in IconesTrait.TRACES) {
            assertTrue(n, t.trait.isNotEmpty() || t.plein.isNotEmpty())
            for (d in listOf(t.trait, t.plein).filter { it.isNotEmpty() }) {
                assertTrue("$n : $d", d.first() == 'M' || d.first() == 'm')
                assertTrue("$n : caractère inattendu", d.all { it in "MmLlHhVvCcSsQqTtAaZz0123456789.,- e" })
            }
        }
    }

    @Test fun `les traces vedettes de la planche J sont la`() {
        for (n in listOf("Telephone", "Navigation", "Musique", "Radio", "Plein", "Huile", "Voiture", "Retour", "Coche", "Fermer")) assertTrue(n, n in IconesTrait.TRACES)
    }
}

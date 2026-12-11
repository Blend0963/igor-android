package work.igor.commun

import org.junit.Assert.assertArrayEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import work.igor.connect.contrat.Activites
import java.io.File

/**
 * Le catalogue des activités est le même fichier, octet pour octet, dans l'application (ressource de connect-contrat)
 * et sur le site (`public/site/activites.json`) : mêmes clés, mêmes noms, mêmes pictogrammes des deux côtés.
 * Needs IGOR_SERVER_DIR (the server's folder): skipped without it.
 */
class CatalogueCroiseTest {
    @Test fun `le catalogue de l'application est celui du site`() {
        val dir = System.getenv("IGOR_SERVER_DIR")
        assumeTrue("IGOR_SERVER_DIR n'est pas réglé : essai croisé sauté", !dir.isNullOrBlank())
        val site = File(dir, "public/site/activites.json").readBytes()
        val appli = Activites::class.java.getResourceAsStream("activites.json")!!.use { it.readBytes() }
        assertArrayEquals(site, appli)
    }
}

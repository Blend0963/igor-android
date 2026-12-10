package work.igor.connect.fit

import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import kotlin.random.Random

/** Le Lecteur sur des octets hostiles (graine fixe) : jamais une exception, jamais une lecture sans fin. */
class LecteurRobustesseTest {
    private val hasard = Random(20261210)
    private val modeles = listOf(FabriqueFit.course(), FabriqueFit.salle(), FabriqueFit.jour(), FabriqueFit.nuit())

    private fun lis(o: ByteArray): Lu {
        val debut = System.nanoTime()
        val lu = Lecteur.lire(o, FabriqueFit.SERIE, ZoneOffset.UTC)
        assertTrue("lecture trop longue", System.nanoTime() - debut < 5_000_000_000L)
        return lu
    }

    @Test(timeout = 300_000)
    fun `des octets au hasard sont abimes ou sans usage`() {
        repeat(200) {
            val o = hasard.nextBytes(hasard.nextInt(0, 4_000))
            val lu = lis(o)
            assertTrue("$lu", lu is Lu.Abime || lu is Lu.Autre)
        }
    }

    @Test(timeout = 300_000)
    fun `un en-tete FIT valable suivi de hasard est abime ou sans usage`() {
        repeat(200) {
            val m = modeles[it % modeles.size]
            val o = m.copyOf(14) + hasard.nextBytes(hasard.nextInt(0, 3_000))
            val lu = lis(o)
            assertTrue("$lu", lu is Lu.Abime || lu is Lu.Autre)
        }
    }

    @Test(timeout = 300_000)
    fun `un fichier tronque est abime ou sans usage`() {
        repeat(200) {
            val m = modeles[it % modeles.size]
            val lu = lis(m.copyOf(hasard.nextInt(0, m.size - 1)))
            assertTrue("$lu", lu is Lu.Abime || lu is Lu.Autre)
        }
    }

    @Test(timeout = 300_000)
    fun `des octets changes au hasard ne font jamais lever le Lecteur`() {
        repeat(200) {
            val o = modeles[it % modeles.size].copyOf()
            repeat(hasard.nextInt(1, 20)) { o[hasard.nextInt(o.size)] = hasard.nextInt(256).toByte() }
            lis(o) // tout résultat est permis, pas une exception
        }
    }
}

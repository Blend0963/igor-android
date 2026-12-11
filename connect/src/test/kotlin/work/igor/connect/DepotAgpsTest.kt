// Igor Connect (AGPL-3.0, voir LICENSE) : les essais du dépôt des données satellites (AGPS). Les fichiers sont
// fabriqués ici (en-têtes vrais, contenu inventé).
package work.igor.connect

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.connect.contrat.AgpsEtat
import work.igor.connect.contrat.DonneesAgps
import work.igor.connect.contrat.ResultatAgps
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.zip.GZIPOutputStream

class DepotAgpsTest {
    @get:Rule val dossier = TemporaryFolder()

    private var maintenant = 1_796_500_000_000L
    private val jour = 86_400_000L
    private val sony = "/ephemeris/cpe/sony/lle-7day.bin"
    private val rx = "/rxnetworks/rto/7day.gz"

    private fun depot() = DepotAgps(File(dossier.root, "agps"), { maintenant })

    private fun sonyCpe(taille: Int = 500) = ByteArray(taille) { 3 }.also { it[0] = 0x2a; it[1] = 0x12; it[2] = 0xa0.toByte(); it[3] = 0x02 }

    private fun rxNetworks(heureMs: Long): ByteArray {
        val sortie = ByteArrayOutputStream()
        GZIPOutputStream(sortie).use { it.write(ByteBuffer.allocate(32).put(1).put(0).putInt((heureMs / 1000).toInt()).array()) }
        return sortie.toByteArray()
    }

    @Test
    fun `un fichier en cours d ecriture pendant Oublier ne recree pas le dossier agps`() {
        // L'horloge est lue au milieu de garder : là, le fil qui écrit s'arrête pendant qu'un autre fil fait « Oublier ».
        val entre = java.util.concurrent.CountDownLatch(1)
        var ecrivain: Thread? = null
        val racine = File(dossier.root, "depot")
        val depot = Depot(racine, {
            if (Thread.currentThread() === ecrivain) {
                entre.countDown()
                Thread.sleep(300)
            }
            maintenant
        })
        depot.agps.onAgpsRequest(sony, ResultatAgps.ABSENT)
        val o = sonyCpe()
        ecrivain = Thread { depot.agps.garder(DonneesAgps(sony, o.size.toLong(), modifie = maintenant), o) }
        ecrivain!!.start()
        assertTrue(entre.await(5, java.util.concurrent.TimeUnit.SECONDS))
        depot.toutEffacer()
        ecrivain!!.join(5_000)
        assertFalse("le dossier agps est revenu après « Oublier »", File(racine, "agps").exists())
        assertTrue(depot.agps.etat().chemins.isEmpty())
    }

    @Test
    fun `une demande de la montre est notee avec son resultat`() {
        val d = depot()
        var signale = 0
        d.quandDemande = { signale++ }
        assertNull(d.getAgpsFile(sony))
        d.onAgpsRequest(sony, ResultatAgps.ABSENT)
        val c = d.etat().chemins.single()
        assertEquals(sony, c.chemin)
        assertEquals(maintenant, c.demande)
        assertEquals(ResultatAgps.ABSENT, c.resultat)
        assertNull(c.taille)
        assertEquals(listOf(sony), d.chemins())
        assertEquals(1, signale)
    }

    @Test
    fun `un fichier choisi est garde et servi pour son chemin`() {
        val d = depot()
        d.onAgpsRequest(sony, ResultatAgps.ABSENT)
        val o = sonyCpe()
        assertNull(d.garder(DonneesAgps(sony, o.size.toLong(), modifie = maintenant - 2 * jour), o))
        assertArrayEquals(o, d.getAgpsFile(sony))
        val c = d.etat().chemins.single()
        assertEquals(o.size.toLong(), c.taille)
        assertEquals(maintenant, c.recu)
        assertEquals(maintenant - 2 * jour, c.date)
        assertNull(c.refus)
        maintenant += 1_000
        d.onAgpsRequest(sony, ResultatAgps.SERVI)
        assertEquals(maintenant, d.etat().chemins.single().servi)
        // Un redémarrage n'oublie rien.
        assertArrayEquals(o, depot().getAgpsFile(sony))
        assertEquals(d.etat(), depot().etat())
    }

    @Test
    fun `la date d un RxNetworks est celle ecrite dans le fichier`() {
        val d = depot()
        d.onAgpsRequest(rx, ResultatAgps.ABSENT)
        val o = rxNetworks(maintenant - jour)
        assertNull(d.garder(DonneesAgps(rx, o.size.toLong(), modifie = maintenant), o))
        assertEquals(maintenant / 1000 * 1000 - jour, d.etat().chemins.single().date)
    }

    @Test
    fun `un fichier refuse ne remplace pas celui en place`() {
        val d = depot()
        d.onAgpsRequest(sony, ResultatAgps.ABSENT)
        d.onAgpsRequest(rx, ResultatAgps.ABSENT)
        val o = sonyCpe()
        assertNull(d.garder(DonneesAgps(sony, o.size.toLong()), o))
        // Mauvais format, taille annoncée fausse, trop gros, trop vieux, daté dans le futur.
        assertEquals(ResultatAgps.FORMAT, d.garder(DonneesAgps(sony, 10), ByteArray(10)))
        assertEquals(ResultatAgps.FORMAT, d.garder(DonneesAgps(sony, 11), sonyCpe(10)))
        assertEquals(ResultatAgps.FORMAT, d.garder(DonneesAgps(sony, 10), null))
        assertEquals(ResultatAgps.TROP_GROS, d.garder(DonneesAgps(sony, DonneesAgps.TAILLE_MAX + 1L), null))
        val vieux = rxNetworks(maintenant - 8 * jour)
        assertEquals(ResultatAgps.TROP_VIEUX, d.garder(DonneesAgps(rx, vieux.size.toLong()), vieux))
        val futur = rxNetworks(maintenant + jour)
        assertEquals(ResultatAgps.DATE_FUTURE, d.garder(DonneesAgps(rx, futur.size.toLong()), futur))
        assertArrayEquals(o, d.getAgpsFile(sony))
        assertNull(d.getAgpsFile(rx))
        val e = d.etat().chemins.associateBy { it.chemin }
        assertEquals(ResultatAgps.TROP_GROS, e[sony]!!.refus) // le dernier refus
        assertEquals(o.size.toLong(), e[sony]!!.taille)
        assertEquals(ResultatAgps.DATE_FUTURE, e[rx]!!.refus)
    }

    @Test
    fun `seul un chemin demande par la montre recoit un fichier`() {
        val d = depot()
        val o = sonyCpe()
        assertEquals(ResultatAgps.INCONNU, d.garder(DonneesAgps(sony, o.size.toLong()), o))
        assertEquals(ResultatAgps.INCONNU, d.garder(DonneesAgps("/ephemeris/../x", o.size.toLong()), o))
        assertTrue(d.etat().chemins.isEmpty())
        assertTrue(File(dossier.root, "agps").listFiles().orEmpty().none { it.name.endsWith(".bin") })
    }

    @Test
    fun `effacer retire le fichier mais garde le chemin`() {
        val d = depot()
        d.onAgpsRequest(sony, ResultatAgps.ABSENT)
        val o = sonyCpe()
        d.garder(DonneesAgps(sony, o.size.toLong()), o)
        d.effacer(sony)
        assertNull(d.getAgpsFile(sony))
        val c = d.etat().chemins.single()
        assertEquals(sony, c.chemin)
        assertNull(c.taille); assertNull(c.recu); assertNull(c.date); assertNull(c.servi)
    }

    @Test
    fun `au plus huit chemins, les plus anciens partent avec leur fichier`() {
        val d = depot()
        d.onAgpsRequest(sony, ResultatAgps.ABSENT)
        d.garder(DonneesAgps(sony, 500), sonyCpe())
        repeat(AgpsEtat.MAX) { i ->
            maintenant += 1_000
            d.onAgpsRequest("/ephemeris/autre$i", ResultatAgps.ABSENT)
        }
        assertEquals(AgpsEtat.MAX, d.etat().chemins.size)
        assertTrue(sony !in d.chemins())
        assertNull(d.getAgpsFile(sony))
        assertTrue(File(dossier.root, "agps").listFiles().orEmpty().none { it.name.endsWith(".bin") })
    }

    @Test
    fun `un chemin invalide demande par la montre n est pas note`() {
        val d = depot()
        d.onAgpsRequest("/weather/x", ResultatAgps.ABSENT)
        assertTrue(d.etat().chemins.isEmpty())
    }

    @Test
    fun `oublier la montre efface aussi les donnees satellites`() {
        val dep = Depot(dossier.root, { maintenant })
        dep.agps.onAgpsRequest(sony, ResultatAgps.ABSENT)
        dep.agps.garder(DonneesAgps(sony, 500), sonyCpe())
        dep.toutEffacer()
        assertTrue(dep.agps.etat().chemins.isEmpty())
        assertNull(dep.agps.getAgpsFile(sony))
    }
}

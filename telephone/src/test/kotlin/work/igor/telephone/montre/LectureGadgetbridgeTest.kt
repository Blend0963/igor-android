package work.igor.telephone.montre

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class LectureGadgetbridgeTest {
    private val m = "files/montre-essai"

    private fun zip(vararg entrees: Pair<String, ByteArray>): ByteArray {
        val sortie = ByteArrayOutputStream()
        ZipOutputStream(sortie).use { z ->
            entrees.forEach { (nom, o) -> z.putNextEntry(ZipEntry(nom)); z.write(o); z.closeEntry() }
        }
        return sortie.toByteArray()
    }

    private fun fit(k: Int) = ByteArray(40) { (it + k).toByte() }

    private fun lis(o: ByteArray, l: LectureGadgetbridge = LectureGadgetbridge(), dossiers: Set<DossierGb> = DossierGb.entries.toSet()): Pair<List<FitGb>, BilanZip> {
        val vus = mutableListOf<FitGb>()
        val b = runBlocking { l.parcours(ByteArrayInputStream(o), dossiers) { vus += it; true } }
        return vus to b
    }

    @Test fun `seuls les FIT des dossiers activite, sommeil et suivi sont gardes`() {
        val o = zip(
            "$m/ACTIVITY/2024/A1.fit" to fit(1),
            "$m/SLEEP/2024/S1.fit" to fit(2),
            "$m/MONITOR/2024/M1.fit" to fit(3),
            "$m/METRICS/2024/X.fit" to fit(4),
            "$m/HRV_STATUS/2024/H.fit" to fit(5),
            "$m/ACTIVITY/2024/trace.gpx" to fit(6),
            "ACTIVITY/A2.fit" to fit(7), // sans files/
            "files/ACTIVITY/A3.fit" to fit(8), // sans le dossier de la montre
            "autre/montre/ACTIVITY/A4.fit" to fit(9),
        )
        val (vus, b) = lis(o)
        assertEquals(listOf(DossierGb.ACTIVITY to "gb-a1", DossierGb.SLEEP to "gb-s1", DossierGb.MONITOR to "gb-m1"), vus.map { it.dossier to it.nom })
        assertArrayEquals(fit(1), vus[0].octets)
        assertEquals(mapOf(DossierGb.ACTIVITY to 1, DossierGb.SLEEP to 1, DossierGb.MONITOR to 1), b.trouves)
        assertEquals(9, b.entrees)
        assertFalse(b.borne)
    }

    @Test fun `le type vient du dossier`() {
        assertEquals(4, DossierGb.ACTIVITY.typeFit)
        assertEquals(49, DossierGb.SLEEP.typeFit)
        assertEquals(32, DossierGb.MONITOR.typeFit)
        assertEquals(listOf(DossierGb.ACTIVITY, DossierGb.SLEEP, DossierGb.MONITOR), DossierGb.entries.toList())
    }

    @Test fun `l extension est insensible a la casse`() {
        val (vus, _) = lis(zip("$m/ACTIVITY/2024/Seance-Du-Matin.FIT" to fit(1), "$m/SLEEP/x.Fit" to fit(2)))
        assertEquals(listOf("gb-seance-du-matin", "gb-x"), vus.map { it.nom })
    }

    @Test fun `les preferences, la base, les journaux et les captures ne sont jamais donnes`() {
        val secret = "cle-d-appairage-secrete".toByteArray()
        val o = zip(
            "preferences/devicesettings.json" to secret,
            "database/Gadgetbridge" to secret,
            "logs/gadgetbridge.log" to secret,
            "screenshots/capture.fit" to secret,
            "preferences/ACTIVITY/x.fit" to secret,
            "$m/ACTIVITY/a.fit" to fit(1),
        )
        val (vus, b) = lis(o)
        assertEquals(1, vus.size)
        assertTrue(vus.none { String(it.octets).contains("secrete") })
        assertEquals(1, b.trouves.values.sum())
    }

    @Test fun `les chemins hostiles sont ignores et le nom ne garde que le dernier segment`() {
        val o = zip(
            "$m/ACTIVITY/../../preferences/vol.fit" to fit(1),
            "$m/ACTIVITY/./a.fit" to fit(2),
            "files//ACTIVITY/b.fit" to fit(3),
            "/files/montre/ACTIVITY/c.fit" to fit(4),
            "files\\montre\\ACTIVITY\\..\\d.fit" to fit(5),
            "$m/ACTIVITY/2024/../e.fit" to fit(6),
            "$m/ACTIVITY/2024/sous/dossier/f g~h.fit" to fit(7),
        )
        val (vus, _) = lis(o)
        assertEquals(listOf("gb-f-g-h"), vus.map { it.nom })
    }

    @Test fun `classement des chemins`() {
        assertEquals(DossierGb.MONITOR, LectureGadgetbridge.classe("files/x/MONITOR/2024/a.fit"))
        assertNull(LectureGadgetbridge.classe("files/x/MONITOR/"))
        assertNull(LectureGadgetbridge.classe("files/x/MONITOR/..fit/../a.fit"))
        assertNull(LectureGadgetbridge.classe("files/x/MONITOR"))
    }

    @Test fun `un fichier de plus de 10 Mo est saute et compte, les suivants sont lus`() {
        val gros = ByteArray(10 * 1024 * 1024 + 1)
        val o = zip("$m/ACTIVITY/gros.fit" to gros, "$m/ACTIVITY/petit.fit" to fit(1))
        val (vus, b) = lis(o)
        assertEquals(listOf("gb-petit"), vus.map { it.nom })
        assertEquals(1, b.tropGros)
        assertEquals(1, b.trouves[DossierGb.ACTIVITY])
    }

    @Test fun `un fichier de 10 Mo tout juste passe`() {
        val o = zip("$m/ACTIVITY/juste.fit" to ByteArray(10 * 1024 * 1024))
        val (vus, b) = lis(o)
        assertEquals(1, vus.size)
        assertEquals(0, b.tropGros)
    }

    @Test fun `au dela de 30 000 entrees la lecture s arrete`() {
        val entrees = (1..12).map { "$m/ACTIVITY/a$it.fit" to fit(it) }.toTypedArray()
        val (vus, b) = lis(zip(*entrees), LectureGadgetbridge(maxEntrees = 10))
        assertEquals(10, vus.size)
        assertTrue(b.borne)
        assertEquals(30_000, LectureGadgetbridge().maxEntrees)
    }

    @Test fun `au dela de 1 Go decompresse la lecture s arrete, les fichiers sautes comptent aussi`() {
        val o = zip("database/Gadgetbridge" to ByteArray(5_000), "$m/ACTIVITY/a.fit" to fit(1), "$m/ACTIVITY/b.fit" to fit(2))
        val (vus, b) = lis(o, LectureGadgetbridge(maxTotal = 5_020))
        assertEquals(0, vus.size)
        assertTrue(b.borne)
        assertEquals(1024L * 1024 * 1024, LectureGadgetbridge().maxTotal)
    }

    @Test fun `un meme nom dans un dossier recoit un suffixe, toujours le meme`() {
        val o = zip("$m/MONITOR/2023/j.fit" to fit(1), "$m/MONITOR/2024/j.fit" to fit(2), "$m/SLEEP/j.fit" to fit(3))
        val (vus, _) = lis(o)
        assertEquals(listOf("gb-j", "gb-j-2", "gb-j"), vus.map { it.nom })
        assertEquals(listOf("gb-j", "gb-j-2"), lis(o, dossiers = setOf(DossierGb.MONITOR)).first.map { it.nom })
    }

    @Test fun `seul le dossier demande est donne, et la visite peut arreter`() {
        val o = zip("$m/ACTIVITY/a.fit" to fit(1), "$m/SLEEP/s.fit" to fit(2), "$m/ACTIVITY/b.fit" to fit(3))
        assertEquals(listOf("gb-s"), lis(o, dossiers = setOf(DossierGb.SLEEP)).first.map { it.nom })
        val vus = mutableListOf<String>()
        runBlocking { LectureGadgetbridge().parcours(ByteArrayInputStream(o), setOf(DossierGb.ACTIVITY)) { vus += it.nom; false } }
        assertEquals(listOf("gb-a"), vus)
    }

    @Test fun `un zip abime leve une erreur d entree sortie`() {
        val o = zip("$m/ACTIVITY/a.fit" to ByteArray(5000) { (it * 7).toByte() })
        val tronque = o.copyOf(o.size / 2)
        val r = runCatching { lis(tronque) }
        assertTrue(r.isFailure && r.exceptionOrNull() is java.io.IOException)
    }
}

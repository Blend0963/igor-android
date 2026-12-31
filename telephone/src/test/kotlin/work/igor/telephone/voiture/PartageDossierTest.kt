package work.igor.telephone.voiture

import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import work.igor.commun.voiture.DossierGarage
import work.igor.commun.voiture.OptionsDossier
import work.igor.commun.voiture.SanteVoiture

class PartageDossierTest {
    @get:Rule val cache = TemporaryFolder()

    @Test fun `un seul export reste, sous un nom sans donnee personnelle`() {
        val a = 1_798_732_800_000L
        val d = DossierGarage.prepare(SanteVoiture(a, 0, null, null, null, null, emptyList(), null, null, emptyList(), emptyList(), emptyList(), null), emptyList(), emptyMap(), OptionsDossier(), a, ZoneId.of("Europe/Paris"))
        val reste = { File(cache.root, PartageDossier.DOSSIER).list()!!.toList() }
        PartageDossier.ecrit(cache.root, d, SortieDossier.PDF) { it.write(1) }
        assertEquals(listOf("dossier-garage-2026-12-31.pdf"), reste())
        for (s in listOf(SortieDossier.EXCEL, SortieDossier.CSV)) { assertTrue(PartageDossier.ecrit(cache.root, d, s) {}.length() > 10); assertEquals(listOf("mesures-voiture-2026-12-31.${s.extension}"), reste()) }
        val t = File(cache.root, PartageDossier.DOSSIER).listFiles()!!.single().lastModified()
        PartageDossier.menage(cache.root, t + 60_000); assertEquals(1, reste().size)
        PartageDossier.menage(cache.root, t + 2 * 3_600_000); assertTrue(!File(cache.root, PartageDossier.DOSSIER).exists())
        assertTrue(File("src/main/res/xml/photos.xml").readText().contains("path=\"${PartageDossier.DOSSIER}/\""))
    }
}

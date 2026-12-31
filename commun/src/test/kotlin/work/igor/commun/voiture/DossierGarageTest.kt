package work.igor.commun.voiture

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DossierGarageTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val a = ZonedDateTime.of(2026, 12, 31, 17, 0, 0, 0, zone).toInstant().toEpochMilli()
    private val dep = ZonedDateTime.of(2026, 12, 28, 16, 36, 0, 0, zone).toInstant().toEpochMilli()
    private val code = dep + 600_000
    private val serie = "VF36DRHTM21234567"
    private fun trajet(id: String, debut: Long) = TrajetVu(id, debut, debut + 1_800_000, 21.0, "Belle-Rive", "Val-Songe", 6.3, false, 1.2, 2.1, 86.0, true)
    private fun part(debut: Long, n: Int = 1_800) = ReleveVoiture(debut, debut, n, mapOf(
        "0C" to List(n) { 800.0 + it % 900 }, "0D" to List(n) { (it / 10.0).coerceAtMost(112.0) }, "0B" to List(n) { 100.0 + it % 60 }, "05" to List(n) { if (it % 10 == 0) 20.0 + it / 30 else null }, "100" to List(n) { 14.1 }, "FF" to List(n) { 1.0 }),
        listOf(CodeVu(code, "P0299", "Pression trop basse", false)), serie)
    private fun releve(t: TrajetVu) = ReleveTrajet(t.debut, t.fin, 86.0, 1, 4.0, 10.4, null, ConsoTrajet(21.0, 6.4, 5.9), emptyList(), emptyList(), listOf(part(t.debut)))
    private val trajets = listOf(trajet("v-3", dep + 86_400_000), trajet("v-2", dep), trajet("v-1", dep - 86_400_000), trajet("v-0", dep - 2 * 86_400_000L))
    private val releves = trajets.associate { it.id to releve(it) }
    private val sante = SanteVoiture(a, 47, dep - 90 * 86_400_000L, 214_380.0, "Peugeot 407 2.2 HDi", serie,
        listOf(Tendance("demarrage", EtatTendance.SURVEILLER, -0.8, dep - 80 * 86_400_000L, listOf(PointTendance(dep - 9, 10.4), PointTendance(dep, 9.6)))),
        DiagVoiture(a - 60_000, true, listOf(CodePresent("P0299", "Pression de suralimentation trop basse", false)), listOf(ControleAntipollution("Filtre à particules", false), ControleAntipollution("Composants", true))),
        null, listOf(CodeSante(CodeVu(code, "P0299", "Pression de suralimentation trop basse", false), "v-2")),
        listOf(MomentVoiture("m1", code + 5_000, "=vibre; en \"accélérant\"", "v-2")), listOf(EcheanceVoiture("Vidange & filtres", 4_200.0, null, "ok")), 0.93)
    private fun prepare(o: OptionsDossier = OptionsDossier()) = DossierGarage.prepare(sante, trajets.map { it.id }, releves, o, a, zone)
    private fun excel(d: DossierGarage) = ByteArrayOutputStream().also { TableurGarage.excel(d, it) }.toByteArray()
    private fun xml(o: ByteArray) = ZipInputStream(ByteArrayInputStream(o)).use { z -> generateSequence { z.nextEntry }.map { it.name to z.readBytes().decodeToString() }.toMap() }
    private fun csv(d: DossierGarage) = ByteArrayOutputStream().also { TableurGarage.csv(d, it) }.toByteArray().decodeToString()
    private fun pages(d: DossierGarage) = PagesDossier.compose(d) { t, taille, gras -> t.length * taille * if (gras) 0.56f else 0.5f }
    private fun mots(d: DossierGarage) = pages(d).flatten().filterIsInstance<TracePdf.Texte>().joinToString("\n") { it.t }

    @Test fun `le depart d'un trajet n'est ni dans le PDF, ni dans le classeur, ni dans le CSV`() {
        val d = prepare()
        for (sortie in listOf(d.toString(), mots(d), xml(excel(d)).values.joinToString(), csv(d), DossierGarage.fichier(a, zone, "pdf"))) {
            for (mot in listOf("Belle-Rive", "Val-Songe", serie)) assertFalse(mot, sortie.contains(mot))
        }
    }

    @Test fun `le texte d'un moment et le numero de serie suivent leur option`() {
        val sans = prepare(OptionsDossier(moments = false)); val avec = prepare(OptionsDossier(serie = true))
        for ((d, dit) in listOf(sans to false, avec to true)) {
            for (sortie in listOf(mots(d), xml(excel(d)).values.joinToString(), csv(d))) assertEquals(dit, sortie.contains("vibre"))
            assertEquals(dit, mots(d).contains(serie)); assertEquals(dit, xml(excel(d)).values.joinToString().contains(serie))
        }
        val rien = prepare(OptionsDossier(false, false, false, false, false))
        assertFalse(mots(rien).contains("P0299") || mots(rien).contains("Vidange") || mots(rien).contains("Démarrage") || mots(rien).contains("Voyant"))
        assertTrue(rien.mesures.isEmpty())
    }

    @Test fun `le code porte ses mesures et dit d'ou elles viennent`() {
        val c = prepare().codes!!.single()
        assertEquals("enregistré", c.etat); assertTrue(c.source!!, c.source!!.endsWith("16:46:00")); assertEquals(61, c.autour!!.n)
        assertEquals(40.0, c.mesures.first { it.mesure.pid == "05" }.valeur, 0.0)
        val figee = sante.copy(codes = listOf(sante.codes[0].let { it.copy(vu = it.vu.copy(figee = mapOf("0C" to 2310.0, "FF" to 1.0))) }))
        DossierGarage.prepare(figee, emptyList(), releves, OptionsDossier(), a, zone).codes!!.single().let { assertEquals("Trame figée du calculateur", it.source); assertEquals(1, it.mesures.size) }
        assertEquals("plus présent", DossierGarage.prepare(sante.copy(diag = sante.diag!!.copy(codes = emptyList())), emptyList(), emptyMap(), OptionsDossier(), a, zone).codes!!.single().etat)
        val nu = DossierGarage.prepare(sante.copy(codes = emptyList()), emptyList(), emptyMap(), OptionsDossier(), a, zone).codes!!.single()
        assertEquals(sante.diag!!.a, nu.a); assertNull(nu.source)
    }

    @Test fun `les pages tiennent dans la feuille et se comptent`() {
        val beaucoup = sante.copy(moments = List(60) { MomentVoiture("m$it", code + it, "un bruit sourd à l'avant droit ".repeat(8)) })
        val p = pages(DossierGarage.prepare(beaucoup, trajets.map { it.id }, releves, OptionsDossier(), a, zone))
        assertTrue(p.size > 3)
        p.forEachIndexed { i, l ->
            assertTrue(l.any { it is TracePdf.Texte && it.t == "Page ${i + 1} / ${p.size}" }); assertTrue(l.any { it is TracePdf.Texte && it.t == PagesDossier.PIED })
            for (e in l) when (e) {
                is TracePdf.Texte -> assertTrue("$e", e.y in 0f..820f && e.x in 40f..555f)
                is TracePdf.Trait -> assertTrue("$e", maxOf(e.y1, e.y2) <= 800f)
                is TracePdf.Courbe -> assertTrue(e.points.all { it.first in 40f..555f && it.second in 100f..800f })
            }
        }
        val m = mots(prepare())
        for (t in listOf("Peugeot 407 2.2 HDi", "relevé du 31 décembre 2026", "La minute autour du code", "Trajet du 28 déc., 16:36 à 17:05", "Incomplet : filtre à particules", "Vidange & filtres")) assertTrue(t, m.contains(t))
        assertFalse(m.contains("5,9") || m.contains("L/100"))
        assertEquals(3, prepare().courbes.size)
    }

    @Test fun csvPourExcelEnFrancais() {
        val l = csv(prepare()).split("\r\n")
        assertEquals("\uFEFFDate;Heure;Régime (tr/min);Vitesse (km/h);Collecteur (kPa);Eau (°C);Tension (V);Repère", l[0])
        assertEquals("27/12/2026;16:36:00;800;0;100;20;14,1;", l[1])
        assertTrue(l.any { it.startsWith("28/12/2026;16:46:00;") && it.endsWith(";P0299") })
        assertTrue(l.any { it.endsWith(";\"'=vibre; en \"\"accélérant\"\"\"") })
        assertEquals("'+33", TableurGarage.texteCsv("+33")); assertEquals("'-x", TableurGarage.texteCsv(" -x")); assertEquals("'@a", TableurGarage.texteCsv("\t@a")); assertEquals("a b", TableurGarage.texteCsv("a\nb"))
    }

    @Test fun classeur() {
        val x = xml(excel(prepare()))
        assertTrue(x.getValue("xl/workbook.xml").contains("Trajet 2026-12-28 16h36")); assertTrue(x.getValue("xl/worksheets/sheet2.xml").contains("state=\"frozen\""))
        assertEquals(46_387.5, ClasseurExcel.serie(ZonedDateTime.of(2026, 12, 31, 12, 0, 0, 0, zone).toInstant().toEpochMilli(), zone), 1e-9)
        assertEquals(listOf("A", "Z", "AA", "AZ", "BA"), listOf(0, 25, 26, 51, 52).map(ClasseurExcel::colonne))
        val n = ClasseurExcel.noms(listOf("a[b]:c*?/\\d", "x".repeat(40), "x".repeat(40), "''", "Santé", "santé"))
        assertTrue(n.all { it.length in 1..31 && it.none { c -> c in "[]:*?/\\" } }); assertEquals(n.size, n.map { it.lowercase() }.toSet().size)
        assertEquals("a&lt;b&gt;&amp;&quot;", ClasseurExcel.xml("a<b>\u0000&\"\uFFFF"))
        // À ouvrir avec un vrai tableur : ESSAI_TABLEUR=<dossier>.
        System.getenv("ESSAI_TABLEUR")?.let { File(it, "essai.xlsx").writeBytes(excel(prepare())); File(it, "essai.csv").writeText(csv(prepare())) }
    }
}

package work.igor.explorer.ecrans.sport.montagne

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import work.igor.commun.explorer.PointGeo
import work.igor.commun.sport.montagne.CadrageMontagne
import work.igor.commun.sport.montagne.CameraMontagne
import work.igor.commun.sport.montagne.Cases
import work.igor.commun.sport.montagne.CasesTerritoire
import work.igor.commun.sport.montagne.Emprise
import work.igor.commun.sport.montagne.ImageMontagne
import work.igor.commun.sport.montagne.Relief
import work.igor.commun.sport.montagne.Teinte
import work.igor.commun.sport.montagne.Terrain
import work.igor.commun.sport.montagne.Trace
import work.igor.commun.sport.montagne.TraceScene
import work.igor.commun.sport.montagne.VueMontagne
import java.io.File
import java.util.Base64

/** Le dessin de la montagne (croquis 207) : ses ordres, ce qu'il envoie une fois, et le rejeu dans un navigateur. */
class DessinMontagneTest {
    private fun terrain(h: Float = 500f) = Terrain(Relief(Emprise(PointGeo(45.0, 5.0), 11.0), 21, FloatArray(441) { h + it % 21 * 10 }))
    private fun trace(t: Terrain, cle: String = "a") = TraceScene(cle, cle, Trace(t, listOf(2f to 2f, 5f to 5f, 8f to 4f)))
    private fun GlMontagneEnregistre.apres(f: () -> Unit): List<String> { val a = ordres.size; f(); return noms().drop(a) }

    @Test fun `le terrain et la trace ne sont envoyes qu'une fois`() {
        val gl = GlMontagneEnregistre(); val d = DessinMontagne(gl); d.prepare(); val t = terrain(); val i = ImageMontagne(t, VueMontagne(), trace(t))
        val un = gl.apres { d.dessine(i, 400, 800, 2f) }; assertEquals(1, un.count { it == "maillage" }); assertEquals(3, un.count { it == "image" })
        val deux = gl.apres { d.dessine(i.copy(vue = VueMontagne(a = 1f)), 400, 800, 2f) }
        assertTrue(deux.none { it in listOf("maillage", "image", "sommets", "uniforme") })
        assertEquals(4, deux.count { it == "bande" }); assertEquals(listOf("dessine", "dessine"), deux.filter { it == "dessine" }); assertEquals("rends", deux.last())
    }

    @Test fun `plein ecran, ni tranche ni ombre au sol - sans trace, aucun ruban`() {
        val gl = GlMontagneEnregistre(); val d = DessinMontagne(gl); d.prepare()
        val o = gl.apres { d.dessine(ImageMontagne(terrain(), VueMontagne(plein = 1f)), 400, 800, 2f) }
        assertEquals(0, o.count { it == "bande" || it == "dessine" }); assertEquals(1, o.count { it == "dessineMaillage" })
        assertTrue(gl.apres { d.dessine(ImageMontagne(terrain(), VueMontagne()), 0, 0, 2f) }.isEmpty())
    }

    @Test fun `les vieux terrains sont oublies, et un refus se dit`() {
        val gl = GlMontagneEnregistre(); val d = DessinMontagne(gl); d.prepare()
        val o = gl.apres { repeat(6) { d.dessine(ImageMontagne(terrain(it * 100f), VueMontagne()), 400, 800, 2f) } }
        assertTrue(o.count { it == "oublieMaillage" } >= 3)
        assertThrows(IllegalStateException::class.java) { DessinMontagne(GlMontagneEnregistre(true)).prepare() }
    }

    // --- le rejeu, à la main : REJEU_MONTAGNE = un dossier où écrire les ordres, DONNEES_207 = donnees.json du croquis ---
    @Test fun `rejeu dans un navigateur`() {
        val dossier = System.getenv("REJEU_MONTAGNE"); assumeTrue(!dossier.isNullOrEmpty())
        val o = Json.parseToJsonElement(File(System.getenv("DONNEES_207")).readText()).jsonObject
        fun terrain(k: String): Terrain { val r = o[k]!!.jsonObject; val b = Base64.getDecoder().decode(r["h"]!!.jsonPrimitive.content); val a = r["min"]!!.jsonPrimitive.double; val z = r["max"]!!.jsonPrimitive.double; val n = r["N"]!!.jsonPrimitive.int
            return Terrain(Relief(Emprise(PointGeo(44.868, 5.545), r["km"]!!.jsonPrimitive.double), n, FloatArray(n * n) { i -> (a + ((b[2 * i].toInt() and 255) or (b[2 * i + 1].toInt() and 255 shl 8)) * (z - a) / 65535).toFloat() })) }
        val vey = terrain("veymont"); val ver = terrain("vercors")
        fun trace(k: String, m: Boolean = false): TraceScene { val t = (o["traces"] as JsonObject)[k]!!.jsonObject; val p = (t["p"] as JsonArray).map { (it.jsonArray[0].jsonPrimitive.double * 11).toFloat() to (it.jsonArray[1].jsonPrimitive.double * 11).toFloat() }; val z = (t["z"] as JsonArray).map { it.jsonPrimitive.double }
            return TraceScene(k, k + m, Trace(vey, p, if (m) z.map { ((it - z.min()) / (z.max() - z.min())).coerceIn(.02, .98) } else null)) }
        fun bloc(v: VueMontagne, h: Float, ouvert: Boolean = false) = CadrageMontagne.bloc(v, ouvert, 893f, h, 70f, false)
        fun sur(t: TraceScene) = CameraMontagne.cadre(t.trace, 11f).let { (x, y, d) -> VueMontagne(x, y, d, a = .85f) }
        val c = trace("cretes"); val r = trace("pisteR"); val vert = Teinte.de("#4fc8bd")
        val scenes = mapOf(
            "accueil" to ImageMontagne(vey, bloc(sur(c), 432f), c), "accueil-ouvert" to ImageMontagne(vey, bloc(sur(c), 432f, true), c),
            "seance" to trace("cretes", true).let { ImageMontagne(vey, bloc(sur(it), 440f), it, rev = 1f) },
            "niveaux" to ImageMontagne(vey, bloc(sur(c), 432f), c, cont = 1f),
            "sommets" to ImageMontagne(ver, bloc(VueMontagne(12f, 12f, 11.4f, 1.2f, .9f), 420f)),
            "territoire" to ImageMontagne(ver, bloc(VueMontagne(12f, 12f, 11.4f, -.25f), 420f), ter = 1f, cases = Cases(CasesTerritoire.image(24f, (0 until 48 * 48).asSequence().filter { (it % 48 - 24) * (it % 48 - 24) + (it / 48 - 22) * (it / 48 - 22) < 200 && (it % 48 + it / 48) % 3 > 0 }.map { (it % 48 + .5) / 2 to (it / 48 + .5) / 2 }))),
            "pistes" to ImageMontagne(vey, bloc(VueMontagne(5.15f, 3.4f, 1.9f, 1.2f, .85f), 420f), r, Teinte.de("#d9606a"), autres = listOf("pisteB" to "#62b6ea", "pisteN" to "#ece7de", "pisteV" to "#7fc79a").map { (k, t) -> trace(k) to Teinte.de(t) }),
            "plein" to ImageMontagne(vey, CadrageMontagne.plein(sur(c), 11f, false, sur(c).demi, false), c),
            "vert" to ImageMontagne(vey, bloc(sur(c), 432f), c, vert, prog = .5f),
        )
        for ((n, i) in scenes) { val gl = GlMontagneEnregistre(); DessinMontagne(gl).also { it.prepare() }.dessine(i, if (n.endsWith("ouvert")) 1700 else 824, if (n.endsWith("ouvert")) 1764 else 1786, 2f); File(dossier!!, "$n.json").writeText(gl.ordres.joinToString(",\n", "[", "]")) }
    }
}

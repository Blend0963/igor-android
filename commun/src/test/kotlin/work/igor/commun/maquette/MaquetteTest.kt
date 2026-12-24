package work.igor.commun.maquette

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Une maison INVENTÉE : deux pièces, une fenêtre au nord, deux lampes. */
object PlanInvente {
    const val PLAN = """{"v":1,"cadre":[100,100,900,1300],"hauteur":118,
      "murs":[[100,100,300,125],[700,100,900,125],[100,100,125,1300],[875,100,900,1300],[100,1275,900,1300],[125,690,620,715]],
      "fenetre":[300,100,700,125],"plante":[820,190],
      "meubles":[{"nom":"Canapé","boites":[[180,260,300,560,0,45,1.1],[180,260,215,560,45,80,1.1]]},{"nom":"Table","boites":[[480,320,700,460,60,70,1.4]]},{"nom":"Lit","fixe":true,"boites":[[200,900,460,1200,0,50,1.2]]},{"nom":"Meuble","boites":[[760,760,870,1160,0,90,0.9]]}],
      "pieces":[{"nom":"Salon","boite":[125,125,875,690]}],
      "emplacements":{"light.salon":{"x":400,"y":380,"z":100},"light.chambre":{"x":560,"y":1050,"z":90},"cover.volet":{"x":500,"y":140,"z":60},"media_player.enceinte":{"x":800,"y":600,"z":40},"igor.voix":{"x":240,"y":640,"z":60}}}"""
    fun reponse(plan: String = PLAN) = """{"plan":$plan,"rev":"0123456789abcdef","modifiable":false}"""
    val plan get() = PlanMaison.lis(reponse())!!.plan!!
}

class PlanMaisonTest {
    @Test fun `le plan du site est lu tel quel`() {
        val p = PlanInvente.plan
        assertEquals(Rectangle(100f, 100f, 900f, 1300f), p.cadre)
        assertEquals(6, p.murs.size); assertEquals(5, p.meubles.size)
        assertEquals(Place3(400f, 380f, 100f), p.places["light.salon"])
        assertNotNull(p.places[PlanMaison.VOIX])
    }
    @Test fun `pas de plan chez le site n'est pas une erreur`() {
        val l = PlanMaison.lis("""{"plan":null,"modifiable":false}""")
        assertNotNull(l); assertNull(l!!.plan)
    }
    @Test fun `une forme inattendue ne donne jamais de plan`() {
        val mauvais = listOf(
            "", "[]", "{}", """{"plan":3}""", PlanInvente.reponse(PlanInvente.PLAN.replace("\"v\":1", "\"v\":2")),
            PlanInvente.reponse(PlanInvente.PLAN.replace("[100,100,900,1300]", "[0,0,10,10]")), PlanInvente.reponse(PlanInvente.PLAN.replace("\"hauteur\":118", "\"hauteur\":1e9")),
            PlanInvente.reponse(PlanInvente.PLAN.replace("\"x\":400", "\"x\":2000")), PlanInvente.reponse(PlanInvente.PLAN.replace("light.salon", "lock.porte")),
            PlanInvente.reponse(PlanInvente.PLAN.replace("[480,320,700,460,60,70,1.4]", "[480,320,700,460,70,60,1.4]")), PlanInvente.reponse(PlanInvente.PLAN.replace("[300,100,700,125]", "[300,300,700,325]")),
            PlanInvente.reponse(PlanInvente.PLAN.replace("[125,690,620,715]", List(80) { "[125,690,620,715]" }.joinToString(","))), "x".repeat(PlanMaison.TAILLE_MAX + 1),
        )
        mauvais.forEach { assertNull(it.take(80), PlanMaison.lis(it)?.plan) }
    }
}

class GeometrieTest {
    private val g = Geometrie(PlanInvente.plan)
    @Test fun `chaque boite a cinq faces de six sommets`() {
        // Le socle, les murs, l'allège, les meubles, le pot et le volet ; plus le sol et neuf feuilles.
        assertEquals((1 + 6 + 1 + 5 + 1 + 1) * 30 + 6 + 9 * 6, g.nombre)
        assertTrue(g.sommets.all { it.isFinite() })
    }
    @Test fun `un mur exterieur a sa facade, une cloison n'en a pas`() {
        assertEquals(-1f to 0f, g.facade(Rectangle(100f, 100f, 125f, 1300f)))
        assertEquals(0f to 1f, g.facade(Rectangle(100f, 1275f, 900f, 1300f)))
        assertNull(g.facade(Rectangle(125f, 690f, 620f, 715f)))
    }
}

class LumiereTest {
    private val l = Lumiere(Geometrie(PlanInvente.plan))
    private fun ByteArray.la(x: Float, y: Float) = this[((y - l.gy) * Lumiere.LY / l.gh).toInt() * Lumiere.LX + ((x - l.gx) * Lumiere.LX / l.gl).toInt()].toInt() and 255
    @Test fun `une lampe eclaire sa piece, et le mur arrete sa lumiere`() {
        val c = l.lampe(400f, 380f)
        assertTrue(c.la(410f, 390f) > 220)
        assertEquals("derrière la cloison", 0, c.la(300f, 760f))
        assertTrue("par l'ouverture", c.la(760f, 740f) > 0)
        assertTrue("plus loin, moins fort", c.la(410f, 390f) > c.la(600f, 600f))
    }
    @Test fun `le jour entre par la fenetre, et par elle seule`() {
        val j = l.jour()
        assertTrue(j.la(500f, 220f) > j.la(500f, 600f))
        assertEquals(0, j.la(200f, 800f))
        assertTrue(Lumiere(Geometrie(PlanInvente.plan.copy(fenetre = null))).jour().all { it.toInt() == 0 })
    }
    @Test fun `le pied des murs est dans l'ombre, le milieu d'une piece non`() {
        val c = l.contact()
        assertTrue("${c.la(130f, 800f)}", c.la(130f, 800f) < 200); assertEquals(255, c.la(560f, 1040f))
    }
}

class VueMaquetteTest {
    private val repos = Angle(-.62f, .86f)
    private fun vue() = VueMaquette(Geometrie(PlanInvente.plan), repos)
    private fun VueMaquette.laisse(t0: Long, ms: Long): Long { var t = t0; while (t < t0 + ms) { t += 16; avance(.016f, t) }; return t }

    @Test fun `toute la maquette tient dans le cadre, a chaque angle`() {
        val g = Geometrie(PlanInvente.plan)
        for (a in 0..12) for (i in listOf(.62f, .86f, 1.5f)) for (f in listOf(1.1f, .6f)) {
            val v = VueMaquette(g, Angle(a * .52f, i)); val m = v.matrice(600f * f, 600f)
            for (x in listOf(100f, 900f)) for (y in listOf(100f, 1300f)) {
                val p = v.ecran(m, x, y, 0f)
                assertTrue("a=$a i=$i $p", p.x in -.1f..1.1f && p.y in -.1f..1.1f)
            }
        }
    }
    @Test fun `au repos, plus rien n'est redessine`() {
        val v = vue(); v.pose(.9f, 1f)
        assertFalse(v.avance(.016f, 0))
        v.jourVoulu = .06f
        assertTrue(v.avance(.016f, 16)); v.laisse(16, 4_000)
        assertFalse(v.avance(.016f, 5_000)); assertEquals(.06f, v.jour, 1e-4f)
    }
    @Test fun `un doigt tourne et penche, et la vue revient seule apres trente secondes`() {
        val v = vue(); v.pose(.9f, 1f)
        v.poseDoigt(0); v.chemin(80f); v.glisse(-60f, 30f, 360f, 16); v.leveDoigt(200)
        var t = v.laisse(200, 2_000)
        assertTrue(v.angle.a > repos.a + .3f); assertTrue(v.angle.i > repos.i)
        t = v.laisse(t, 26_000); assertTrue(v.angle.a > repos.a + .3f)
        v.laisse(t, 4_000); assertEquals(repos.a, v.angle.a, .01f); assertEquals(repos.i, v.angle.i, .01f)
    }
    @Test fun `deux appuis brefs remettent droit, un seul non`() {
        val v = vue(); v.pose(.9f, 1f)
        v.poseDoigt(0); v.chemin(99f); v.approche(1.8f, 10); v.glisse(40f, 0f, 360f, 20); v.leveDoigt(300)
        var t = v.laisse(300, 1_500)
        assertEquals(1.8f, v.angle.z, .02f)
        v.poseDoigt(t); v.leveDoigt(t + 50); t = v.laisse(t + 50, 100); assertTrue(v.angle.z > 1.7f)
        v.poseDoigt(t); v.leveDoigt(t + 40); v.laisse(t + 40, 1_500)
        assertEquals(1f, v.angle.z, .01f); assertEquals(repos.a, v.angle.a, .01f)
    }
    @Test fun `l'approche et l'inclinaison ont des bornes, le retour prend le plus court chemin`() {
        val v = vue(); v.pose(.9f, 1f)
        v.poseDoigt(0); v.chemin(99f); v.approche(50f, 5); v.glisse(-1_250f, 900f, 360f, 10); v.leveDoigt(200)
        v.laisse(200, 2_000)
        assertEquals(VueMaquette.Z_MAX, v.angle.z, .01f); assertEquals(VueMaquette.I_MAX, v.angle.i, .01f)
        val avant = v.angle.a
        v.va(repos); v.laisse(3_000, 2_000)
        assertTrue("moins d'un demi-tour", abs(v.angle.a - avant) <= 3.2f)
    }
    @Test fun `une lampe s'allume et s'eteint en fondu`() {
        val v = vue(); val l = LampeMaquette("light.a", 400f, 380f, 100f, true, .8f, Triple(255, 196, 130))
        v.lampes(listOf(l)); v.avance(.016f, 0)
        assertTrue(v.force("light.a") in .001f..0.4f)
        v.laisse(0, 3_000); assertEquals(.8f, v.force("light.a"), .001f)
        v.lampes(listOf(l.copy(allumee = false))); v.laisse(3_000, 3_000); assertEquals(0f, v.force("light.a"), .001f)
    }
}

class SuitePlanTest {
    @Test fun `un plan se garde, un refus l'efface, une panne n'y touche pas`() {
        val v = SuitePlan.de(200, PlanInvente.reponse())
        assertTrue(v is SuitePlan.Voici && v.plan == PlanInvente.plan && v.texte == PlanInvente.reponse())
        assertEquals(SuitePlan.Aucun, SuitePlan.de(200, """{"plan":null}"""))
        for (s in listOf(403, 404)) assertEquals(SuitePlan.Aucun, SuitePlan.de(s, """{"error":"not found"}"""))
        for (s in listOf(0, 401, 429, 502, 503)) assertEquals(SuitePlan.Garde, SuitePlan.de(s, ""))
        assertEquals("un corps illisible n'efface rien", SuitePlan.Garde, SuitePlan.de(200, "<html>"))
    }
}

class AppareilsMaquetteTest {
    private fun e(id: String, etat: String, attrs: String = "{}") = work.igor.commun.EntityState(id, etat, kotlinx.serialization.json.Json.parseToJsonElement(attrs) as kotlinx.serialization.json.JsonObject)
    private val etats = listOf(e("light.salon", "on", """{"brightness":128,"friendly_name":"Salon"}"""), e("light.chambre", "off"), e("cover.volet", "open", """{"current_position":40}"""), e("media_player.enceinte", "playing")).associateBy { it.entityId }
    private val plan = PlanInvente.plan

    @Test fun `une pastille par appareil lu, aucune pour un appareil sans etat`() {
        assertEquals(setOf("light.salon", "light.chambre", "cover.volet", "media_player.enceinte"), AppareilsMaquette.pastilles(plan, etats, PageMaquette.MAISON).map { it.id }.toSet())
        assertEquals(setOf("light.salon"), AppareilsMaquette.pastilles(plan, etats.filterKeys { it == "light.salon" }, PageMaquette.MAISON).map { it.id }.toSet())
        assertTrue(AppareilsMaquette.pastilles(plan, etats, PageMaquette.SECURITE).isEmpty())
    }
    @Test fun `le son ne montre que ce qui en fait`() =
        assertEquals(setOf("media_player.enceinte", "igor.voix"), AppareilsMaquette.pastilles(plan, etats, PageMaquette.SON).map { it.id }.toSet())
    @Test fun `la lampe eclaire a sa force, le volet laisse entrer sa part du jour`() {
        val l = AppareilsMaquette.lampes(plan, etats)
        assertEquals(128 / 255f, l.first { it.id == "light.salon" }.force, 1e-3f); assertTrue(l.first { it.id == "light.salon" }.allumee); assertFalse(l.first { it.id == "light.chambre" }.allumee)
        assertEquals(.4f, AppareilsMaquette.volet(plan, etats), 1e-3f)
        assertEquals("50 %", AppareilsMaquette.pastilles(plan, etats, PageMaquette.MAISON).first { it.id == "light.salon" }.detail)
    }
    @Test fun `le jour suit le soleil de la maison, sinon l'heure`() {
        assertEquals(.06f, AppareilsMaquette.jour(emptyMap(), 22)); assertEquals(.9f, AppareilsMaquette.jour(emptyMap(), 12))
        assertEquals(.06f, AppareilsMaquette.jour(mapOf("sun.sun" to e("sun.sun", "below_horizon")), 12))
    }
}

/** Le rendu logiciel (le même calcul que la carte graphique) : la maquette est là, et ses lampes l'éclairent. */
class RenduLogicielTest {
    private val g = Geometrie(PlanInvente.plan); private val l = Lumiere(g)
    private fun rend(allumee: Boolean, jour: Float = .06f, volet: Float = 0f): IntArray {
        val lampes = listOf(LampeMaquette("light.salon", 400f, 380f, 100f, allumee, .8f, Triple(255, 176, 92)))
        val v = VueMaquette(g, Angle(-.62f, .86f)); v.lampes(lampes, true); v.pose(jour, volet)
        return RenduLogiciel(g, l).dessine(ImageMaquette.de(g, v, lampes, 220f, 160f), mapOf("light.salon" to l.lampe(400f, 380f)), 220, 160)
    }
    private fun lum(i: IntArray) = i.sumOf { ((it shr 16 and 255) + (it shr 8 and 255) + (it and 255)).toLong() }
    @Test fun `la maquette couvre une bonne part de l'image, le fond reste transparent`() {
        val i = rend(false); val pleins = i.count { it != 0 }
        assertTrue("$pleins", pleins in 220 * 160 / 6..220 * 160 * 9 / 10); assertEquals(0, i[0])
    }
    @Test fun `une lampe allumee eclaire, et en ambre`() {
        val nuit = rend(false); val lampe = rend(true)
        assertTrue("${lum(nuit)} ${lum(lampe)}", lum(lampe) > lum(nuit) * 1.15)
        assertTrue(lampe.sumOf { ((it shr 16 and 255) - (it and 255)).toLong() } > nuit.sumOf { ((it shr 16 and 255) - (it and 255)).toLong() })
    }
    @Test fun `le jour entre quand le volet s'ouvre`() = assertTrue(lum(rend(false, .9f, 1f)) > lum(rend(false, .9f, 0f)))
}

class MaquetteMachinesTest {
    private fun m(n: String, c: Float, hote: Boolean = false, marche: Boolean = true, alerte: Boolean = false) = MachineVue(n, c, marche, alerte, hote, "")

    @Test fun `rien sans machine, et un socle vide n'est pas pose`() {
        assertNull(MaquetteMachines.de(emptyList()))
        val un = MaquetteMachines.de(listOf(m("hote", .2f, hote = true)))!!
        assertEquals(1, un.places.size)
        assertEquals(1, un.plan.meubles.count { it.b == 0f && it.h == 40f })
        assertEquals(0, un.plan.meubles.count { it.b == 0f && it.h == 5f })
    }

    @Test fun `au plus huit machines, les hotes sur les petits socles, la hauteur suit la charge`() {
        val t = MaquetteMachines.de(listOf(m("h", .1f, hote = true)) + (1..9).map { m("v$it", it / 10f) })!!
        assertEquals(MaquetteMachines.MAX, t.places.size)
        assertEquals(1150f, t.places.first { it.first.nom == "h" }.second.y)
        val (bas, haut) = t.places.first { it.first.nom == "v1" }.second.z to t.places.first { it.first.nom == "v6" }.second.z
        assertTrue(haut > bas)
        t.plan.meubles.forEach { b -> assertTrue(MaquetteMachines.CADRE.contient(Rectangle(b.x0, b.y0, b.x1, b.y1))) }
    }

    @Test fun `une machine arretee n'a pas de filet, une surchargee l'a en ambre`() {
        val t = MaquetteMachines.de(listOf(m("a", .9f, marche = false), m("b", .95f, alerte = true)))!!
        assertEquals(4, t.plan.meubles.count { it.genre == Geometrie.VIF2 })
        assertEquals(0, t.plan.meubles.count { it.genre == Geometrie.VIF })
    }
}

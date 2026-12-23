package work.igor.commun.explorer

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le tracé choisi seul, à la couleur de son type, et les calques changés en place (croquis 178). */
class TracesSportTest {
    private val pts = listOf(PointGeo(45.0, 5.0), PointGeo(45.01, 5.01))
    private fun lus(l: List<String>) = l.associate { Json.parseToJsonElement(it).jsonObject.let { o -> o["id"]!!.jsonPrimitive.content to o } }
    private fun piste(n: Piste.Niveau, s: Piste.Sorte = Piste.Sorte.ALPIN, nom: String = "Le Grand Couloir", trace: List<PointGeo> = pts, remontee: String = "") =
        Piste("w-$nom", nom, s, n, remontee, listOf(trace))

    @Test fun `chaque type a sa couleur et son motif`() {
        assertEquals("#FF6B2C" to MotifTrace.PLEIN, TracesSport.course(FamilleSport.COURSE, pts).let { it.couleur to it.motif })
        // Sans balisage connu (les tuiles ne le disent pas encore) : le vert du sport, en tirets.
        assertEquals("un VTT connu, en tirets", MotifTrace.TIRETS, TracesSport.course(FamilleSport.VELO, pts, vtt = true).motif)
        assertEquals("#2FE07A" to MotifTrace.TIRETS, TracesSport.course(FamilleSport.RANDO, pts).let { it.couleur to it.motif })
        assertEquals("#2F8BFF" to MotifTrace.PLEIN, TracesSport.course(FamilleSport.VELO, pts).let { it.couleur to it.motif })
        assertEquals("#D7372F" to MotifTrace.PLEIN, TracesSport.piste(piste(Piste.Niveau.ROUGE)).let { it.couleur to it.motif })
        assertEquals(MotifTrace.POINTS, TracesSport.piste(piste(Piste.Niveau.BLEU, Piste.Sorte.FOND)).motif)
        assertEquals(MotifTrace.TIRETS, TracesSport.piste(piste(Piste.Niveau.AUCUN, Piste.Sorte.RANDO)).motif)
        // La noire porte un liseré clair ; les autres, le sombre.
        assertEquals("#F2EFE9", TracesSport.piste(piste(Piste.Niveau.NOIR)).lisere)
        assertEquals("rgba(4,6,12,0.85)", TracesSport.piste(piste(Piste.Niveau.ROUGE)).lisere)
        // Ma séance : or, avec une lueur.
        val s = TracesSport.seance(pts)
        assertEquals(FamilleSport.OR, s.couleur); assertTrue(s.lueur); assertEquals(5.0, s.largeur, 0.0)
        assertFalse(TracesSport.course(FamilleSport.COURSE, pts).lueur)
    }

    @Test fun `le choix part en geojson - le trace, son depart et l'epingle`() {
        val c = ChoisiSport("osm-r12", FamilleSport.COURSE, fait = true, depart = pts[0], nom = "Les Crêtes", trace = TracesSport.course(FamilleSport.COURSE, pts))
        val f = Json.parseToJsonElement(TracesSport.geojson(c)).jsonObject["features"]!!.jsonArray.map { it.jsonObject }
        assertEquals(listOf("LineString", "Point"), f.map { it["geometry"]!!.jsonObject["type"]!!.jsonPrimitive.content })
        val ligne = f[0]["properties"]!!.jsonObject
        assertEquals("#FF6B2C", ligne["couleur"]!!.jsonPrimitive.content); assertEquals("1", ligne["fait"]!!.jsonPrimitive.content)
        assertEquals("6.0", ligne["largeur"]!!.jsonPrimitive.content)
        val p = f[1]["properties"]!!.jsonObject
        assertEquals("osm-r12", p["id"]!!.jsonPrimitive.content); assertEquals("course", p["d"]!!.jsonPrimitive.content)
        assertEquals(StyleDepartsSport.nomEpingleChoisie("course", true), p["image"]!!.jsonPrimitive.content)
        // Sa fiche pas encore lue : l'épingle seule ; rien de choisi : rien.
        assertEquals(1, Json.parseToJsonElement(TracesSport.geojson(c.copy(trace = null))).jsonObject["features"]!!.jsonArray.size)
        assertEquals(0, Json.parseToJsonElement(TracesSport.geojson(null)).jsonObject["features"]!!.jsonArray.size)
    }

    private val tuiles = listOf("sport-traces-faites", "sport-traces-lisere", "sport-traces", "sport-traces-tirets", "sport-traces-points")
    private fun JsonObject.vu() = this["layout"]!!.jsonObject["visibility"]!!.jsonPrimitive.content
    private fun choisi(id: String, f: FamilleSport = FamilleSport.RANDO, balise: String? = null, lu: Boolean = false, fait: Boolean = false) =
        ChoisiSport(id, f, fait, pts[0], "", if (lu) TracesSport.course(f, pts, balise = balise) else null, TracesSport.course(f, emptyList(), balise = balise))

    @Test fun `la couleur du trace est celle de son balisage`() {
        fun t(f: FamilleSport, b: String?) = TracesSport.course(f, pts, balise = b).let { Triple(it.couleur, it.motif, it.fond) }
        assertEquals(Triple("#E0332B", MotifTrace.TIRETS, "#FFFFFF"), t(FamilleSport.RANDO, "gr"))
        assertEquals(Triple("#E0332B", MotifTrace.TIRETS, "#FFD21F"), t(FamilleSport.RANDO, "grp"))
        assertEquals(Triple("#FFD21F", MotifTrace.PLEIN, null), t(FamilleSport.RANDO, "pr"))
        assertEquals(Triple("#3B9BFF", MotifTrace.TIRETS, "#FFFFFF"), t(FamilleSport.RANDO, "bleu"))
        assertEquals(Triple("#2E6FD8", MotifTrace.POINTS, null), t(FamilleSport.SKI, "fond-bleu"))
        assertEquals(Triple("#A45CFF", MotifTrace.POINTS, null), t(FamilleSport.SKI, "fond"))
        assertEquals(Triple("#A45CFF", MotifTrace.TIRETS, null), t(FamilleSport.SKI, "rando"))
        assertEquals(MotifTrace.TIRETS, t(FamilleSport.VELO, "vtt").second)
        // Un mot inconnu (ou venu du web) ne change rien : la couleur du sport.
        for (b in listOf(null, "", "javascript:", "fond-rose")) for (f in FamilleSport.entries) assertEquals(f.couleur, t(f, b).first)
        assertEquals("GR", TracesSport.nomBalise(FamilleSport.RANDO, "gr")); assertEquals("Fond · bleue", TracesSport.nomBalise(FamilleSport.SKI, "fond-bleu"))
        assertNull(TracesSport.nomBalise(FamilleSport.RANDO, "autre")); assertNull(TracesSport.nomBalise(FamilleSport.COURSE, "gr"))
    }

    @Test fun `aucun trace tant que rien n'est choisi, meme avec un filtre`() {
        for (f in listOf(null, FamilleSport.SKI)) lus(StyleDepartsSport.calques(f, setOf("osm-r1"))).let { c -> for (id in tuiles) assertEquals(id, "none", c.getValue(id).vu()) }
    }

    @Test fun `des le toucher, le seul trace du depart choisi, a sa couleur, puis sa fiche prend la suite`() {
        val c = lus(StyleDepartsSport.calques(null, emptySet(), choisi("osm-r12", balise = "gr")))
        for (id in tuiles) assertEquals(id, """["==",["get","id"],"osm-r12"]""", c.getValue(id)["filter"].toString())
        assertEquals(listOf("sport-traces-lisere", "sport-traces", "sport-traces-tirets"), tuiles.filter { c.getValue(it).vu() == "visible" })
        assertEquals("#FFFFFF", c.getValue("sport-traces")["paint"]!!.jsonObject["line-color"]!!.jsonPrimitive.content)
        assertEquals("#E0332B", c.getValue("sport-traces-tirets")["paint"]!!.jsonObject["line-color"]!!.jsonPrimitive.content)
        assertEquals("visible", lus(StyleDepartsSport.calques(null, emptySet(), choisi("osm-r12", fait = true))).getValue("sport-traces-faites").vu())
        val lu = lus(StyleDepartsSport.calques(null, emptySet(), choisi("osm-r12", balise = "gr", lu = true)))
        for (id in tuiles) assertEquals(id, "none", lu.getValue(id).vu())
    }

    @Test fun `un depart choisi reste seul - les autres epingles, les groupes et les noms sont caches`() {
        val autres = listOf("sport-departs", "sport-moi-departs", "sport-groupes", "sport-groupes-fond", "sport-moi-groupes", "sport-moi-groupes-fond", "sport-noms")
        val c = lus(StyleDepartsSport.calques(null, setOf("osm-r1"), choisi("osm-r12")))
        for (id in autres) assertEquals(id, "none", c.getValue(id).vu())
        val libre = lus(StyleDepartsSport.calques(null, setOf("osm-r1")))
        for (id in autres) assertEquals(id, "visible", libre.getValue(id).vu())
    }

    @Test fun `la marque peinte de chaque balisage`() {
        assertEquals(MarqueBalise(listOf("#FFFFFF", "#E0332B")), TracesSport.marque(FamilleSport.RANDO, "gr"))
        assertEquals(MarqueBalise(listOf("#FFD21F", "#E0332B")), TracesSport.marque(FamilleSport.RANDO, "grp"))
        assertEquals(MarqueBalise(listOf("#FFD21F")), TracesSport.marque(FamilleSport.RANDO, "pr"))
        assertEquals(MarqueBalise(listOf("#3B9BFF")), TracesSport.marque(FamilleSport.RANDO, "bleu"))
        assertEquals(MarqueBalise(listOf("#2E6FD8"), ronde = true), TracesSport.marque(FamilleSport.SKI, "fond-bleu"))
        for (b in listOf(null, "", "inconnu")) assertNull(TracesSport.marque(FamilleSport.RANDO, b))
        assertNull(TracesSport.marque(FamilleSport.SKI, "rando")); assertNull(TracesSport.marque(FamilleSport.COURSE, "gr"))
    }

    @Test fun `les calques gardent leurs noms et leurs proprietes, seules les valeurs changent`() {
        val etats = listOf(
            StyleDepartsSport.calques(null, emptySet()), StyleDepartsSport.calques(FamilleSport.VELO, setOf("osm-r1")),
            StyleDepartsSport.calques(FamilleSport.RANDO, emptySet(), choisi("osm-r3")),
        ).map(::lus)
        fun cles(o: JsonObject) = o.keys + o["layout"]?.jsonObject?.keys.orEmpty() + o["paint"]?.jsonObject?.keys.orEmpty()
        for (e in etats) {
            assertEquals(etats[0].keys.toList(), e.keys.toList())
            for ((id, o) in e) assertEquals(id, cles(etats[0].getValue(id)), cles(o))
        }
    }

    @Test fun `un changement de discipline ne touche que ce qui change`() {
        val avant = StyleDepartsSport.calques(null, emptySet()); val apres = StyleDepartsSport.calques(FamilleSport.VELO, emptySet())
        assertEquals(emptyList<ChangementCalque>(), StyleDepartsSport.changements(avant, avant))
        val c = StyleDepartsSport.changements(avant, apres)
        assertTrue(c.any { it.calque == "sport-groupes" && it.propriete == "filter" && "n_velo" in it.valeur })
        assertTrue(c.any { it.calque == "sport-groupes" && it.propriete == "text-field" })
        // La taille, l'ancrage, les couleurs : rien à refaire.
        assertTrue(c.none { it.propriete in setOf("icon-anchor", "text-size", "id", "type", "source", "layout", "paint") })
        // Un départ choisi sur la même discipline : son tracé se montre, les épingles pâlissent, sans filtre de départs refait.
        val choisi = StyleDepartsSport.changements(apres, StyleDepartsSport.calques(FamilleSport.VELO, emptySet(), choisi("osm-r1", FamilleSport.VELO)))
        assertTrue(choisi.any { it == ChangementCalque("sport-traces", "visibility", "\"visible\"") })
        assertTrue(choisi.none { it.propriete == "filter" && !it.calque.startsWith("sport-traces") })
        // Et le retour est l'inverse exact.
        assertEquals(choisi.map { it.calque to it.propriete }, StyleDepartsSport.changements(StyleDepartsSport.calques(FamilleSport.VELO, emptySet(), choisi("osm-r1", FamilleSport.VELO)), apres).map { it.calque to it.propriete })
    }

    @Test fun `aucune epingle n'est cachee par le relief`() {
        for ((id, o) in lus(StyleDepartsSport.calques(null, emptySet()))) {
            val paint = o["paint"]?.jsonObject ?: continue
            if ("icon-image" in o["layout"]?.jsonObject.orEmpty()) assertEquals(id, "1", paint["icon-occlusion-opacity"].toString())
            if (id.endsWith("groupes")) assertEquals(id, "1", paint["text-occlusion-opacity"].toString())
        }
    }

    @Test fun `les autres pistes a vingt-cinq pour cent`() {
        assertEquals("rgba(215,55,47,0.25)", TracesSport.pale("#D7372F", 0.25))
        assertEquals("rgba(7,8,10,0.09)", TracesSport.pale("rgba(7,8,10,0.35)", 0.25))
        assertEquals("autre", TracesSport.pale("autre", 0.25))
    }

    @Test fun `la remontee la plus proche du haut de la piste, jamais inventee`() {
        val p = piste(Piste.Niveau.ROUGE)
        val pres = piste(Piste.Niveau.AUCUN, Piste.Sorte.REMONTEE, "Télésiège des Crêtes", listOf(PointGeo(45.02, 5.02), PointGeo(45.001, 5.0)), "telesiege")
        val loin = piste(Piste.Niveau.AUCUN, Piste.Sorte.REMONTEE, "Le Lac", listOf(PointGeo(45.1, 5.1), PointGeo(45.11, 5.11)), "teleski")
        assertEquals("télésiège des Crêtes", TracesSport.remonteeProche(p, listOf(p, loin, pres)))
        assertEquals("téléski Le Lac", TracesSport.nomRemontee(loin))
        assertNull(TracesSport.remonteeProche(p, listOf(p, loin)))
    }

    @Test fun `le temps estime suit la regle d'igor-geo`() {
        // Les allures d'igor-geo (sorties.py) ; la montée ne compte que pour la marche et le ski de randonnée.
        assertEquals(114, TracesSport.estimeMin(SportCourse.TRAIL, 14.2, 1120.0))
        assertEquals(262, TracesSport.estimeMin(SportCourse.RANDONNEE, 10.0, 1120.0))
        assertNull("sans la montée, une randonnée n'est pas estimée", TracesSport.estimeMin(SportCourse.RANDONNEE, 10.0, null))
        assertNull(TracesSport.estimeMin(SportCourse.TRAIL, 0.0, 0.0))
    }

    @Test fun `les courbes discretes - une sur cinq`() {
        assertEquals("""["match",["get","index"],[5,10],true,false]""", SentiersWaymarked.filtreCourbes(discretes = true))
        assertNull(SentiersWaymarked.filtreCourbes(discretes = false))
    }

    @Test fun `les courbes en Sport - eteintes, remises par le reglage, gardees`() {
        assertFalse(ModeSport.courbes(ReglagesCarte(mode = ModeCarte.SPORT)))
        val r = ReglagesCarte(mode = ModeCarte.SPORT, courbesSport = true)
        assertTrue(ModeSport.courbes(r))
        assertTrue(ReglagesCarte.lis(r.enTexte()).courbesSport)
        assertFalse("courbes" in ReglagesCarte().enTexte())
        // En Ville, elles suivent le relief, comme avant.
        assertTrue(ModeSport.courbes(ReglagesCarte().avec(Calque.RELIEF, true)))
        assertFalse(ModeSport.courbes(ReglagesCarte(courbesSport = true)))
    }

    @Test fun `le trace se cadre dans ce que la feuille laisse voir`() {
        assertEquals(404, SurvolTrace.marges(412, 822, 380).bas)
        // Un écran large : la feuille est à gauche.
        assertTrue(SurvolTrace.marges(1024, 600, 380).gauche > 560)
    }
}

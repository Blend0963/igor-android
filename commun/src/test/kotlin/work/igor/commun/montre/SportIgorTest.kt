package work.igor.commun.montre

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.explorer.PointGeo

class SportIgorTest {
    @Test fun `the casier is read field by field, a bad object is skipped`() {
        val c = LecturesSport.casier("""{"objets":[
          {"id":"trail-1","nom":"Speedgoat 5","marque":"Hoka","place":"pieds","sport":"course","depuis":1,"retire":false,
           "km":512.4,"heures":60.5,"seances":48,"usurePct":64.1,"palier":"epique"},
          {"id":"m","nom":"Instinct","marque":null,"place":"montre","sport":"autre","depuis":1,"retire":false,"km":0,"heures":12,"seances":3,"usurePct":null,"palier":"inconnu"},
          {"nom":"sans id"}]}""")!!
        assertEquals(2, c.size)
        assertEquals("Hoka", c[0].marque); assertEquals(PlaceCasier.PIEDS, c[0].place); assertEquals(Palier.EPIQUE, c[0].palier)
        assertEquals(512.4, c[0].km, 0.0); assertEquals(64.1, c[0].usurePct!!, 0.0)
        assertNull(c[1].marque); assertEquals(Palier.COMMUN, c[1].palier)
        assertEquals("12 h", c[1].compteur()); assertEquals("512 km", c[0].compteur())
        assertNull(LecturesSport.casier("pas du json"))
    }

    @Test fun `the collection, the territory and the ghost`() {
        val col = LecturesSport.collection("""{"sommets":[{"id":"n1","nom":"Puy de Dôme","alt":1465,"lat":45.77,"lon":2.96,"seance":"s1","debut":5}],
          "total":1,"saison":1,"aTraiter":3,"enCours":true,"objectif":50}""")!!
        assertEquals(50, col.objectif)
        assertEquals(null, LecturesSport.collection("""{"sommets":[],"objectif":null}""")!!.objectif)
        // Les pistes descendues : une couleur fausse prend le gris, une piste sans id est oubliée ; absentes (cœur d'avant) : vide.
        val p = LecturesSport.collection("""{"sommets":[],"pistes":[{"id":"w1","nom":"La Verte","sorte":"alpin","niveau":"novice","couleur":"#2FBF5B","seance":"s1","debut":5,"fois":3},
            {"id":"w2","nom":"","sorte":"fond","niveau":"","couleur":"red;x","seance":"s2","debut":6,"fois":1},{"nom":"sans id"}]}""")!!.pistes
        assertEquals(listOf("w1", "w2"), p.map { it.id })
        assertEquals(PisteDescendue("w1", "La Verte", "alpin", "novice", "#2FBF5B", "s1", 5, 3), p[0])
        assertEquals("#888888", p[1].couleur)
        assertEquals(emptyList<PisteDescendue>(), LecturesSport.collection("""{"sommets":[]}""")!!.pistes)
        assertEquals("Puy de Dôme", col.sommets[0].nom); assertEquals(1465, col.sommets[0].alt)
        assertEquals(3, col.aTraiter); assertTrue(col.enCours)
        val t = LecturesSport.territoire("""{"rayonKm":20,"celluleM":150,"pas":[0.00135,0.0019],"sentiers":200,"parcourues":30,"pct":15,"cellules":[[1,2],[3,"x"],[4,5]],"enCours":false}""")!!
        assertEquals(15.0, t.pct, 0.0); assertEquals(listOf(1 to 2, 4 to 5), t.cellules)
        assertEquals(PointGeo(0.00135 * 1.5, 0.0019 * 2.5), t.centre(1 to 2))
        assertNull(LecturesSport.fantome("""{"fantome":null}"""))
        val f = LecturesSport.fantome("""{"fantome":{"seance":"s","debut":1,"dureeS":100,"points":[[45,3,0],[45.001,3,50],[45.002,3,100]]}}""")!!
        assertEquals(100, f.dureeS); assertEquals(3, f.points.size)
    }

    @Test fun `the ghost runs along its trace in time, and the gap is read where I am`() {
        val f = FantomeSport("s", 0, 100, listOf(PointFantome(45.0, 3.0, 0.0), PointFantome(45.001, 3.0, 50.0), PointFantome(45.002, 3.0, 100.0)))
        assertEquals(PointGeo(45.0005, 3.0), Course.ou(f, 25.0))
        assertEquals(PointGeo(45.002, 3.0), Course.ou(f, 500.0))
        assertEquals(PointGeo(45.0, 3.0), Course.ou(f, -3.0))
        // À la moitié en 60 s : le fantôme y était à 50 s, vous avez 10 s de retard.
        assertEquals(10.0, Course.ecart(f, PointGeo(45.001, 3.0), 60.0)!!, 0.5)
        assertEquals("Fantôme : 10 s devant", Course.texte(10.0))
        assertEquals("Vous menez de 1 min 05", Course.texte(-65.0))
        assertEquals("Au coude à coude", Course.texte(1.0))
        // Loin du tracé : pas d'écart.
        assertNull(Course.ecart(f, PointGeo(45.1, 3.1), 60.0))
    }

    @Test fun `the equipment list is written whole, with brand and place, and read back from the settings`() = runBlocking {
        val m = LecturesSport.materiel("""{"seuilHaut":110,"materiel":[{"id":"a","nom":"Speedgoat","sport":"course","depuis":3,"kmMax":800,"retire":false,"marque":"Hoka","place":"pieds"}]}""")
        assertEquals(listOf(Materiel("a", "Speedgoat", Categorie.Course, 3, 800.0, false, "Hoka", PlaceCasier.PIEDS)), m)
        var corps = ""
        val porte = Porte { meth, chemin, b -> corps = "$meth $chemin ${b?.decodeToString()}"; Answer(200, """{"seuilHaut":110}""") }
        ClientSport(porte).ecrisMateriel(m + Materiel("b", "Instinct", Categorie.Autre, 4, null, false, null, PlaceCasier.MONTRE))
        assertEquals("""POST /site/app/montre/reglages {"materiel":[{"id":"a","nom":"Speedgoat","sport":"course","depuis":3,"kmMax":800.0,"retire":false,"marque":"Hoka","place":"pieds"},{"id":"b","nom":"Instinct","sport":"autre","depuis":4,"kmMax":null,"retire":false,"marque":null,"place":"montre"}]}""", corps)
        assertTrue(Materiel.nouvelId(setOf("x")).matches(Regex("^[a-z0-9_-]{1,40}$")))
    }

    @Test fun `the ghost is asked with the trace points, at most 2000`() = runBlocking {
        var corps = ""
        val porte = Porte { _, chemin, b -> corps = "$chemin ${b?.decodeToString()}"; Answer(200, """{"fantome":null}""") }
        assertNull(ClientSport(porte).fantome(listOf(PointGeo(45.0, 3.0), PointGeo(45.1, 3.1))))
        assertEquals("""/site/app/montre/fantome {"points":[[45.0,3.0],[45.1,3.1]]}""", corps)
        ClientSport(porte).fantome((0 until 5000).map { PointGeo(45.0 + it * 1e-5, 3.0) })
        assertEquals(2000, Regex("\\[45").findAll(corps).count())
    }

    @Test fun `a brand logo is a PNG asked by name, anything else is nothing`() = runBlocking {
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 1, 2)
        var demande = ""
        class P(val b: ByteArray, val st: Int = 200) : Porte, work.igor.commun.PorteOctets {
            override suspend fun appel(method: String, path: String, body: ByteArray?) = Answer(404, "")
            override suspend fun octets(path: String): work.igor.commun.BinaryAnswer { demande = path; return work.igor.commun.BinaryAnswer(st, "image/png", b) }
        }
        assertEquals(10, ClientSport(P(png)).logo("La Sportiva")!!.size)
        assertEquals("/site/app/geo/marque/logo?nom=La+Sportiva", demande)
        assertNull(ClientSport(P("<html>".toByteArray())).logo("Hoka"))
        assertNull(ClientSport(P(png, 404)).logo("Hoka"))
        assertNull(ClientSport(P(png)).logo("H"))
    }

    @Test fun `the territory a session gained and Igor's word on it`() = runBlocking {
        var chemin = ""
        class P(val st: Int, val corps: String) : Porte {
            override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { chemin = path; return Answer(st, corps) }
        }
        val t = """{"rayonKm":20,"celluleM":150,"pas":[0.001,0.002],"sentiers":100,"parcourues":40,"pct":40,"cellules":[],"enCours":false,"seance":{"id":"s-1","nouvelles":7,"gagnePct":7}}"""
        assertEquals(GainTerritoire(7, 7.0), ClientSport(P(200, t)).gainSeance("s-1"))
        assertEquals("/site/app/montre/territoire?seance=s-1", chemin)
        assertNull(ClientSport(P(404, "")).gainSeance("s-1"))
        assertNull(ClientSport(P(200, t)).gainSeance("../x"))
        val m = """{"texte":"Belle sortie, cardio sage.","sources":["montre"],"date":"2026-12-19"}"""
        assertEquals(MotIgor("Belle sortie, cardio sage.", listOf("montre"), "2026-12-19"), ClientSport(P(200, m)).mot("seance", "s-1"))
        assertEquals("/site/app/montre/mot?sujet=seance&id=s-1", chemin)
        // Igor n'a rien à dire : pas de carte
        assertNull(ClientSport(P(200, """{"texte":null,"sources":[],"date":"2026-12-19"}""")).mot("seance", "s-1"))
        assertNull(ClientSport(P(404, "")).mot("seance", "s-1"))
    }

    @Test fun `the year's review is read field by field and asked for one year`() = runBlocking {
        var chemin = ""
        class P(val st: Int, val corps: String) : Porte {
            override suspend fun appel(method: String, path: String, body: ByteArray?): Answer { chemin = path; return Answer(st, corps) }
        }
        val b = """{"annee":2026,"parSport":[{"sport":"course","seances":48,"km":412.5,"montee":6100,"dureeS":160000},{"sport":"??","seances":1,"km":1,"montee":0,"dureeS":10}],
          "total":{"seances":49,"km":413.5,"montee":6100,"dureeS":160010},"records":{"plusLongueKm":31.2,"plusGrandeMontee":1820},
          "materiel":[{"id":"trail-1","km":512.4,"usurePct":64.1},{"id":"m","km":0,"usurePct":null}],
          "defis":[{"sport":"tout","kmAn":1000,"fait":413.5},{"sport":"velo","kmAn":2000,"fait":0}]}"""
        val bilan = ClientSport(P(200, b)).bilan(2026)!!
        assertEquals("/site/app/montre/bilan?annee=2026", chemin)
        assertEquals(2026, bilan.annee)
        assertEquals(listOf("course", "autre"), bilan.parSport.map { it.sport.cle })
        assertEquals(412.5, bilan.parSport[0].km, 0.0); assertEquals(6100, bilan.parSport[0].montee)
        assertEquals(49, bilan.total.seances); assertEquals(31.2, bilan.plusLongueKm, 0.0); assertEquals(1820, bilan.plusGrandeMontee)
        assertEquals(64.1, bilan.materiel[0].usurePct!!, 0.0); assertNull(bilan.materiel[1].usurePct)
        assertEquals("Tout", bilan.defis[0].nom); assertEquals(0.41, bilan.defis[0].part, 0.01)
        assertEquals(0.0, bilan.defis[1].part, 0.0)
        // Une année hors bornes n'est pas demandée ; un site d'avant (404) : pas de bilan.
        chemin = ""
        assertNull(ClientSport(P(200, b)).bilan(1999)); assertEquals("", chemin)
        assertNull(ClientSport(P(404, "")).bilan(2026))
        assertNull(LecturesSport.bilan("pas du json"))
    }
}

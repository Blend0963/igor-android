package work.igor.commun.coeur

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les pièces d'Igor (contrat v1 du cœur) : les exemples du cœur, recopiés tels quels dans `resources/pieces/`. */
class PiecesIgorTest {
    private fun exemple(nom: String): String = javaClass.getResource("/pieces/$nom.json")!!.readText()
    private fun lu(nom: String): Composition = PiecesIgor.lis(exemple(nom)) ?: error("exemple $nom illisible")

    private val tous = listOf(
        "appareils", "calculatrice", "commandes", "explorer", "formulaire", "graphique-valeurs", "meteo-indisponible",
        "meteo", "minuteur", "question", "recette", "tableau", "texte", "vignette",
    )

    @Test fun chaqueExempleDuCoeurSeLitAvecSaPiece() {
        tous.forEach { n ->
            val c = lu(n)
            assertEquals("$n : une pièce", 1, c.pieces.size)
            assertTrue("$n : une phrase", c.phrase.isNotBlank())
        }
    }

    @Test fun meteo() {
        val c = lu("meteo")
        val p = c.pieces[0]
        assertEquals(Sorte.NATIVE, p.sorte)
        assertEquals("Météo · Maison", p.titre)
        val m = p.contenu as ContenuPiece.Meteo
        assertTrue(m.ok)
        assertEquals(7.5, m.maintenant!!.temp!!, 0.0)
        assertEquals(3, m.maintenant!!.code)
        assertEquals(2, m.heures.size)
        assertEquals(9.0, m.jours[0].max!!, 0.0)
        assertEquals(listOf("maison", "zone.travail"), m.lieux.map { it.id })
        val local = p.boutons.single()
        assertEquals(GenreBouton.LOCAL, local.genre)
        assertEquals("zone.travail", local.cible["lieu"])
        val demande = c.suite.single()
        assertEquals(GenreBouton.DEMANDE, demande.genre)
        assertEquals("Et demain ?", demande.texte)
    }

    @Test fun meteoIndisponible() {
        val m = lu("meteo-indisponible").pieces[0].contenu as ContenuPiece.Meteo
        assertFalse(m.ok)
        assertNull(m.maintenant)
        assertEquals("Maison", m.lieu.nom)
    }

    @Test fun question() {
        val c = lu("question")
        val p = c.pieces[0]
        assertEquals(Sorte.QUESTION, p.sorte)
        assertEquals("pEx00000002", c.question)
        val q = p.contenu as ContenuPiece.Question
        assertEquals(listOf("Salon", "Cuisine", "Chambre"), q.choix.map { it.texte })
        assertFalse(q.multiple)
        assertEquals("Quelle lampe ? : Cuisine", PiecesIgor.reponse(q, setOf(1)))
        assertEquals("Quelle lampe ? : Salon, Chambre", PiecesIgor.reponse(q, setOf(2, 0)))
        assertNull(PiecesIgor.reponse(q, emptySet()))
        assertTrue(p.vivante(1765540860000))
        assertFalse(p.vivante(1765540860001))
    }

    @Test fun formulaire() {
        val f = lu("formulaire").pieces[0].contenu as ContenuPiece.Formulaire
        assertEquals("Régler", f.action)
        val t = f.champs[0]
        assertEquals(GenreChamp.NOMBRE, t.genre)
        assertEquals("20", PiecesIgor.valeurDepart(t))
        assertEquals(20.5, PiecesIgor.pas(t, 20.0, +1), 1e-9)
        assertEquals(25.0, PiecesIgor.pas(t, 25.0, +1), 1e-9)
        assertEquals(15.0, PiecesIgor.pas(t, 15.0, -1), 1e-9)
        assertEquals("Chauffage\nTempérature : 20,5\nPièce : Salon", PiecesIgor.reponse(f, mapOf("temperature" to "20,5")))
    }

    @Test fun graphiqueTexteTableauRecette() {
        val g = (lu("graphique-valeurs").pieces[0].contenu as ContenuPiece.Graphique).spec
        assertEquals(TypeGraphique.BAR, g.type)
        assertEquals("kWh", g.unite)
        assertEquals(listOf(12.0, 9.5, 11.0), g.series[0].valeurs)
        val t = lu("texte").pieces[0].contenu as ContenuPiece.Texte
        assertEquals("Préchauffer le four à 180 degrés.\nCuire 25 minutes.", t.corps)
        val tab = lu("tableau").pieces[0].contenu as ContenuPiece.Tableau
        assertEquals(listOf("Mois", "Montant"), tab.colonnes)
        assertEquals("62", tab.lignes[0][1].texte)
        assertEquals(62.0, tab.lignes[0][1].nombre!!, 0.0)
        val r = lu("recette").pieces[0]
        assertEquals(Sorte.COMPOSEE, r.sorte)
        assertEquals(2, (r.contenu as ContenuPiece.Recette).etapes.size)
    }

    @Test fun appareilsEtCommandes() {
        val c = lu("appareils")
        val a = c.pieces[0].contenu as ContenuPiece.Appareils
        assertEquals(listOf("on", "off"), a.appareils.map { it.etat })
        assertEquals("AbCdEfGhIjKlMnOpQrStUv", a.appareils[0].jeton)
        assertEquals(GenreBouton.ACTION, c.suite[0].genre)
        val apres = PiecesIgor.avecEtats(c.pieces[0], mapOf("light.cuisine" to "on"))
        assertEquals(listOf("on", "on"), (apres.contenu as ContenuPiece.Appareils).appareils.map { it.etat })
        val k = lu("commandes").pieces[0]
        val l = (k.contenu as ContenuPiece.Commandes).lignes.single()
        assertEquals("Salon", l.nom)
        assertTrue(l.ok)
        assertEquals("off", l.apres)
        assertEquals("Annuler", k.boutons.single().libelle)
    }

    @Test fun lesTypesNonDessinesSontAVoirAilleursEtGardentLeursBoutons() {
        listOf("calculatrice", "minuteur", "vignette", "explorer").forEach { n ->
            val p = lu(n).pieces[0]
            assertTrue(n, p.contenu is ContenuPiece.Ailleurs)
            assertEquals("À voir sur le mur ou sur le site", (p.contenu as ContenuPiece.Ailleurs).texte)
        }
        val ouvrir = lu("explorer").pieces[0].boutons.single()
        assertEquals(GenreBouton.OUVRIR, ouvrir.genre)
        assertEquals("explorer", ouvrir.cible["ecran"])
    }

    @Test fun unTypeInconnuDuCoeurDevientAVoirAilleurs() {
        val c = PiecesIgor.lis(exemple("texte").replace("\"type\": \"texte\"", "\"type\": \"hologramme\""))!!
        assertEquals("hologramme", (c.pieces.single().contenu as ContenuPiece.Ailleurs).type)
    }

    @Test fun lAncienNomCarteEstLuVignette() {
        val c = PiecesIgor.lis(exemple("vignette").replace("\"type\": \"vignette\"", "\"type\": \"carte\""))!!
        assertEquals("vignette", c.pieces.single().type)
    }

    @Test fun formesStrictes() {
        // Une clé inconnue dans l'enveloppe : la composition entière est refusée (zod strict).
        assertNull(PiecesIgor.lis(exemple("texte").replaceFirst("\"v\": 1,", "\"v\": 1, \"html\": \"<b>\",")))
        assertNull(PiecesIgor.lis(exemple("texte").replaceFirst("\"v\": 1,", "\"v\": 2,")))
        // Une clé inconnue dans une ref : la pièce est laissée de côté, la composition reste.
        val c = PiecesIgor.lis(exemple("texte").replace("\"titre\": \"En bref\",", "\"titre\": \"En bref\", \"couleur\": \"rouge\","))!!
        assertTrue(c.pieces.isEmpty())
        // Un ⚡ sans jeton, un ✦ sans texte : refusés.
        assertNull(PiecesIgor.lis(exemple("appareils").replace("\"jeton\": \"ZzCdEfGhIjKlMnOpQrStUv\"", "\"texte\": \"x\"")))
        assertNull(PiecesIgor.lis(exemple("meteo").replace("\"texte\": \"Et demain ?\"", "\"jeton\": \"ZzCdEfGhIjKlMnOpQrStUv\"")))
        // Un jeton mal formé.
        assertNull(PiecesIgor.lis(exemple("appareils").replace("ZzCdEfGhIjKlMnOpQrStUv", "court")))
    }

    @Test fun bornes() {
        // Une question d'un seul choix, ou de sept : refusée.
        val un = exemple("question").replace("{\n            \"texte\": \"Cuisine\"\n          },\n          {\n            \"texte\": \"Chambre\"\n          }", "")
        val p = PiecesIgor.lis(un)
        assertTrue(p == null || p.pieces.isEmpty())
        // Sept pièces : refusé (6 au plus).
        val piece = Regex("(?s)\"pieces\": \\[(.*)],\\s*\"suite\"").find(exemple("recette"))!!.groupValues[1].trim()
        val sept = exemple("recette").replace(piece, List(7) { piece }.joinToString(","))
        assertNull(PiecesIgor.lis(sept))
        // Un titre trop long est coupé à 60 ; au-delà de 4 fois sa borne, refusé.
        val long = exemple("texte").replace("\"titre\": \"Texte\"", "").replace("\"titre\": \"En bref\",", "\"titre\": \"" + "a".repeat(100) + "\",")
        assertEquals(1, PiecesIgor.lis(long)!!.pieces.size)
        val tresLong = exemple("recette").replace("\"titre\": \"Gratin\"", "\"titre\": \"" + "a".repeat(300) + "\"")
        assertTrue(PiecesIgor.lis(tresLong)!!.pieces.isEmpty())
        val titrePiece = exemple("appareils").replace("\"titre\": \"Appareils\"", "\"titre\": \"" + "b".repeat(80) + "\"")
        assertEquals(60, PiecesIgor.lis(titrePiece)!!.pieces[0].titre!!.length)
    }

    @Test fun lesTextesSontNettoyes() {
        assertEquals("Salut toi", PiecesIgor.propre("<b>Salut</b>​ toi", 60))
        assertEquals("a\nb", PiecesIgor.propre("a\n\n\n\nb", 60, lignes = true).replace("\n\n", "\n"))
        assertEquals("abc", PiecesIgor.propre("abcdef", 3))
        // Un « texte » fait de dessin (un plan en flèches et traits de boîte) est refusé.
        assertTrue(PiecesIgor.estUnDessin("┌──┐\n│  │\n└──┘ → ← ↑ ↓"))
        assertTrue(PiecesIgor.estUnDessin("```\nplan\n```"))
        assertFalse(PiecesIgor.estUnDessin("Cuire 25 minutes → servir."))
        val dessin = exemple("texte").replace("Préchauffer le four à 180 degrés.\\nCuire 25 minutes.", "┌────────┐\\n│ salon  │\\n└────────┘")
        assertTrue(PiecesIgor.lis(dessin)!!.pieces.isEmpty())
    }

    @Test fun annonce() {
        val a = PiecesIgor.annonce()
        assertEquals("meteo,question,formulaire,graphique-valeurs,tableau,texte,appareils,commandes,musique,morceau,passages,recette", a)
        assertEquals("question", PiecesIgor.annonce(listOf("question", "bidon", "question")))
        assertTrue(PiecesIgor.DESSINES.all { it in PiecesIgor.TYPES })
    }

    @Test fun enRoulantSeulementMusiqueEtQuestion() {
        val c = Composition("x", lu("question").pieces + lu("meteo").pieces + lu("appareils").pieces)
        assertEquals(listOf("question"), PiecesIgor.enRoulant(c).map { it.type })
        assertEquals("x", PiecesIgor.pourLaVoix(c))
    }

    @Test fun musiqueMorceauPassagesLusAvecTolerance() {
        fun avec(type: String, ref: String, donnees: String) = """{"v":1,"phrase":"p","pieces":[{"id":"pAbcdefghij","type":"$type","sorte":"native","ref":$ref,"donnees":$donnees}],"suite":[]}"""
        val m = PiecesIgor.lis(avec("musique", "{}", """{"titre":"Clair de lune","artiste":"Debussy","etat":"playing","lecteur":{"nom":"Salon"}}"""))!!.pieces[0].contenu as ContenuPiece.Musique
        assertEquals("Clair de lune", m.titre)
        assertEquals("Salon", m.lecteur)
        assertTrue(m.enLecture)
        val k = PiecesIgor.lis(avec("morceau", """{"deezer":"3135556"}""", """{"titre":"Harder","artiste":"Daft Punk"}"""))!!.pieces[0].contenu as ContenuPiece.Morceau
        assertEquals("3135556", k.deezer)
        val faux = PiecesIgor.lis(avec("morceau", """{"deezer":"abc"}""", "{}"))!!
        assertTrue(faux.pieces.isEmpty())
        val ps = PiecesIgor.lis(avec("passages", "{}", """{"arret":{"nom":"Gare"},"passages":[{"ligne":"7","direction":"Centre","minutes":4},{"direction":"sans ligne"}]}"""))!!.pieces[0].contenu as ContenuPiece.Passages
        assertEquals("Gare", ps.arret)
        assertEquals(1, ps.passages.size)
        assertEquals(4, ps.passages[0].minutes)
    }

    @Test fun uneAutreMeteo() {
        val p = lu("meteo").pieces[0]
        val corps = """{"etat":"ok","lieu":{"id":"zone.travail","nom":"Travail"},"meteo":{"maintenant":{"temp":3,"code":0,"jour":true},"t":1765540800000,"heures":[],"jours":[]},"lieux":[{"id":"maison","nom":"Maison"}]}"""
        val q = PiecesIgor.avecMeteo(p, corps)!!
        val m = q.contenu as ContenuPiece.Meteo
        assertEquals("Travail", m.lieu.nom)
        assertEquals(3.0, m.maintenant!!.temp!!, 0.0)
        assertEquals("Météo · Travail", q.titre)
        assertNull(PiecesIgor.avecMeteo(p, "pas du json"))
        assertNotNull(PiecesIgor.avecMeteo(p, """{"etat":"indisponible","lieu":{"id":"maison","nom":"Maison"},"lieux":[]}"""))
    }
}

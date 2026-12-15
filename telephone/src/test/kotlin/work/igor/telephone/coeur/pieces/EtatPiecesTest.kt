package work.igor.telephone.coeur.pieces

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.PiecesIgor
import work.igor.commun.coeur.ResultatAgir

/** Les gestes des boutons et l'état d'une composition à l'écran (pur). */
class EtatPiecesTest {
    private fun lu(n: String) = PiecesIgor.lis(javaClass.getResource("/pieces/$n.json")!!.readText())!!

    @Test fun gestes() {
        val m = lu("meteo")
        val local = m.pieces[0].boutons[0]
        assertEquals(GestePiece.Local(mapOf("lieu" to "zone.travail")), GestesPieces.geste(local, m.pieces[0], actif = true, maintenant = 0))
        val demande = m.suite[0]
        assertEquals(GestePiece.Envoyer("Et demain ?"), GestesPieces.geste(demande, null, actif = true, maintenant = 0))
        assertEquals(GestePiece.Refus(GestesPieces.DERNIERE), GestesPieces.geste(demande, null, actif = false, maintenant = 0))
        val k = lu("commandes").pieces[0]
        val annuler = k.boutons[0]
        assertEquals(GestePiece.Agir("YyCdEfGhIjKlMnOpQrStUv"), GestesPieces.geste(annuler, k, actif = false, maintenant = 1765540830000))
        assertEquals(GestePiece.Refus("Ce bouton n'est plus valable."), GestesPieces.geste(annuler, k, actif = true, maintenant = 1765540830001))
        val ouvrir = lu("explorer").pieces[0].boutons[0]
        assertEquals(GestePiece.Ouvrir(mapOf("ecran" to "explorer")), GestesPieces.geste(ouvrir, null, true, 0))
        assertEquals("⚡", GestesPieces.signe(annuler))
        assertEquals("✦", GestesPieces.signe(demande))
        assertNull(GestesPieces.signe(local))
    }

    @Test fun etiquettes() {
        assertEquals("native", GestesPieces.etiquette(lu("meteo").pieces[0]))
        assertEquals("composée", GestesPieces.etiquette(lu("texte").pieces[0]))
        assertEquals("question", GestesPieces.etiquette(lu("question").pieces[0]))
        assertEquals("allumé", GestesPieces.etat("on"))
        assertEquals("fermé", GestesPieces.etat("closed"))
    }

    @Test fun unActionFaitePoseLesEtats() {
        val e = EtatComposition(lu("appareils")).enCours("pEx00000008")
        assertEquals(MotPiece("…"), e.mots["pEx00000008"])
        val f = e.apres("pEx00000008", "vUtSrQpOnMlKjIhGfEdCbA", ResultatAgir.Fait("C'est allumé.", mapOf("light.cuisine" to "on")))
        assertEquals(listOf("on", "on"), (f.pieces[0].contenu as ContenuPiece.Appareils).appareils.map { it.etat })
        assertEquals(MotPiece("C'est allumé."), f.mots["pEx00000008"])
    }

    @Test fun uneActionLourdeAttendConfirmation() {
        val e = EtatComposition(lu("appareils")).apres("suite", "ZzCdEfGhIjKlMnOpQrStUv", ResultatAgir.AConfirmer("Ouvrir « Portail » ?"))
        assertEquals(Confirmation("suite", "ZzCdEfGhIjKlMnOpQrStUv", "Ouvrir « Portail » ?"), e.aConfirmer)
        val a = e.annuleConfirmation()
        assertNull(a.aConfirmer)
        assertEquals("Rien n'a été fait.", a.mots["suite"]!!.texte)
        val r = e.apres("suite", "ZzCdEfGhIjKlMnOpQrStUv", ResultatAgir.Refus("La maison ne répond pas."))
        assertTrue(r.mots["suite"]!!.erreur)
    }

    @Test fun questionUniquePuisFigee() {
        var e = EtatComposition(lu("question")).choisit("pEx00000002", 2, multiple = false)
        val (f, texte) = e.reponseQuestion("pEx00000002")!!
        assertEquals("Quelle lampe ? : Chambre", texte)
        assertTrue("pEx00000002" in f.repondu)
        assertNull(f.reponseQuestion("pEx00000002"))
        e = EtatComposition(lu("question")).choisit("x", 0, true).choisit("x", 1, true).choisit("x", 0, true)
        assertEquals(setOf(1), e.choix["x"])
    }

    @Test fun formulaire() {
        val e = EtatComposition(lu("formulaire")).valeur("pEx00000003", "piece", "Chambre")
        assertEquals("Chauffage\nTempérature : 20\nPièce : Chambre", e.reponseFormulaire("pEx00000003")!!.second)
    }
}

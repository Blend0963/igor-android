package work.igor.voiture.ecrans.route

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.guidage.LieuChoisi
import work.igor.commun.guidage.GesteTrajet

class ChercherTest {
    @Test fun `a l'arret le clavier, au-dessus de 5 km-h la voix seule`() {
        assertEquals(Saisie.Clavier, ReglesChercher.saisie(Saisie.Clavier, 0.0))
        assertEquals(Saisie.Clavier, ReglesChercher.saisie(Saisie.Clavier, 5.0))
        assertEquals(Saisie.Voix, ReglesChercher.saisie(Saisie.Clavier, 5.5))
        assertEquals(Saisie.Voix, ReglesChercher.saisie(Saisie.Clavier, 90.0))
    }

    @Test fun `le clavier revient seulement presque arrete (pas de va-et-vient a 5 km-h)`() {
        assertEquals(Saisie.Voix, ReglesChercher.saisie(Saisie.Voix, 5.0))
        assertEquals(Saisie.Voix, ReglesChercher.saisie(Saisie.Voix, 3.5))
        assertEquals(Saisie.Clavier, ReglesChercher.saisie(Saisie.Voix, 3.0))
    }

    @Test fun `vitesse inconnue (OBD absent) - le clavier reste, comme l'original`() {
        assertEquals(Saisie.Clavier, ReglesChercher.saisie(Saisie.Clavier, null))
        assertEquals(Saisie.Voix, ReglesChercher.saisie(Saisie.Voix, null))
        assertEquals(Saisie.Clavier, ReglesChercher.saisie(Saisie.Clavier, Double.NaN))
    }

    @Test fun `le texte cherche - nettoye, deux lettres au moins, 80 au plus`() {
        assertNull(ReglesChercher.aChercher(""))
        assertNull(ReglesChercher.aChercher(" b "))
        assertEquals("bo", ReglesChercher.aChercher("  bo "))
        assertEquals("rue  du\tpont".replace(Regex("\\s+"), " "), ReglesChercher.aChercher("rue  du\tpont"))
        assertEquals(80, ReglesChercher.aChercher("a".repeat(200))!!.length)
    }

    @Test fun `y aller ou en etape - l'etape n'existe que guide`() {
        val l = LieuTrouve("Boulangerie du Marché", "12 place du Marché", 48.1, 2.2, 2100)
        assertEquals(GesteTrajet.Aller(48.1, 2.2, "Boulangerie du Marché"), ReglesChercher.geste(l, enEtape = false, guide = true))
        assertEquals(GesteTrajet.Etape(48.1, 2.2, "Boulangerie du Marché"), ReglesChercher.geste(l, enEtape = true, guide = true))
        assertEquals(GesteTrajet.Aller(48.1, 2.2, "Boulangerie du Marché"), ReglesChercher.geste(l, enEtape = true, guide = false))
        val long = l.copy(nom = "x".repeat(90) + "\n")
        assertEquals(60, (ReglesChercher.geste(long, false, false) as GesteTrajet.Aller).nom.length)
    }

    @Test fun `la distance en mots`() {
        assertEquals("2,1 km", ReglesChercher.distance(2100))
        assertEquals("350 m", ReglesChercher.distance(347))
        assertEquals("", ReglesChercher.distance(null))
    }

    @Test fun `le clavier AZERTY - lettres, majuscule une fois, effacer, espace`() {
        val c = EtatClavier()
        var t = ""
        t = c.tape(t, Touche.Lettre("b"))
        c.tape(t, Touche.Majuscule).also { t = it }
        t = c.tape(t, Touche.Lettre("o"))
        assertEquals("bO", t)
        // La majuscule ne vaut qu'une lettre.
        t = c.tape(t, Touche.Lettre("u"))
        assertEquals("bOu", t)
        t = c.tape(t, Touche.Effacer)
        t = c.tape(t, Touche.Espace)
        assertEquals("bO ", t)
        assertEquals(listOf("a", "z", "e", "r", "t", "y", "u", "i", "o", "p"), c.rangees()[0].map { (it as Touche.Lettre).l })
    }

    @Test fun `le clavier - les accents et les chiffres sont des pages, et le texte est borne`() {
        val c = EtatClavier()
        c.tape("", Touche.Page(PageClavier.Accents))
        assertTrue(c.rangees().flatten().contains(Touche.Lettre("é")))
        assertEquals("é", c.tape("", Touche.Lettre("é")))
        // Une lettre accentuée ramène aux lettres.
        assertEquals(PageClavier.Lettres, c.page)
        c.tape("", Touche.Page(PageClavier.Chiffres))
        assertTrue(c.rangees().flatten().contains(Touche.Lettre("7")))
        // Les chiffres restent (un numéro de rue en a plusieurs).
        c.tape("1", Touche.Lettre("2"))
        assertEquals(PageClavier.Chiffres, c.page)
        assertEquals("a".repeat(80), c.tape("a".repeat(80), Touche.Lettre("b")))
    }

    @Test fun `l'historique sous la barre - tout avant deux lettres, filtre ensuite`() {
        val h = listOf(LieuChoisi("Gare de l'Est", 48.87, 2.36), LieuChoisi("Bureau", 48.85, 2.35, "Paris 11e"))
        assertEquals(listOf("Gare de l'Est", "Bureau"), ReglesChercher.historique("", h).map { it.nom })
        assertEquals(listOf("Gare de l'Est", "Bureau"), ReglesChercher.historique("b", h).map { it.nom })
        assertEquals(listOf(LieuTrouve("Bureau", "Paris 11e", 48.85, 2.35)), ReglesChercher.historique("bur", h))
        assertTrue(ReglesChercher.historique("piscine", h).isEmpty())
        // Un lieu de l'historique se choisit comme un résultat : y aller, ou en étape quand on est guidé.
        val l = ReglesChercher.historique("bur", h).first()
        assertEquals(GesteTrajet.Aller(48.85, 2.35, "Bureau"), ReglesChercher.geste(l, enEtape = false, guide = true))
    }

    @Test fun `la recherche - 8 resultats au plus, refus dit, reponse perimee ignoree`() = runTest {
        val faux = FauxChercheur(lieux = List(12) { LieuTrouve("Lieu $it", "", 48.0, 2.0, 100 * it) })
        val e = EtatChercher()
        e.texte = "li"
        e.cherche(faux)
        assertEquals(8, (e.resultats as Resultats.Trouves).lieux.size)
        assertEquals(listOf("li"), faux.demandes)

        e.texte = "zz"
        e.cherche(FauxChercheur(lieux = emptyList()))
        assertEquals(Resultats.Rien, e.resultats)

        e.cherche(FauxChercheur(refus = "hors ligne : la recherche attend le réseau"))
        assertEquals(Resultats.Refus("hors ligne : la recherche attend le réseau"), e.resultats)

        // Le texte change pendant la recherche : la réponse de l'ancien texte n'est pas montrée.
        val lent = FauxChercheur(lieux = listOf(LieuTrouve("Ancien", "", 1.0, 1.0)), pendant = { e.texte = "nouveau" })
        e.cherche(lent)
        assertTrue(e.resultats !is Resultats.Trouves)

        // Trop court : rien n'est demandé.
        e.texte = "a"
        val muet = FauxChercheur()
        e.cherche(muet)
        assertTrue(muet.demandes.isEmpty())
        assertEquals(Resultats.Repos, e.resultats)
    }
}

package work.igor.voiture.ecrans.parler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.BoutonPiece
import work.igor.commun.coeur.ChoixQuestion
import work.igor.commun.coeur.ContenuPiece
import work.igor.commun.coeur.GenreBouton
import work.igor.commun.coeur.PieceIgor
import work.igor.commun.coeur.Sorte

class PiecesEnRoulantTest {
    private val jeton = "A".repeat(22)

    private fun question(n: Int) = PieceIgor(
        "p0000000001", "question", Sorte.QUESTION, "Quelle pièce ?",
        ContenuPiece.Question("Quelle pièce ?", (1..n).map { ChoixQuestion("Choix $it") }, multiple = false),
    )

    private val musique = PieceIgor(
        "p0000000002", "musique", Sorte.NATIVE, "Musique",
        ContenuPiece.Musique("Le Phare", "Lune Rousse", null, "Salon", enLecture = true),
        boutons = listOf(
            BoutonPiece("b1", "Pause", GenreBouton.ACTION, jeton = jeton),
            BoutonPiece("b2", "Plus fort", GenreBouton.DEMANDE, texte = "Monte le son du salon."),
            BoutonPiece("b3", "Voir", GenreBouton.LOCAL),
        ),
    )

    @Test fun uneQuestionDonneUnBoutonParChoixEtLaReponseEnPhrase() {
        val b = PiecesEnRoulant.boutons(listOf(question(3)))
        assertEquals(listOf("Choix 1", "Choix 2", "Choix 3"), b.map { it.libelle })
        assertEquals(GesteRoulant.Dire("Quelle pièce ? : Choix 2"), b[1].geste)
    }

    @Test fun auPlusQuatreBoutons() {
        assertEquals(4, PiecesEnRoulant.boutons(listOf(question(6))).size)
        assertEquals(4, PiecesEnRoulant.boutons(listOf(question(3), musique)).size)
    }

    @Test fun laMusiqueGardeSesBoutonsActionEtDemandeSeulement() {
        val b = PiecesEnRoulant.boutons(listOf(musique))
        assertEquals(listOf(GesteRoulant.Agir(jeton), GesteRoulant.Dire("Monte le son du salon.")), b.map { it.geste })
    }

    @Test fun laQuestionPasseAvantLaMusique() {
        val b = PiecesEnRoulant.boutons(listOf(musique, question(2)))
        assertEquals("Choix 1", b.first().libelle)
    }

    @Test fun pieceExpireeOuAutreTypeIgnoree() {
        val vieille = question(2).copy(vitJusqua = 1_000L)
        assertTrue(PiecesEnRoulant.boutons(listOf(vieille), maintenant = 2_000L).isEmpty())
        val tableau = musique.copy(type = "tableau")
        assertTrue(PiecesEnRoulant.boutons(listOf(tableau)).isEmpty())
    }

    @Test fun laLigneDeLaMusique() {
        assertEquals("Le Phare · Lune Rousse · Salon", PiecesEnRoulant.ligneMusique(listOf(musique)))
        assertEquals(null, PiecesEnRoulant.ligneMusique(listOf(question(2))))
    }
}

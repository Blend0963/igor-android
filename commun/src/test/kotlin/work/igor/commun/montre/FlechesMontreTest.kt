package work.igor.commun.montre

import org.junit.Assert.assertEquals
import org.junit.Test
import work.igor.commun.explorer.guidage.Bandeau
import work.igor.commun.guidage.GuidageEnCours
import work.igor.commun.guidage.Pictos

/** Les flèches du guidage sur la montre : une notification par manœuvre, retirée à l'arrivée ou à l'arrêt. */
class FlechesMontreTest {
    private fun r(picto: String, distance: String, rue: String, cle: String, sorte: String = "", rang: Int? = null) =
        GuidageEnCours.resume("Chez des amis", Bandeau(picto, distance, "texte", sorte = sorte, rang = rang, rue = rue, cle = cle))

    @Test fun `la fleche en mots`() {
        assertEquals("Tournez à droite", FlechesMontre.mots(Pictos.TOURNER_DROITE, null))
        assertEquals("Légèrement à gauche", FlechesMontre.mots(Pictos.LEGER_GAUCHE, null))
        assertEquals("Demi-tour", FlechesMontre.mots(Pictos.DEMI_TOUR, null))
        assertEquals("Rond-point, 1re sortie", FlechesMontre.mots(Pictos.ROND_POINT, 1))
        assertEquals("Rond-point, 3e sortie", FlechesMontre.mots(Pictos.ROND_POINT, 3))
        assertEquals("Rond-point", FlechesMontre.mots(Pictos.ROND_POINT, null))
        assertEquals("Arrivée à droite", FlechesMontre.mots(Pictos.ARRIVEE_DROITE, null))
        assertEquals("Tournez à gauche", FlechesMontre.mots("arrow-left-top", null))
        assertEquals("Tout droit", FlechesMontre.mots("inconnu", null))
    }

    @Test fun `une notification par manoeuvre, pas a chaque metre`() {
        val s = FlechesMontre.Suivi()
        assertEquals(FlechesMontre.Ordre.Montrer("Tournez à droite", "300 m · Rue des Lilas"), s.suit(r(Pictos.TOURNER_DROITE, "300 m", "Rue des Lilas", "1200")))
        assertEquals(FlechesMontre.Ordre.Rien, s.suit(r(Pictos.TOURNER_DROITE, "250 m", "Rue des Lilas", "1200")))
        assertEquals(FlechesMontre.Ordre.Montrer("Rond-point, 2e sortie", "1,2 km"), s.suit(r(Pictos.ROND_POINT, "1,2 km", "", "2400", rang = 2)))
    }

    @Test fun `retiree a l'arrivee, puis plus rien`() {
        val s = FlechesMontre.Suivi()
        s.suit(r(Pictos.TOURNER_GAUCHE, "100 m", "", "10"))
        assertEquals(FlechesMontre.Ordre.Retirer, s.suit(r(Pictos.ARRIVEE, "", "", "", sorte = "arrive")))
        assertEquals(FlechesMontre.Ordre.Rien, s.suit(r(Pictos.ARRIVEE, "", "", "", sorte = "arrive")))
        assertEquals(FlechesMontre.Ordre.Rien, s.suit(null))
    }

    @Test fun `retiree a l'arret, rien si rien n'a ete montre`() {
        val s = FlechesMontre.Suivi()
        assertEquals(FlechesMontre.Ordre.Rien, s.suit(null))
        s.suit(r(Pictos.TOURNER_GAUCHE, "100 m", "", "10"))
        assertEquals(FlechesMontre.Ordre.Retirer, s.suit(null))
    }

    @Test fun `en attente d'un calcul, rien ne change sur la montre`() {
        val s = FlechesMontre.Suivi()
        s.suit(r(Pictos.TOURNER_GAUCHE, "100 m", "", "10"))
        assertEquals(FlechesMontre.Ordre.Rien, s.suit(r(Pictos.TOUT_DROIT, "", "", "", sorte = "attente")))
    }

    @Test fun `le resume porte la fleche, sans changer le texte d'avant`() {
        val x = r(Pictos.TOURNER_DROITE, "300 m", "Rue des Lilas", "1200")
        assertEquals("300 m · texte", x.texte)
        assertEquals("Rue des Lilas", x.fleche!!.rue)
    }

    @Test fun `remis a zero, la meme manoeuvre se montre a nouveau`() {
        val s = FlechesMontre.Suivi()
        s.suit(r(Pictos.TOURNER_DROITE, "300 m", "", "1200"))
        s.remet()
        assertEquals(FlechesMontre.Ordre.Montrer("Tournez à droite", "300 m"), s.suit(r(Pictos.TOURNER_DROITE, "300 m", "", "1200")))
    }
}

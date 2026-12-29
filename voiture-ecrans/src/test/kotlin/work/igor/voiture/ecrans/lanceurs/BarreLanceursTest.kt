package work.igor.voiture.ecrans.lanceurs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.ecrans.lanceurs.EcranLanceur.Carnet
import work.igor.voiture.ecrans.lanceurs.EcranLanceur.Chercher
import work.igor.voiture.ecrans.lanceurs.EcranLanceur.Musique
import work.igor.voiture.ecrans.lanceurs.EcranLanceur.Stations
import work.igor.voiture.ecrans.lanceurs.EcranLanceur.Telephone

/** La barre du bas : des pages d'Igor seulement, les applications sont dans « Plus » (demande du 29 décembre). */
class BarreLanceursTest {
    @Test fun `au depart, le telephone et la musique`() =
        assertEquals(listOf("Téléphone", "Musique"), BarreLanceurs.DEPART.visibles().map { it.nom })

    @Test fun `ecrire puis relire - les places vides restent vides`() {
        val b = BarreLanceurs(listOf(Telephone, null, Musique, null, Carnet, null))
        assertEquals("3;e:telephone;;e:musique;;e:carnet;", BarreLanceurs.ecrit(b))
        assertEquals(b, BarreLanceurs.lit(BarreLanceurs.ecrit(b)))
    }

    @Test fun `une barre d'avant perd ses applications et gagne la musique`() {
        assertEquals(listOf(Telephone, Musique, Carnet, null, null, null), BarreLanceurs.lit("2;e:telephone;a:org.exemple.nav;a:org.exemple.musique|Deezer|note;e:carnet;;")!!.places)
        assertEquals(BarreLanceurs.DEPART.places, BarreLanceurs.lit("1;a:org.exemple.nav;;;;;")!!.places)
        // La musique retirée depuis : elle ne revient pas.
        assertEquals(listOf(Telephone, null, null, null, null, null), BarreLanceurs.lit("3;e:telephone;;;;;")!!.places)
    }

    @Test fun `relire un texte abime - rien en double, toujours 6 places`() {
        assertNull(BarreLanceurs.lit(null)); assertNull(BarreLanceurs.lit("")); assertNull(BarreLanceurs.lit("4;e:telephone"))
        assertEquals(listOf(Telephone, null, null, null, null, null), BarreLanceurs.lit("3;e:telephone;e:telephone;a:org.ok.app;x:y;e:inconnu;;e:carnet")!!.places)
        assertEquals(6, BarreLanceurs.lit("3;e:carnet")!!.places.size)
    }

    @Test fun `ajouter - a la premiere place vide, jamais en double, rien si c'est plein`() {
        val b = BarreLanceurs(listOf(Telephone, null, Musique, null, null, null)).ajoute(Carnet)
        assertEquals(Carnet, b.places[1])
        assertSame(b, b.ajoute(Carnet))
        val pleine = BarreLanceurs(EcranLanceur.entries.take(6))
        assertTrue(pleine.pleine)
        assertSame(pleine, pleine.ajoute(EcranLanceur.entries[6]))
    }

    @Test fun `mettre a une place, avancer, reculer, retirer`() {
        val b = BarreLanceurs(listOf(Telephone, Musique, Carnet, null, null, null))
        assertEquals(listOf(Telephone, Stations, Carnet, null, null, null), b.place(1, Stations).places)
        assertEquals(listOf(Telephone, null, Carnet, Musique, null, null), b.place(3, Musique).places)
        assertSame(b, b.place(9, Stations))
        assertEquals(listOf(Musique, Telephone, Carnet, null, null, null), b.avance(1).places)
        assertSame(b, b.avance(0))
        assertEquals(listOf(Telephone, Carnet, Musique, null, null, null), b.recule(1).places)
        assertSame(b, b.recule(5))
        assertEquals(listOf(Telephone, null, Carnet, null, null, null), b.retire(1).places)
        assertEquals(1, b.ou(Musique)); assertEquals(-1, b.ou(Stations))
    }

    @Test fun `un toucher dans la liste - remplace la place choisie, sinon ajoute ou retire`() {
        val b = BarreLanceurs(listOf(Telephone, Musique, null, null, null, null))
        assertEquals(listOf(Telephone, Chercher, null, null, null, null), b.touche(Chercher, choisie = 1).places)
        assertEquals(listOf(Telephone, Musique, Chercher, null, null, null), b.touche(Chercher, choisie = null).places)
        assertEquals(listOf(Telephone, null, null, null, null, null), b.touche(Musique, choisie = null).places)
    }
}

package work.igor.voiture.ecrans.lanceurs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le nom et le pictogramme choisis pour une place de la rangée du bas (demande du 20 décembre). */
class PersoLanceursTest {
    private val tel = EcranLanceur.Telephone
    private val a = EcranLanceur.Musique
    private val b0 = BarreLanceurs(listOf(tel, a, null, null, null, null))

    @Test fun `renommer et changer le pictogramme, montres dans la rangee`() {
        val b = b0.renomme(1, "  Waze du boulot  ").pictogramme(1, PictoLanceur.Travail)
        val v = b.visibles()
        assertEquals("Waze du boulot", v[1].nom)
        assertEquals(PictoLanceur.Travail.trace, traceLanceur(v[1]))
        // le téléphone garde son nom et son pictogramme
        assertEquals("Téléphone", v[0].nom)
        assertNull(v[0].picto)
    }

    @Test fun `le nom est nettoye et borne, vide revient au nom d'origine`() {
        val b = b0.renomme(0, "Mon;télé|phone\u0007 à moi très long vraiment")
        assertEquals("Montéléphone à moi", b.perso[tel]!!.nom)
        assertTrue(b.perso[tel]!!.nom!!.length <= PersoLanceur.NOM_MAX)
        assertNull(b.renomme(0, "   ").perso[tel])
        assertEquals("Téléphone", b.retablit(0).visibles()[0].nom)
    }

    @Test fun `le choix suit le lanceur quand il bouge, et part quand il quitte la barre`() {
        val b = b0.renomme(1, "Route").recule(1)
        assertEquals("Route", b.visibles()[1].nom)
        assertEquals(a, b.places[2])
        assertTrue(b.retire(2).perso.isEmpty())
        // une place vide ne se renomme pas
        assertTrue(b0.renomme(3, "x").perso.isEmpty())
    }

    @Test fun `ecrire puis relire garde noms et pictogrammes, l'ancien format se lit encore`() {
        val b = b0.renomme(1, "Route").pictogramme(1, PictoLanceur.Lieu).pictogramme(0, PictoLanceur.Maison)
        val relue = BarreLanceurs.lit(BarreLanceurs.ecrit(b))!!
        assertEquals(b, relue)
        assertEquals(b0, BarreLanceurs.lit("2;e:telephone;e:musique;;;;"))
        // un pictogramme inconnu ou un nom abîmé : ignorés, la place reste
        val abime = BarreLanceurs.lit("3;e:telephone|\u0007|zzz;e:musique|Route|lieu;;;;")!!
        assertEquals(b0.places, abime.places)
        assertNull(abime.perso[tel])
        assertEquals(PersoLanceur("Route", PictoLanceur.Lieu), abime.perso[a])
    }
}

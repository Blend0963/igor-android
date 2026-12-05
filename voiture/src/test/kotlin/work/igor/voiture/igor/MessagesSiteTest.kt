package work.igor.voiture.igor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'événement `igor` du site : liste fermée de sortes, bornes, péremption ; un message de tiers n'est jamais lu en entier. */
class MessagesSiteTest {
    private val t0 = 1_765_472_400_000L
    private fun json(sorte: String = "colis", titre: String = "Colis livré à la maison", texte: String = "Déposé devant la porte", urgence: String = "info", expire: Long = t0 + 600_000, id: String = "m1") =
        """{"id":"$id","a":$t0,"sorte":"$sorte","titre":"$titre","texte":"$texte","urgence":"$urgence","expire":$expire}"""

    @Test fun `un message bien forme est lu`() {
        val m = MessagesSite.lit(json())!!
        assertEquals("m1", m.id)
        assertEquals(SorteSite.Colis, m.sorte)
        assertEquals(Urgence.Info, m.urgence)
        assertEquals("Colis livré à la maison", m.titre)
        assertEquals(t0 + 600_000, m.expire)
    }

    @Test fun `hors de la liste fermee ou hors bornes, rien`() {
        assertNull(MessagesSite.lit(json(sorte = "pub")))
        assertNull(MessagesSite.lit(json(urgence = "panique")))
        assertNull(MessagesSite.lit(json(titre = "x".repeat(81))))
        assertNull(MessagesSite.lit(json(texte = "x".repeat(241))))
        assertNull(MessagesSite.lit(json(titre = "")))
        assertNull(MessagesSite.lit(json(id = "")))
        assertNull(MessagesSite.lit(json(expire = t0 - 1)))
        assertNull(MessagesSite.lit("pas du json"))
        assertNull(MessagesSite.lit("[1,2]"))
        assertNull(MessagesSite.lit("""{"id":"a","sorte":"colis"}"""))
    }

    @Test fun `les caracteres de commande sont retires`() {
        val m = MessagesSite.lit(json(titre = "Portail\\u0007 ouvert"))!!
        assertEquals("Portail ouvert", m.titre)
    }

    @Test fun `les caracteres invisibles et bidi sont retires, comme sur le site`() {
        val m = MessagesSite.lit(json(titre = "Por\\u200btail\\u202e ou\\u2066vert\\ufeff", texte = "co\\u200flis\\u2069 \\u2060là"))!!
        assertEquals("Portail ouvert", m.titre)
        assertEquals("colis là", m.texte)
    }

    @Test fun `un message perime est jete, un bon devient un message d'Igor`() {
        val m = MessagesSite.lit(json())!!
        assertNull(MessagesSite.versIgor(m, t0 + 600_001))
        val i = MessagesSite.versIgor(m, t0 + 1000)!!
        assertEquals(SorteIgor.Maison, i.sorte)
        assertEquals(Forme.Bulle, i.forme)
        assertTrue("le colis passe tout de suite", i.toutDeSuite)
        assertEquals("site:m1", i.cle)
    }

    @Test fun `le message d'un proche n'est jamais lu en entier`() {
        val m = MessagesSite.lit(json(sorte = "message", titre = "Message de Claire : achète du pain", texte = "et du beurre, merci"))!!
        val i = MessagesSite.versIgor(m, t0)!!
        assertEquals("Message de Claire", i.phrase)
        assertFalse(i.phrase!!.contains("pain"))
        assertFalse(i.phrase!!.contains("beurre"))
        // Un titre qui ne dit pas de qui : seulement « Nouveau message ».
        val j = MessagesSite.versIgor(MessagesSite.lit(json(sorte = "message", titre = "Rentre vite", texte = ""))!!, t0)!!
        assertEquals("Nouveau message.", j.phrase)
        // Le texte reste lisible à l'écran (à l'arrêt), jamais dans la phrase.
        assertTrue(i.lignes.any { it.texte == "et du beurre, merci" })
        assertTrue(i.lignesALArret)
    }

    @Test fun `l'alarme est une alerte, le conseil un conseil`() {
        val a = MessagesSite.versIgor(MessagesSite.lit(json(sorte = "alarme", titre = "Alarme de la maison déclenchée", urgence = "alerte"))!!, t0)!!
        assertEquals(Urgence.Alerte, a.urgence)
        assertEquals(Forme.Alerte, a.forme)
        // L'alarme suit le réglage des alertes (voix haute par défaut), pas celui de la maison.
        assertEquals(SorteIgor.Alerte, a.sorte)
        assertNotNull(a.phrase)
        val c = MessagesSite.versIgor(MessagesSite.lit(json(sorte = "conseil", titre = "Consommation plus haute que d'habitude", urgence = "conseil"))!!, t0)!!
        assertEquals(SorteIgor.Conseil, c.sorte)
        assertEquals(Forme.Encart, c.forme)
        assertFalse(c.toutDeSuite)
        val al = MessagesSite.versIgor(MessagesSite.lit(json(sorte = "alerte", titre = "Verglas annoncé sur votre route", urgence = "alerte"))!!, t0)!!
        assertEquals(SorteIgor.Alerte, al.sorte)
    }

    @Test fun `alarme et alerte sous les alertes, sonnette, ouverture et colis sous la maison`() {
        fun sorte(s: String, u: String = "alerte") = MessagesSite.versIgor(MessagesSite.lit(json(sorte = s, titre = "Titre", urgence = u))!!, t0)!!.sorte
        assertEquals(SorteIgor.Alerte, sorte("alarme"))
        assertEquals(SorteIgor.Alerte, sorte("alerte"))
        for (s in listOf("sonnette", "ouverture", "colis")) assertEquals(s, SorteIgor.Maison, sorte(s, "info"))
    }

    @Test fun `par défaut l'alarme se dit, la sonnette s'écrit, réglée, l'alarme suit les alertes`() {
        fun dit(sorte: String, urgence: String, r: ReglagesIgor = ReglagesIgor()): String? {
            val igor = IgorRoute(r)
            igor.ajoute(MessagesSite.versIgor(MessagesSite.lit(json(sorte = sorte, titre = "Titre $sorte", urgence = urgence))!!, t0)!!)
            return igor.avance(EntreeIgor(maintenant = t0, minuteDuJour = 12 * 60, jour = 20_000, moteurTourne = true, vitesseKmh = 80.0)).aDire?.texte
        }
        assertEquals("Titre alarme", dit("alarme", "alerte"))
        assertEquals("Titre alerte", dit("alerte", "alerte"))
        assertNull(dit("sonnette", "conseil"))
        assertNull(dit("alarme", "alerte", ReglagesIgor().avec(SorteIgor.Alerte, Rendu.Ecrit)))
        assertEquals("Titre alarme", dit("alarme", "alerte", ReglagesIgor().avec(SorteIgor.Maison, Rendu.Ecrit).avec(SorteIgor.Alerte, Rendu.Voix)))
        assertEquals("Titre sonnette", dit("sonnette", "conseil", ReglagesIgor().avec(SorteIgor.Maison, Rendu.Voix)))
    }

    @Test fun `une échéance au-delà de 24 heures est ramenée à 24 heures, comme le site`() {
        val loin = MessagesSite.lit(json(expire = t0 + 30L * 24 * 3_600_000))!!
        assertTrue(loin.expire <= loin.a + 24 * 3_600_000L)
        assertTrue(MessagesSite.versIgor(loin, t0)!!.expire <= t0 + 24 * 3_600_000L)
    }

    @Test fun `les caracteres tag et de format sont retires du titre et du texte`() {
        val m = MessagesSite.lit(json(titre = "Colis\uDB40\uDC41 livré\u00AD", texte = "Devant\u2028la porte"))!!
        assertEquals("Colis livré", m.titre); assertEquals("Devant la porte", m.texte)
    }

    @Test fun `une information du site ne parle pas`() {
        val i = MessagesSite.versIgor(MessagesSite.lit(json(sorte = "maison", titre = "Le lave-linge a fini", urgence = "info"))!!, t0)!!
        assertNull(i.phrase)
    }
}

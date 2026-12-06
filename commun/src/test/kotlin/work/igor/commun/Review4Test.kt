package work.igor.commun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.CoeurWire

/** La quatrième relecture de sécurité : codes à usage unique, identifiants des messages, textes du site, traces. */
class Review4Test {
    @Test fun `un code a usage unique se decide sur le titre et le texte ensemble, et les deux sont masques`() {
        // Le mot dans le titre, le code dans le texte : séparément, aucun des deux n'est un code.
        assertFalse(Privacy.oneTimeCode("Code de vérification"))
        assertFalse(Privacy.oneTimeCode("482913"))
        assertEquals(Privacy.HIDDEN to Privacy.HIDDEN, Privacy.masque("Code de vérification", "482913"))
        assertEquals(Privacy.HIDDEN to Privacy.HIDDEN, Privacy.masque("Banque", "Votre code : 1234"))
        assertEquals("Paul" to "On mange à 20 h ?", Privacy.masque("Paul", "On mange à 20 h ?"))
        assertEquals("Rendez-vous" to "à 18 h au 12 rue des Lilas", Privacy.masque("Rendez-vous", "à 18 h au 12 rue des Lilas"))
    }

    @Test fun `la cle d'un message rend aussi son heure`() {
        var n = 0
        val t = TableMessages { "00000000-0000-4000-8000-%012d".format(++n) }
        val id = t.etat(listOf(NotificationEntry("k", "Messagerie", "Paul", "Salut", 1_000, true))).liste.single().id
        assertEquals("k" to 1_000L, t.cle(id))
        assertNull(t.cle("00000000-0000-4000-8000-999999999999"))
    }

    @Test fun `les textes du site perdent aussi les caracteres invisibles et ceux qui retournent le texte`() {
        val caches = listOf('​', '‎', '‏', '‪', '‮', '⁦', '⁩', '﻿', '\u0007', '\t')
        for (c in caches) assertEquals("%04X".format(c.code), "Bonjour Igor", CoeurWire.propre("Bon${c}jour ${c}Igor", 100))
        assertEquals("ligne 1\nligne 2", CoeurWire.propre("ligne 1\nligne 2", 100))
        assertEquals("abc", CoeurWire.propre("abcdef", 3))
    }

    @Test fun `les traces ne montrent ni le texte des messages, ni les notifications, ni l'etat du telephone`() {
        val m = MessageVoiture("00000000-0000-4000-8000-000000000001", "Messagerie", "Paul Secret", "Le code est 4821", 1_000, true)
        val e = NotificationEntry("0|paquet|1|x", "Messagerie", "Paul Secret", "Le code est 4821", 1_000, true)
        val s = PhoneState(CallInfo(CallStatus.InCall, "0600000000", "Paul Secret"), MediaInfo("Musique", "Titre secret", "Artiste", true),
            MessagesTelephone(1, listOf(m)))
        for (o in listOf<Any>(m, e, s)) {
            val t = o.toString()
            assertFalse(t, t.contains("Paul Secret") || t.contains("4821") || t.contains("Titre secret") || t.contains("paquet") || t.contains("0600000000"))
            assertTrue(t, t.contains("masqué"))
        }
        // L'égalité ne change pas (les essais comparent des objets).
        assertEquals(m, m.copy())
        assertEquals(e, e.copy())
        assertEquals(s, s.copy())
        assertFalse(m == m.copy(texte = "autre"))
    }
}

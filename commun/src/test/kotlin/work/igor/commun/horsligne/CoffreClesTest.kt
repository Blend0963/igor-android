package work.igor.commun.horsligne

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.CarteMapbox
import work.igor.commun.SiteException
import java.io.IOException

/** Un faux chiffreur (inversion des octets et un en-tête), assez pour vérifier que rien n'est gardé en clair. */
private class FauxChiffreur : Chiffreur {
    var detruit = false
    var casse = false
    override fun chiffre(clair: ByteArray) = byteArrayOf(42) + clair.map { (it.toInt() xor 0x5A).toByte() }
    override fun dechiffre(chiffre: ByteArray): ByteArray {
        if (casse || chiffre.firstOrNull() != 42.toByte()) throw ChiffreIrrecuperable()
        return chiffre.drop(1).map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
    }
    override fun detruit() { detruit = true }
}

private class SupportMemoire : SupportCles {
    val m = mutableMapOf<String, String>()
    override fun lis(nom: String) = m[nom]
    override fun ecris(nom: String, valeur: String?) { if (valeur == null) m.remove(nom) else m[nom] = valeur }
    override fun videTout() = m.clear()
}

class CoffreClesTest {
    @Test fun `enregistre, relit, et rien n'est gardé en clair`() {
        val s = SupportMemoire()
        val c = CoffreCles(FauxChiffreur(), s)
        c.enregistre("mistral", "sk-secret-1234abcd")
        assertEquals("sk-secret-1234abcd", c.lis("mistral"))
        assertTrue(s.m.values.none { it.contains("secret") || it.contains("1234abcd") })
    }

    @Test fun `l'apercu dit la presence et les 4 derniers caracteres, jamais plus`() {
        val c = CoffreCles(FauxChiffreur(), SupportMemoire())
        assertEquals(ApercuCle(false, null), c.apercu("mistral"))
        c.enregistre("mistral", "abcdefghWXYZ")
        assertEquals(ApercuCle(true, "WXYZ"), c.apercu("mistral"))
        c.enregistre("court", "abc")
        assertEquals(ApercuCle(true, null), c.apercu("court"))
        assertEquals("ApercuCle(presente=true, fin=WXYZ)", c.apercu("mistral").toString())
    }

    @Test fun `effacer une cle, puis tout (la cle du chiffrement aussi)`() {
        val ch = FauxChiffreur()
        val c = CoffreCles(ch, SupportMemoire())
        c.enregistre("a", "1"); c.enregistre("b", "2")
        c.efface("a")
        assertNull(c.lis("a"))
        assertEquals("2", c.lis("b"))
        c.effaceTout()
        assertNull(c.lis("b"))
        assertTrue(ch.detruit)
    }

    @Test fun `un texte indechiffrable (cle du Keystore perdue) est efface, sans exception`() {
        val ch = FauxChiffreur()
        val s = SupportMemoire()
        val c = CoffreCles(ch, s)
        c.enregistre("a", "valeur")
        ch.casse = true
        assertNull(c.lis("a"))
        assertTrue(s.m.isEmpty())
    }

    @Test fun `un nom hors de la forme permise est refuse, une valeur vide aussi`() {
        val c = CoffreCles(FauxChiffreur(), SupportMemoire())
        for (n in listOf("", "A", "a b", "../x", "x".repeat(41))) {
            try { c.enregistre(n, "v"); fail("nom « $n » accepté") } catch (_: IllegalArgumentException) {}
        }
        try { c.enregistre("a", ""); fail("valeur vide acceptée") } catch (_: IllegalArgumentException) {}
        assertNull(c.lis("../x"))
    }

    @Test fun `le message d'une erreur de chiffrement ne contient jamais la valeur`() {
        val ch = object : Chiffreur {
            override fun chiffre(clair: ByteArray): ByteArray = throw IllegalStateException(String(clair))
            override fun dechiffre(chiffre: ByteArray) = chiffre
            override fun detruit() {}
        }
        try { CoffreCles(ch, SupportMemoire()).enregistre("a", "tres-secret"); fail() } catch (e: Exception) {
            assertFalse((e.message ?: "").contains("tres-secret"))
            assertNull(e.cause)
        }
    }
}

class JetonCarteGardeTest {
    private val carte = CarteMapbox("pk.abc", "mapbox://styles/igor/nuit")

    @Test fun `le site d'abord, sa reponse est gardee chiffree`() = runTest {
        val s = SupportMemoire()
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), s))
        assertEquals(carte, g.obtiens { carte })
        assertTrue(s.m.values.none { it.contains("pk.abc") })
        assertEquals(carte, g.lis())
    }

    @Test fun `sans site, la carte gardee`() = runTest {
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), SupportMemoire()))
        g.obtiens { carte }
        assertEquals(carte, g.obtiens { throw IOException("hors ligne") })
        assertEquals(carte, g.obtiens { throw SiteException(502, "Home Assistant ne répond pas.") })
        assertEquals(carte, g.obtiens { throw SiteException(503, "igor-geo") })
    }

    @Test fun `avec une copie, un site trop lent n'est pas attendu`() = runTest {
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), SupportMemoire()))
        g.obtiens { carte }
        val t0 = testScheduler.currentTime
        assertEquals(carte, g.obtiens { kotlinx.coroutines.delay(60_000); CarteMapbox("pk.autre", null) })
        assertTrue(testScheduler.currentTime - t0 <= JetonCarteGarde.ATTENTE_MS)
    }

    @Test fun `sans site et sans copie, l'erreur du site`() = runTest {
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), SupportMemoire()))
        try { g.obtiens { throw IOException("hors ligne") }; fail() } catch (_: IOException) {}
    }

    @Test fun `un refus net du site efface la copie`() = runTest {
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), SupportMemoire()))
        g.obtiens { carte }
        try { g.obtiens { throw SiteException(403, "Pas le droit") }; fail() } catch (e: SiteException) { assertEquals(403, e.status) }
        assertNull(g.lis())
    }

    @Test fun `un rejeu refuse (401 replayed) n'efface pas la copie`() = runTest {
        val g = JetonCarteGarde(CoffreCles(FauxChiffreur(), SupportMemoire()))
        g.obtiens { carte }
        assertEquals(carte, g.obtiens { throw SiteException(401, "x", "replayed") })
        assertEquals(carte, g.lis())
    }

    @Test fun `un jeton garde qui n'est plus public n'est pas rendu`() = runTest {
        val c = CoffreCles(FauxChiffreur(), SupportMemoire())
        c.enregistre(JetonCarteGarde.NOM, """{"token":"sk.secret","style":null}""")
        assertNull(JetonCarteGarde(c).lis())
    }
}

/** Une erreur passagère du Keystore n'efface pas la clé ; une étiquette GCM fausse ou une clé perdue, si. */
class CoffreClesErreursTest {
    private class Support : SupportCles {
        val m = mutableMapOf<String, String>()
        override fun lis(nom: String) = m[nom]
        override fun ecris(nom: String, valeur: String?) { if (valeur == null) m.remove(nom) else m[nom] = valeur }
        override fun videTout() = m.clear()
    }
    private class Chiffreur1(var panne: Exception? = null) : Chiffreur {
        override fun chiffre(clair: ByteArray) = clair.reversedArray()
        override fun dechiffre(chiffre: ByteArray): ByteArray { panne?.let { throw it }; return chiffre.reversedArray() }
        override fun detruit() {}
    }

    @Test fun `erreur passagere - rien n'est efface`() {
        val s = Support(); val c = Chiffreur1(); val coffre = CoffreCles(c, s)
        coffre.enregistre("mistral", "valeur-inventee")
        c.panne = java.security.ProviderException("Keystore occupé")
        org.junit.Assert.assertNull(coffre.lis("mistral"))
        org.junit.Assert.assertTrue(s.m.containsKey("mistral"))
        c.panne = null
        org.junit.Assert.assertEquals("valeur-inventee", coffre.lis("mistral"))
    }

    @Test fun `etiquette GCM fausse ou cle du coffre perdue - efface`() {
        for (e in listOf(javax.crypto.AEADBadTagException("x"), ChiffreIrrecuperable())) {
            val s = Support(); val c = Chiffreur1(); val coffre = CoffreCles(c, s)
            coffre.enregistre("mistral", "valeur-inventee")
            c.panne = e
            org.junit.Assert.assertNull(coffre.lis("mistral"))
            org.junit.Assert.assertFalse(s.m.containsKey("mistral"))
        }
    }
}

package work.igor.voiture.tunnel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.tunnel.SuiviTunnel.Ordre
import java.util.Base64

class TunnelTest {
    private fun cle(o: Int) = Base64.getEncoder().encodeToString(ByteArray(32) { o.toByte() })
    private fun fichier(itf: String = "PrivateKey = ${cle(1)}\nAddress = 10.9.0.2/32\nDNS = 10.9.0.1", pair: String = "PublicKey = ${cle(2)}\nEndpoint = vpn.exemple.org:51820\nAllowedIPs = 10.0.0.0/8") =
        "[Interface]\n$itf\n\n[Peer]\n$pair\n"
    private fun bonne(t: String) = (ConfTunnel.lit(t) as ConfTunnel.Lue.Bonne).conf
    private fun refus(t: String) = (ConfTunnel.lit(t) as ConfTunnel.Lue.Refusee).phrase

    @Test fun `tout passe par le tunnel, quoi que dise le fichier`() {
        val t = bonne(fichier()).texte()
        assertTrue("AllowedIPs = 0.0.0.0/0, ::/0" in t)
        assertFalse("10.0.0.0/8" in t)
        assertTrue("PersistentKeepalive = 25" in t)
        assertEquals(t, bonne(t).texte())
    }

    @Test fun `les commandes et les exceptions du fichier sont laissees de cote`() {
        val t = bonne(fichier(itf = "PrivateKey = ${cle(1)} # moi\nAddress = 10.9.0.2/32\nAddress = fd00::2/128\nDNS = 10.9.0.1, maison.exemple\nPostUp = rm -rf /\nExcludedApplications = com.waze")).texte()
        assertFalse("PostUp" in t || "Excluded" in t || "maison.exemple" in t)
        assertTrue("Address = 10.9.0.2/32, fd00::2/128" in t)
    }

    @Test fun `la cle privee ne parait ni dans le nom ni dans un refus`() {
        assertFalse(cle(1) in bonne(fichier()).toString())
        assertFalse("cle-a-moi" in refus(fichier(itf = "PrivateKey = cle-a-moi\nAddress = 10.9.0.2/32\nDNS = 10.9.0.1")))
    }

    @Test fun `ce qui manque est dit`() {
        assertTrue("WireGuard" in refus("bonjour"))
        assertTrue("clé privée" in refus(fichier(itf = "Address = 10.9.0.2/32\nDNS = 1.1.1.1")))
        assertTrue("DNS" in refus(fichier(itf = "PrivateKey = ${cle(1)}\nAddress = 10.9.0.2/32")))
        assertTrue("serveur" in refus(fichier(pair = "PublicKey = ${cle(2)}\nEndpoint = http://x")))
        assertTrue("plusieurs" in refus(fichier() + "[Peer]\nPublicKey = ${cle(3)}\n"))
        assertTrue("trop grand" in refus("#".repeat(20_000)))
        assertTrue("adresse" in refus(fichier(itf = "PrivateKey = ${cle(1)}\nAddress = 10.9.0.999/32\nDNS = 1.1.1.1")))
    }

    // ── Le suivi ──
    private val s = SuiviTunnel().apply { regle(true) }
    private var t = 0L
    private fun vu(reseau: Boolean = true, monte: Boolean = true, poignee: Long? = null, autorise: Boolean = true, recule: Boolean = false) =
        s.suit(SuiviTunnel.Vu(t, reseau, autorise, monte, poignee, recule))

    @Test fun `monte des que le reseau est la, puis se tait tant que les poignees de main arrivent`() {
        assertEquals(Ordre.Rien, vu(reseau = false, monte = false)); assertEquals(EtatTunnel.SansReseau, s.etat)
        assertEquals(Ordre.Monter, vu(monte = false)); assertEquals(EtatTunnel.Connexion, s.etat)
        t += 5_000; assertEquals(Ordre.Rien, vu()); assertEquals(EtatTunnel.Connexion, s.etat)
        assertEquals(Ordre.Rien, vu(poignee = 100)); assertEquals(EtatTunnel.Connecte, s.etat)
        t += 3_600_000; assertEquals(Ordre.Rien, vu(poignee = 119_000)); assertEquals(EtatTunnel.Connecte, s.etat)
    }

    @Test fun `muet, il est relance de plus en plus tard, jamais au-dela de deux minutes`() {
        vu(monte = false)
        val quand = mutableListOf<Long>()
        repeat(3_000) { t += 1_000; if (vu(poignee = 200_000) == Ordre.Relancer) quand += t / 1000 }
        assertEquals(listOf(20L, 60L, 120L, 240L, 360L), quand.take(5))
        // Le réseau coupé puis revenu : tout de suite.
        vu(reseau = false); t += 1_000
        assertEquals(Ordre.Relancer, vu(poignee = 200_000))
    }

    @Test fun `la voiture a dormi - le tunnel est refait, meme si la derniere poignee de main parait fraiche`() {
        vu(monte = false); vu(poignee = 10); assertEquals(EtatTunnel.Connecte, s.etat)
        s.reveil()
        // La 4G n'est pas encore revenue : rien ne part, et l'ordre n'est pas perdu.
        t += 1_000; assertEquals(Ordre.Rien, vu(reseau = false, poignee = 90_000))
        t += 1_000; assertEquals(Ordre.Relancer, vu(poignee = 91_000)); assertEquals(EtatTunnel.Connexion, s.etat)
        // Une seule fois.
        t += 2_000; assertEquals(Ordre.Rien, vu()); t += 1_000; assertEquals(Ordre.Rien, vu(poignee = 100)); assertEquals(EtatTunnel.Connecte, s.etat)
    }

    @Test fun `le reveil n'attend pas la fin d'un long delai`() {
        vu(monte = false)
        repeat(900) { t += 1_000; vu(poignee = 200_000) }
        s.reveil(); assertEquals(Ordre.Relancer, vu(poignee = 200_000))
        t += 19_000; assertEquals(Ordre.Rien, vu()); t += 1_000; assertEquals(Ordre.Relancer, vu())
    }

    @Test fun `une coupure trop breve pour etre vue compte quand meme`() {
        vu(monte = false)
        repeat(900) { t += 1_000; vu(poignee = 200_000) }
        t += 1_000; s.reseauNeuf(); assertEquals(Ordre.Relancer, vu(poignee = 200_000))
        // Un tunnel vivant n'est pas touché par un changement d'antenne.
        vu(poignee = 10); s.reseauNeuf(); t += 1_000; assertEquals(Ordre.Rien, vu(poignee = 1_000))
    }

    @Test fun `le reveil ne reprend pas un tunnel quitte`() {
        vu(monte = false); s.quitte(); s.reveil()
        assertEquals(Ordre.Couper, vu(poignee = 10)); assertEquals(Ordre.Rien, vu(monte = false)); assertEquals(EtatTunnel.Direct, s.etat)
    }

    @Test fun `en direct il est coupe, et ne remonte que sur un geste ou apres cinq minutes d'ecran eteint`() {
        vu(monte = false); vu(poignee = 10)
        s.quitte()
        assertEquals(EtatTunnel.Direct, s.etat)
        assertEquals(Ordre.Couper, vu(poignee = 10))
        t += 3_600_000; assertEquals(Ordre.Rien, vu(monte = false)); assertEquals(EtatTunnel.Direct, s.etat)
        s.ecran(false, t); t += 60_000; s.ecran(true, t); assertTrue(s.direct)
        s.ecran(false, t); t += 299_000; vu(monte = false); assertTrue(s.direct)
        t += 1_000; assertEquals(Ordre.Monter, vu(monte = false))
        s.quitte(); s.reprend(); assertEquals(Ordre.Monter, vu(monte = false))
    }

    @Test fun `la voiture a dormi en direct - le rallumage suffit`() {
        s.quitte(); s.ecran(false, 0); t = 8 * 3_600_000L; s.ecran(true, t)
        assertEquals(Ordre.Monter, vu(monte = false))
    }

    @Test fun `sans accord d'Android il attend, sans fichier il s'efface`() {
        assertEquals(Ordre.Rien, vu(monte = false, autorise = false)); assertEquals(EtatTunnel.Autorisation, s.etat)
        s.regle(false); assertEquals(Ordre.Couper, vu()); assertEquals(EtatTunnel.Absent, s.etat)
        s.quitte(); assertFalse(s.direct)
    }

    @Test fun `une horloge en retard laisse une minute a Android, puis essaie quand meme`() {
        assertEquals(Ordre.Rien, vu(monte = false, recule = true)); assertEquals(EtatTunnel.HeureFausse, s.etat)
        t += 59_000; assertEquals(Ordre.Rien, vu(monte = false, recule = true))
        t += 1_000; assertEquals(Ordre.Monter, vu(monte = false, recule = true))
    }

    @Test fun `un montage refuse se retente toutes les dix secondes`() {
        assertEquals(Ordre.Monter, vu(monte = false))
        t += 5_000; assertEquals(Ordre.Rien, vu(monte = false))
        t += 5_000; assertEquals(Ordre.Monter, vu(monte = false))
    }

    @Test fun `l'adresse trouvee remplace le nom, le port reste`() {
        val c = bonne(fichier())
        assertEquals("vpn.exemple.org", c.hote)
        assertTrue("Endpoint = 192.0.2.7:51820\n" in c.texte("192.0.2.7"))
        assertTrue("Endpoint = [2001:db8::7]:51820\n" in c.texte("2001:db8::7"))
        assertTrue("Endpoint = vpn.exemple.org:51820\n" in c.texte())
    }

    @Test fun `Igor relance - direct ne tient que cinq minutes apres l'ecran eteint`() {
        val g = SuiviTunnel.gardeDirect("12", 1_000_000)
        assertTrue(SuiviTunnel.directTient(g, "12", 1_299_999))
        assertFalse(SuiviTunnel.directTient(g, "12", 1_300_000))
        assertFalse(SuiviTunnel.directTient(g, "13", 1_000_001))
        assertFalse(SuiviTunnel.directTient(g, "12", 5))
        assertFalse(SuiviTunnel.directTient("12", "12", 5)); assertFalse(SuiviTunnel.directTient(null, "12", 5))
    }
}

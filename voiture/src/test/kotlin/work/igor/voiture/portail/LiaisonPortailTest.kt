package work.igor.voiture.portail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiaisonPortailTest {
    private val l = LiaisonPortail(0)
    private fun dit(texte: String, a: Long) = texte.toByteArray().let { l.recoit(it, it.size, a) }
    private val deux = "PORTAIL 1 PRET Nord\r\nPORTAIL 2 ATTENTE Sud\r\n"
    private fun relie(a: Long = 100, annonce: String = deux) { assertEquals("IGOR?\n", l.tic(0)); dit("IGOR PORTAIL 1\r\n$annonce", a) }

    @Test fun `le boitier se reconnait a son nom, quel que soit son numero`() {
        assertFalse(l.reconnu)
        assertEquals("IGOR?\n", l.tic(0))
        assertNull(l.tic(300))
        assertEquals("IGOR?\n", l.tic(600))
        dit("ets Jul 29 2019\r\nREADY\r\nIGOR POR", 700); assertFalse(l.reconnu)
        dit("TAIL 2\r\n", 720); assertTrue(l.reconnu)
        assertEquals(EtatPortail.Pret, l.etat(720))
    }

    @Test fun `un recepteur GPS, du bruit ou un nom approchant ne sont pas le boitier`() {
        for (t in listOf("\$GPGGA,1,2\r\n", "IGOR PORTAIL\n", "IGOR PORTAIL 1 X\n", "OK\n", "xIGOR PORTAIL 1\n", "é".repeat(5000) + "\n", "A".repeat(40) + "IGOR PORTAIL 1\n")) dit(t, 100)
        assertFalse(l.reconnu)
        assertFalse(l.ouvre(200))
    }

    @Test fun `sans nom au bout du delai, ce n'est pas le boitier`() {
        assertFalse(l.renonce(LiaisonPortail.ESSAI_MS - 1))
        assertTrue(l.renonce(LiaisonPortail.ESSAI_MS))
        dit("IGOR PORTAIL 1\n", 100); assertFalse(l.renonce(60_000))
    }

    @Test fun `un ordre part une seule fois, et Emis attend la reponse`() {
        relie()
        assertTrue(l.ouvre(1_000)); assertEquals(EtatPortail.Envoi, l.etat(1_000))
        assertFalse(l.ouvre(1_010))
        assertEquals("OPEN\n", l.tic(1_050))
        for (t in 1_100L..1_900L step 100) assertNull(l.tic(t))
        dit("OK\r\n", 1_700)
        assertEquals(EtatPortail.Emis, l.etat(1_700))
        assertEquals(EtatPortail.Pret, l.etat(1_700 + LiaisonPortail.MONTRE_MS))
    }

    @Test fun `pas de reponse, rien n'est renvoye`() {
        relie(); l.ouvre(1_000); l.tic(1_000)
        val t = 1_000 + LiaisonPortail.REPONSE_MS
        val envoyes = (1_100L..t + 4_000 step 100).mapNotNull { l.tic(it) }
        assertTrue(envoyes.none { it.startsWith("OPEN") })
        assertEquals(EtatPortail.SansReponse, l.etat(t))
    }

    @Test fun `un OK en retard corrige le message, un OK sans ordre ne dit rien`() {
        relie(); dit("OK\n", 500); assertEquals(EtatPortail.Pret, l.etat(500))
        l.ouvre(1_000); l.tic(1_000)
        assertEquals(EtatPortail.SansReponse, l.etat(4_100)); dit("OK\n", 4_200)
        assertEquals(EtatPortail.Emis, l.etat(4_200))
    }

    @Test fun `trop tot, le boitier fait attendre, premier programme compris`() {
        relie()
        for ((mot, t) in listOf("ATTENDRE" to 1_000L, "BUSY" to 9_000L)) {
            dit("IGOR PORTAIL 1\n", t); assertTrue(l.ouvre(t)); l.tic(t); dit("$mot\n", t + 100)
            assertEquals(EtatPortail.Attendre, l.etat(t + 100))
        }
    }

    @Test fun `il est interroge toutes les cinq secondes, et muet il est dit deconnecte`() {
        relie()
        assertNull(l.tic(4_000)); assertEquals("IGOR?\n", l.tic(5_200))
        val perdu = 100 + LiaisonPortail.PERDU_MS
        assertEquals(EtatPortail.Pret, l.etat(perdu - 1)); assertEquals(EtatPortail.Deconnecte, l.etat(perdu))
        assertFalse(l.ouvre(perdu))
        dit("IGOR PORTAIL 1\n", perdu + 500); assertEquals(EtatPortail.Pret, l.etat(perdu + 500))
    }

    @Test fun `le boitier donne ses portails et leurs noms, celui en attente ne se commande pas`() {
        relie(annonce = ""); assertEquals(listOf(PortailVu(1, null, EtatPortail.Pret)), l.portails(110))
        assertEquals("PORTAILS?\n", l.tic(110)); dit(deux, 150)
        assertEquals(listOf(PortailVu(1, "Nord", EtatPortail.Pret), PortailVu(2, "Sud", EtatPortail.EnAttente)), l.portails(200))
        assertFalse(l.ouvre(200, 2)); assertFalse(l.ouvre(200, 3)); assertNull(l.tic(210))
    }

    @Test fun `un boitier qui ne connait pas la question garde son seul portail`() {
        relie(annonce = "")
        assertEquals(3, (100L..4_000L step 100).count { l.tic(it) == "PORTAILS?\n" })
        assertTrue(l.ouvre(4_100)); assertEquals("OPEN\n", l.tic(4_100)); assertFalse(l.ouvre(4_100, 2))
    }

    @Test fun `le second portail construit a son ordre et sa reponse`() {
        relie(annonce = "PORTAIL 1 PRET Nord\nPORTAIL 2 PRET Sud\n")
        assertTrue(l.ouvre(1_000, 2)); assertEquals("OPEN 2\n", l.tic(1_000))
        assertEquals(listOf(EtatPortail.Pret, EtatPortail.Envoi), l.portails(1_100).map { it.etat })
        dit("OK\n", 1_200); assertEquals("le OK du premier n'est pas le sien", EtatPortail.Envoi, l.etat(1_200))
        dit("OK 2\n", 1_300); assertEquals(listOf(EtatPortail.Pret, EtatPortail.Emis), l.portails(1_300).map { it.etat })
    }

    @Test fun `un nom bizarre ou trop long est ignore`() {
        relie(annonce = "PORTAIL 1 PRET <b>x</b>\nPORTAIL 2 PRET Unnombeaucouptroplong\nPORTAIL 9 PRET Est\nPORTAIL 1 OUVERT Nord\n")
        assertEquals(listOf(PortailVu(1, null, EtatPortail.Pret)), l.portails(200))
    }

    @Test fun `un ordre qui n'a pas pu partir tout de suite ne part plus`() {
        relie(); l.ouvre(1_000)
        assertFalse(l.tic(1_000 + LiaisonPortail.ORDRE_MS)?.startsWith("OPEN") == true)
        assertEquals(EtatPortail.SansReponse, l.etat(1_000 + LiaisonPortail.ORDRE_MS))
    }
}

class PrisesUsbTest {
    private val cp = 0x10C4
    private val p = PrisesUsb()

    @Test fun `sans portail suivi, le GPS prend tout comme avant`() { assertTrue(p.pourGps(cp, "a")) }

    @Test fun `le GPS attend que l'appareil de meme puce soit examine`() {
        p.suitPortail(true)
        assertFalse(p.pourGps(cp, "a")); assertTrue(p.pourGps(0x1546, "u-blox"))
        p.pasLePortail("a"); assertTrue(p.pourGps(cp, "a")); assertFalse(p.pourPortail(cp, "a"))
        assertTrue(p.pourPortail(cp, "b")); assertFalse(p.pourGps(cp, "b"))
    }

    @Test fun `un recepteur que le GPS lit deja ne lui est pas pris quand le portail arrive`() {
        p.gpsPrend(cp, "a"); p.suitPortail(true)
        assertTrue(p.pourGps(cp, "a")); assertFalse(p.pourPortail(cp, "a"))
    }

    @Test fun `le GPS rend un appareil muet, le portail lui redemande son nom`() {
        assertFalse(p.gpsRend("a"))
        p.suitPortail(true); p.pasLePortail("a"); p.gpsPrend(cp, "a")
        assertTrue(p.gpsRend("a")); assertTrue(p.pourPortail(cp, "a")); assertFalse(p.pourGps(cp, "a"))
        p.gpsPrend(0x1546, "u"); assertFalse(p.gpsRend("u"))
    }

    @Test fun `le boitier reconnu, un GPS de meme puce est lu`() {
        p.suitPortail(true); p.estLePortail("a")
        assertTrue(p.pourGps(cp, "b")); assertFalse(p.pourGps(cp, "a"))
        p.estLePortail(null); assertFalse(p.pourGps(cp, "c")); assertTrue(p.pourPortail(cp, "a"))
    }

    @Test fun `un inconnu n'est pas derange sans fin`() {
        p.suitPortail(true)
        repeat(PrisesUsb.ESSAIS_MAX) { p.reexamine(); assertTrue(p.pourPortail(cp, "a")); p.pasLePortail("a") }
        p.reexamine(); assertFalse(p.pourPortail(cp, "a")); assertFalse(p.gpsRend("a"))
        p.presents(emptySet()); assertTrue(p.pourPortail(cp, "a"))
    }

    @Test fun `le portail ne regarde que sa puce`() { p.suitPortail(true); assertFalse(p.pourPortail(0x1546, "u")); assertFalse(p.pourPortail(0x1A86, "c")) }

    @Test fun `debranche, il est oublie, GPS eteint, on le reexamine`() {
        p.suitPortail(true); p.pasLePortail("a"); p.presents(setOf("b")); assertTrue(p.pourPortail(cp, "a"))
        p.pasLePortail("a"); p.gpsAllume = true; p.reexamine(); assertFalse(p.pourPortail(cp, "a"))
        p.gpsAllume = false; p.reexamine(); assertTrue(p.pourPortail(cp, "a"))
    }
}

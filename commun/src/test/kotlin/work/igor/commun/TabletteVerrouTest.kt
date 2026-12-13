package work.igor.commun

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.horsligne.CopieMaison
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** La tablette suit le rôle de l'appairage, la clé retirée la verrouille, l'écran d'accueil (contrat « son et tablette », § 4). */
class TabletteVerrouTest {
    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun me(role: String, champs: String): Me {
        val t = object : Transport {
            override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) =
                Answer(200, """{"id":"x","name":"T","role":"$role","disarm":false,"talk":true,"locked":false$champs}""")
        }
        var m: Me? = null
        runTest { m = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567").me() }
        return m!!
    }

    @Test fun `me lit verrouillee et roleAppaire`() {
        val m = me("tablette-verrouillee", ""","verrouillee":true,"roleAppaire":"tablette"""")
        assertTrue(m.verrouillee)
        assertEquals("tablette", m.roleAppaire)
        assertEquals("tablette", m.roleDuMode)
    }

    @Test fun `un site plus ancien, comme avant`() {
        val m = me("tablette", "")
        assertFalse(m.verrouillee)
        assertNull(m.roleAppaire)
        assertEquals("tablette", m.roleDuMode)
    }

    @Test fun `des champs mal formes ne valent rien`() {
        val m = me("telephone", ""","verrouillee":"true","roleAppaire":"Tablette !"""")
        assertFalse(m.verrouillee)
        assertNull(m.roleAppaire)
        assertEquals("telephone", m.roleDuMode)
        assertNull(me("telephone", ""","roleAppaire":""""").roleAppaire)
        assertNull(me("telephone", ""","roleAppaire":42""").roleAppaire)
    }

    @Test fun `le role du mode, celui de l'appairage quand il est donne`() {
        assertEquals("tablette", DeviceRules.roleDuMode("tablette-verrouillee", "tablette"))
        assertEquals("tablette", DeviceRules.roleDuMode("tablette", null))
        assertEquals("telephone", DeviceRules.roleDuMode("telephone", "telephone"))
        // Le rôle de l'appairage décide du mode, même quand le site donne un autre rôle.
        assertEquals("tablette", DeviceRules.roleDuMode("telephone", "tablette"))
        assertEquals("autoradio", DeviceRules.roleDuMode(null, "autoradio"))
        assertNull(DeviceRules.roleDuMode(null, null))
    }

    @Test fun `la tablette verrouillee garde son mode (plein ecran, sortie protegee)`() {
        val m = me("tablette-verrouillee", ""","verrouillee":true,"roleAppaire":"tablette"""")
        assertTrue(DeviceRules.kiosk(m.roleDuMode))
        assertTrue(DeviceRules.modeTablette(m.roleDuMode, vues = false))
        assertTrue(DeviceRules.maisonVerrouillee(m))
        assertFalse(DeviceRules.maisonVerrouillee(me("tablette", ""","verrouillee":false,"roleAppaire":"tablette"""")))
        assertFalse(DeviceRules.maisonVerrouillee(null))
    }

    @Test fun `le mode tablette, role tablette ou vues imposees`() {
        assertTrue(DeviceRules.modeTablette("tablette", vues = false))
        assertTrue(DeviceRules.modeTablette("telephone", vues = true))
        assertFalse(DeviceRules.modeTablette("telephone", vues = false))
        assertFalse(DeviceRules.modeTablette("autoradio", vues = false))
        assertFalse(DeviceRules.modeTablette(null, vues = false))
    }

    @Test fun `l'ecran d'accueil, la tablette (role ou vues) et l'autoradio, a la demande`() {
        assertTrue(DeviceRules.homeScreen("telephone", wanted = true, vues = true))
        assertFalse(DeviceRules.homeScreen("telephone", wanted = false, vues = true))
        assertFalse(DeviceRules.homeScreen("telephone", wanted = true, vues = false))
        assertTrue(DeviceRules.homeScreen("tablette", wanted = true))
    }

    @Test fun `le toggle de l'ecran d'accueil, sans verrou, le choix du code d'abord`() {
        assertEquals(GesteAccueil.ChoisirCode, EcranAccueil.geste(allumer = true, verrou = false))
        assertEquals(GesteAccueil.Allumer, EcranAccueil.geste(allumer = true, verrou = true))
        assertEquals(GesteAccueil.Eteindre, EcranAccueil.geste(allumer = false, verrou = false))
        assertEquals(GesteAccueil.Eteindre, EcranAccueil.geste(allumer = false, verrou = true))
    }

    @Test fun `le code choisi pour l'ecran d'accueil l'allume, choisi pour lui-meme, rien de plus`() {
        assertTrue(EcranAccueil.allumerApresCode(attendu = true, codeChoisi = true))
        assertFalse(EcranAccueil.allumerApresCode(attendu = true, codeChoisi = false))
        assertFalse(EcranAccueil.allumerApresCode(attendu = false, codeChoisi = true))
    }

    @Test fun `retirer le verrou, refuse tant que l'ecran d'accueil de la tablette est allume`() {
        assertFalse(EcranAccueil.verrouRetirable(modeTablette = true, accueilVoulu = true))
        assertTrue(EcranAccueil.verrouRetirable(modeTablette = true, accueilVoulu = false))
        assertTrue(EcranAccueil.verrouRetirable(modeTablette = false, accueilVoulu = true))
    }

    @Test fun `la copie gardee garde le verrou et le role de l'appairage`() {
        val m = me("tablette-verrouillee", ""","verrouillee":true,"roleAppaire":"tablette"""")
        val lue = CopieMaison.lis(CopieMaison(m, null, emptyList(), 5).texte())!!
        assertTrue(lue.me.verrouillee)
        assertEquals("tablette", lue.me.roleAppaire)
        val ancienne = CopieMaison(me("tablette", ""), null, emptyList(), 5).texte()
        assertNull(CopieMaison.lis(ancienne)!!.me.roleAppaire)
    }

    @Test fun `l'etat de l'ecran d'accueil se dit tel qu'Android le voit`() {
        // Android lance Igor au bouton Accueil : c'est fait, quoi qu'on ait voulu.
        assertEquals(EtatAccueil.ACCUEIL, EcranAccueil.etat(declare = true, parDefaut = true))
        // Proposé à Android (l'alias allumé), pas encore choisi : il reste à le choisir dans Android.
        assertEquals(EtatAccueil.A_CHOISIR, EcranAccueil.etat(declare = true, parDefaut = false))
        assertEquals(EtatAccueil.A_CHOISIR, EcranAccueil.etat(declare = true, parDefaut = null))
        assertEquals(EtatAccueil.AUTRE, EcranAccueil.etat(declare = false, parDefaut = false))
        assertEquals(EtatAccueil.AUTRE, EcranAccueil.etat(declare = false, parDefaut = null))
        for (e in EtatAccueil.entries) assertTrue(e.texte.isNotBlank())
        // Le bouton « En faire l'écran d'accueil » tant qu'Igor ne l'est pas.
        assertFalse(EtatAccueil.ACCUEIL.bouton)
        assertTrue(EtatAccueil.A_CHOISIR.bouton)
        assertTrue(EtatAccueil.AUTRE.bouton)
    }
}

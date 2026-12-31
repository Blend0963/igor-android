package work.igor.commun

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec

/** Les écrans par rôle (plan 7) : l'autoradio et les mises à jour ; l'ordre `obd` ; les deux champs nouveaux de /me. */
class RolesEcransTest {
    private val roles = listOf(null, "", "telephone", "tablette", "autoradio", "admin", "inconnu")

    @Test fun `the car's screens, for the car radio only`() {
        assertTrue(DeviceRules.car("autoradio"))
        assertTrue(DeviceRules.car(DeviceRules.CAR))
        for (r in roles.filter { it != "autoradio" }) assertFalse("$r", DeviceRules.car(r))
    }

    @Test fun `the updates, for an administrator's device, never the tablet nor the car radio`() {
        assertTrue(DeviceRules.updates("telephone", admin = true))
        // Un rôle inconnu : un téléphone (comme pour les réglages d'Igor) ; le site décide en dernier.
        assertTrue(DeviceRules.updates(null, admin = true))
        assertFalse(DeviceRules.updates("tablette", admin = true))
        assertFalse(DeviceRules.updates("autoradio", admin = true))
        for (r in roles) assertFalse("$r", DeviceRules.updates(r, admin = false))
    }

    private val id = "ordre-1"
    private fun ordre(kind: String, value: String?) = Inbox.order(Json.parseToJsonElement(
        """{"id":"$id","kind":"$kind","at":5""" + (if (value != null) ""","value":"$value"""" else "") + "}",
    ).jsonObject)

    @Test fun `the obd order, effacer or relire, nothing else`() {
        assertEquals(Event.Order(id, 5, DeviceOrder.Obd("effacer")), ordre("obd", "effacer"))
        assertEquals(Event.Order(id, 5, DeviceOrder.Obd("relire")), ordre("obd", "relire"))
        // Tout le reste est seulement acquitté, jamais suivi.
        for (v in listOf(null, "", "Effacer", "effacer ", "rescanner", "arreter", "effacer;relire")) assertEquals("$v", Event.Ignored(id), ordre("obd", v))
        assertEquals(Event.Ignored(id), ordre("OBD", "effacer"))
        assertEquals(DeviceOrder.OBD_VALUES, setOf("effacer", "relire"))
    }

    @Test fun `un moment note, sur une ligne, borne, jamais vide`() {
        fun texte(v: String?) = ((ordre("moment", v) as? Event.Order)?.order as? DeviceOrder.Moment)?.texte
        assertEquals("vibre en accélérant", texte("vibre en accélérant"))
        assertEquals("bruit à droite", texte("  bruit\\n\\t à \\u0007 droite "))
        assertEquals(160, texte("a".repeat(400))!!.length)
        assertEquals(160, texte("é😀".repeat(200))!!.let { it.codePointCount(0, it.length) })
        for (v in listOf(null, "", "   ", "\\n\\n")) assertEquals(Event.Ignored(id), ordre("moment", v))
        // Ce qui s'écrit dans un journal ne dit pas le texte noté.
        assertFalse(DeviceOrder.Moment("vibre").label.contains("vibre"))
    }

    @Test fun `the obd order is said in words`() {
        assertEquals("Effacer les défauts de la voiture", DeviceOrder.Obd("effacer").label)
        assertEquals("Relire les défauts de la voiture", DeviceOrder.Obd("relire").label)
    }

    private val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    private fun me(champs: String): Me {
        val t = object : Transport {
            override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?) =
                Answer(200, """{"id":"x","name":"T","role":"telephone","disarm":false,"talk":true,"locked":false$champs}""")
        }
        var m: Me? = null
        runTest { m = SiteClient(SiteAddress("igor.example", "https://igor.example"), JcaSigner(keys.private, keys.public), t, "0123456789abcdef01234567").me() }
        return m!!
    }

    @Test fun `me carries vehicle and updates, false on an older site`() {
        assertTrue(me(""","vehicle":true,"updates":false""").vehicle)
        assertFalse(me(""","vehicle":true,"updates":false""").updates)
        assertTrue(me(""","updates":true""").updates)
        // Un site ancien n'a pas ces champs : faux, les écrans ne s'affichent pas.
        assertFalse(me("").vehicle)
        assertFalse(me("").updates)
        // Autre chose qu'un booléen ne vaut pas oui.
        assertFalse(me(""","vehicle":"oui","updates":1""").vehicle)
        assertFalse(me(""","vehicle":"oui","updates":1""").updates)
    }
}

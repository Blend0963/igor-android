package work.igor.commun.degrade

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.commun.horsligne.Chiffreur
import work.igor.commun.horsligne.CoffreCles
import work.igor.commun.horsligne.SupportCles
import java.io.IOException

/** Des clés inventées pour les essais : jamais une vraie. */
private const val CLE_A = "cle-inventee-relecture-0001"
private const val CLE_B = "autre-cle-inventee-relecture-9876"

private class Chiffreur0 : Chiffreur {
    override fun chiffre(clair: ByteArray) = byteArrayOf(7) + clair.map { (it.toInt() xor 0x5a).toByte() }
    override fun dechiffre(chiffre: ByteArray) = chiffre.drop(1).map { (it.toInt() xor 0x5a).toByte() }.toByteArray()
    override fun detruit() {}
}

private class Support0 : SupportCles {
    val m = mutableMapOf<String, String>()
    override fun lis(nom: String) = m[nom]
    override fun ecris(nom: String, valeur: String?) { if (valeur == null) m.remove(nom) else m[nom] = valeur }
    override fun videTout() = m.clear()
}

private class Porte0(var repond: (String, String?) -> Answer) : Porte {
    val appels = mutableListOf<Pair<String, String?>>()
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        appels += method to body?.decodeToString()
        return repond(method, body?.decodeToString())
    }
}

private fun corps(s: String?) = s?.let { Json.parseToJsonElement(it).jsonObject }

/** La relecture de la sécurité (11 décembre 2026) : révocation, envoi périmé ou en conflit, oubli pendant un appel. */
class GardeCleRelectureTest {
    private val support = Support0()
    private var heure = 1_000_000_000L
    private var appaire = true
    private val garde = GardeCleDegradee(CoffreCles(Chiffreur0(), support), { heure }, { appaire })
    private val duSite = Porte0 { _, _ -> Answer(200, """{"cle":"$CLE_A","version":"0a1b2c3d"}""") }

    @Test fun `un appareil revoque (401) perd la cle a la relecture , un rejeu ou une horloge ne l'effacent pas`() = runTest {
        garde.relis(duSite)
        garde.relis(Porte0 { _, _ -> Answer(401, """{"error":"replayed"}""") })
        assertEquals(CLE_A, garde.cle())
        garde.relis(Porte0 { _, _ -> Answer(401, """{"error":"clock"}""") })
        assertEquals(CLE_A, garde.cle())
        garde.relis(Porte0 { _, _ -> Answer(401, """{"error":"refused"}""") })
        assertNull(garde.cle())
        assertTrue(support.m.isEmpty())
    }

    @Test fun `un envoi en attente refuse (401 ou 403) efface la cle saisie, la relecture dit ce que le site garde`() = runTest {
        garde.remplace(CLE_B, Porte0 { _, _ -> throw IOException("réseau") })
        assertEquals(CLE_B, garde.cle())
        val revoque = Porte0 { _, _ -> Answer(401, """{"error":"unknown device"}""") }
        garde.connexion(revoque)
        assertNull(garde.cle())
        assertTrue(support.m.isEmpty())

        garde.remplace(CLE_B, Porte0 { _, _ -> throw IOException("réseau") })
        val interdit = Porte0 { m, _ -> if (m == "PUT") Answer(403, """{"error":"not allowed"}""") else Answer(200, """{"cle":"$CLE_A","version":"0a1b2c3d"}""") }
        garde.connexion(interdit)
        assertEquals(listOf("PUT", "GET"), interdit.appels.map { it.first })
        assertEquals(CLE_A, garde.cle())
        assertEquals(ApercuDegrade.Sorte.SITE, garde.apercu().sorte)
    }

    @Test fun `le PUT et le DELETE portent si_version, la version connue a la saisie`() = runTest {
        val p = Porte0 { m, _ -> if (m == "GET") Answer(200, """{"cle":null,"version":null}""") else Answer(200, """{"ok":true,"version":"12345678"}""") }
        garde.remplace(CLE_B, p)
        assertEquals(JsonNull, corps(p.appels.last().second)!!["si_version"])
        assertEquals(CLE_B, (corps(p.appels.last().second)!!["cle"] as kotlinx.serialization.json.JsonPrimitive).content)

        garde.relis(duSite)
        garde.remplace(CLE_B, p)
        assertEquals("\"0a1b2c3d\"", corps(p.appels.last().second)!!["si_version"].toString())

        garde.relis(duSite)
        garde.efface(p)
        assertEquals("DELETE", p.appels.last { it.first != "GET" }.first)
        assertEquals("\"0a1b2c3d\"", corps(p.appels.last { it.first == "DELETE" }.second)!!["si_version"].toString())
    }

    @Test fun `hors ligne, si_version reste celle d'avant la premiere saisie`() = runTest {
        garde.relis(duSite)
        val morte = Porte0 { _, _ -> throw IOException("réseau") }
        garde.remplace(CLE_B, morte)
        garde.remplace("encore-une-cle-inventee-42", morte)
        val vive = Porte0 { m, _ -> if (m == "PUT") Answer(200, """{"ok":true,"version":"12345678"}""") else Answer(200, """{"cle":"encore-une-cle-inventee-42","version":"12345678"}""") }
        garde.connexion(vive)
        assertEquals("\"0a1b2c3d\"", corps(vive.appels.first().second)!!["si_version"].toString())
    }

    @Test fun `un conflit (409) abandonne l'envoi et relit la cle du site`() = runTest {
        garde.relis(duSite)
        garde.remplace(CLE_B, Porte0 { _, _ -> throw IOException("réseau") })
        val site = Porte0 { m, _ ->
            if (m == "PUT") Answer(409, """{"ok":false,"error":"conflit","version":"99999999"}""")
            else Answer(200, """{"cle":"$CLE_A","version":"99999999"}""")
        }
        assertTrue(garde.relis(site))
        assertEquals(listOf("PUT", "GET"), site.appels.map { it.first })
        assertEquals(CLE_A, garde.cle())
        assertEquals("99999999", garde.version())
        assertFalse(garde.apercu().enAttente)
        // Plus rien n'attend : la connexion suivante ne renvoie pas le PUT.
        heure += 2 * GardeCleDegradee.HEURE_MS
        garde.connexion(site)
        assertEquals(listOf("PUT", "GET", "GET"), site.appels.map { it.first })
    }

    @Test fun `un conflit au remplacement en ligne le dit et relit`() = runTest {
        garde.relis(duSite)
        val site = Porte0 { m, _ ->
            if (m == "PUT") Answer(409, """{"ok":false,"error":"conflit","version":"99999999"}""")
            else Answer(200, """{"cle":"$CLE_A","version":"99999999"}""")
        }
        val dit = garde.remplace(CLE_B, site)
        assertTrue(dit, dit.contains("changé"))
        assertEquals(CLE_A, garde.cle())
        assertEquals("99999999", garde.version())
    }

    @Test fun `un envoi en attente depuis plus de 24 h est abandonne`() = runTest {
        garde.remplace(CLE_B, Porte0 { _, _ -> throw IOException("réseau") })
        heure += 24 * GardeCleDegradee.HEURE_MS + 1
        val site = Porte0 { _, _ -> Answer(200, """{"cle":"$CLE_A","version":"0a1b2c3d"}""") }
        garde.connexion(site)
        assertEquals(listOf("GET"), site.appels.map { it.first })
        assertEquals(CLE_A, garde.cle())
        assertFalse(garde.apercu().enAttente)
    }

    @Test fun `un effacement en attente depuis plus de 24 h est abandonne aussi`() = runTest {
        garde.relis(duSite)
        garde.efface(Porte0 { _, _ -> throw IOException("réseau") })
        heure += 25 * GardeCleDegradee.HEURE_MS
        val site = Porte0 { _, _ -> Answer(200, """{"cle":"$CLE_A","version":"0a1b2c3d"}""") }
        garde.connexion(site)
        assertEquals(listOf("GET"), site.appels.map { it.first })
        assertEquals(CLE_A, garde.cle())
    }

    @Test fun `l'appareil oublie pendant un appel - rien n'est reecrit`() = runTest {
        val p = Porte0 { _, _ -> appaire = false; support.m.clear(); Answer(200, """{"cle":"$CLE_A","version":"0a1b2c3d"}""") }
        garde.relis(p)
        assertNull(garde.cle())
        assertTrue(support.m.isEmpty())
        val q = Porte0 { _, _ -> throw IOException("réseau") }
        garde.remplace(CLE_B, q)
        assertTrue(support.m.isEmpty())
    }
}

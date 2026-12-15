package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** La page « Modèles d'IA » (contrat du lot 2, `/site/app/modeles-ia`) : réponses écrites à la main d'après le contrat. */
class ClientModelesIaTest {
    private val etat = """{"mode":"sur_mesure","roles":{"voix":"local","fils":"en_ligne","code":"en_ligne","recherche":"local"},
        "briques":[{"nom":"parole","libelle":"Parole locale","installee":true,"actif":true,"repond":true,"ms":498},
                   {"nom":"oreille","libelle":"Oreille","installee":true,"actif":false,"repond":false,"ms":null},
                   {"nom":"aec","installee":false,"actif":false,"repond":false},
                   {"nom":"../x","libelle":"Mauvaise","installee":true,"actif":true,"repond":true},
                   "pas une brique"],
        "pilote":true}"""

    @Test fun `the state is read as the contract says, a bad brick is left out`() = runTest {
        val p = FaussePorte(200 to etat)
        val m = ClientModelesIa(p).lit()
        assertEquals("GET" to "/site/app/modeles-ia", p.appels[0].first to p.appels[0].second)
        assertEquals(ModeIa.SUR_MESURE, m.mode)
        assertEquals(OuIa.LOCAL, m.roles[RoleIa.VOIX])
        assertEquals(OuIa.EN_LIGNE, m.roles[RoleIa.FILS])
        assertTrue(m.pilote)
        assertEquals(listOf("parole", "oreille", "aec"), m.briques.map { it.nom })
        assertEquals("Parole locale", m.briques[0].libelle)
        // Sans libellé : le nom connu en mots.
        assertEquals("Annulation d'écho", m.briques[2].libelle)
        assertEquals(498L, m.briques[0].ms)
        assertNull(m.briques[1].ms)
    }

    @Test fun `each brick says its state in words`() = runTest {
        val m = ClientModelesIa(FaussePorte(200 to etat)).lit()
        assertEquals("Prête · 498 ms", m.briques[0].etat)
        assertEquals("Arrêtée", m.briques[1].etat)
        assertEquals("Non installée", m.briques[2].etat)
        assertEquals("Ne répond pas", BriqueIa("mains", "Mains", installee = true, actif = true, repond = false, ms = null).etat)
    }

    @Test fun `without the pilot, no brick and a sentence`() = runTest {
        val m = ClientModelesIa(FaussePorte(200 to """{"mode":"local","roles":{},"briques":[],"pilote":false}""")).lit()
        assertFalse(m.pilote)
        assertEquals("vm-ia ne répond pas", m.avisPilote)
        assertTrue(m.briques.isEmpty())
        // Roles absents : les défauts du contrat.
        assertEquals(OuIa.LOCAL, m.roles[RoleIa.VOIX])
        assertEquals(OuIa.EN_LIGNE, m.roles[RoleIa.FILS])
        assertEquals(OuIa.EN_LIGNE, m.roles[RoleIa.CODE])
        assertEquals(OuIa.LOCAL, m.roles[RoleIa.RECHERCHE])
    }

    @Test fun `unknown words fall back to the defaults`() = runTest {
        val m = ClientModelesIa(FaussePorte(200 to """{"mode":"turbo","roles":{"voix":"cloud","code":"local"},"pilote":"oui"}""")).lit()
        assertEquals(ModeIa.SUR_MESURE, m.mode)
        assertEquals(OuIa.LOCAL, m.roles[RoleIa.VOIX])
        // Le code n'est qu'en ligne pour l'instant, quoi que dise le site.
        assertEquals(OuIa.EN_LIGNE, m.roles[RoleIa.CODE])
        assertFalse(m.pilote)
    }

    @Test fun `the effective place follows the general switch`() {
        val roles = mapOf(RoleIa.VOIX to OuIa.EN_LIGNE, RoleIa.FILS to OuIa.LOCAL, RoleIa.CODE to OuIa.EN_LIGNE, RoleIa.RECHERCHE to OuIa.LOCAL)
        val sur = ModelesIa(ModeIa.SUR_MESURE, roles, emptyList(), true)
        assertEquals(OuIa.EN_LIGNE, sur.effectif(RoleIa.VOIX))
        assertEquals(OuIa.LOCAL, sur.effectif(RoleIa.FILS))
        val local = sur.copy(mode = ModeIa.LOCAL)
        assertEquals(OuIa.LOCAL, local.effectif(RoleIa.VOIX))
        assertEquals(OuIa.EN_LIGNE, local.effectif(RoleIa.CODE))
        val ligne = sur.copy(mode = ModeIa.EN_LIGNE)
        assertEquals(OuIa.EN_LIGNE, ligne.effectif(RoleIa.RECHERCHE))
    }

    @Test fun `a change sends only what is given, and reads the answer`() = runTest {
        val p = FaussePorte(200 to etat, 200 to etat)
        ClientModelesIa(p).change(mode = ModeIa.LOCAL)
        assertEquals("PUT", p.appels[0].first)
        assertEquals("/site/app/modeles-ia", p.appels[0].second)
        assertEquals("""{"mode":"local"}""", p.appels[0].third)
        ClientModelesIa(p).change(role = RoleIa.VOIX to OuIa.EN_LIGNE)
        val corps = Json.parseToJsonElement(p.appels[1].third!!).jsonObject
        assertEquals(setOf("roles"), corps.keys)
        assertEquals("en_ligne", corps["roles"]!!.jsonObject["voix"]!!.jsonPrimitive.content)
    }

    @Test fun `the code cannot be set to local`() = runTest {
        val p = FaussePorte()
        val e = runCatching { ClientModelesIa(p).change(role = RoleIa.CODE to OuIa.LOCAL) }.exceptionOrNull() as SiteException
        assertEquals(0, e.status)
        assertTrue(p.appels.isEmpty())
    }

    @Test fun `a brick is switched by its known name only`() = runTest {
        val p = FaussePorte(200 to etat)
        val m = ClientModelesIa(p).brique("parole", false)
        assertEquals("POST", p.appels[0].first)
        assertEquals("/site/app/modeles-ia/brique/parole", p.appels[0].second)
        assertEquals("""{"actif":false}""", p.appels[0].third)
        assertEquals(ModeIa.SUR_MESURE, m.mode)
        val e = runCatching { ClientModelesIa(FaussePorte()).brique("../etat", true) }.exceptionOrNull() as SiteException
        assertEquals(0, e.status)
    }

    @Test fun `not the owner, in words`() = runTest {
        val e = runCatching { ClientModelesIa(FaussePorte(403 to "{}")).change(mode = ModeIa.EN_LIGNE) }.exceptionOrNull() as SiteException
        assertEquals(CoeurWire.PROPRIETAIRE, e.message)
    }
}

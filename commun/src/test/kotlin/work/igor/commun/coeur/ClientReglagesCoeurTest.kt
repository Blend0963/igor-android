package work.igor.commun.coeur

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.SiteException

/** Les réglages du cœur (contrat K2) : réponses écrites à la main, valeurs inventées, aucune vraie clé. */
class ClientReglagesCoeurTest {
    private val lecture = """{
        "valeurs":{"voix":"fr-FR-Denise","effort":"moyen","jetons_max":4000,"veille":true,"resume_heure":"07:30","veille_entites":["light.salon","cover.garage"]},
        "secrets":{"mistral":"reglee","cle_modele":"vide","local_cle":"autre"},
        "schema":[
          {"cle":"voix","famille":"Voix","titre":"Voix d'Igor","aide":"La voix des réponses dites.","type":"texte","defaut":"","redemarrage":false},
          {"cle":"effort","famille":"Modèles","titre":"Réflexion","aide":"","type":"choix","choix":["bas","moyen","haut"],"defaut":"moyen","redemarrage":true},
          {"cle":"jetons_max","famille":"Modèles","titre":"Longueur des réponses","aide":"","type":"nombre","defaut":2000,"redemarrage":false},
          {"cle":"veille","famille":"Maison","titre":"Veille de la maison","aide":"","type":"interrupteur","defaut":false,"redemarrage":false},
          {"cle":"resume_heure","famille":"Résumé du matin","titre":"Heure","aide":"","type":"heure","defaut":"07:00","redemarrage":false},
          {"cle":"veille_entites","famille":"Maison","titre":"Entités suivies","aide":"","type":"liste","defaut":[],"redemarrage":false},
          {"cle":"prompt","famille":"Igor","titre":"Consigne","aide":"","type":"long","defaut":"","redemarrage":false},
          {"cle":"etrange","famille":"Igor","titre":"Type inconnu","type":"curseur","defaut":0}
        ],
        "historique":[{"a":1765000000000,"par":"Téléphone d'essai","cles":["voix","effort"]}],
        "redemarrageAttendu":true}"""

    @Test fun `the settings are read with their schema, secrets only as set or empty`() = runTest {
        val p = FaussePorte(200 to lecture)
        val r = ClientReglagesCoeur(p).lit()
        assertEquals("GET", p.appels[0].first)
        assertEquals("/site/app/reglages/coeur", p.appels[0].second)
        assertEquals(JsonPrimitive("fr-FR-Denise"), r.valeurs["voix"])
        // Un secret dont l'état n'est ni « reglee » ni « vide » : compté vide (jamais « réglé » à tort).
        assertEquals(mapOf("mistral" to true, "cle_modele" to false, "local_cle" to false), r.secrets)
        assertEquals(listOf("voix", "effort", "jetons_max", "veille", "resume_heure", "veille_entites", "prompt"), r.schema.map { it.cle })
        assertEquals(listOf("bas", "moyen", "haut"), r.schema[1].choix)
        assertTrue(r.schema[1].redemarrage)
        assertEquals(TypeReglage.LISTE, r.schema[5].type)
        assertEquals(listOf(EtatPasse(1_765_000_000_000L, "Téléphone d'essai", listOf("voix", "effort"))), r.historique)
        assertTrue(r.redemarrageAttendu)
        assertEquals(listOf("Igor", "Modèles", "Voix", "Maison", "Résumé du matin"), r.familles().map { it.first })
    }

    @Test fun `values are checked by type before sending`() {
        val r = ReglagesCoeurWire.lecture(lecture)
        val c = r.schema.associateBy { it.cle }
        assertNull(ReglagesCoeurWire.probleme(c["jetons_max"]!!, JsonPrimitive(3000)))
        assertEquals("Un nombre.", ReglagesCoeurWire.probleme(c["jetons_max"]!!, JsonPrimitive("beaucoup")))
        assertEquals("Une heure, comme 07:30.", ReglagesCoeurWire.probleme(c["resume_heure"]!!, JsonPrimitive("25:00")))
        assertEquals("Un des choix proposés.", ReglagesCoeurWire.probleme(c["effort"]!!, JsonPrimitive("extrême")))
        assertEquals("Oui ou non.", ReglagesCoeurWire.probleme(c["veille"]!!, JsonPrimitive("oui")))
        assertNull(ReglagesCoeurWire.probleme(c["veille_entites"]!!, JsonArray(listOf(JsonPrimitive("light.salon")))))
        assertEquals("Une seule ligne.", ReglagesCoeurWire.probleme(c["voix"]!!, JsonPrimitive("a\nb")))
        assertNull(ReglagesCoeurWire.probleme(c["prompt"]!!, JsonPrimitive("Sois bref.\nVouvoie.")))
    }

    @Test fun `saving is done, or refused key by key and nothing written`() = runTest {
        val p = FaussePorte(
            200 to """{"valeurs":{"voix":"fr-FR-Henri"},"redemarrageAttendu":false}""",
            400 to """{"erreurs":{"jetons_max":"trop grand","inconnue":"x"}}""",
        )
        val c = ClientReglagesCoeur(p)
        val ok = c.enregistre(mapOf("voix" to JsonPrimitive("fr-FR-Henri")))
        assertEquals(Enregistrement.Fait(mapOf("voix" to JsonPrimitive("fr-FR-Henri")), false), ok)
        assertEquals("PUT", p.appels[0].first)
        assertEquals("""{"voix":"fr-FR-Henri"}""", p.appels[0].third)
        val refus = c.enregistre(mapOf("jetons_max" to JsonPrimitive(999999)))
        assertEquals(Enregistrement.Refuse(mapOf("jetons_max" to "trop grand", "inconnue" to "x")), refus)
    }

    @Test fun `a secret is written only, never kept anywhere`() = runTest {
        val p = FaussePorte(200 to "{}", 200 to "{}", 200 to "{}")
        val c = ClientReglagesCoeur(p)
        c.secret("mistral", "valeur-inventee-pour-l-essai")
        c.effaceSecret("cle_modele")
        assertEquals("PUT", p.appels[0].first)
        assertEquals("/site/app/reglages/coeur/secrets/mistral", p.appels[0].second)
        assertEquals("DELETE", p.appels[1].first)
        // La porte des applications refuse « _ » dans l'adresse : le site lit « cle-modele » comme « cle_modele ».
        assertEquals("/site/app/reglages/coeur/secrets/cle-modele", p.appels[1].second)
        c.secret("local_cle", "valeur-inventee")
        assertEquals("/site/app/reglages/coeur/secrets/local-cle", p.appels[2].second)
    }

    @Test fun `a refused secret never repeats its value in the error`() = runTest {
        val p = FaussePorte(400 to """{"error":"valeur-inventee-pour-l-essai est fausse"}""")
        val e = runCatching { ClientReglagesCoeur(p).secret("mistral", "valeur-inventee-pour-l-essai") }.exceptionOrNull() as SiteException
        assertFalse(e.message!!.contains("valeur-inventee"))
        assertNull(e.error)
        val vide = runCatching { ClientReglagesCoeur(FaussePorte()).secret("mistral", " ") }.exceptionOrNull() as SiteException
        assertEquals(0, vide.status)
        val nom = runCatching { ClientReglagesCoeur(FaussePorte()).secret("../x", "v") }.exceptionOrNull() as SiteException
        assertEquals(0, nom.status)
    }

    @Test fun `restarting and going back`() = runTest {
        val p = FaussePorte(202 to "", 200 to """{"valeurs":{},"redemarrageAttendu":true}""")
        val c = ClientReglagesCoeur(p)
        c.redemarre()
        c.revient(2)
        assertEquals("/site/app/reglages/coeur/redemarrer", p.appels[0].second)
        assertEquals("/site/app/reglages/coeur/revenir", p.appels[1].second)
        assertEquals("""{"index":2}""", p.appels[1].third)
    }

    @Test fun `a device that is not the owner's administrator is told so`() = runTest {
        val e = runCatching { ClientReglagesCoeur(FaussePorte(403 to "{}")).lit() }.exceptionOrNull() as SiteException
        assertEquals("Réservé au propriétaire d'Igor.", e.message)
    }
}

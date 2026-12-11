package work.igor.commun.degrade

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Event
import work.igor.commun.Porte
import work.igor.commun.Reply
import work.igor.commun.SecoursConversation
import work.igor.commun.SseParser
import work.igor.commun.Talk
import work.igor.commun.SiteException
import work.igor.commun.Transport
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote
import work.igor.commun.horsligne.Chiffreur
import work.igor.commun.horsligne.CoffreCles
import work.igor.commun.horsligne.CopieAgenda
import work.igor.commun.horsligne.SupportCles
import work.igor.commun.meteo.MeteoComplete
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Des clés inventées pour les essais : jamais une vraie. */
private const val CLE = "cle-inventee-pour-les-essais-0001"
private const val CLE2 = "autre-cle-inventee-essais-9876"

private class FauxChiffreur : Chiffreur {
    override fun chiffre(clair: ByteArray) = byteArrayOf(7) + clair.map { (it.toInt() xor 0x33).toByte() }
    override fun dechiffre(chiffre: ByteArray) = chiffre.drop(1).map { (it.toInt() xor 0x33).toByte() }.toByteArray()
    override fun detruit() {}
}

private class SupportMemoire : SupportCles {
    val m = mutableMapOf<String, String>()
    override fun lis(nom: String) = m[nom]
    override fun ecris(nom: String, valeur: String?) { if (valeur == null) m.remove(nom) else m[nom] = valeur }
    override fun videTout() = m.clear()
}

/** Un faux transport : il garde chaque demande et rend les réponses données, dans l'ordre. */
private class FauxTransport(vararg reponses: Answer) : Transport {
    val reponses = ArrayDeque(reponses.toList())
    val demandes = mutableListOf<Triple<String, Map<String, String>, String>>()
    var panne: Exception? = null
    var attente = 0L
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        demandes += Triple(url, headers, body?.decodeToString() ?: "")
        if (attente > 0) delay(attente)
        panne?.let { throw it }
        return reponses.removeFirstOrNull() ?: Answer(500, "")
    }
}

/** Une fausse porte du site : chaque appel est noté ; [repond] décide. */
private class FaussePorte(var repond: (String, String?) -> Answer) : Porte {
    val appels = mutableListOf<Pair<String, String?>>()
    override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
        assertEquals(GardeCleDegradee.CHEMIN, path)
        appels += method to body?.decodeToString()
        return repond(method, body?.decodeToString())
    }
}

private fun texte(t: String) = Answer(200, """{"choices":[{"message":{"role":"assistant","content":${JsonPrimitive(t)}}}]}""")
private fun outil(id: String, nom: String, args: String) =
    Answer(200, """{"choices":[{"message":{"role":"assistant","content":"","tool_calls":[{"id":"$id","type":"function","function":{"name":"$nom","arguments":${JsonPrimitive(args)}}}]}}]}""")

class ClientMistralTest {
    @Test fun `une demande va a l'adresse fixe, avec la cle en Bearer, le modele et max_tokens bornes, sans flux`() = runTest {
        val t = FauxTransport(texte("Bonjour."))
        val r = ClientMistral(t, { CLE }).complete(listOf(JsonObject(mapOf("role" to JsonPrimitive("user"), "content" to JsonPrimitive("Salut")))))
        assertEquals("Bonjour.", r.texte)
        val (url, h, corps) = t.demandes.single()
        assertEquals("https://api.mistral.ai/v1/chat/completions", url)
        assertEquals("Bearer $CLE", h["Authorization"])
        val o = Json.parseToJsonElement(corps).jsonObject
        assertEquals("mistral-small-latest", o["model"]!!.jsonPrimitive.content)
        assertEquals(400, o["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("false", o["stream"]!!.jsonPrimitive.content)
        // La clé ne part que dans l'en-tête, jamais dans le corps.
        assertFalse(corps.contains(CLE))
    }

    @Test fun `les outils demandes sont lus, arguments en texte JSON ou en objet`() = runTest {
        val t = FauxTransport(outil("abc123XYZ", "minuteur", """{"secondes":300}"""))
        val r = ClientMistral(t, { CLE }).complete(emptyList(), JsonArray(emptyList()))
        assertEquals(AppelOutil("abc123XYZ", "minuteur", Json.parseToJsonElement("""{"secondes":300}""").jsonObject), r.appels.single())
        assertEquals("abc123XYZ", r.message["tool_calls"]!!.jsonArray[0].jsonObject["id"]!!.jsonPrimitive.content)
    }

    @Test fun `aucune redirection suivie, aucun autre hote`() = runTest {
        val t = FauxTransport(Answer(302, ""))
        try { ClientMistral(t, { CLE }).complete(emptyList()); fail() } catch (e: MistralException) { assertEquals(302, e.status) }
        assertTrue(ClientMistral.hoteSur(ClientMistral.URL_CHAT))
        assertTrue(ClientMistral.hoteSur(ClientMistral.URL_STT))
        assertFalse(ClientMistral.hoteSur("http://api.mistral.ai/v1/chat/completions"))
        assertFalse(ClientMistral.hoteSur("https://api.mistral.ai.evil.example/v1"))
        assertFalse(ClientMistral.hoteSur("https://x@api.mistral.ai/v1"))
        assertFalse(ClientMistral.hoteSur("https://api.mistral.ai:8443/v1"))
    }

    @Test fun `sans cle, rien ne part , une panne ne dit jamais la cle`() = runTest {
        val t = FauxTransport()
        try { ClientMistral(t, { null }).complete(emptyList()); fail() } catch (e: MistralException) { assertEquals(ClientMistral.SANS_CLE, e.message) }
        assertTrue(t.demandes.isEmpty())
        for (status in listOf(401, 429, 500, 400)) {
            try { ClientMistral(FauxTransport(Answer(status, """{"message":"$CLE"}""")), { CLE }).complete(emptyList()); fail() } catch (e: MistralException) {
                assertFalse(e.message!!.contains(CLE)); assertNull(e.cause)
            }
        }
        val p = FauxTransport().apply { panne = IOException("en-tête Bearer $CLE") }
        try { ClientMistral(p, { CLE }).complete(emptyList()); fail() } catch (e: MistralException) {
            assertEquals(ClientMistral.MUET, e.message); assertNull(e.cause)
        }
    }

    @Test fun `vingt secondes au plus`() = runTest {
        val t = FauxTransport(texte("trop tard")).apply { attente = 25_000 }
        try { ClientMistral(t, { CLE }).complete(emptyList()); fail() } catch (e: MistralException) { assertEquals(ClientMistral.LENT, e.message) }
    }

    @Test fun `la transcription part en multipart avec voxtral, le texte revient`() = runTest {
        val t = FauxTransport(Answer(200, """{"text":" Ajoute du pain "}"""))
        assertEquals("Ajoute du pain", ClientMistral(t, { CLE }).transcrit(byteArrayOf(1, 2, 3), "audio/wav"))
        val (url, h, corps) = t.demandes.single()
        assertEquals(ClientMistral.URL_STT, url)
        assertTrue(h["Content-Type"]!!.startsWith("multipart/form-data; boundary="))
        assertTrue(corps.contains("voxtral-mini-latest") && corps.contains("filename=\"audio.wav\""))
        try { ClientMistral(t, { CLE }).transcrit(ByteArray(0), "audio/wav"); fail() } catch (_: MistralException) {}
    }
}

class GardeCleDegradeeTest {
    private val support = SupportMemoire()
    private var heure = 1_000_000L
    private val garde = GardeCleDegradee(CoffreCles(FauxChiffreur(), support), horloge = { heure })

    @Test fun `la cle recue du site est gardee chiffree avec sa version , null l'efface`() = runTest {
        var reponse = Answer(200, """{"cle":"$CLE","version":"0a1b2c3d"}""")
        val porte = FaussePorte { _, _ -> reponse }
        assertTrue(garde.relis(porte))
        assertEquals(CLE, garde.cle())
        assertEquals("0a1b2c3d", garde.version())
        assertEquals(ApercuDegrade.Sorte.SITE, garde.apercu().sorte)
        assertEquals("Reçue du site", garde.apercu().texte())
        assertTrue(support.m.values.none { it.contains(CLE) || it.contains("inventee") })
        reponse = Answer(200, """{"cle":null,"version":null}""")
        assertTrue(garde.relis(porte))
        assertNull(garde.cle())
        assertEquals("Aucune", garde.apercu().texte())
    }

    @Test fun `un role sans droit (403) efface , une reponse illisible ne change rien`() = runTest {
        garde.relis(FaussePorte { _, _ -> Answer(200, """{"cle":"$CLE","version":"0a1b2c3d"}""") })
        garde.relis(FaussePorte { _, _ -> Answer(200, """{"cle":"court","version":"0a1b2c3d"}""") })
        assertEquals(CLE, garde.cle())
        garde.relis(FaussePorte { _, _ -> Answer(429, """{"error":"too many"}""") })
        assertEquals(CLE, garde.cle())
        garde.relis(FaussePorte { _, _ -> Answer(403, """{"error":"not allowed"}""") })
        assertNull(garde.cle())
    }

    @Test fun `l'evenement relit seulement si la version differe , la connexion au plus une fois par heure`() = runTest {
        val porte = FaussePorte { _, _ -> Answer(200, """{"cle":"$CLE","version":"0a1b2c3d"}""") }
        garde.connexion(porte)
        assertEquals(1, porte.appels.size)
        garde.evenement("0a1b2c3d", porte)
        assertEquals(1, porte.appels.size)
        garde.evenement("ffffffff", porte)
        assertEquals(2, porte.appels.size)
        heure += 30 * 60_000
        garde.connexion(porte)
        assertEquals(2, porte.appels.size)
        heure += 31 * 60_000
        garde.connexion(porte)
        assertEquals(3, porte.appels.size)
    }

    @Test fun `remplacer  - PUT, puis enregistree avec ses 4 derniers caracteres`() = runTest {
        val porte = FaussePorte { m, _ -> if (m == "PUT") Answer(200, """{"ok":true,"version":"12345678"}""") else Answer(500, "") }
        val dit = garde.remplace(CLE, porte)
        assertFalse(dit.contains(CLE))
        assertEquals("PUT" to """{"cle":"$CLE","si_version":null}""", porte.appels.single())
        assertEquals("Enregistrée •••• 0001", garde.apercu().texte())
        assertEquals("12345678", garde.version())
        // Relue ensuite du site : la même clé reste « enregistrée » (saisie ici).
        garde.relis(FaussePorte { _, _ -> Answer(200, """{"cle":"$CLE","version":"12345678"}""") })
        assertEquals(ApercuDegrade.Sorte.SAISIE, garde.apercu().sorte)
    }

    @Test fun `une forme fausse ne part pas`() = runTest {
        val porte = FaussePorte { _, _ -> fail(); Answer(500, "") }
        assertEquals(GardeCleDegradee.FORME, garde.remplace("trop court", porte))
        assertEquals(GardeCleDegradee.FORME, garde.remplace("avec des espaces dedans, non", porte))
        assertNull(garde.cle())
    }

    @Test fun `le site injoignable  - la cle est gardee, et le PUT repart au retour avant la relecture`() = runTest {
        val morte = FaussePorte { _, _ -> throw IOException("réseau") }
        assertEquals(GardeCleDegradee.GARDEE, garde.remplace(CLE, morte))
        assertEquals(CLE, garde.cle())
        assertTrue(garde.apercu().enAttente)
        val vive = FaussePorte { m, _ -> if (m == "PUT") Answer(200, """{"ok":true,"version":"12345678"}""") else Answer(200, """{"cle":"$CLE","version":"12345678"}""") }
        garde.connexion(vive)
        assertEquals(listOf("PUT", "GET"), vive.appels.map { it.first })
        assertFalse(garde.apercu().enAttente)
    }

    @Test fun `un refus du site remet la cle d'avant`() = runTest {
        garde.relis(FaussePorte { _, _ -> Answer(200, """{"cle":"$CLE2","version":"0a1b2c3d"}""") })
        val dit = garde.remplace(CLE, FaussePorte { _, _ -> Answer(403, """{"error":"not allowed"}""") })
        assertTrue(dit.startsWith("Seul le téléphone"))
        assertEquals(CLE2, garde.cle())
    }

    @Test fun `effacer  - DELETE , si le site donne sa propre cle, elle arrive`() = runTest {
        garde.remplace(CLE, FaussePorte { _, _ -> Answer(200, """{"ok":true,"version":"12345678"}""") })
        val porte = FaussePorte { m, _ -> if (m == "DELETE") Answer(200, """{"ok":true,"version":null}""") else fail().let { Answer(500, "") } }
        assertEquals("Clé effacée, ici et sur le site.", garde.efface(porte))
        assertNull(garde.cle())
        garde.remplace(CLE, FaussePorte { _, _ -> Answer(200, """{"ok":true,"version":"12345678"}""") })
        val site = FaussePorte { m, _ -> if (m == "DELETE") Answer(200, """{"ok":true,"version":"87654321"}""") else Answer(200, """{"cle":"$CLE2","version":"87654321"}""") }
        assertTrue(garde.efface(site).contains("sa propre clé"))
        assertEquals(CLE2, garde.cle())
        assertEquals("Reçue du site", garde.apercu().texte())
    }

    @Test fun `effacer sans le site  - efface ici, et le DELETE part au retour`() = runTest {
        garde.remplace(CLE, FaussePorte { _, _ -> Answer(200, """{"ok":true,"version":"12345678"}""") })
        garde.efface(FaussePorte { _, _ -> throw IOException("réseau") })
        assertNull(garde.cle())
        val vive = FaussePorte { m, _ -> if (m == "DELETE") Answer(200, """{"ok":true,"version":null}""") else Answer(200, """{"cle":null,"version":null}""") }
        garde.connexion(vive)
        assertEquals(listOf("DELETE", "GET"), vive.appels.map { it.first })
    }

    @Test fun `l'oubli l'efface`() = runTest {
        garde.relis(FaussePorte { _, _ -> Answer(200, """{"cle":"$CLE","version":"0a1b2c3d"}""") })
        garde.oublie()
        assertNull(garde.cle())
        assertTrue(support.m.isEmpty())
    }
}

class PlafondEtFileTest {
    private class Memoire : SupportPlafond { var v: String? = null; override fun lis() = v; override fun ecris(valeur: String) { v = valeur } }

    @Test fun `soixante appels par jour, puis rien , le lendemain repart`() {
        val m = Memoire()
        val p = PlafondDegrade(m)
        val j = LocalDate.of(2026, 12, 11)
        repeat(60) { assertTrue(p.prends(j)) }
        assertFalse(p.prends(j))
        assertEquals(0, p.restants(j))
        // Garde le compte d'un processus à l'autre.
        assertFalse(PlafondDegrade(m).prends(j))
        assertTrue(PlafondDegrade(m).prends(j.plusDays(1)))
        m.v = "abîmé"
        assertEquals(60, PlafondDegrade(m).restants(j))
    }

    @Test fun `la file garde 200 echanges, se relit, ignore ce qui est abime`() {
        var f = FileDegradee.vide()
        repeat(205) { f = f.ajoute(EchangeDegrade("q$it", "r$it", it.toLong())) }
        assertEquals(200, f.echanges.size)
        assertEquals("q5", f.echanges.first().question)
        assertEquals(f, FileDegradee.lis(f.texte(), maintenant = 205))
        assertEquals(FileDegradee.vide(), FileDegradee.lis("{"))
        assertEquals(1, FileDegradee.lis("""[{"q":"a","r":"b","a":1},{"q":2}]""", maintenant = 2).echanges.size)
    }
}

private class FauxLocaux : OutilsLocaux {
    val faits = mutableListOf<String>()
    var notes = listOf<Note>()
    override suspend fun notes() = notes
    override suspend fun ajouteALaListe(id: String, texte: String): String? { faits += "liste $id $texte"; return null }
    override suspend fun creeNote(texte: String): String? { faits += "note $texte"; return null }
    override suspend fun agenda() = CopieAgenda.vide()
    override suspend fun minuteur(secondes: Int, nom: String?): String? { faits += "minuteur $secondes $nom"; return null }
    override suspend fun reveil(heure: Int, minute: Int, nom: String?): String? { faits += "réveil $heure:$minute"; return null }
    override suspend fun meteo(): Pair<MeteoComplete, Long>? = null
    override suspend fun ouvreExplorer(): String? { faits += "explorer"; return null }
}

private fun note(id: String, titre: String, igor: NiveauIgor, sorte: SorteNote = SorteNote.NOTE, local: Boolean = false, corps: String = "corps de $titre") =
    Note(id, "moi", false, sorte, titre, corps, emptyList(), false, igor, local, 1, 1, 1, "x", false)

class OutilsDegradesTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val locaux = FauxLocaux()
    private val outils = OutilsDegrades(locaux, zone, { 1_765_450_000_000 })
    private fun appel(nom: String, args: String?) = AppelOutil("id1", nom, args?.let { Json.parseToJsonElement(it).jsonObject })

    @Test fun `une liste fermee de sept outils`() {
        val noms = outils.definitions().map { it.jsonObject["function"]!!.jsonObject["name"]!!.jsonPrimitive.content }.toSet()
        assertEquals(OutilsDegrades.NOMS, noms)
    }

    @Test fun `seules les notes ouvertes a Igor, jamais une note locale`() = runTest {
        locaux.notes = listOf(
            note("a", "Fermée", NiveauIgor.FERMEE), note("b", "Ouverte", NiveauIgor.LECTURE),
            note("c", "Locale", NiveauIgor.AJOUT, local = true), note("d", "Courses", NiveauIgor.AJOUT, SorteNote.LISTE),
        )
        val t = outils.execute(appel("lire_notes", "{}")).texte
        assertTrue(t.contains("Ouverte") && t.contains("Courses"))
        assertFalse(t.contains("Fermée") || t.contains("Locale"))
    }

    @Test fun `ajouter a une liste ouverte a l'ajout, sinon une nouvelle note`() = runTest {
        locaux.notes = listOf(note("d", "Courses", NiveauIgor.AJOUT, SorteNote.LISTE), note("e", "Bricolage", NiveauIgor.LECTURE, SorteNote.LISTE))
        assertEquals("Liste", outils.execute(appel("ajouter_note", """{"texte":"du pain","liste":"courses"}""")).fait)
        assertNull(outils.execute(appel("ajouter_note", """{"texte":"vis","liste":"Bricolage"}""")).fait)
        assertEquals("Note", outils.execute(appel("ajouter_note", """{"texte":"Appeler le garage"}""")).fait)
        assertEquals(listOf("liste d du pain", "note Appeler le garage"), locaux.faits)
    }

    @Test fun `les arguments sont lus strictement`() = runTest {
        assertNull(outils.execute(appel("minuteur", """{"secondes":0}""")).fait)
        assertNull(outils.execute(appel("minuteur", """{"secondes":"60"}""")).fait)
        assertNull(outils.execute(appel("minuteur", """{"secondes":60,"maison":"lumiere"}""")).fait)
        assertNull(outils.execute(appel("minuteur", null)).fait)
        assertNull(outils.execute(appel("reveil", """{"heure":24,"minute":0}""")).fait)
        assertEquals("Minuteur", outils.execute(appel("minuteur", """{"secondes":300,"nom":"pâtes"}""")).fait)
        assertEquals("Réveil", outils.execute(appel("reveil", """{"heure":7,"minute":5}""")).fait)
        assertEquals(listOf("minuteur 300 pâtes", "réveil 7:5"), locaux.faits)
        assertNull(outils.execute(appel("allume_salon", "{}")).fait)
    }
}

class ConversationDegradeeTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val quand = ZonedDateTime.of(2026, 12, 11, 18, 30, 0, 0, zone)
    private class Memoire : SupportPlafond { var v: String? = null; override fun lis() = v; override fun ecris(valeur: String) { v = valeur } }

    private fun conversation(t: FauxTransport, locaux: FauxLocaux = FauxLocaux(), plafond: PlafondDegrade = PlafondDegrade(Memoire())) =
        ConversationDegradee(ClientMistral(t, { CLE }), OutilsDegrades(locaux, zone, { quand.toInstant().toEpochMilli() }), plafond, { quand })

    @Test fun `la consigne dit le mode degrade, le vouvoiement et la date`() = runTest {
        val t = FauxTransport(texte("Je suis là, en mode dégradé."))
        val r = conversation(t).demande("Tu es là ?", voix = true)
        assertEquals("Je suis là, en mode dégradé.", r.text)
        val msgs = Json.parseToJsonElement(t.demandes.single().third).jsonObject["messages"]!!.jsonArray
        val sys = msgs[0].jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(sys.contains("MODE DÉGRADÉ") && sys.contains("vouvoyez") && sys.contains("vendredi 11 décembre 2026, 18 h 30"))
        assertTrue(sys.contains("voix"))
        assertEquals("Tu es là ?", msgs.last().jsonObject["content"]!!.jsonPrimitive.content)
    }

    @Test fun `un outil, puis la reponse , le resultat repart a Mistral`() = runTest {
        val locaux = FauxLocaux()
        val t = FauxTransport(outil("m1", "minuteur", """{"secondes":600}"""), texte("C'est parti pour dix minutes."))
        val r = conversation(t, locaux).demande("Minuteur dix minutes", voix = false)
        assertEquals("C'est parti pour dix minutes.", r.text)
        assertEquals(listOf("Minuteur"), r.done)
        assertEquals(listOf("minuteur 600 null"), locaux.faits)
        val msgs = Json.parseToJsonElement(t.demandes[1].third).jsonObject["messages"]!!.jsonArray
        val dernier = msgs.last().jsonObject
        assertEquals("tool", dernier["role"]!!.jsonPrimitive.content)
        assertEquals("m1", dernier["tool_call_id"]!!.jsonPrimitive.content)
    }

    @Test fun `la boucle d'outils est bornee a quatre appels, le dernier sans outil`() = runTest {
        val t = FauxTransport(outil("a1", "meteo", "{}"), outil("a2", "meteo", "{}"), outil("a3", "meteo", "{}"), texte("Voilà."))
        assertEquals("Voilà.", conversation(t).demande("Météo ?", false).text)
        assertEquals(4, t.demandes.size)
        assertEquals("none", Json.parseToJsonElement(t.demandes[3].third).jsonObject["tool_choice"]!!.jsonPrimitive.content)
        assertEquals("auto", Json.parseToJsonElement(t.demandes[0].third).jsonObject["tool_choice"]!!.jsonPrimitive.content)
    }

    @Test fun `au-dela du plafond, rien ne part`() = runTest {
        val m = Memoire().apply { v = "2026-12-11 60" }
        val t = FauxTransport(texte("x"))
        try { conversation(t, plafond = PlafondDegrade(m)).demande("Bonjour", false); fail() } catch (e: MistralException) {
            assertEquals(PlafondDegrade.MESSAGE, e.message)
        }
        assertTrue(t.demandes.isEmpty())
    }

    @Test fun `les echanges precedents du mode degrade servent de contexte`() = runTest {
        val t = FauxTransport(texte("Oui."))
        conversation(t).demande("Et demain ?", false, listOf(EchangeDegrade("Il pleut ?", "Pas aujourd'hui.", quand.toInstant().toEpochMilli() - 60_000)))
        val msgs = Json.parseToJsonElement(t.demandes.single().third).jsonObject["messages"]!!.jsonArray
        assertEquals(listOf("system", "user", "assistant", "user"), msgs.map { it.jsonObject["role"]!!.jsonPrimitive.content })
    }
}

class EvenementCleDegradeeTest {
    private fun lis(data: String): Event? {
        val p = SseParser()
        p.feed("event: cle_degradee"); p.feed("data: $data")
        return p.feed("")
    }

    @Test fun `la version seulement, strictement`() {
        assertEquals(Event.CleDegradee("0a1b2c3d"), lis("""{"version":"0a1b2c3d"}"""))
        assertEquals(Event.CleDegradee(null), lis("""{"version":null}"""))
        assertNull(lis("""{"version":"ZZZ"}"""))
        assertNull(lis("""{"version":"0a1b2c3d","cle":"$CLE"}"""))
        assertNull(lis("""{}"""))
    }
}

class TalkDegradeTest {
    private class Secours(var site: Boolean = true) : SecoursConversation {
        val questions = mutableListOf<String>()
        var pannes = 0
        override suspend fun actif() = !site
        override fun panne(e: Throwable) { pannes++; site = false }
        override suspend fun demande(question: String, voix: Boolean): Reply { questions += question; return Reply("Réponse de secours.", emptyList()) }
        override suspend fun transcrit(audio: ByteArray, mime: String) = "dit au micro"
    }

    @Test fun `le site repond  - rien ne change`() = runTest {
        val s = Secours()
        val t = Talk(ask = { Reply("Du site.", emptyList()) }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Bonjour")
        assertEquals("Du site.", t.lines.value.last().text)
        assertFalse(t.lines.value.last().degrade)
    }

    @Test fun `le site injoignable  - la question part au secours, marquee`() = runTest {
        val s = Secours()
        val t = Talk(ask = { throw IOException("réseau") }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Bonjour")
        assertEquals(1, s.pannes)
        assertEquals(listOf("Bonjour"), s.questions)
        assertEquals("Réponse de secours.", t.lines.value.last().text)
        assertTrue(t.lines.value.last().degrade)
        // Ensuite, le site n'est plus essayé tant que le secours est actif.
        t.say("Encore")
        assertEquals(listOf("Bonjour", "Encore"), s.questions)
    }

    @Test fun `Home Assistant muet (502)  - pas de mode degrade`() = runTest {
        val s = object : SecoursConversation {
            override suspend fun actif() = false
            override suspend fun demande(question: String, voix: Boolean): Reply = fail().let { Reply("", emptyList()) }
            override suspend fun transcrit(audio: ByteArray, mime: String) = ""
        }
        val t = Talk(ask = { throw SiteException(502, "Home Assistant ne répond pas.") }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Allume")
        assertTrue(t.lines.value.last().failed)
        assertFalse(t.lines.value.last().degrade)
    }

    @Test fun `en mode degrade, le site est d'abord reessaye (sonde courte) - revenu, la question va au site`() = runTest {
        val s = object : SecoursConversation {
            var sondes = 0
            var revenu = false
            // Le site revenu, l'état de la maison repasse en direct : le mode dégradé ne sert plus.
            override suspend fun actif() = !revenu
            override suspend fun siteRevenu(): Boolean { sondes++; revenu = true; return true }
            override suspend fun demande(question: String, voix: Boolean): Reply = fail().let { Reply("", emptyList()) }
            override suspend fun transcrit(audio: ByteArray, mime: String) = fail().let { "" }
        }
        val t = Talk(ask = { Reply("Du site.", emptyList()) }, transcribe = { _, _ -> "entendu" }, secours = s)
        t.say("Bonjour")
        assertEquals(1, s.sondes)
        assertEquals("Du site.", t.lines.value.last().text)
        assertFalse(t.lines.value.last().degrade)
        t.spoken(byteArrayOf(1), "audio/wav")
        assertEquals(1, s.sondes)
        assertEquals("Du site.", t.lines.value.last().text)
    }

    @Test fun `en mode degrade, la sonde sans reponse - Mistral, sans attendre le site`() = runTest {
        val s = Secours(site = false)
        val t = Talk(ask = { fail(); Reply("", emptyList()) }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Bonjour")
        assertEquals(listOf("Bonjour"), s.questions)
        assertTrue(t.lines.value.last().degrade)
    }

    @Test fun `avant une question au site, les echanges du mode degrade sont verses`() = runTest {
        val ordre = mutableListOf<String>()
        val s = object : SecoursConversation {
            override suspend fun actif() = false
            override suspend fun avantSite() { ordre += "versés" }
            override suspend fun demande(question: String, voix: Boolean): Reply = fail().let { Reply("", emptyList()) }
            override suspend fun transcrit(audio: ByteArray, mime: String) = ""
        }
        val t = Talk(ask = { ordre += "question"; Reply("Du site.", emptyList()) }, transcribe = { _, _ -> "" }, secours = s)
        t.say("Bonjour")
        assertEquals(listOf("versés", "question"), ordre)
    }

    @Test fun `la voix  - transcrite par le secours quand le site est injoignable`() = runTest {
        val s = Secours(site = false)
        val t = Talk(ask = { fail(); Reply("", emptyList()) }, transcribe = { _, _ -> fail(); "" }, secours = s)
        t.spoken(byteArrayOf(1), "audio/wav")
        assertEquals(listOf("dit au micro"), s.questions)
    }
}

class ReglesDegradeTest {
    @Test fun `le telephone et l'autoradio, jamais la tablette, la saisie au telephone administrateur seulement`() {
        assertTrue(work.igor.commun.DeviceRules.modeDegrade("telephone"))
        assertTrue(work.igor.commun.DeviceRules.modeDegrade("autoradio"))
        assertFalse(work.igor.commun.DeviceRules.modeDegrade("tablette"))
        assertFalse(work.igor.commun.DeviceRules.modeDegrade(null))
        assertTrue(work.igor.commun.DeviceRules.cleDegradeeSaisie("telephone", true))
        assertFalse(work.igor.commun.DeviceRules.cleDegradeeSaisie("telephone", false))
        assertFalse(work.igor.commun.DeviceRules.cleDegradeeSaisie("autoradio", true))
    }
}

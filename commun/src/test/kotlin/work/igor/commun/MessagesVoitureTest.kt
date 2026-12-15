package work.igor.commun

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val ID = "0f8fad5b-d9cb-469f-a165-70867728950e"

private fun sse(event: String, data: String): Event? {
    val p = SseParser()
    p.feed("event: $event")
    p.feed("data: $data")
    return p.feed("")
}

private fun entree(cle: String, at: Long, titre: String = "Paul", texte: String = "On mange à 20 h ?", app: String = "Messagerie", repondre: Boolean = true) =
    NotificationEntry(cle, app, titre, texte, at, repondre)

/** Les messages du téléphone pour l'autoradio : la table des identifiants, ce qui part, ce qui revient. */
class MessagesVoitureTest {
    private var n = 0
    private fun table() = TableMessages { "00000000-0000-4000-8000-%012d".format(++n) }

    @Test fun `un identifiant propre au telephone, jamais la cle d'Android, stable tant que le message ne change pas`() {
        val t = table()
        val e = listOf(entree("0|paquet|1|x|10", 1_000))
        val a = t.etat(e).liste.single()
        assertFalse(a.id.contains("paquet"))
        assertTrue(MessagesWire.ID.matches(a.id))
        assertEquals(a.id, t.etat(e).liste.single().id)
        assertEquals("0|paquet|1|x|10" to 1_000L, t.cle(a.id))
        // Le même fil reçoit un nouveau message (même clé, nouvelle heure) : un nouvel identifiant.
        val b = t.etat(listOf(entree("0|paquet|1|x|10", 2_000, texte = "Et demain ?"))).liste.single()
        assertTrue(a.id != b.id)
        assertNull(t.cle(a.id))
        // Le vrai générateur donne un uuid aléatoire en minuscules.
        assertTrue(MessagesWire.ID.matches(TableMessages().etat(e).liste.single().id))
    }

    @Test fun `les trente plus recents non lus, bornes, et le compte des non lus`() {
        val t = table()
        val e = (1..35).map { entree("k$it", it * 1_000L, titre = "T".repeat(80), texte = "x".repeat(900), app = "A".repeat(50)) }
        val m = t.etat(e.reversed())
        assertEquals(35, m.nonLus)
        assertEquals((35 downTo 6).map { it * 1_000L }, m.liste.map { it.a })
        assertEquals(30, MessagesWire.LISTE_MAX)
        val un = m.liste.first()
        assertEquals(40, un.app.length)
        assertEquals(60, un.de.length)
        assertEquals(500, un.texte.length)
        assertTrue(un.texte.endsWith("…"))
        assertEquals(99, t.etat((1..150).map { entree("k$it", it.toLong()) }).nonLus)
    }

    @Test fun `marque lu, retire par Android, et un nouveau message du meme fil redevient non lu`() {
        val t = table()
        val e = listOf(entree("a", 1_000), entree("b", 2_000))
        val premier = t.etat(e).liste.first { it.a == 2_000L }
        assertTrue(t.lu(premier.id))
        assertFalse(t.lu(ID))
        assertEquals(1, t.etat(e).nonLus)
        t.retire("a", 1_500)
        assertEquals(0, t.etat(e).nonLus)
        assertEquals(1, t.etat(listOf(entree("a", 3_000), entree("b", 2_000))).nonLus)
    }

    @Test fun `les textes sont nettoyes comme le site les nettoie`() {
        val m = table().etat(listOf(entree("a", 1, titre = " Pa​ul\n", texte = "Ligne\nune‮\tdeux ", app = "Messa\u0007gerie"))).liste.single()
        assertEquals("Paul", m.de)
        assertEquals("Ligne une deux", m.texte)
        assertEquals("Messagerie", m.app)
    }

    @Test fun `l'etat du telephone porte ses messages, et revient pareil`() {
        val m = MessagesTelephone(2, listOf(MessageVoiture(ID, "Messagerie", "Paul", "On mange ?", 1_000, true)))
        val s = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false), m)
        val body = String(PhoneStateWire.body(s))
        val o = Json.parseToJsonElement(body).jsonObject["messages"]!!.jsonObject
        assertEquals(setOf("nonLus", "liste"), o.keys)
        assertEquals(s, (sse("telephone", body) as Event.Phone).state)
        // Sans messages : pas de clé (le site d'avant refuserait une clé inconnue).
        val sans = PhoneState(CallInfo(CallStatus.None, null, null), MediaInfo(null, null, null, false))
        assertFalse(String(PhoneStateWire.body(sans)).contains("messages"))
        assertNull((sse("telephone", String(PhoneStateWire.body(sans))) as Event.Phone).state.messages)
    }

    @Test fun `a la lecture, un message mal forme est laisse, le reste de l'etat passe`() {
        val base = """{"appel":{"etat":"aucun"},"media":{"lecture":false},"messages":"""
        val bon = """{"id":"$ID","app":"M","de":"P","texte":"t","a":1,"repondre":false}"""
        val e = sse("telephone", base + """{"nonLus":3,"liste":[$bon,{"id":"0|cle","app":"M","de":"P","texte":"t","a":1,"repondre":false}]}}""") as Event.Phone
        assertEquals(1, e.state.messages!!.liste.size)
        assertEquals(3, e.state.messages!!.nonLus)
        val casse = sse("telephone", base + """{"nonLus":"trois"}}""") as Event.Phone
        assertNull(casse.state.messages)
    }

    @Test fun `repondre et marquer lu, lus strictement`() {
        fun lit(nom: String, args: String) = Actions.decode(nom, Json.parseToJsonElement(args).jsonObject)
        assertEquals(PhoneAction.MessageReply(ID, "D'accord"), lit("message_repondre", """{"id":"$ID","texte":"D'accord"}"""))
        assertEquals(PhoneAction.MessageRead(ID), lit("message_lu", """{"id":"$ID"}"""))
        assertNull(lit("message_repondre", """{"id":"0|paquet","texte":"oui"}"""))
        assertNull(lit("message_repondre", """{"id":"$ID","texte":"${"a".repeat(501)}"}"""))
        assertNull(lit("message_repondre", """{"id":"$ID","texte":" "}"""))
        assertNull(lit("message_lu", """{"id":"$ID","texte":"x"}"""))
        assertEquals("message_repondre" to Json.parseToJsonElement("""{"id":"$ID","texte":"D'accord"}""").jsonObject, Actions.encode(PhoneAction.MessageReply(ID, "D'accord")))
        assertTrue(ActionName.MessageReply.remote)
        assertEquals(Capability.Notifications, ActionName.MessageRead.capability)
        assertEquals(ActionError.NoReply, ActionError.of("pas_de_reponse"))
    }
}

/** Retour de route n° 7 : ce que l'écran des capacités dit de l'écouteur de notifications. */
class EtatEcouteurTest {
    @Test fun `chaque cas a sa phrase`() {
        assertTrue(EtatEcouteur.phrase(voulue = true, accordee = false, branche = false, gardees = 0).contains("pas accordé"))
        assertTrue(EtatEcouteur.phrase(voulue = false, accordee = true, branche = true, gardees = 0).contains("éteint"))
        assertTrue(EtatEcouteur.phrase(voulue = true, accordee = true, branche = false, gardees = 0).contains("pas branché"))
        assertTrue(EtatEcouteur.phrase(voulue = true, accordee = true, branche = true, gardees = 0).contains("aucune"))
        assertEquals("Écouteur branché : Igor voit 3 notifications.", EtatEcouteur.phrase(voulue = true, accordee = true, branche = true, gardees = 3))
        assertEquals("Écouteur branché : Igor voit 1 notification.", EtatEcouteur.phrase(voulue = true, accordee = true, branche = true, gardees = 1))
    }
}

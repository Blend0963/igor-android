package work.igor.commun.degrade

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Annulable
import work.igor.commun.Transport
import work.igor.commun.coeur.NiveauIgor
import work.igor.commun.coeur.Note
import work.igor.commun.coeur.SorteNote
import work.igor.commun.horsligne.CopieAgenda
import work.igor.commun.meteo.MeteoComplete
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

private const val CLE_R = "cle-inventee-remarques-0001"

private class Transport1(private val texte: String) : Transport {
    val corps = mutableListOf<String>()
    override suspend fun send(method: String, url: String, headers: Map<String, String>, body: ByteArray?): Answer {
        corps += body!!.decodeToString()
        return Answer(200, """{"choices":[{"message":{"role":"assistant","content":${JsonPrimitive(texte)}}}]}""")
    }
}

private class Locaux1 : OutilsLocaux {
    val faits = mutableListOf<String>()
    var notes = listOf<Note>()
    var jours = 0
    override suspend fun notes() = notes
    override suspend fun ajouteALaListe(id: String, texte: String): String? { faits += "liste $id $texte"; return null }
    override suspend fun creeNote(texte: String): String? { faits += "note $texte"; return null }
    override suspend fun agenda() = CopieAgenda.vide()
    override suspend fun minuteur(secondes: Int, nom: String?): String? { faits += "minuteur $secondes $nom"; return null }
    override suspend fun reveil(heure: Int, minute: Int, nom: String?): String? { faits += "réveil $heure:$minute $nom"; return null }
    override suspend fun meteo(): Pair<MeteoComplete, Long>? = null
    override suspend fun ouvreExplorer(): String? = null
}

private fun liste(id: String, titre: String) = Note(id, "moi", false, SorteNote.LISTE, titre, "", emptyList(), false, NiveauIgor.AJOUT, false, 1, 1, 1, "x", false)

/** Les remarques de la relecture de sécurité du mode dégradé (11 décembre 2026). */
class RemarquesDegradeTest {
    private val zone = ZoneId.of("Europe/Paris")
    private val quand = ZonedDateTime.of(2026, 12, 11, 18, 30, 0, 0, zone)
    private val maintenant = quand.toInstant().toEpochMilli()
    private class Memoire : SupportPlafond { @Volatile var v: String? = null; override fun lis() = v; override fun ecris(valeur: String) { v = valeur } }

    @Test fun `seuls les echanges de moins d'une heure partent a Mistral`() = runTest {
        val t = Transport1("Oui.")
        val c = ConversationDegradee(ClientMistral(t, { CLE_R }), OutilsDegrades(Locaux1(), zone, { maintenant }), PlafondDegrade(Memoire()), { quand })
        c.demande("Et maintenant ?", false, listOf(
            EchangeDegrade("vieille question", "vieille réponse", maintenant - 2 * 3_600_000),
            EchangeDegrade("question récente", "réponse récente", maintenant - 30 * 60_000),
        ))
        val textes = Json.parseToJsonElement(t.corps.single()).jsonObject["messages"]!!.jsonArray.map { it.jsonObject["content"]!!.jsonPrimitive.content }
        assertFalse(textes.any { it.contains("vieille") })
        assertTrue(textes.contains("question récente"))
    }

    @Test fun `la file oublie les echanges de plus de 7 jours, a l'ajout comme a la lecture`() {
        val jour = 86_400_000L
        var f = FileDegradee.vide()
        f = f.ajoute(EchangeDegrade("ancien", "r", maintenant - 8 * jour))
        f = f.ajoute(EchangeDegrade("récent", "r", maintenant - jour))
        f = f.ajoute(EchangeDegrade("maintenant", "r", maintenant))
        assertEquals(listOf("récent", "maintenant"), f.echanges.map { it.question })
        val texte = FileDegradee(listOf(EchangeDegrade("ancien", "r", maintenant - 8 * jour), EchangeDegrade("récent", "r", maintenant - jour))).texte()
        assertEquals(listOf("récent"), FileDegradee.lis(texte, maintenant).echanges.map { it.question })
    }

    @Test fun `le plafond est tenu par un verrou commun a toutes les instances`() {
        val support = object : SupportPlafond {
            @Volatile var v: String? = null
            override fun lis(): String? { val x = v; Thread.sleep(0, 50_000); return x }
            override fun ecris(valeur: String) { Thread.yield(); v = valeur }
        }
        val pris = AtomicInteger()
        val depart = CountDownLatch(1)
        val j = LocalDate.of(2026, 12, 11)
        val fils = (1..4).map { thread { depart.await(); repeat(40) { if (PlafondDegrade(support).prends(j)) pris.incrementAndGet() } } }
        depart.countDown()
        fils.forEach { it.join() }
        assertEquals(PlafondDegrade.MAX, pris.get())
    }

    @Test fun `un appel bloque s'interrompt a l'echeance (la connexion est fermee)`() = runBlocking {
        val bloque = CountDownLatch(1)
        val ferme = AtomicInteger()
        val debut = System.nanoTime()
        val r = withTimeoutOrNull(200) {
            Annulable.bloquant(Dispatchers.IO, ferme = { ferme.incrementAndGet(); bloque.countDown() }) {
                // Comme une lecture HTTP bloquée : seul `ferme` la libère.
                if (!bloque.await(10, TimeUnit.SECONDS)) "jamais" else throw java.io.IOException("fermé")
            }
        }
        assertNull(r)
        assertEquals(1, ferme.get())
        assertTrue(System.nanoTime() - debut < TimeUnit.SECONDS.toNanos(5))
        // Sans échéance, le résultat passe et la connexion est fermée une fois.
        assertEquals("ok", Annulable.bloquant(Dispatchers.IO, ferme = { ferme.incrementAndGet() }) { "ok" })
        assertEquals(2, ferme.get())
    }
}

class OutilsDegradesRemarquesTest {
    private val locaux = Locaux1()
    private val outils = OutilsDegrades(locaux, ZoneId.of("Europe/Paris"), { 1_765_450_000_000 })
    private fun appel(nom: String, args: String) = AppelOutil("id1", nom, Json.parseToJsonElement(args).jsonObject)

    @Test fun `un argument facultatif a null vaut absent`() = runTest {
        assertEquals("Minuteur", outils.execute(appel("minuteur", """{"secondes":60,"nom":null}""")).fait)
        assertEquals("Réveil", outils.execute(appel("reveil", """{"heure":7,"minute":0,"nom":null}""")).fait)
        assertEquals("Note", outils.execute(appel("ajouter_note", """{"texte":"pain","liste":null}""")).fait)
        assertFalse(outils.execute(appel("lire_agenda", """{"jours":null}""")).texte.startsWith("Arguments"))
        assertEquals(listOf("minuteur 60 null", "réveil 7:0 null", "note pain"), locaux.faits)
    }

    @Test fun `une liste n'est cherchee par morceau qu'avec 3 caracteres au moins`() = runTest {
        locaux.notes = listOf(liste("d", "Courses de la semaine"))
        assertNull(outils.execute(appel("ajouter_note", """{"texte":"pain","liste":"co"}""")).fait)
        assertEquals("Liste", outils.execute(appel("ajouter_note", """{"texte":"pain","liste":"cou"}""")).fait)
        assertEquals(listOf("liste d pain"), locaux.faits)
    }
}

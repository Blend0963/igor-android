package work.igor.telephone.voiture

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.Defauts
import work.igor.voiture.Effacement
import work.igor.voiture.EtatLiaison
import work.igor.voiture.EtatVoiture
import work.igor.voiture.Horloge
import work.igor.voiture.Journal
import work.igor.voiture.Liaison
import work.igor.voiture.Memoire
import work.igor.voiture.Mesure
import work.igor.voiture.Trajet
import work.igor.voiture.android.Reglages
import work.igor.voiture.android.SuiviTrajets
import work.igor.voiture.envoi.ClientVoiture
import work.igor.voiture.envoi.FileEnvoi
import work.igor.voiture.envoi.Geste
import work.igor.voiture.obd.ChoixMesures
import java.io.IOException

/** Les adaptateurs que l'assemblage pose entre le service de la voiture et l'OBD, les trajets, l'envoi. Valeurs inventées. */
@OptIn(ExperimentalCoroutinesApi::class)
class BranchementsTest {
    private class Mem : Memoire {
        val cles = HashMap<String, String>()
        override fun lit(cle: String): String? = cles[cle]
        override fun ecrit(cle: String, valeur: String?) { if (valeur == null) cles.remove(cle) else cles[cle] = valeur }
    }
    private class Heure(var t: Long = 0) : Horloge {
        override fun maintenant(): Long = 1_765_000_000_000 + t
        override fun ecoule(): Long = t
    }
    private val journal = object : Journal { override fun note(ligne: String) = Unit }

    /** Un site d'essai : note les appels, répond ce qu'on lui dit. */
    private class Site(var reponse: (String) -> Answer = { Answer(200, "{\"ok\":true,\"relaye\":true}") }) {
        val appels = ArrayList<Pair<String, String>>()
        var coupe = false
        val porte = Porte { m, p, b ->
            if (coupe) throw IOException("pas de réseau")
            appels += "$m $p" to (b?.decodeToString() ?: "")
            reponse(p)
        }
    }

    private val lecture = EtatVoiture.ARRET.copy(liaison = EtatLiaison.Lecture, mesures = mapOf(0x0C to Mesure(0x0C, 850.0, 1_765_000_000_000)))

    private fun envoyeur(site: Site?, h: Heure, nom: String = "Voiture d'essai") =
        EnvoyeurIgor({ site?.porte }, FileEnvoi(Mem(), h), { nom }, h)

    @Test fun `unpaired, nothing leaves and the queue fills`() = runTest {
        val h = Heure()
        val e = envoyeur(null, h)
        e.direct(lecture)
        e.defauts(Defauts(false, emptyList(), emptyList(), emptyList(), h.maintenant(), null))
        e.geste(Geste.Plein)
        assertEquals(2, e.file().enAttente)
        assertEquals(2, e.envoieFile().enAttente)
        assertNull(e.joint.value)
    }

    @Test fun `the live snapshot goes to the site's route, with the car's name, once a second at most`() = runTest {
        val h = Heure()
        val site = Site()
        val e = envoyeur(site, h)
        e.direct(lecture)
        e.direct(lecture)  // dans la même seconde : pas envoyé
        assertEquals(listOf("POST ${ClientVoiture.MESURES}"), site.appels.map { it.first })
        assertTrue(site.appels[0].second.contains("\"device\":\"Voiture d'essai\""))
        assertTrue(site.appels[0].second.contains("\"0C\":850"))
        assertEquals(true, e.joint.value)
        h.t = 1_000
        e.direct(lecture)
        assertEquals(2, site.appels.size)
    }

    @Test fun `too soon - the live sending slows down, and the site is still there`() = runTest {
        val h = Heure()
        val site = Site { Answer(429, "{\"ok\":false,\"error\":\"too soon\"}") }
        val e = envoyeur(site, h)
        e.direct(lecture)
        assertEquals(true, e.joint.value)
        h.t = 1_500
        e.direct(lecture)
        assertEquals(1, site.appels.size)
        h.t = 3_000
        e.direct(lecture)
        assertEquals(2, site.appels.size)
    }

    @Test fun `offline, the live sending says so and never throws`() = runTest {
        val h = Heure()
        val site = Site().apply { coupe = true }
        val e = envoyeur(site, h)
        e.direct(lecture)
        assertEquals(false, e.joint.value)
        e.geste(Geste.Vidange)
        assertEquals(1, e.envoieFile().enAttente)
        site.coupe = false
        site.reponse = { Answer(200, "{\"ok\":true,\"deja\":false}") }
        assertEquals(0, e.envoieFile().enAttente)
        assertEquals("POST ${ClientVoiture.FILE}", site.appels.last().first)
        assertTrue(site.appels.last().second.contains("\"geste\":\"vidange\""))
        assertEquals(true, e.joint.value)
    }

    @Test fun `a finished trip, a clearing report and faults are queued`() = runTest {
        val h = Heure()
        val e = envoyeur(null, h)
        e.trajet(trajet(active = true))  // il roule encore : rien
        assertEquals(0, e.file().enAttente)
        e.trajet(trajet(active = false))
        e.effacement(null, Effacement(false, "Moteur en marche", h.maintenant()))
        assertEquals(2, e.file().enAttente)
    }

    // ── Les trajets ─────────────────────────────────────────────────────────────────────────────────────────────────

    private class Suivi : SuiviTrajets {
        var recues = 0; var tics = 0; var termines = 0; var oublis = 0
        override fun oublie() { oublis++; enCours = null; dernier = null }
        override var enCours: Trajet? = null
        override var dernier: Trajet? = null
        override fun recoit(m: Mesure): Trajet? { recues++; return null }
        override fun tic(): Trajet? { tics++; return null }
        override fun termine(): Trajet? { termines++; return enCours?.copy(active = false).also { enCours = null } }
    }

    @Test fun `trips - switched off, nothing is counted and the running trip is closed`() {
        var actif = true
        val s = Suivi()
        val t = TrajetsRegles(s) { actif }
        t.recoit(Mesure(0x0C, 850.0, 1))
        t.tic()
        assertEquals(1 to 1, s.recues to s.tics)
        actif = false
        s.enCours = trajet(active = true)
        val ferme = t.recoit(Mesure(0x0C, 850.0, 2))
        assertEquals(false, ferme?.active)
        assertNull(t.enCours)
        assertNull(t.recoit(Mesure(0x0C, 850.0, 3)))
        assertNull(t.tic())
        assertEquals(1 to 1, s.recues to s.tics)
    }

    @Test fun `les trajets - oublier l'appareil efface le trajet en cours et le dernier, meme reglage eteint`() {
        for (actif in listOf(true, false)) {
            val s = Suivi().apply { enCours = trajet(active = true); dernier = trajet(active = false) }
            val t = TrajetsRegles(s) { actif }
            t.oublie()
            assertEquals(1, s.oublis)
            assertNull(t.enCours); assertNull(t.dernier)
            assertEquals(0, s.termines)  // rien n'est rendu : rien ne part dans la file
        }
    }

    @Test fun `oublier l'appareil vide la file - rien ne part vers le site appaire ensuite`() = runTest {
        val h = Heure()
        var site: Site? = Site().apply { coupe = true }
        val e = EnvoyeurIgor({ site?.porte }, FileEnvoi(Mem(), h), { "Voiture d'essai" }, h)
        e.trajet(trajet(active = false))
        e.defauts(Defauts(false, emptyList(), emptyList(), emptyList(), h.maintenant(), null))
        e.geste(Geste.Plein)
        assertEquals(3, e.envoieFile().enAttente)
        assertEquals(false, e.joint.value)
        e.oublie()
        assertEquals(0, e.file().enAttente)
        assertNull(e.joint.value)
        // Appairé à un autre site : il ne reçoit rien de ce qui attendait
        val autre = Site { Answer(200, "{\"ok\":true,\"deja\":false}") }
        site = autre
        assertEquals(0, e.envoieFile().enAttente)
        assertTrue(autre.appels.isEmpty())
    }

    // ── L'OBD ───────────────────────────────────────────────────────────────────────────────────────────────────────

    /** Un ELM327 d'essai : chaque commande reçoit sa réponse, suivie de l'invite. */
    private class Elm(val reponses: (String) -> String) : Liaison {
        val recues = ArrayList<String>()
        private var attente = ByteArray(0)
        override var ouverte = true
        override suspend fun ouvre() = Unit
        override suspend fun ecrit(octets: ByteArray) {
            val c = octets.decodeToString().trim()
            recues += c
            attente = (reponses(c) + "\r>").toByteArray()
        }
        override suspend fun lit(delaiMs: Long): ByteArray = attente.also { attente = ByteArray(0) }
        override fun ferme() { ouverte = false }
    }

    private fun elm() = Elm { c ->
        when (c) {
            "ATZ" -> "ELM327 v2.3"
            "0100" -> "41 00 BE 1F A8 13"
            "ATDPN" -> "A6"
            "ATRV" -> "12.4V"
            "04" -> "44"
            "0101" -> "41 01 00 07 E5 00"
            "03", "07" -> "NO DATA"
            else -> "OK"
        }
    }

    @Test fun `the engine adapter remembers the protocol that answered and follows the forced one`() = runTest {
        val mem = Mem()
        val reglages = Reglages(mem)
        val liaison = elm()
        val m = MoteurElm(liaison, journal, mem, reglages, Heure())
        m.reinitialise()
        assertEquals("ISO 15765-4 CAN 11 bits 500 kbit/s", m.connecte())
        assertEquals("ISO_15765_CAN_11_500", reglages.dernierProtocole)
        // Forcé : seul ce protocole est demandé
        reglages.protocole = "ISO_14230_KWP_FAST"
        val force = elm()
        MoteurElm(force, journal, mem, reglages, Heure()).connecte()
        assertTrue(force.recues.contains("ATSP5"))
        assertFalse(force.recues.contains("ATSP0"))
        // Un nom inconnu dans la mémoire : automatique, jamais une panne
        reglages.protocole = "N_IMPORTE_QUOI"
        val auto = elm()
        MoteurElm(auto, journal, mem, reglages, Heure()).connecte()
        assertEquals("ATSP5", auto.recues.first { it.startsWith("ATSP") })  // le dernier qui a répondu, essayé d'abord
    }

    @Test fun `clearing is never sent to the car while the engine runs`() = runTest {
        val mem = Mem()
        val liaison = elm()
        val m = MoteurElm(liaison, journal, mem, Reglages(mem), Heure())
        val refus = m.effaceDefauts(850.0)
        assertFalse(refus.reussi)
        assertFalse(liaison.recues.contains("04"))
        // Régime nul ou non lu : la demande part
        assertTrue(m.effaceDefauts(0.0).reussi)
        assertTrue(m.effaceDefauts(null).reussi)
        assertEquals(2, liaison.recues.count { it == "04" })
    }

    @Test fun `le regime se lit a la demande, hors de la lecture en boucle`() = runTest {
        val mem = Mem()
        val tourne = Elm { c -> if (c == "010C") "41 0C 0D 48" else "OK" }
        assertEquals(850.0, MoteurElm(tourne, journal, mem, Reglages(mem), Heure()).regime()!!, 0.0)
        assertEquals(listOf("010C"), tourne.recues)
        // Le calculateur ne le donne pas : inconnu
        assertNull(MoteurElm(Elm { "NO DATA" }, journal, mem, Reglages(mem), Heure()).regime())
    }

    @Test fun `with nothing to read, the reading fails instead of spinning`() = runTest {
        val mem = Mem()
        val m = MoteurElm(elm(), journal, mem, Reglages(mem), Heure())
        assertTrue(runCatching { m.mesures().first() }.exceptionOrNull() is IOException)
        assertNull(m.cycleMs())
        ChoixMesures.gardeConnues(mem, setOf(0x0C))
        mem.ecrit(ChoixMesures.CLE_RAPIDES, "C")
        val liaison = Elm { c -> if (c == "010C") "41 0C 0D 48" else "OK" }
        val lu = MoteurElm(liaison, journal, mem, Reglages(mem), Heure()).mesures().first()
        assertEquals(0x0C, lu.pid)
        assertEquals(850.0, lu.valeur, 0.0)
    }

    private fun trajet(active: Boolean) = Trajet(
        id = 1_765_000_000_000, active = active, startMs = 1_765_000_000_000, endMs = 1_765_000_600_000, distanceKm = 12.0, drivingSeconds = 500.0,
        idleSeconds = 100.0, maxSpeedKmh = 90.0, maxRpm = 3000.0, maxCoolantC = 88.0, fuelLitres = 1.0, harshAccelerations = 0, harshBrakings = 0,
        overRevs = 0, coldOverRevs = 0, crankVoltage = null, zeroTo100Seconds = null, eightyTo120Seconds = null, fuelRateLh = null, fuelL100 = null,
    )
}

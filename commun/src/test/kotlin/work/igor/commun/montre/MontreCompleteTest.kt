package work.igor.commun.montre

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.connect.contrat.Accuser
import work.igor.connect.contrat.Diagnostic
import work.igor.connect.contrat.Disponible
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.FichierMontre
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.VersConnect
import work.igor.connect.contrat.Wire

/** La montre complète, côté application : fichiers bruts, état vers le site, diagnostic, alerte « injoignable ». */
class MontreCompleteTest {
    private var heure = 1_765_000_000_000
    private val ordres = mutableListOf<VersConnect>()
    private val recus = mutableListOf<RecuMontre>()
    private val file = FileMontre(FauxRangement(), { heure })
    private val r = Recolte({ ordres += it }, file, { heure }) { recus += it }
    private val rangement = FauxRangement()
    private val fileDurable = FileMontre(rangement, { heure })
    private val recolteDurable = Recolte({ ordres += it }, fileDurable, { heure }) { recus += it }

    // ---------- Le fichier brut, de bout en bout ----------

    @Test fun `un brut est lu, range, envoye en PUT brut avec son type, puis accuse`() = runTest {
        val octets = fit(ByteArray(300) { it.toByte() })
        recolteDurable.message(Disponible("b-44-1-1796003600", Sorte.Brut, 300, 44))
        assertEquals(listOf<VersConnect>(Lire("b-44-1-1796003600")), ordres)
        recolteDurable.fichier(Fichier("b-44-1-1796003600", Sorte.Brut, 44), octets)
        assertEquals(listOf<RecuMontre>(RecuMontre.UnBrut("b-44-1-1796003600", 44)), recus)
        assertTrue(fileDurable.contient("b-44-1-1796003600"))
        // La file survit à un redémarrage (l'en-tête relu garde le chemin et sa requête).
        val porte = FaussePorte()
        FileMontre(rangement, { heure }).envoie(ClientMontre(porte)::envoie, recolteDurable::accuse)
        val (methode, chemin, corps) = porte.appels.single()
        assertEquals("PUT", methode)
        assertEquals("/site/app/montre/brut/b-44-1-1796003600?type=44", chemin)
        assertArrayEquals(octets, corps)
        assertEquals(listOf(Lire("b-44-1-1796003600"), Accuser("b-44-1-1796003600")), ordres)
    }

    @Test fun `un brut refuse par le site est mis de cote et accuse`() = runTest {
        recolteDurable.fichier(Fichier("b-68-2-1796003600", Sorte.Brut, 68), fit(ByteArray(20)))
        fileDurable.envoie(ClientMontre(FaussePorte(Answer(413, """{"ok":false,"error":"too large"}""")))::envoie, recolteDurable::accuse)
        assertEquals(listOf<VersConnect>(Accuser("b-68-2-1796003600")), ordres)
        assertTrue(fileDurable.misDeCote("b-68-2-1796003600"))
    }

    @Test fun `un brut sans type, au type impossible, a l identifiant douteux ou trop gros n est ni range ni accuse`() {
        r.fichier(Fichier("b-1", Sorte.Brut), byteArrayOf(1))
        r.fichier(Fichier("b-2", Sorte.Brut, 300), byteArrayOf(1))
        r.fichier(Fichier("B/3", Sorte.Brut, 44), byteArrayOf(1))
        r.fichier(Fichier("b-4", Sorte.Brut, 44), ByteArray(ElementsMontre.BRUT_MAX + 1))
        assertEquals(0, file.etat().enAttente)
        assertTrue(recus.isEmpty())
        assertTrue(ordres.isEmpty())
    }

    @Test fun `l element brut`() {
        val o = fit(ByteArray(14))
        val (e, corps) = ElementsMontre.brut("b-44-1", 44, o)!!
        assertEquals(ElementMontre("b-44-1", Sorte.Brut, "PUT", "/site/app/montre/brut/b-44-1?type=44"), e)
        assertArrayEquals(o, corps)
        assertNull(ElementsMontre.brut("b-44-1", null, o))
        assertNull(ElementsMontre.brut("b-44-1", -1, o))
    }

    @Test fun `un brut sans en-tete FIT ne part pas`() {
        assertNull(ElementsMontre.brut("b-245-1", 245, "Rapport d'erreur inventé, en texte".toByteArray()))
        assertNull(ElementsMontre.brut("b-44-1", 44, byteArrayOf(5)))
        assertNull(ElementsMontre.brut("b-44-1", 44, fit(ByteArray(14)).copyOf(13))) // en-tête coupé
        assertNull(ElementsMontre.brut("b-44-1", 44, ByteArray(14)))
    }

    /** Des octets avec « .FIT » aux octets 8 à 11 (l'en-tête d'un fichier FIT), le reste inventé. */
    private fun fit(o: ByteArray): ByteArray = o.also {
        it[0] = 14
        ".FIT".toByteArray(Charsets.US_ASCII).copyInto(it, 8)
    }

    // ---------- L'état de la montre vers le site ----------

    @Test fun `l etat part en POST etat, avec seulement ses cinq champs`() = runTest {
        val porte = FaussePorte()
        val e = EtatSiteMontre(batterie = 64, enCharge = true, derniereSynchro = 1_796_000_000_000, micrologiciel = "15.20", nom = "Instinct 2")
        ClientMontre(porte).etat(e)
        val (methode, chemin, corps) = porte.appels.single()
        assertEquals("POST", methode)
        assertEquals("/site/app/montre/etat", chemin)
        val o = Json.parseToJsonElement(String(corps!!)) as JsonObject
        assertEquals(setOf("batterie", "enCharge", "derniereSynchro", "micrologiciel", "nom"), o.keys)
        assertEquals(JsonPrimitive(64), o["batterie"])
        assertEquals(JsonPrimitive(true), o["enCharge"])
        assertEquals(JsonPrimitive("15.20"), o["micrologiciel"])
        // Un champ inconnu n'est pas envoyé.
        assertEquals(setOf("nom"), (Json.parseToJsonElement(EtatSiteMontre(nom = "X").json()) as JsonObject).keys)
    }

    @Test fun `l etat part quand il change, au plus une fois toutes les 15 min`() = runTest {
        val envoyes = mutableListOf<EtatSiteMontre>()
        val envoi = EnvoiEtatMontre({ heure })
        val a = EtatSiteMontre(batterie = 64, nom = "Instinct 2")
        assertTrue(envoi.envoie(a) { envoyes += it })
        assertFalse(envoi.envoie(a) { envoyes += it }) // pareil
        heure += 5 * 60_000
        val b = a.copy(batterie = 63)
        assertFalse(envoi.envoie(b) { envoyes += it }) // changé, mais trop tôt
        heure += 10 * 60_000
        assertTrue(envoi.envoie(b) { envoyes += it })
        heure += 60 * 60_000
        assertFalse(envoi.envoie(b) { envoyes += it }) // pas changé
        assertFalse(envoi.envoie(EtatSiteMontre()) { envoyes += it }) // vide : rien à dire
        assertEquals(listOf(a, b), envoyes)
    }

    @Test fun `un envoi d etat echoue est retente au plus tot 15 min apres`() = runTest {
        val envoi = EnvoiEtatMontre({ heure })
        val a = EtatSiteMontre(batterie = 50)
        assertFalse(envoi.envoie(a) { throw IllegalStateException("hors ligne") })
        heure += 14 * 60_000
        var fait = false
        assertFalse(envoi.envoie(a) { fait = true })
        heure += 60_000
        assertTrue(envoi.envoie(a) { fait = true })
        assertTrue(fait)
    }

    // ---------- Le diagnostic ----------

    private val diagnostic = Diagnostic(
        protocole = 2,
        capacites = listOf("CONNECTIQ_HTTP", "GNCS", "SYNC"),
        fichiers = listOf(FichierMontre(128, 4, 12_345), FichierMontre(128, 44, 321, archive = true), FichierMontre(255, 245, 10)),
        agps = listOf("/agps/donnees.ept"),
    )

    @Test fun `le diagnostic passe le contrat aller et retour`() {
        val texte = Wire.encode(diagnostic)
        assertTrue(texte.contains("\"type\":\"diagnostic\""))
        assertEquals(diagnostic, Wire.decodeDeConnect(texte))
    }

    @Test fun `le texte a copier dit tout ce que la montre annonce, et rien d autre`() {
        val t = TexteDiagnostic.texte(diagnostic, micrologiciel = "15.20")
        assertFalse("le nom de la montre ne se copie pas", t.contains("Montre :"))
        listOf("Protocole : V2", "Micrologiciel : 15.20", "CONNECTIQ_HTTP, GNCS, SYNC", "128/4 (activité) : 12 345 octets",
            "128/44 (METRICS) : 321 octets, archivé", "255/245 : 10 octets", "/agps/donnees.ept", "Messages FIT inconnus : aucun",
        ).forEach { assertTrue("« $it » absent de :\n$t", t.contains(it)) }
    }

    @Test fun `un diagnostic demesure ou bizarre est borne avant d etre montre`() {
        val d = Diagnostic(
            protocole = 9,
            capacites = List(800) { "C$it" } + "A\u0007\nB",
            agps = listOf("/" + "x".repeat(1_000)),
        )
        val b = TexteDiagnostic.borne(d)
        assertNull(b.protocole)
        assertEquals(Diagnostic.MAX, b.capacites.size)
        assertTrue(b.agps.single().length <= TexteDiagnostic.TEXTE_MAX)
        assertFalse(TexteDiagnostic.borne(Diagnostic(capacites = listOf("A\u0007\nB"))).capacites.single().contains("\n"))
    }

    @Test fun `un diagnostic demesure, une fois borne, tient en peu de place pour etre garde`() {
        val long = "x".repeat(5_000)
        val d = Diagnostic(
            capacites = List(1_000) { long },
            fichiers = List(5_000) { FichierMontre(128, it, 1L) },
            inconnus = List(5_000) { it },
            agps = List(1_000) { "/$long" },
        )
        val b = TexteDiagnostic.borne(d)
        assertTrue(Wire.encode(b).length < 300_000)
        assertEquals(b, TexteDiagnostic.borne(b)) // borner deux fois ne change rien (relu au démarrage)
    }

    // ---------- L'alerte « montre injoignable », par une minuterie ----------

    @Test fun `la phrase de l alerte`() {
        assertEquals("La montre ne répond plus depuis 2 h (Bluetooth coupé, mode furtif ou trop loin).", VeilleInjoignable.TEXTE)
    }

    @Test fun `la minuterie alerte une fois par absence, sans attendre un nouvel etat`() = runTest {
        val debut = currentTime
        var connectee = false
        var derniere: Long? = debut
        var vue: Long? = null
        val alertes = mutableListOf<Long>()
        val veille = VeilleInjoignable(
            horloge = { currentTime },
            etat = { connectee to derniere },
            actif = { true },
            vue = { vue },
            noter = { vue = it },
            alerter = { alertes += it },
        )
        val tache = launch { veille.tourne() }
        advanceTimeBy(2 * 3_600_000L - 60_000); runCurrent()
        assertTrue(alertes.isEmpty())
        advanceTimeBy(VeilleInjoignable.PERIODE_MS + 120_000); runCurrent()
        assertEquals(listOf(debut), alertes) // aucune réception d'Etat : la minuterie seule
        advanceTimeBy(3 * 3_600_000L); runCurrent()
        assertEquals(1, alertes.size) // une fois par absence
        // La montre revient, se synchronise, puis repart : une nouvelle absence, une nouvelle alerte.
        connectee = true; derniere = currentTime
        advanceTimeBy(VeilleInjoignable.PERIODE_MS); runCurrent()
        connectee = false
        advanceTimeBy(2 * 3_600_000L + VeilleInjoignable.PERIODE_MS); runCurrent()
        assertEquals(2, alertes.size)
        tache.cancel()
    }

    @Test fun `eteinte, connectee ou jamais synchronisee, la minuterie ne dit rien`() = runTest {
        val alertes = mutableListOf<Long>()
        for ((actif, etat) in listOf<Pair<Boolean, Pair<Boolean, Long?>>>(false to (false to 0L), true to (true to 0L), true to (false to null))) {
            val v = VeilleInjoignable({ currentTime + 10 * 3_600_000L }, { etat }, { actif }, { null }, { }, { alertes += it })
            v.verifie()
        }
        assertTrue(alertes.isEmpty())
    }

    @Test fun `la minuterie tourne toujours apres une erreur`() = runTest {
        var n = 0
        val v = VeilleInjoignable({ currentTime }, { n++; error("essai") }, { true }, { null }, { }, { })
        val tache = launch { v.tourne() }
        advanceTimeBy(3 * VeilleInjoignable.PERIODE_MS); runCurrent()
        assertTrue(n >= 3)
        tache.cancel()
        delay(1)
    }
}

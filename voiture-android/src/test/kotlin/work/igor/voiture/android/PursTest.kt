package work.igor.voiture.android

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.Masque
import work.igor.voiture.android.bluetooth.Adaptateurs
import work.igor.voiture.android.bluetooth.Liaisons
import work.igor.voiture.android.bluetooth.RechercheAdaptateurs
import work.igor.voiture.android.bluetooth.Tampon
import java.io.File
import java.io.IOException

/** Tout ce qui se décide sans Android : attentes, démarrages, niveaux d'API, réglages, journal, tampon de liaison. */
@OptIn(ExperimentalCoroutinesApi::class)
class PursTest {
    // ── Les attentes ────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `reconnection waits 5, 10, 30, 60 seconds and stays there`() {
        assertEquals(listOf(5_000L, 10_000L, 30_000L, 60_000L, 60_000L, 60_000L), (0..5).map(Attente::reconnexion))
        assertEquals(5_000L, Attente.reconnexion(-1))
    }

    @Test fun `un adaptateur injoignable est rappele de pres, sans fin`() {
        assertEquals(listOf(3_000L, 5_000L, 10_000L, 15_000L, 15_000L, 15_000L), (0..5).map(Attente::bluetooth))
    }

    @Test fun `le Bluetooth est relance apres 45 secondes d'echecs, au plus toutes les 5 minutes et trois fois`() {
        val r = RegleSecours()
        val vrais = (0..2_000).filter { r.echoue(it * 1_000L) }
        assertEquals(listOf(45, 345, 645), vrais)
        r.rejoint()
        val encore = (2_001..2_100).filter { r.echoue(it * 1_000L) }
        assertEquals(listOf(2_046), encore)
    }

    @Test fun `quand Android n'est pas sur du type, l'autre sorte de liaison est essayee une fois sur trois`() {
        assertEquals(listOf(false, false, true, false, false, true), (0..5).map { Liaisons.bleEssai(Lien.AUTO, typeBle = false, typeSur = false, echecs = it) })
        assertFalse((0..5).any { Liaisons.bleEssai(Lien.AUTO, typeBle = false, typeSur = true, echecs = it) })
        assertTrue((0..5).all { Liaisons.bleEssai(Lien.BLE, typeBle = false, typeSur = false, echecs = it) })
    }

    @Test fun `engine off - every 20 seconds for ten minutes, then every two minutes`() {
        assertEquals(20_000L, Attente.moteur(0))
        assertEquals(20_000L, Attente.moteur(599_999))
        assertEquals(120_000L, Attente.moteur(600_000))
        assertEquals(13.3, Attente.TENSION_MOTEUR, 0.0)
    }

    @Test fun `the queue waits from 5 seconds to 5 minutes`() {
        assertEquals(300_000L, Attente.file(0))
        assertEquals(listOf(5_000L, 10_000L, 20_000L, 40_000L, 80_000L, 160_000L, 300_000L), (1..7).map(Attente::file))
        assertEquals(300_000L, Attente.file(500))
    }

    // ── Les démarrages ──────────────────────────────────────────────────────────────────────────────────────────────

    private fun decide(c: Cause, autoradio: Boolean = true, auto: Boolean = true, arrete: Boolean = false, marche: Boolean = false) =
        Demarrage.decide(c, autoradio, auto, arrete, marche)

    @Test fun `nothing starts when the role is not the car radio`() {
        for (c in Cause.entries) assertTrue(c.name, decide(c, autoradio = false) is Decision.Rien)
        assertFalse(Demarrage.filet(autoradio = false))
        assertTrue(Demarrage.filet(autoradio = true))
        // Coupé dans les réglages : il n'est plus posé, même sur l'autoradio
        assertFalse(Demarrage.filet(autoradio = true, voulu = false))
        assertFalse(Demarrage.filet(autoradio = false, voulu = true))
    }

    @Test fun `every cause starts the car radio, once`() {
        for (c in Cause.entries) {
            assertTrue(c.name, decide(c) is Decision.Demarre)
            assertTrue(c.name, decide(c, marche = true) is Decision.Rien)
        }
    }

    @Test fun `stopped by the user - boots, the safety net and the GPS leave it alone`() {
        for (c in listOf(Cause.Demarrage, Cause.DemarrageVerrouille, Cause.DemarrageRapide, Cause.MiseAJour, Cause.Filet, Cause.GpsUsb)) {
            assertTrue(c.name, decide(c, arrete = true) is Decision.Rien)
        }
        // Une demande explicite (l'écran, la commande d'une autre application) lève l'arrêt
        assertEquals(Decision.Demarre(leveArret = true), decide(Cause.Ecran, arrete = true))
        assertEquals(Decision.Demarre(leveArret = true), decide(Cause.Ordre, arrete = true))
    }

    @Test fun `automatic start off - only explicit requests and the GPS start it`() {
        for (c in listOf(Cause.Demarrage, Cause.DemarrageVerrouille, Cause.DemarrageRapide, Cause.MiseAJour, Cause.Filet)) {
            assertTrue(c.name, decide(c, auto = false) is Decision.Rien)
        }
        for (c in listOf(Cause.Ecran, Cause.Ordre, Cause.GpsUsb)) assertTrue(c.name, decide(c, auto = false) is Decision.Demarre)
    }

    @Test fun `an outside intent knows start, stop and the USB GPS, nothing else`() {
        assertEquals(Demarrage.Demande.Demarrer(Cause.Ordre), Demarrage.demande("work.igor.action.DEMARRER"))
        assertEquals(Demarrage.Demande.Arreter, Demarrage.demande("work.igor.action.ARRETER"))
        assertEquals(Demarrage.Demande.Demarrer(Cause.GpsUsb), Demarrage.demande("android.hardware.usb.action.USB_DEVICE_ATTACHED"))
        for (a in listOf(null, "", "work.igor.action.EFFACER", "android.intent.action.VIEW", "work.igor.action.demarrer")) {
            assertEquals(Demarrage.Demande.Inconnue, Demarrage.demande(a))
        }
    }

    @Test fun `the boot broadcasts of the manifest are all understood`() {
        val manifeste = File("src/main/AndroidManifest.xml").readText()
        val bloc = manifeste.substringAfter(".DemarrageReceiver").substringBefore("</receiver>")
        val actions = Regex("<action android:name=\"([^\"]+)\"").findAll(bloc).map { it.groupValues[1] }.toList()
        assertEquals(5, actions.size)
        for (a in actions) assertTrue(a, Demarrage.annonce(a) != null)
        assertNull(Demarrage.annonce("work.igor.action.DEMARRER"))
        assertEquals(Cause.DemarrageVerrouille, Demarrage.annonce("android.intent.action.LOCKED_BOOT_COMPLETED"))
    }

    // ── Les niveaux d'API : un faux « Android 13 » est un Android 10 ou 11 ────────────────────────────────────────────

    @Test fun `API 33 calls are made on 33 and above only`() {
        for (sdk in listOf(26, 29, 30, 31, 32)) {
            assertFalse("$sdk", Niveaux.ecritureBleAvecOctets(sdk))
            assertFalse("$sdk", Niveaux.extraType(sdk))
            assertFalse("$sdk", Niveaux.recepteurDeclare(sdk))
        }
        for (sdk in listOf(33, 34, 36)) {
            assertTrue("$sdk", Niveaux.ecritureBleAvecOctets(sdk))
            assertTrue("$sdk", Niveaux.extraType(sdk))
            assertTrue("$sdk", Niveaux.recepteurDeclare(sdk))
        }
    }

    @Test fun `API 31 permissions are asked on 31 and above only`() {
        for (sdk in listOf(26, 29, 30)) assertTrue("$sdk", Niveaux.permissionsBluetooth(sdk).isEmpty())
        for (sdk in listOf(31, 33, 36)) {
            assertEquals("$sdk", listOf("android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH_SCAN"), Niveaux.permissionsBluetooth(sdk))
        }
        assertFalse(Niveaux.serviceType(28))
        assertTrue(Niveaux.serviceType(29))
    }

    // ── Les réglages ────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `settings - the defaults, then what was written`() {
        val m = FausseMemoire()
        val r = Reglages(m)
        assertFalse(r.autoradio)
        assertTrue(r.demarrageAuto)
        assertFalse(r.moteurAllumeSeulement)
        assertFalse(r.gpsUsb)
        assertEquals("Voiture", r.nomVoiture)
        assertNull(r.adaptateur)
        assertNull(r.protocole)
        r.autoradio = true; r.demarrageAuto = false; r.moteurAllumeSeulement = true; r.gpsUsb = true
        r.nomVoiture = "  Une voiture d'essai au nom vraiment beaucoup trop long  "
        r.adaptateur = Adaptateur("00:11:22:33:44:55", "OBDII", ble = true, lien = Lien.BLE)
        val relu = Reglages(m)
        assertTrue(relu.autoradio && !relu.demarrageAuto && relu.moteurAllumeSeulement && relu.gpsUsb)
        assertEquals(40, relu.nomVoiture.length)
        assertEquals(Adaptateur("00:11:22:33:44:55", "OBDII", ble = true, lien = Lien.BLE), relu.adaptateur)
        relu.adaptateur = null
        assertNull(Reglages(m).adaptateur)
        assertFalse(m.cles.keys.any { it.startsWith("adaptateur.") })
    }

    @Test fun `the keys of the other lots pass through untouched`() {
        val m = FausseMemoire()
        val r = Reglages(m)
        for (cle in listOf("obd.mesures", "obd.rapides", "obd.lentes", "obd.mode22", "trajet.enCours")) {
            r.memoire.ecrit(cle, "0C,0D")
            assertEquals("0C,0D", r.memoire.lit(cle))
        }
        val miennes = listOf(Reglages.AUTORADIO, Reglages.DEMARRAGE, Reglages.MOTEUR, Reglages.GPS_USB, Reglages.NOM, Reglages.PROTOCOLE,
            Reglages.DERNIER_PROTOCOLE, Reglages.ADRESSE, Reglages.NOM_ADAPTATEUR, Reglages.LIEN, Reglages.DEFAUTS)
        assertEquals(miennes.size, miennes.toSet().size)
        assertTrue(miennes.none { it in setOf("obd.mesures", "obd.rapides", "obd.lentes", "obd.mode22", "trajet.enCours") || it.startsWith("file.") })
    }

    @Test fun `an adapter looks like an OBD one by its name`() {
        assertTrue(Adaptateur("x", "Vgate iCar Pro", ble = false).ressembleObd)
        assertTrue(Adaptateur("x", "OBDII", ble = false).ressembleObd)
        assertFalse(Adaptateur("x", "Casque", ble = false).ressembleObd)
        assertFalse(Adaptateur("x", null, ble = false).ressembleObd)
    }

    // ── Le journal ──────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `the journal keeps 500 lines`() {
        val j = JournalBorne(FausseHorloge { 0 })
        repeat(620) { j.note("ligne $it") }
        assertEquals(500, j.lignes.value.size)
        assertTrue(j.lignes.value.first().endsWith("ligne 120"))
        assertTrue(j.lignes.value.last().endsWith("ligne 619"))
        j.vide()
        assertTrue(j.lignes.value.isEmpty())
    }

    @Test fun `no whole address in the journal`() {
        assertEquals("Connexion à …:EE:FF ratée", Masque.nettoie("Connexion à aa:bb:cc:dd:ee:ff ratée"))
        assertEquals("…:44:55", Masque.nettoie("00-11-22-33-44-55"))
        assertEquals("appel de (adresse) refusé", Masque.nettoie("appel de https://exemple.invalid/chemin?cle=valeur refusé"))
        assertEquals("hôte (adresse) injoignable", Masque.nettoie("hôte 192.0.2.7 injoignable"))
        assertEquals("41 0C 0B B8⏎>", Masque.nettoie("41 0C 0B B8\r>"))
        assertEquals("14,1 V à 12:30:05", Masque.nettoie("14,1 V à 12:30:05"))
        // Un nom d'hôte nu (sans « https:// ») : masqué aussi ; un nombre décimal ou une version, non.
        assertEquals("Unable to resolve host (adresse) : no address", Masque.nettoie("Unable to resolve host igor.maison.example : no address"))
        assertEquals("connexion à (adresse) refusée", Masque.nettoie("connexion à site-igor.example.org refusée"))
        assertEquals("14.1 V · ELM327 v2.3", Masque.nettoie("14.1 V · ELM327 v2.3"))
        assertEquals(Masque.LONGUEUR, Masque.nettoie("x".repeat(2_000)).length)
    }

    // ── Le tampon de la liaison ─────────────────────────────────────────────────────────────────────────────────────

    @Test fun `the buffer gives what arrived, nothing after the delay, and returns at once with no delay`() = runTest {
        val t = Tampon()
        assertEquals(0, t.prend(0).size)
        assertEquals(0L, currentTime)
        assertEquals(0, t.prend(200).size)
        assertEquals(200L, currentTime)
        t.depose("41 0C".toByteArray()); t.depose(" 0B B8\r>".toByteArray())
        assertArrayEquals("41 0C 0B B8\r>".toByteArray(), t.prend(0))
        val lecture = async { t.prend(1_000) }
        advanceTimeBy(300)
        t.depose(">".toByteArray())
        assertArrayEquals(">".toByteArray(), lecture.await())
        assertEquals(500L, currentTime)
        t.depose("retard".toByteArray())
        t.vide()
        assertEquals(0, t.prend(0).size)
    }

    @Test fun `a broken link gives its last bytes, then an error`() = runTest {
        val t = Tampon()
        t.depose("OK".toByteArray())
        t.casse(IOException("Liaison Bluetooth fermée"))
        assertArrayEquals("OK".toByteArray(), t.prend(100))
        var erreur: IOException? = null
        try { t.prend(100) } catch (e: IOException) { erreur = e }
        assertEquals("Liaison Bluetooth fermée", erreur?.message)
        assertThrows(IOException::class.java) { kotlinx.coroutines.runBlocking { t.prend(0) } }
    }

    // ── Le Bluetooth, sans Bluetooth ────────────────────────────────────────────────────────────────────────────────

    @Test fun `classic or BLE - the choice made with the adapter wins over what Android knows`() {
        assertTrue(Liaisons.ble(Lien.BLE, typeBle = false))
        assertFalse(Liaisons.ble(Lien.CLASSIQUE, typeBle = true))
        assertTrue(Liaisons.ble(Lien.AUTO, typeBle = true))
        assertFalse(Liaisons.ble(Lien.AUTO, typeBle = false))
    }

    @Test fun `what the adapter answered, in a sentence`() {
        assertEquals("Adaptateur trouvé : ELM327 v2.3.", Adaptateurs.phrase("ATI\r\rELM327 v2.3\r\r>"))
        assertEquals("L'adaptateur est joint, mais il ne répond pas.", Adaptateurs.phrase(""))
        assertTrue(Adaptateurs.phrase("BONJOUR\r>").contains("pas un ELM327"))
    }

    @Test fun `a device seen again keeps its name and its pairing`() {
        val a = Adaptateur("00:11:22:33:44:55", "OBDII", ble = false, associe = true)
        val liste = RechercheAdaptateurs.fusionne(listOf(a), Adaptateur("00:11:22:33:44:55", null, ble = false, associe = false))
        assertEquals(listOf(a), liste)
        assertEquals(2, RechercheAdaptateurs.fusionne(liste, Adaptateur("00:11:22:33:44:66", "ELM327", ble = true)).size)
    }

    // ── Le module ───────────────────────────────────────────────────────────────────────────────────────────────────

    @Test fun `nothing here knows the old ways out`() {
        val interdits = listOf("mq" + "tt", "web" + "hook", "Bea" + "rer", "home" + "assistant", "androidx.")
        File("src/main").walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") && !it.path.contains("/gps/") }.forEach { f ->
            // Le nom de l'ancienne application n'est là que pour la reconnaître et proposer de la retirer
            val texte = f.readText().lowercase().replace("com.frodrigues.obdmq" + "tt", "")
            for (mot in interdits) assertFalse("${f.name} : $mot", texte.contains(mot.lowercase()))
        }
        assertFalse(File("src/main/kotlin/work/igor/voiture/android/Provisoire.kt").exists())
    }

    @Test fun `every component of the manifest has its class`() {
        val manifeste = File("src/main/AndroidManifest.xml").readText()
        val noms = Regex("android:name=\"\\.([A-Za-z]+)\"").findAll(manifeste).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("ServiceVoiture", "AutoStartJobService", "DemarrageReceiver", "OrdreReceiver", "OrdreActivity"), noms)
        for (n in noms) Class.forName("work.igor.voiture.android.$n")
    }
}

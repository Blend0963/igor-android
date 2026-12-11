package work.igor.telephone.montre

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.connect.contrat.Canal
import work.igor.connect.contrat.DeConnect
import work.igor.connect.contrat.Direct
import work.igor.connect.contrat.EnvoyerParcours
import work.igor.connect.contrat.EtapeParcours
import work.igor.connect.contrat.ParcoursEtat
import work.igor.connect.contrat.Etat
import work.igor.connect.contrat.Fichier
import work.igor.connect.contrat.Lire
import work.igor.connect.contrat.Pouls
import work.igor.connect.contrat.Reglages
import work.igor.connect.contrat.Sorte
import work.igor.connect.contrat.Synchroniser
import work.igor.connect.contrat.Wire

/** Un faux service de Connect, côté JVM : il note ce qu'Igor lui envoie et parle quand l'essai le dit. */
private class FauxCanal(var present: Boolean = true) : CanalConnect {
    var recepteur: RecepteurConnect? = null
    var liaisons = 0
    val recus = mutableListOf<String>()
    val fichiersEnvoyes = mutableListOf<Pair<String, ByteArray>>()
    var delie = false
    override var cause: String? = null
    override fun lie(recepteur: RecepteurConnect): Boolean {
        if (!present) { cause = "le service d'Igor Connect est introuvable"; return false }
        cause = null; liaisons++; this.recepteur = recepteur; return true
    }
    override fun envoie(json: String): Boolean { recus += json; return true }
    override fun envoieFichier(entete: String, octets: ByteArray): Boolean { fichiersEnvoyes += entete to octets; return true }
    override fun delie() { delie = true; recepteur = null }
}

class LienConnectTest {
    private val messages = mutableListOf<DeConnect>()
    private val fichiers = mutableListOf<Pair<Fichier, ByteArray?>>()
    private val canal = FauxCanal()
    private val lien = LienConnect(canal, { messages += it }, { f, o -> fichiers += f to o })

    @Test fun `avant la liaison, les ordres attendent, puis partent dans l'ordre`() {
        assertTrue(lien.ouvre())
        lien.envoie(Reglages(15)); lien.envoie(Synchroniser)
        assertTrue(canal.recus.isEmpty())
        canal.recepteur!!.connecte()
        assertTrue(lien.lie.value)
        assertEquals(listOf(Wire.encode(Reglages(15)), Wire.encode(Synchroniser)), canal.recus)
        lien.envoie(Lire("j1"))
        assertEquals(Wire.encode(Lire("j1")), canal.recus.last())
    }

    @Test fun `les messages de Connect sont lus, l'inconnu est ignore`() {
        lien.ouvre(); canal.recepteur!!.connecte()
        canal.recepteur!!.json(Wire.encode(Etat(connectee = true, batterie = 80)))
        canal.recepteur!!.json(Wire.encode(Pouls(1, 70)))
        canal.recepteur!!.json("""{"v":2,"type":"pouls","t":1,"bpm":60}""")
        canal.recepteur!!.json("n'importe quoi")
        assertEquals(listOf(Etat(connectee = true, batterie = 80), Pouls(1, 70)), messages)
    }

    @Test fun `un fichier arrive avec son en-tete, un en-tete illisible est jete`() {
        lien.ouvre(); canal.recepteur!!.connecte()
        canal.recepteur!!.fichier(Wire.encode(Fichier("j1", Sorte.Jour)), byteArrayOf(1))
        canal.recepteur!!.fichier("pas un en-tête", byteArrayOf(1))
        assertEquals(1, fichiers.size)
        assertEquals(Fichier("j1", Sorte.Jour), fichiers[0].first)
    }

    @Test fun `deconnecte, il attend de nouveau, puis rejoue`() {
        lien.ouvre(); canal.recepteur!!.connecte()
        canal.recepteur!!.deconnecte()
        assertFalse(lien.lie.value)
        lien.envoie(Direct(true))
        val avant = canal.recus.size
        canal.recepteur!!.connecte()
        assertEquals(avant + 1, canal.recus.size)
    }

    @Test fun `une liaison morte (Connect mis a jour) est refaite tout de suite, et les ordres attendent`() {
        assertTrue(lien.ouvre()); canal.recepteur!!.connecte()
        canal.recepteur!!.perdue()
        assertFalse(lien.lie.value)
        assertTrue(canal.delie)
        assertEquals(2, canal.liaisons)
        lien.envoie(Synchroniser)
        val avant = canal.recus.size
        canal.recepteur!!.connecte()
        assertTrue(lien.lie.value)
        assertEquals(avant + 1, canal.recus.size)
    }

    @Test fun `une liaison qui avait echoue est retentee a la prochaine ouverture`() {
        val c = FauxCanal(present = false)
        val l = LienConnect(c, {}, { _, _ -> })
        assertFalse(l.ouvre())
        c.present = true
        assertTrue(l.ouvre())
        assertEquals(1, c.liaisons)
        assertTrue(l.ouvre())
        assertEquals(1, c.liaisons) // déjà ouverte : pas de seconde liaison
    }

    @Test fun `la file d'attente est bornee, les plus anciens tombent`() {
        lien.ouvre()
        repeat(80) { lien.envoie(Lire("x$it")) }
        canal.recepteur!!.connecte()
        assertEquals(LienConnect.ATTENTE_MAX, canal.recus.size)
        assertEquals(Wire.encode(Lire("x79")), canal.recus.last())
    }

    @Test fun `sans Connect, rien ne se lie, et fermer delie`() {
        val absent = LienConnect(FauxCanal(present = false), {}, { _, _ -> })
        assertFalse(absent.ouvre())
        lien.ouvre(); lien.ferme()
        assertTrue(canal.delie)
        assertFalse(lien.lie.value)
    }

    @Test fun `le service n'est accepte que de Connect, signe de la meme cle, protege par la permission`() {
        val ok = LienRegles.SIGNATURE_PAREILLE
        assertTrue(LienRegles.serviceAcceptable(ok, Canal.PAQUET_CONNECT, Canal.PERMISSION))
        assertFalse(LienRegles.serviceAcceptable(-3, Canal.PAQUET_CONNECT, Canal.PERMISSION))
        assertFalse(LienRegles.serviceAcceptable(ok, "com.imposteur", Canal.PERMISSION))
        assertFalse(LienRegles.serviceAcceptable(ok, Canal.PAQUET_CONNECT, null))
        assertFalse(LienRegles.serviceAcceptable(ok, Canal.PAQUET_CONNECT, "android.permission.INTERNET"))
    }

    @Test fun `seul un message envoye par Connect est lu, jamais avant de connaitre Connect`() {
        assertTrue(LienRegles.expediteurAcceptable(uidConnect = 10123, sendingUid = 10123))
        assertFalse(LienRegles.expediteurAcceptable(uidConnect = 10123, sendingUid = 10456))
        assertFalse(LienRegles.expediteurAcceptable(uidConnect = 10123, sendingUid = -1))
        assertFalse(LienRegles.expediteurAcceptable(uidConnect = -1, sendingUid = 10123))
        assertFalse(LienRegles.expediteurAcceptable(uidConnect = -1, sendingUid = -1))
    }

    @Test fun `Connect n'est installee que signee de la meme cle qu'Igor`() {
        assertTrue(LienRegles.memeCle(LienRegles.SIGNATURE_PAREILLE))
        assertFalse(LienRegles.memeCle(-3)) // SIGNATURE_NO_MATCH
        assertFalse(LienRegles.memeCle(-4)) // SIGNATURE_UNKNOWN_PACKAGE
    }

    @Test fun `un parcours part en fichier avec son en-tete, seulement lie`() {
        val m = EnvoyerParcours("0f8fad5b-d9cb-469f-a165-70867728950e", "Lac", true, 2)
        val octets = ByteArray(24) { it.toByte() }
        lien.ouvre()
        assertFalse(lien.envoieParcours(m, octets)) // pas encore lié : pas de file d'attente pour un fichier
        canal.recepteur!!.connecte()
        assertTrue(lien.envoieParcours(m, octets))
        assertEquals(1, canal.fichiersEnvoyes.size)
        assertEquals(m, Wire.decodeVersConnect(canal.fichiersEnvoyes[0].first))
        assertTrue(octets.contentEquals(canal.fichiersEnvoyes[0].second))
        assertTrue(canal.recus.none { it.contains("parcours") })
    }

    @Test fun `seul l'etat du parcours en cours est garde`() {
        val suivi = SuiviParcours()
        val id = "0f8fad5b-d9cb-469f-a165-70867728950e"
        val autre = "1f8fad5b-d9cb-469f-a165-70867728950e"
        assertFalse(suivi.recu(ParcoursEtat(id, EtapeParcours.Envoi, 10)))
        suivi.commence(id)
        assertEquals(null, suivi.etat.value)
        assertTrue(suivi.recu(ParcoursEtat(id, EtapeParcours.Envoi, 10)))
        assertFalse(suivi.recu(ParcoursEtat(autre, EtapeParcours.Envoye, 100)))
        assertEquals(ParcoursEtat(id, EtapeParcours.Envoi, 10), suivi.etat.value)
        suivi.commence(autre)
        assertEquals(null, suivi.etat.value)
    }

    @Test fun `un fichier importe part par le tube seulement quand Connect est lie`() {
        val m = work.igor.connect.contrat.ImporterFit("0f8fad5b-d9cb-469f-a165-70867728950e", "gb-a", 4, 3)
        lien.ouvre()
        assertFalse(lien.envoieImport(m, byteArrayOf(1, 2, 3)))
        assertTrue(canal.fichiersEnvoyes.isEmpty())
        canal.recepteur!!.connecte()
        assertTrue(lien.envoieImport(m, byteArrayOf(1, 2, 3)))
        assertEquals(m, Wire.decodeVersConnect(canal.fichiersEnvoyes.single().first))
    }

    @Test fun `la raison d'un refus de liaison est dite`() {
        val ok = LienRegles.SIGNATURE_PAREILLE
        assertEquals(null, LienRegles.refus(true, ok, Canal.PAQUET_CONNECT, Canal.PERMISSION))
        assertEquals("le service d'Igor Connect est introuvable : mettez-la à jour", LienRegles.refus(false, ok, null, null))
        assertEquals("Igor Connect n'est pas signée de la même clé qu'Igor : installez les deux de la même version", LienRegles.refus(true, -3, Canal.PAQUET_CONNECT, Canal.PERMISSION))
        assertEquals("le service d'Igor Connect n'est pas protégé comme prévu", LienRegles.refus(true, ok, Canal.PAQUET_CONNECT, null))
        assertEquals("le service d'Igor Connect n'est pas protégé comme prévu", LienRegles.refus(true, ok, "com.imposteur", Canal.PERMISSION))
    }

    @Test fun `le lien garde la raison du dernier echec, et l'oublie une fois lie`() {
        val absent = FauxCanal(present = false)
        val l = LienConnect(absent, {}, { _, _ -> })
        assertFalse(l.ouvre())
        assertEquals("le service d'Igor Connect est introuvable", l.cause())
        absent.present = true
        assertTrue(l.ouvre())
        // Liaison demandée, mais Connect n'a pas encore répondu : le lien le dit.
        assertEquals(LienConnect.SANS_REPONSE, l.cause())
        absent.recepteur!!.connecte()
        assertEquals(null, l.cause())
    }

    @Test fun `le message de l'import dit la raison quand elle est connue`() {
        assertEquals("Igor Connect ne répond pas : ouvrez-le une fois, puis reprenez l'import.", ImportMontre.pasLie(null))
        assertEquals("Igor Connect ne répond pas (Android a refusé la liaison) : ouvrez-le une fois, puis reprenez l'import.", ImportMontre.pasLie("Android a refusé la liaison"))
    }
}

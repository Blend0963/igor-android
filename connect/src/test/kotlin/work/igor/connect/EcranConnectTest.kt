// Igor Connect (AGPL-3.0, voir LICENSE) : ce que dit l'écran « Essai » selon l'état de la montre (croquis 185).
package work.igor.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.compagnon.Bloc
import work.igor.compagnon.Genre

class EcranConnectTest {
    private val la = EtatConnect(igor = true, bluetoothPermis = true, bluetooth = true, appairee = true, connectee = true,
        nom = "Instinct 2", batterie = 68, synchro = Moment("14:05", "aujourd'hui"), exemptee = true)
    private fun tete(e: EtatConnect) = ecranConnect(e).first() as Bloc.Tete
    private fun gestes(e: EtatConnect) = ecranConnect(e).filterIsInstance<Bloc.Bouton>().map { it.geste }
    private fun ligne(e: EtatConnect, nom: String) = ecranConnect(e).filterIsInstance<Bloc.Etats>().first().lignes.first { it.nom == nom }

    @Test fun `connected - the watch's name, its figures, synchronise first`() {
        assertEquals("Instinct 2", tete(la).titre); assertEquals("Connectée", tete(la).etat); assertTrue(tete(la).bien)
        assertEquals(listOf("68", "14:05"), (ecranConnect(la)[1] as Bloc.Chiffres).chiffres.map { it.valeur })
        assertEquals(listOf(SYNCHRONISER, POULS, APPAIRER), gestes(la))
        assertEquals(Genre.Principal, ecranConnect(la).filterIsInstance<Bloc.Bouton>().first().genre)
    }

    @Test fun `first time - pairing is the only way forward`() {
        val e = la.copy(appairee = false, connectee = false, nom = null, batterie = null, synchro = null)
        assertEquals("Igor Connect", tete(e).titre); assertEquals("Aucune montre appairée", tete(e).etat)
        assertEquals(listOf(APPAIRER), gestes(e))
        assertTrue(ecranConnect(e).any { it is Bloc.Texte && "n'a pas Internet" in it.texte })
        assertTrue(ecranConnect(e).none { it is Bloc.Chiffres })
    }

    @Test fun `paired but away - amber, still offers to synchronise at its return`() {
        val e = la.copy(connectee = false, nom = null, batterie = null)
        assertEquals("Ma montre", tete(e).titre); assertEquals("Appairée, pas à portée", tete(e).etat); assertFalse(tete(e).bien)
        assertEquals(1, (ecranConnect(e)[1] as Bloc.Chiffres).chiffres.size)
        assertTrue(SYNCHRONISER in gestes(e))
    }

    @Test fun `live pulse - replaces the figures, says what it waits for`() {
        val e = la.copy(direct = true, bpm = 72)
        assertEquals(72, (ecranConnect(e)[1] as Bloc.Pouls).bpm)
        assertEquals("Arrêter le pouls", ecranConnect(e).filterIsInstance<Bloc.Bouton>().first().texte)
        assertFalse(SYNCHRONISER in gestes(e))
        fun attente(x: EtatConnect) = (ecranConnect(x)[1] as Bloc.Pouls)
        assertEquals("En attente de la montre…", attente(e.copy(bpm = null)).attente)
        assertTrue("V2" in attente(e.copy(bpm = null)).note)
        assertEquals("La montre n'est pas à portée", attente(e.copy(bpm = null, connectee = false)).attente)
    }

    @Test fun `battery saver, low watch battery, missing permission and Bluetooth off are amber`() {
        val e = la.copy(exemptee = false, batterie = 15)
        assertTrue(EXEMPTER in gestes(e)); assertFalse(ligne(e, "Économie de batterie").bien)
        assertFalse((ecranConnect(e)[1] as Bloc.Chiffres).chiffres[0].bien)
        assertEquals("Non accordé", ligne(la.copy(bluetoothPermis = false), "Bluetooth").valeur)
        assertEquals("Éteint", ligne(la.copy(bluetooth = false), "Bluetooth").valeur)
        assertEquals("Autre publication", ligne(la.copy(igor = false), "Igor").valeur)
    }

    @Test fun `exchanges and message`() {
        val e = la.copy(echanges = listOf("synchronisation terminée" to "14:05"), message = "Synchronisation demandée.")
        val l = ecranConnect(e).filterIsInstance<Bloc.Etats>()[1].lignes.single()
        assertEquals("Synchronisation terminée", l.nom); assertEquals("14:05", l.valeur)
        assertTrue(Bloc.Texte("Synchronisation demandée.", alerte = true) in ecranConnect(e))
    }
}

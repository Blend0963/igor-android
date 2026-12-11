package work.igor.telephone.voiture

import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.musique.EcouteMusique
import work.igor.commun.musique.ReponseMusique
import work.igor.voiture.ecrans.MusiqueVue
import work.igor.voiture.ecrans.parler.EtatParler

/** « C'est quoi cette chanson ? » sur l'autoradio (conception, § 4) : l'ordre des gestes, sans Android. */
class MusiqueAutoradioTest {
    private class Pieces(
        val extrait: Extrait? = Extrait(ByteArray(20_000), 5_000),
        val reponse: () -> ReponseMusique = { ReponseMusique(true, "C'est Le Phare, de Lune Rousse.") },
    ) : PiecesMusique {
        val gestes = mutableListOf<String>()
        val etats = mutableListOf<EtatParler>()
        var ecouteA = -1L
        var horloge: () -> Long = { 0 }
        override fun montre(e: EtatParler) { etats += e }
        override fun rend() { gestes += "aucun" }
        override suspend fun relance() { gestes += "relance" }
        override suspend fun ecoute(): Extrait? { gestes += "écoute"; ecouteA = horloge(); return extrait }
        override suspend fun envoie(audio: ByteArray): ReponseMusique { gestes += "envoi"; return reponse() }
        override suspend fun dit(phrase: String) { gestes += "parole:$phrase" }
    }

    @Test fun `metadonnees d'abord - la phrase sur place, rien n'ecoute ni ne part`() = runTest {
        val p = Pieces()
        MusiqueAutoradio(p).deroule(MusiqueVue("Deezer", "Le Phare (Remastered)", "Lune Rousse", joue = true))
        assertEquals(listOf("parole:C'est Le Phare, de Lune Rousse.", "aucun", "relance"), p.gestes)
        assertEquals(EtatParler.Repond("C'est Le Phare, de Lune Rousse."), p.etats.last())
    }

    @Test fun `sinon - aucun, relance, 1 s, ecoute sans focus, envoi, parole, aucun, relance`() = runTest {
        val p = Pieces()
        p.horloge = { currentTime }
        // La radio : le titre est le nom de la station, il ne compte pas.
        MusiqueAutoradio(p).deroule(MusiqueVue("Radio Lune", "Radio Lune", "Lune FM", joue = true))
        assertEquals(listOf("aucun", "relance", "écoute", "envoi", "parole:C'est Le Phare, de Lune Rousse.", "aucun", "relance"), p.gestes)
        // Une seconde de stabilisation entre la relance et l'écoute.
        assertEquals(MusiqueAutoradio.STABILISATION_MS, p.ecouteA)
        // Croquis 83 : le disque pendant l'écoute, puis « Je cherche le morceau… » avant l'envoi.
        assertEquals(EtatParler.Musique(), p.etats.first())
        assertEquals(EtatParler.Musique(cherche = true), p.etats[p.etats.size - 2])
        assertEquals(EtatParler.Repond("C'est Le Phare, de Lune Rousse."), p.etats.last())
    }

    @Test fun `reconnue avec un numero Deezer - le bouton s'affiche, et l'ecran reste le temps de le toucher`() = runTest {
        val p = Pieces(reponse = { ReponseMusique(true, "C'est Le Phare, de Lune Rousse.", "3135556") })
        val deezer = MusiqueAutoradio(p).deroule(null)
        assertEquals("3135556", deezer)
        assertEquals(EtatParler.Repond("C'est Le Phare, de Lune Rousse.", deezer = "3135556"), p.etats.last())
        assertTrue(MusiqueAutoradio.attenteFin(deezer) >= 8_000)
        // Sans numéro (sur place, ou pas chez Deezer) : l'écran se retire comme avant.
        assertEquals(null, MusiqueAutoradio(Pieces()).deroule(MusiqueVue("Deezer", "Le Phare", "Lune Rousse", joue = true)))
        assertEquals(null, MusiqueAutoradio(Pieces()).deroule(null))
        assertEquals(MusiqueAutoradio.FIN_MS, MusiqueAutoradio.attenteFin(null))
    }

    @Test fun `rangee dans Reconnues - la puce Enregistree, rien a toucher, sinon pas de puce`() = runTest {
        val p = Pieces(reponse = { ReponseMusique(true, "C'est Le Phare, de Lune Rousse.", reconnue = "0b6a3c1e-1f2d-4c3b-9a8e-7d6c5b4a3f21") })
        MusiqueAutoradio(p).deroule(null)
        assertEquals(EtatParler.Repond("C'est Le Phare, de Lune Rousse.", enregistree = true), p.etats.last())
        // Ce que l'autoradio savait déjà (sur place) n'est pas rangé par le site : pas de puce.
        val surPlace = Pieces()
        MusiqueAutoradio(surPlace).deroule(MusiqueVue("Deezer", "Le Phare", "Lune Rousse", joue = true))
        assertEquals(false, (surPlace.etats.last() as EtatParler.Repond).enregistree)
    }

    @Test fun `pas de musique entendue - rien ne part`() = runTest {
        val p = Pieces(extrait = Extrait(ByteArray(20_000), EcouteMusique.SEUIL_AUTORADIO - 1))
        MusiqueAutoradio(p).deroule(null)
        assertEquals(listOf("aucun", "relance", "écoute", "parole:${EcouteMusique.PAS_DE_MUSIQUE}", "aucun", "relance"), p.gestes)
        val vide = Pieces(extrait = Extrait(null, 9_000))
        MusiqueAutoradio(vide).deroule(null)
        assertTrue("envoi" !in vide.gestes)
    }

    @Test fun `pas de micro`() = runTest {
        val p = Pieces(extrait = null)
        MusiqueAutoradio(p).deroule(null)
        assertEquals(listOf("aucun", "relance", "écoute", "parole:${EcouteMusique.PAS_DE_MICRO}", "aucun", "relance"), p.gestes)
    }

    @Test fun `echec - la phrase dite, puis aucun et relance`() = runTest {
        val refus = Pieces(reponse = { ReponseMusique(false, "Le service de reconnaissance ne répond pas.") })
        MusiqueAutoradio(refus).deroule(null)
        assertEquals(listOf("aucun", "relance", "écoute", "envoi", "parole:Le service de reconnaissance ne répond pas.", "aucun", "relance"), refus.gestes)

        val panne = Pieces(reponse = { throw IllegalStateException("panne") })
        MusiqueAutoradio(panne).deroule(null)
        assertEquals(listOf("aucun", "relance", "écoute", "envoi", "parole:${MusiqueAutoradio.PANNE}", "aucun", "relance"), panne.gestes)
    }
}

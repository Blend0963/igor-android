package work.igor.telephone.musique

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.Answer
import work.igor.commun.Porte
import work.igor.voiture.ecrans.musique.EtatMusique
import work.igor.voiture.ecrans.musique.ListeMusique
import work.igor.voiture.ecrans.musique.Rayon
import work.igor.voiture.ecrans.musique.VueMusique
import work.igor.voiture.musique.ClientMusique
import work.igor.voiture.musique.ClientPartout

/** L'accueil de la musique : relu à chaque retour à l'écran, sans jamais se vider. */
@OptIn(ExperimentalCoroutinesApi::class)
class AccueilMusiqueTest {
    private class Site : Porte {
        val vu = mutableListOf<String>(); var ok = true; var nom = "Un"
        override suspend fun appel(method: String, path: String, body: ByteArray?): Answer {
            vu += path.substringAfter("/lecteur"); if (!ok) return Answer(502, "{}")
            fun x(t: String) = """{"uri":"library://$t/1","type":"$t","nom":"$nom"}"""
            val t = Regex("type=(\\w+)").find(path)?.groupValues?.get(1) ?: "radio"
            return Answer(200, """{"recents":true,"elements":[${x(t)}],"stations":[${x("radio")}],"selections":[]}""")
        }
    }
    private fun musique(s: Site) = ClientMusique { s }.let { c -> EtatMusique(VueMusique.Bibliotheque).let { e -> MusiqueTelephone(e, c, EtatPartout(ClientPartout { s }, c)) } }
    private suspend fun MusiqueTelephone.lit() = (accueil() + { etat.litRayon(client!!) }).map { it() }
    private fun EtatMusique.noms() = listOf(recents, favorites, (rayons[Rayon.Radios] as ListeMusique.Elements).elements, (rayons[Rayon.Podcasts] as ListeMusique.Elements).elements, (rayons[Rayon.Playlists] as ListeMusique.Elements).elements).map { it.single().nom }

    @Test fun `chaque retour relit tout, un echec garde ce qui est montre et le dit a reprendre`() = runTest {
        val s = Site(); val m = musique(s)
        assertTrue(m.lit().all { it }); assertEquals(List(5) { "Un" }, m.etat.noms())
        s.nom = "Deux"; assertTrue(m.lit().all { it }); assertEquals(List(5) { "Deux" }, m.etat.noms())
        s.ok = false; s.nom = "Trois"; assertTrue(m.lit().none { it }); assertEquals(List(5) { "Deux" }, m.etat.noms())
    }

    @Test fun `quitter l'ecran arrete, y revenir relit`() = runTest {
        val main = UnconfinedTestDispatcher(testScheduler); Dispatchers.setMain(main)
        try {
            val chez = object : LifecycleOwner { val r = LifecycleRegistry.createUnsafe(this); override val lifecycle: Lifecycle get() = r }
            var n = 0; val j = launch(main) { chez.r.relit(listOf { n++; true }) }; assertEquals(0, n)
            chez.r.currentState = Lifecycle.State.STARTED; assertEquals(1, n); chez.r.currentState = Lifecycle.State.CREATED; chez.r.currentState = Lifecycle.State.RESUMED; assertEquals(2, n)
            j.cancel()
        } finally { Dispatchers.resetMain() }
    }
}

package work.igor.voiture.musique

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.voiture.musique.GesteArrivee.Attend
import work.igor.voiture.musique.GesteArrivee.Prend
import work.igor.voiture.musique.GesteArrivee.Propose
import work.igor.voiture.musique.GesteArrivee.Retire

class PassageMusiqueTest {
    private val MIN = 60_000L
    private fun e(g: GenreEnceinte, etat: EtatLecture = EtatLecture.Arret, present: Boolean = true, nom: String = g.mot, position: Int? = null, duree: Int? = null) =
        EnceintePartout(g, nom, "media_player.${g.mot}", etat, false, present, if (etat == EtatLecture.Arret) null else "Nationale 12", dureeS = duree, positionS = position)
    private val tel = e(GenreEnceinte.Telephone, EtatLecture.Lecture, position = 92, duree = 187)
    private val auto = e(GenreEnceinte.Voiture)
    private fun vue(suite: SuiteMusique = SuiteMusique.Proposer, joue: EnceintePartout? = tel, voiture: EnceintePartout = auto, proposer: EnceintePartout? = joue) =
        VuePartout(listOfNotNull(joue.takeIf { it?.genre != GenreEnceinte.Voiture }, voiture), joue, proposer, suite)

    // ── Les mots et la position ──
    @Test fun `ou joue la musique`() {
        assertEquals("Sur le téléphone", ReglesPartout.ou(tel)); assertEquals("Séjour", ReglesPartout.ou(e(GenreEnceinte.Maison, nom = "Séjour")))
        assertEquals(95, ReglesPartout.position(tel, 3_400)); assertEquals(187, ReglesPartout.position(tel, 10 * MIN)); assertEquals(92, ReglesPartout.position(tel.copy(etat = EtatLecture.Pause), 9_000))
    }

    @Test fun `quatre cases, la piece qui joue pour la maison`() {
        val sejour = e(GenreEnceinte.Maison, nom = "Séjour"); val cuisine = e(GenreEnceinte.Maison, EtatLecture.Lecture, nom = "Cuisine")
        val v = VuePartout(listOf(sejour, cuisine, e(GenreEnceinte.Pc), auto, tel), cuisine, null)
        assertEquals(listOf("telephone", "voiture", "Cuisine", "pc"), ReglesPartout.quatre(v).map { it.nom })
        assertEquals(listOf("voiture", "Séjour"), ReglesPartout.quatre(VuePartout(listOf(sejour, auto), null, null)).map { it.nom })
    }

    @Test fun `un son qui repart de zero garde sa place dans le titre`() {
        assertEquals(92_000L, ReglesPartout.decalage(0, 93_000, 1_000))
        assertEquals(92_000L, ReglesPartout.decalage(92_000, 95_000, 6_000)) // le site a quelques secondes de retard
        assertEquals(0L, ReglesPartout.decalage(0, 3_000, 5_000))
        assertEquals(0L, ReglesPartout.decalage(92_000, 4_000, 4_000)) // le titre suivant
    }

    @Test fun `un lecteur renomme ne perd pas un appareil - seule la maison se designe par le sien`() {
        assertEquals(listOf("telephone", "voiture", "pc", "media_player.maison"), GenreEnceinte.entries.map { e(it).cle })
    }

    // ── L'enceinte du téléphone qui s'éteint seule ──
    @Test fun `elle s'eteint sans rien en main, ou apres une longue pause`() {
        val v = VeilleEnceinte(); v.reveille(0)
        assertFalse(v.eteint(page = true, enMain = false, joue = false, maintenant = 60 * MIN))
        assertFalse(v.eteint(false, false, false, 61 * MIN)); assertFalse(v.eteint(false, false, false, 65 * MIN)); assertTrue(v.eteint(false, false, false, 66 * MIN))
        v.reveille(70 * MIN); assertFalse(v.eteint(false, false, false, 74 * MIN)); assertTrue(v.eteint(false, false, false, 75 * MIN))
        v.reveille(80 * MIN); assertFalse(v.eteint(false, true, true, 80 * MIN)); assertFalse(v.eteint(false, true, true, 400 * MIN))
        assertFalse(v.eteint(false, true, false, 401 * MIN)); assertFalse(v.eteint(false, true, false, 430 * MIN)); assertTrue(v.eteint(false, true, false, 431 * MIN))
    }

    // ── L'autoradio en montant ──
    @Test fun `la carte, une fois par trajet`() {
        val a = ArriveeAutoradio()
        assertFalse(a.tic(false, 0)); assertTrue(a.tic(true, 1_000)); assertEquals(Attend, a.lu(vue(joue = null), 1_000)); assertEquals(Attend, a.lu(null, 1_500))
        assertTrue(a.tic(true, 5_000)); assertEquals(Propose(tel), a.lu(vue(), 5_000))
        assertTrue(a.tic(true, 9_000)); assertEquals(Propose(tel), a.lu(vue(), 9_000)); assertEquals(Attend, a.lu(null, 10_000))
        a.repondu(); assertFalse(a.tic(true, 12_000)); assertFalse(a.tic(true, 9 * MIN))
        // Une coupure courte reste le même trajet ; l'autoradio éteint un quart d'heure en ouvre un autre.
        assertFalse(a.tic(true, 18 * MIN)); assertTrue(a.tic(true, 33 * MIN)); assertEquals(Propose(tel), a.lu(vue(), 33 * MIN))
    }

    @Test fun `l'application qui renait en route ne propose pas deux fois`() {
        val a = ArriveeAutoradio(); a.tic(true, 0); assertEquals(null, a.gardeA); a.lu(vue(), 0); a.repondu(); a.tic(true, 60_000); assertEquals(60_000L, a.gardeA)
        assertFalse(ArriveeAutoradio(a.gardeA).tic(true, 90_000)); assertTrue(ArriveeAutoradio(a.gardeA).tic(true, 12 * MIN))
    }

    @Test fun `la carte s'en va seule`() {
        val a = ArriveeAutoradio(); a.tic(true, 0); a.lu(vue(), 0)
        assertEquals(Retire, a.lu(vue(joue = null), 5_000)); assertFalse(a.tic(true, 6_000))
        val b = ArriveeAutoradio(); b.tic(true, 0); b.lu(vue(), 0)
        assertTrue(b.tic(false, 40_000)); assertEquals(Attend, b.lu(null, 40_000)); assertEquals(Retire, b.lu(null, 46_000))
    }

    @Test fun `auto prend, jamais se tait, et une musique lancee en route est laissee`() {
        val a = ArriveeAutoradio(); a.tic(true, 0); assertEquals(Prend(tel), a.lu(vue(SuiteMusique.Auto), 0)); assertFalse(a.tic(true, 5_000)); assertEquals(Attend, a.lu(vue(SuiteMusique.Auto), 5_000))
        val j = ArriveeAutoradio(); j.tic(true, 0); assertEquals(Attend, j.lu(vue(SuiteMusique.Jamais), 0)); assertFalse(j.tic(true, 5_000))
        val r = ArriveeAutoradio(); assertTrue(r.tic(true, 0)); r.lu(vue(joue = null), 0); assertFalse(r.tic(true, 4 * MIN))
    }

    // ── Le téléphone qui entre dans la voiture ──
    @Test fun `le telephone propose quand l'autoradio est la, une fois`() {
        val p = PassageVoiture(); assertFalse(p.voiture(false, 0)); assertTrue(p.voiture(true, 1_000))
        assertEquals(Attend, p.lu(vue(voiture = auto.copy(present = false)), false, 1_000))
        assertEquals(Propose(tel), p.lu(vue(), false, 9_000)); assertEquals(Attend, p.lu(vue(), false, 12_000)); assertTrue(p.suit(12_000))
        // « Continuer ici » touché sur l'autoradio : la notification s'en va.
        val la = auto.copy(etat = EtatLecture.Lecture, titre = "Nationale 12")
        assertEquals(Retire, p.lu(vue(joue = la, voiture = la), false, 20_000)); assertFalse(p.suit(21_000))
        // Le Bluetooth qui saute deux minutes n'est pas un nouveau trajet ; une heure plus tard, si.
        p.voiture(false, 30_000); assertFalse(p.voiture(true, 150_000)); p.voiture(false, 160_000); assertTrue(p.voiture(true, 60 * MIN))
    }

    @Test fun `la notification s'en va a la sortie de la voiture`() {
        val p = PassageVoiture(); p.voiture(true, 0); p.lu(vue(), false, 0); p.voiture(false, 5_000)
        assertEquals(Retire, p.lu(null, false, 5_000)); assertEquals(Attend, p.lu(null, false, 6_000))
    }

    @Test fun `auto laisse l'autoradio faire, et ne prend le relais qu'ensuite`() {
        val p = PassageVoiture(); p.voiture(true, 0); val v = vue(SuiteMusique.Auto)
        assertEquals(Attend, p.lu(v, false, 0)); assertEquals(Attend, p.lu(v, false, 15_000)); assertEquals(Prend(tel), p.lu(v, false, 20_000)); assertEquals(Attend, p.lu(v, false, 25_000)); assertFalse(p.suit(25_000))
        val q = PassageVoiture(); q.voiture(true, 0); q.lu(v, false, 0); val la = auto.copy(etat = EtatLecture.Lecture)
        assertEquals(Attend, q.lu(vue(SuiteMusique.Auto, joue = la, voiture = la), false, 10_000)); assertFalse(q.suit(11_000)); assertEquals(Attend, q.lu(v, false, 30_000))
    }

    @Test fun `en pause au telephone, seulement si elle est encore en main`() {
        val pause = tel.copy(etat = EtatLecture.Pause)
        val p = PassageVoiture(); p.voiture(true, 0); assertEquals(Attend, p.lu(vue(joue = pause), false, 0)); assertEquals(Propose(pause), p.lu(vue(joue = pause), true, 5_000))
        val j = PassageVoiture(); j.voiture(true, 0); assertEquals(Attend, j.lu(vue(SuiteMusique.Jamais), true, 0)); assertFalse(j.suit(1_000))
    }
}

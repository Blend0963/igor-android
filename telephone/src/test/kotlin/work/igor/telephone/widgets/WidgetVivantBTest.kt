package work.igor.telephone.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.meteo.CaseMoment
import work.igor.commun.meteo.CouleurVigilance
import work.igor.commun.meteo.HeureMoment
import work.igor.commun.meteo.LieuMeteoMoment
import work.igor.commun.meteo.MeteoMoment
import work.igor.commun.meteo.OuvreMoment
import work.igor.commun.meteo.TonCase
import work.igor.commun.meteo.TypeCase
import work.igor.commun.meteo.VigilanceMoment
import java.time.ZoneId
import java.time.ZonedDateTime

/** Le widget vivant B (croquis 99 B, conception « widget vivant v2 ») : grille, bande météo, en-tête, disposition. Purs. */
class WidgetVivantBTest {
    private fun case(id: String, type: TypeCase = TypeCase.MAISON, large: Boolean = false, apparu: Long = 0) =
        CaseMoment(id, type, TonCase.CALME, id, "", large, apparu, OuvreMoment.Agenda)

    @Test fun `quatre petites cases font deux rangees de deux`() {
        val r = GrilleCases.rangees(listOf(case("a"), case("b"), case("c"), case("d")))
        assertEquals(listOf(listOf("a", "b"), listOf("c", "d")), r.map { l -> l.map { it.id } })
    }

    @Test fun `une case large prend une rangee, en tete si le site la met parmi les deux premieres`() {
        val r = GrilleCases.rangees(listOf(case("tv", large = true), case("msg"), case("bat")))
        assertEquals(listOf(listOf("tv"), listOf("msg", "bat")), r.map { l -> l.map { it.id } })
        val s = GrilleCases.rangees(listOf(case("a"), case("b"), case("jauge", large = true)))
        assertEquals(listOf(listOf("a", "b"), listOf("jauge")), s.map { l -> l.map { it.id } })
        val t = GrilleCases.rangees(listOf(case("a"), case("jauge", large = true), case("b"), case("c")))
        assertEquals(listOf(listOf("jauge"), listOf("a", "b")), t.map { l -> l.map { it.id } })
    }

    @Test fun `une seule rangee quand la place manque, rien sans case`() {
        assertEquals(listOf(listOf("a", "b")), GrilleCases.rangees(listOf(case("a"), case("b"), case("c")), max = 1).map { l -> l.map { it.id } })
        assertEquals(listOf(listOf("c")), GrilleCases.rangees(listOf(case("c")), max = 2).map { l -> l.map { it.id } })
        assertTrue(GrilleCases.rangees(emptyList()).isEmpty())
        assertTrue(GrilleCases.rangees(listOf(case("a")), max = 0).isEmpty())
    }

    @Test fun `la case du rendez-vous disparait quand un widget Agenda est pose`() {
        val l = listOf(case("rdv", TypeCase.RDV), case("piles", TypeCase.PILES))
        assertEquals(listOf("rdv", "piles"), CasesVivant.visibles(l, agendaPose = false).map { it.id })
        assertEquals(listOf("piles"), CasesVivant.visibles(l, agendaPose = true).map { it.id })
    }

    @Test fun `le bord dessine dure les 10 premieres minutes`() {
        val c = case("a", apparu = 1_000_000)
        assertTrue(CasesVivant.nouvelle(c, 1_000_000))
        assertTrue(CasesVivant.nouvelle(c, 1_000_000 + 9 * 60_000))
        assertFalse(CasesVivant.nouvelle(c, 1_000_000 + 10 * 60_000))
        assertFalse(CasesVivant.nouvelle(c, 1_000_000 - 60_000))
        assertFalse(CasesVivant.nouvelle(case("b", apparu = 0), 5 * 60_000))
    }

    private val heures = listOf(7 to 0.0, 8 to 0.0, 9 to 0.0, 10 to 0.0, 11 to 0.0, 12 to 0.1, 13 to 1.2, 14 to 1.8, 15 to 0.6, 16 to 0.0).map { (h, p) -> HeureMoment(h, 4.0 + h / 4, p) }

    @Test fun `la bande dit la temperature, le lieu, et la pluie s il y en a`() {
        val m = MeteoMoment(4.4, "Couvert", LieuMeteoMoment.MAISON, heures, 12.0, null)
        assertEquals("4°", BandeMeteo.temperature(m))
        assertEquals("Maison · pluie 12 h – 15 h", BandeMeteo.titre(m))
        val sec = m.copy(heures = heures.map { it.copy(pluie = 0.0) }, lieu = LieuMeteoMoment.ICI)
        assertEquals("Ici · Couvert", BandeMeteo.titre(sec))
        assertEquals("Ici · sec", BandeMeteo.titre(sec.copy(condition = null)))
        assertNull(BandeMeteo.temperature(m.copy(t = null)))
        assertEquals("-2°", BandeMeteo.temperature(m.copy(t = -1.6)))
    }

    @Test fun `en vigilance, le vent s ajoute et la vigilance est dite`() {
        val m = MeteoMoment(11.0, "Venteux", LieuMeteoMoment.ICI, heures, 64.0, VigilanceMoment(CouleurVigilance.ORANGE, "Vigilance orange vent · maison · 18 h → 6 h"))
        assertEquals("Ici · vent 64 km/h", BandeMeteo.titre(m))
        assertTrue(BandeMeteo.alerte(m))
        assertFalse(BandeMeteo.alerte(m.copy(vigilance = null)))
        assertEquals("Ici · pluie 12 h – 15 h", BandeMeteo.titre(m.copy(vent = null)))
    }

    @Test fun `l en-tete dit l heure, ou le dernier releve hors ligne`() {
        val zone = ZoneId.of("Europe/Paris")
        val releve = ZonedDateTime.of(2026, 12, 11, 7, 12, 0, 0, zone).toInstant().toEpochMilli()
        val maintenant = ZonedDateTime.of(2026, 12, 11, 7, 42, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("Igor · 07:42", EnTeteVivant.texte(maintenant, horsLigne = false, releve = releve, zone = zone))
        assertEquals("Igor · dernier relevé 07:12", EnTeteVivant.texte(maintenant, horsLigne = true, releve = releve, zone = zone))
        assertEquals("Igor · 07:42", EnTeteVivant.texte(maintenant, horsLigne = true, releve = null, zone = zone))
    }

    @Test fun `la phrase prend la place laissee libre (12 decembre)`() {
        // Le widget de la capture : grand, la bande, aucune case : la phrase a toute la place (huit lignes au plus).
        assertEquals(8, DispositionVivant.lignesPossibles(480f, bande = true, rangees = 0))
        // Deux rangées de cases : il reste 380 - 24 - 28 - 6 - 84 - 144 = 94 dp, soit quatre lignes.
        assertEquals(4, DispositionVivant.lignesPossibles(380f, bande = true, rangees = 2))
        // Jamais moins de deux.
        assertEquals(2, DispositionVivant.lignesPossibles(150f, bande = true, rangees = 1))
    }

    @Test fun `la phrase tient entiere - plus petite, puis sans la bande`() {
        // Courte : 17, la bande reste.
        assertEquals(PlacePhrase(17f, 2, true), DispositionVivant.placePhrase(330f, true, 2, false) { 2 })
        // Six lignes à 17, cinq à 15 : avec la bande il reste 44 dp (deux lignes) ; sans elle 128 dp, cinq lignes à 17, six à 15.
        val p = DispositionVivant.placePhrase(330f, true, 2, false) { t -> if (t >= 17f) 6 else if (t >= 15f) 5 else 4 }
        assertEquals(PlacePhrase(15f, 5, false), p)
        // Rien ne tient : la plus petite taille, coupée aux lignes possibles.
        val r = DispositionVivant.placePhrase(250f, true, 1, false) { 20 }
        assertEquals(13.5f, r.taille); assertFalse(r.bande); assertTrue(r.lignes in 2..8)
    }

    @Test fun `la disposition suit la hauteur`() {
        val grand = DispositionVivant.de(380f, avecBande = true)
        assertEquals(3, grand.lignesPhrase); assertTrue(grand.bande); assertEquals(2, grand.rangees)
        val moyen = DispositionVivant.de(330f, avecBande = true)
        assertEquals(2, moyen.lignesPhrase); assertTrue(moyen.bande); assertEquals(2, moyen.rangees)
        val bas = DispositionVivant.de(260f, avecBande = true)
        assertTrue(bas.bande); assertEquals(1, bas.rangees)
        val petit = DispositionVivant.de(190f, avecBande = true)
        assertFalse(petit.bande); assertEquals(1, petit.rangees)
        assertEquals(0, DispositionVivant.de(120f, avecBande = true).rangees)
        // Sans météo (site plus ancien), la place va aux cases et à la phrase.
        val sans = DispositionVivant.de(330f, avecBande = false)
        assertFalse(sans.bande); assertEquals(3, sans.lignesPhrase); assertEquals(2, sans.rangees)
    }

    @Test fun `la couleur d une case suit son ton, les messages en violet, la maison calme en vert`() {
        assertEquals(TonCouleur.TEXTE, TonCouleur.de(case("a", TypeCase.RDV)))
        assertEquals(TonCouleur.VERT, TonCouleur.de(case("a", TypeCase.MAISON)))
        assertEquals(TonCouleur.VIOLET, TonCouleur.de(case("a", TypeCase.MESSAGES)))
        assertEquals(TonCouleur.CYAN, TonCouleur.de(case("a", TypeCase.MEDIA).copy(ton = TonCase.LOISIRS)))
        assertEquals(TonCouleur.AMBRE, TonCouleur.de(case("a", TypeCase.PILES).copy(ton = TonCase.SAVOIR)))
        assertEquals(TonCouleur.ORANGE, TonCouleur.de(case("a", TypeCase.MAISON).copy(ton = TonCase.ALERTE)))
    }

    // — Les prénoms de la case « messages » (relecture de sécurité) —

    private val messages = CaseMoment("msg", TypeCase.MESSAGES, TonCase.CALME, "3 messages", "Léa · 2 · SMS · 1", false, 0, OuvreMoment.Conversation)

    @Test fun `la case messages sans prenoms dit seulement N messages`() {
        val c = CasesVivant.sansPrenom(messages)
        assertEquals("Messages", c.titre)
        assertEquals("3 messages", c.texte)
        assertEquals("1 message", CasesVivant.sansPrenom(messages.copy(titre = "1 message de Léa", texte = "WhatsApp")).texte)
        // Le nombre pris dans le texte quand le titre n'en a pas ; rien du tout sinon.
        assertEquals("3 messages", CasesVivant.sansPrenom(messages.copy(titre = "Léa et Marc")).texte)
        assertEquals("", CasesVivant.sansPrenom(messages.copy(titre = "Léa", texte = "Marc")).texte)
        // Les autres cases ne changent pas.
        val m = case("maison")
        assertEquals(m, CasesVivant.sansPrenom(m))
    }

    @Test fun `avec le verrou, la case messages n affiche aucun prenom`() {
        val l = work.igor.commun.meteo.MomentListe(1, emptyList(), cases = listOf(messages, case("maison")), v = 2)
        assertEquals("Léa · 2 · SMS · 1", CasesVivant.affichees(l, verrou = false)!!.cases[0].texte)
        val v = CasesVivant.affichees(l, verrou = true)!!
        assertEquals(listOf("Messages", "maison"), v.cases.map { it.titre })
        assertEquals("3 messages", v.cases[0].texte)
    }

    @Test fun `aucun prenom n est ecrit sur le disque`() {
        val l = work.igor.commun.meteo.MomentListe(1, emptyList(), cases = listOf(messages), v = 2)
        val disque = DonneesMoments.pourDisque(l, 10)
        assertFalse(disque, disque.contains("Léa"))
        assertEquals("3 messages", work.igor.commun.meteo.Moments.lis(disque)!!.cases.single().texte)
    }

    @Test fun `l oubli de l appairage efface aussi le reglage du resume`() {
        assertTrue(work.igor.telephone.WidgetData.PREFS_OUBLIEES.contains(work.igor.telephone.resume.ResumePrefs.PREFS))
    }
}

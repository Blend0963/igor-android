package work.igor.telephone.coeur

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.coeur.ChampReglage
import work.igor.commun.coeur.CoutsMois
import work.igor.commun.coeur.EtatRappel
import work.igor.commun.coeur.Etape
import work.igor.commun.coeur.EvenementFil
import work.igor.commun.coeur.Fait
import work.igor.commun.coeur.Fil
import work.igor.commun.coeur.FilResume
import work.igor.commun.coeur.Frequence
import work.igor.commun.coeur.ImageJointe
import work.igor.commun.coeur.Images
import work.igor.commun.coeur.MemoireFil
import work.igor.commun.coeur.MemoireVue
import work.igor.commun.coeur.MessageFil
import work.igor.commun.coeur.ModeFil
import work.igor.commun.coeur.Ou
import work.igor.commun.coeur.Rappel
import work.igor.commun.coeur.ReglagesCoeur
import work.igor.commun.coeur.Repete
import work.igor.commun.coeur.TypeReglage
import java.time.ZoneId
import java.time.ZonedDateTime

/** Les états des écrans du cœur (purs) : fils, mémoire, rappels, coûts, réglages. Données inventées. */
class EtatsCoeurTest {
    private val zone = ZoneId.of("Europe/Paris")
    /** Samedi 5 décembre 2026, 9 h 41. */
    private val maintenant = ZonedDateTime.of(2026, 12, 5, 9, 41, 0, 0, zone).toInstant().toEpochMilli()
    private fun a(jour: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2026, 12, jour, h, m, 0, 0, zone).toInstant().toEpochMilli()

    // ── Fils ──────────────────────────────────────────────────────────────

    private fun fil(id: String, maj: Long, mode: ModeFil = ModeFil.FIL) = FilResume(id, "Fil $id", maj, mode, MemoireFil.SEULE, null, false, "")

    @Test fun `threads are grouped by date, the code filter keeps Igor Code only`() {
        val e = FilsEtat(fils = listOf(fil("a", a(5, 8)), fil("b", a(3, 20), ModeFil.CODE), fil("c", a(20, 1).minus(30L * 86_400_000))))
        assertEquals(listOf("Aujourd'hui" to listOf("a"), "Cette semaine" to listOf("b"), "Plus anciens" to listOf("c")),
            e.groupes(maintenant, zone).map { (t, l) -> t to l.map { it.id } })
        assertEquals(listOf("b"), e.copy(filtre = FiltreFils.CODE).groupes(maintenant, zone).flatMap { it.second }.map { it.id })
    }

    @Test fun `creating starts with the thread's own memory`() {
        val c = FilsEtat().creer()
        assertEquals(FeuilleFils.Creer("", MemoireFil.SEULE, false), c.feuille)
    }

    private val ouvert = FilEtat("f-1", fil = Fil("f-1", "Porte", ModeFil.FIL, MemoireFil.SEULE, null, listOf(MessageFil(false, "Bonjour.", 1))))

    @Test fun `sending empties the field, then steps, text and the end come in`() {
        val (e1, envoi) = ouvert.tape("Et la porte ?").envoi(maintenant)
        assertEquals("Et la porte ?", envoi!!.texte)
        assertEquals("", e1.saisie)
        assertTrue(e1.enCours)
        assertTrue(e1.fil!!.messages.last().deMoi)
        val e2 = e1.recoit(EvenementFil.Etape("Historique", "porte du garage")).recoit(EvenementFil.Texte("Fermée ")).recoit(EvenementFil.Texte("depuis 21 h."))
        assertEquals(listOf(Etape("Historique", "porte du garage")), e2.etapes)
        assertEquals("Fermée depuis 21 h.", e2.partiel)
        val e3 = e2.recoit(EvenementFil.Fin("Fermée depuis 21 h."), maintenant)
        assertFalse(e3.enCours)
        assertEquals("", e3.partiel)
        val dernier = e3.fil!!.messages.last()
        assertEquals("Fermée depuis 21 h.", dernier.texte)
        assertEquals(listOf(Etape("Historique", "porte du garage")), dernier.etapes)
    }

    @Test fun `a message typed while Igor works is queued, then posted and sent when the turn ends`() {
        val (e1, premier) = ouvert.tape("Et la porte ?").envoi(maintenant)
        assertTrue(premier != null)
        val (e2, rien) = e1.tape("Et la fenêtre ?").envoi(maintenant + 1)
        assertNull(rien)
        assertEquals(listOf("Et la fenêtre ?"), e2.file.map { it.texte })
        assertEquals("", e2.saisie)
        assertTrue(e2.enCours)
        assertEquals("Et la porte ?", e2.fil!!.messages.last().texte)
        val e3 = e2.recoit(EvenementFil.Fin("Fermée depuis 21 h."), maintenant)
        assertFalse(e3.enCours)
        val (e4, second) = e3.suivant(maintenant + 2)
        assertEquals("Et la fenêtre ?", second!!.texte)
        assertTrue(e4.enCours)
        assertTrue(e4.file.isEmpty())
        assertEquals("Et la fenêtre ?", e4.fil!!.messages.last().texte)
        assertEquals("Fermée depuis 21 h.", e4.fil!!.messages[e4.fil!!.messages.size - 2].texte)
    }

    @Test fun `a failed turn keeps the queue and returns the current text, the queue is not pulled`() {
        val (e1, _) = ouvert.tape("Première").envoi(maintenant)
        val (e2, _) = e1.tape("Deuxième").envoi(maintenant + 1)
        val e3 = e2.recoit(EvenementFil.Erreur("Igor ne répond pas."))
        assertEquals("Première", e3.saisie)
        assertEquals(listOf("Deuxième"), e3.file.map { it.texte })
        assertFalse(e3.enCours)
    }

    @Test fun `queued messages can be removed before their turn`() {
        val (e1, _) = ouvert.tape("A").envoi(maintenant)
        val (e2, _) = e1.tape("B").envoi(maintenant + 1)
        val (e3, _) = e2.tape("C").envoi(maintenant + 2)
        assertEquals(listOf("B", "C"), e3.file.map { it.texte })
        assertEquals(listOf("C"), e3.retireFile(0).file.map { it.texte })
    }

    @Test fun `dictation has its own state and does not block a send`() {
        val (e1, envoi) = ouvert.copy(dicteeEnCours = true).tape("Va-y").envoi(maintenant)
        assertTrue(envoi != null && envoi.texte == "Va-y")
        assertTrue(e1.dicteeEnCours)
    }

    @Test fun `le texte dicte s'ajoute a la saisie et n'est jamais envoye tout seul`() {
        val e1 = ouvert.copy(dicteeEnCours = true).tape("Rappelle-moi").dicte("  d'appeler le garage ")
        assertEquals("Rappelle-moi d'appeler le garage", e1.saisie)
        assertTrue(e1.voix)
        assertFalse(e1.dicteeEnCours)
        // Rien n'est parti : aucun message de plus, Igor ne travaille pas, la file est vide.
        assertEquals(ouvert.fil!!.messages, e1.fil!!.messages)
        assertFalse(e1.enCours)
        assertTrue(e1.file.isEmpty())
        // Une saisie vide prend le texte tel quel ; rien entendu ne change pas la saisie.
        assertEquals("Bonjour", ouvert.dicte("Bonjour").saisie)
        assertEquals("Rappelle-moi", ouvert.tape("Rappelle-moi").dicte("  ").saisie)
        assertFalse(ouvert.tape("Rappelle-moi").dicte("  ").voix)
    }

    @Test fun `answering a poll sends the answer as a normal message, the draft and images stay`() {
        val brouillon = ouvert.tape("un brouillon").ajoute(ImageJointe("image/jpeg", ByteArray(10)))
        val (suite, quoi) = brouillon.repond("Le chauffage ? : Éco", 5)
        assertEquals("Le chauffage ? : Éco", quoi!!.texte)
        assertTrue(quoi.images.isEmpty())
        assertTrue(suite.enCours)
        assertEquals("Le chauffage ? : Éco", suite.fil!!.messages.last().texte)
        assertEquals("un brouillon", suite.saisie)
        assertEquals(1, suite.images.size)
        // Igor travaille : rien ne part.
        assertNull(suite.repond("encore", 6).second)
    }

    @Test fun `Autre puts the question in the field without sending, and asks for the field`() {
        val e = ouvert.preRemplit("Le chauffage ? : ")
        assertEquals("Le chauffage ? : ", e.saisie)
        assertFalse(e.enCours)
        assertEquals(ouvert.saisieDemandee + 1, e.saisieDemandee)
    }

    @Test fun `nothing is lost on an error, the unsent message goes back to the field`() {
        val (e1, _) = ouvert.tape("Et la porte ?").envoi(maintenant)
        val e2 = e1.recoit(EvenementFil.Erreur("Igor ne répond pas."))
        assertEquals("Et la porte ?", e2.saisie)
        assertEquals("Igor ne répond pas.", e2.erreur)
        assertFalse(e2.enCours)
        assertEquals(1, e2.fil!!.messages.size)
    }

    @Test fun `a cut answer keeps what was written`() {
        val (e1, _) = ouvert.tape("Un menu ?").envoi(maintenant)
        val e2 = e1.recoit(EvenementFil.Texte("Entrée : velouté")).recoit(EvenementFil.Erreur("Igor ne répond pas."), maintenant)
        assertEquals("Entrée : velouté", e2.fil!!.messages.last().texte)
        assertEquals("", e2.saisie)
        assertTrue(e2.coupe)
    }

    @Test fun `images are shown before sending, refused beyond the limits, gone after sending`() {
        val img = ImageJointe("image/jpeg", ByteArray(10))
        var e = ouvert
        repeat(4) { e = e.ajoute(img) }
        assertEquals(4, e.images.size)
        val cinq = e.ajoute(img)
        assertEquals(4, cinq.images.size)
        assertEquals("4 images au plus.", cinq.dit)
        val lourde = ouvert.ajoute(ImageJointe("image/png", ByteArray(Images.MAX_OCTETS + 1)))
        assertTrue(lourde.images.isEmpty())
        assertEquals("Les images sont trop lourdes (8 Mo en tout au plus).", lourde.dit)
        val (apres, envoi) = e.envoi(maintenant)
        assertEquals(4, envoi!!.images.size)
        assertTrue(apres.images.isEmpty())
        assertEquals(4, apres.fil!!.messages.last().pieces.size)
        assertNull(ouvert.envoi(maintenant).second)
    }

    // ── Mémoire ────────────────────────────────────────────────────────────

    private val faits = listOf(
        Fait("m-1", "Vous vous appelez Camille.", "identity", 1.0, 1, null, null),
        Fait("m-2", "Vous préférez 19 °C la nuit.", "preference", 0.9, 1, null, null),
        Fait("m-3", "Réponses courtes à la voix.", "preference", 0.9, 1, null, null),
    )

    @Test fun `facts are grouped by category, counted, searched`() {
        val e = MemoireEtat(vue = MemoireVue(faits, 0, emptyList()))
        assertEquals(listOf("identity" to 1, "preference" to 2), e.groupes().map { it.first to it.second.size })
        assertEquals(mapOf("identity" to 1, "preference" to 2), e.comptes())
        assertEquals(listOf("m-2"), e.copy(recherche = "19 °c").groupes().flatMap { it.second }.map { it.id })
        assertEquals(listOf("m-1"), e.copy(categorie = "identity").groupes().flatMap { it.second }.map { it.id })
    }

    @Test fun `a corrected fact takes the new id from the site, even when it is open`() {
        val e = MemoireEtat(vue = MemoireVue(faits, 0, emptyList()), ouvert = "m-2").corriger("m-2")
        val c = e.corrige("m-2", "m-9", " Vous préférez 18 °C la nuit. ", "preference")
        assertEquals(listOf("m-1", "m-9", "m-3"), c.vue!!.faits.map { it.id })
        assertEquals("Vous préférez 18 °C la nuit.", c.vue!!.faits[1].texte)
        assertEquals("m-9", c.ouvert)
        assertNull(c.feuille)
    }

    @Test fun `the stream's title renames the thread, its state shows while Igor works, and goes at the end`() {
        val (e1, _) = ouvert.tape("Et la porte ?").envoi(10)
        val e2 = e1.recoit(EvenementFil.Titre("Porte du garage")).recoit(EvenementFil.Etat("Je cherche dans l'historique"))
        assertEquals("Porte du garage", e2.fil!!.titre)
        assertEquals("Je cherche dans l'historique", e2.etat)
        assertNull(e2.recoit(EvenementFil.Fin("Fermée."), 20).etat)
    }

    @Test fun `forgetting a fact has the original message ticked by default, erasing all asks the word`() {
        val e = MemoireEtat(vue = MemoireVue(faits, 0, emptyList()))
        assertEquals(FeuilleMemoire.Effacer("m-1", message = true), e.effacer("m-1").feuille)
        val t = e.toutEffacer(nombre = 3)
        assertEquals(FeuilleMemoire.ToutEffacer(3, null, ""), t.feuille)
        assertFalse((t.feuille as FeuilleMemoire.ToutEffacer).pret)
        assertTrue(FeuilleMemoire.ToutEffacer(3, "jeton", "EFFACER").pret)
        assertFalse(FeuilleMemoire.ToutEffacer(3, "jeton", "effacer").pret)
    }

    // ── Rappels ─────────────────────────────────────────────────────────────

    private fun rappel(id: String, quand: Long, repete: Repete? = null, etat: EtatRappel = EtatRappel.ACTIF) =
        Rappel(id, "Rappel $id", quand, repete, listOf(Ou.TELEPHONE), etat, null, false)

    @Test fun `reminders by tab, and the coming ones by day`() {
        val e = RappelsEtat(rappels = listOf(
            rappel("soir", a(5, 22, 30)), rappel("demain", a(6, 10)), rappel("plus", a(9, 19)),
            rappel("hebdo", a(6, 18), Repete(Frequence.SEMAINE, listOf(7))), rappel("vieux", a(1, 8), etat = EtatRappel.PASSE),
        ))
        assertEquals(listOf("Aujourd'hui" to listOf("soir"), "Demain" to listOf("demain"), "Plus tard" to listOf("plus")),
            e.groupes(maintenant, zone).map { (t, l) -> t to l.map { it.id } })
        assertEquals(listOf("hebdo"), e.copy(onglet = OngletRappels.RECURRENTS).groupes(maintenant, zone).flatMap { it.second }.map { it.id })
        assertEquals(listOf("vieux"), e.copy(onglet = OngletRappels.PASSES).groupes(maintenant, zone).flatMap { it.second }.map { it.id })
    }

    @Test fun `when a reminder rings, in words`() {
        assertEquals("ce soir, 22:30", Quand.texte(rappel("x", a(5, 22, 30)), maintenant, zone))
        assertEquals("demain, 10:00", Quand.texte(rappel("x", a(6, 10)), maintenant, zone))
        assertEquals("mer. 9 déc., 19:00", Quand.texte(rappel("x", a(9, 19)), maintenant, zone))
        assertEquals("chaque dim., 18:00", Quand.texte(rappel("x", a(6, 18), Repete(Frequence.SEMAINE, listOf(7))), maintenant, zone))
        assertEquals("chaque jour, 07:15", Quand.texte(rappel("x", a(6, 7, 15), Repete(Frequence.JOUR)), maintenant, zone))
    }

    @Test fun `the new reminder form gives the time, phone ticked by default`() {
        val f = FeuilleRappel.Edition.nouveau()
        assertEquals(setOf(Ou.TELEPHONE), f.ou)
        val g = f.copy(texte = "Appeler le plombier", jour = 1, heure = "10:00")
        assertEquals(a(6, 10), g.quand(maintenant, zone))
        assertNull(g.copy(heure = "10h").quand(maintenant, zone))
        val n = g.nouveau(maintenant, zone)!!
        assertEquals(listOf(Ou.TELEPHONE), n.ou)
        assertNull(n.repete)
        assertEquals(Repete(Frequence.SEMAINE, listOf(3, 6)), g.copy(frequence = Frequence.SEMAINE, jours = setOf(6, 3)).nouveau(maintenant, zone)!!.repete)
    }

    // ── Coûts ─────────────────────────────────────────────────────────────

    @Test fun `months move back and forth, never past the current one, projected while current`() {
        assertEquals("2026-11", Mois.precedent("2026-12"))
        assertEquals("2026-01", Mois.suivant("2025-12"))
        assertEquals("Décembre 2026", Mois.titre("2026-12"))
        assertEquals("2026-12", Mois.courant(maintenant, zone))
        val m = CoutsMois("2026-12", 2.5, null, emptyList(), emptyList(), emptyList(), emptyList())
        // 2,50 € en 5 jours (le 5 compté) : 0,50 € par jour, 31 jours.
        assertEquals(15.5, Mois.projection(m, maintenant, zone)!!, 1e-9)
        assertNull(Mois.projection(m.copy(mois = "2026-11"), maintenant, zone))
        assertFalse(CoutsEtat(mois = "2026-12").peutAvancer(maintenant, zone))
        assertTrue(CoutsEtat(mois = "2026-11").peutAvancer(maintenant, zone))
    }

    // ── Réglages du cœur ───────────────────────────────────────────────────

    private fun champ(cle: String, type: TypeReglage, choix: List<String> = emptyList()) = ChampReglage(cle, "Igor", cle, "", type, choix, null, false)

    @Test fun `settings are edited as text, sent typed, refused locally when wrong`() {
        val r = ReglagesCoeur(
            valeurs = mapOf("jetons_max" to JsonPrimitive(4000), "veille" to JsonPrimitive(true), "veille_entites" to JsonArray(listOf(JsonPrimitive("light.salon")))),
            secrets = mapOf("mistral" to true), redemarrageAttendu = false, historique = emptyList(),
            schema = listOf(champ("jetons_max", TypeReglage.NOMBRE), champ("veille", TypeReglage.INTERRUPTEUR), champ("veille_entites", TypeReglage.LISTE), champ("resume_heure", TypeReglage.HEURE)),
        )
        val e = ReglagesCoeurEtat(reglages = r)
        assertEquals("4000", e.texte("jetons_max"))
        assertEquals("light.salon", e.texte("veille_entites"))
        val (pret, erreurs) = e.change("jetons_max", "3000").change("veille", "false").change("veille_entites", "light.salon\ncover.garage\n").change("resume_heure", "7h").envoi()
        assertEquals(mapOf("resume_heure" to "Une heure, comme 07:30."), erreurs)
        assertEquals(JsonPrimitive(3000), pret["jetons_max"])
        assertEquals(JsonPrimitive(false), pret["veille"])
        assertEquals(JsonArray(listOf(JsonPrimitive("light.salon"), JsonPrimitive("cover.garage"))), pret["veille_entites"])
        // Rien de changé : rien à envoyer.
        assertTrue(e.envoi().first.isEmpty())
    }

    @Test fun `a secret typed never shows in the state's text`() {
        val e = ReglagesCoeurEtat().saisitSecret("mistral").tapeSecret("valeur-inventee")
        assertFalse(e.toString().contains("valeur-inventee"))
        val (apres, envoi) = e.envoieSecret()
        assertEquals("", apres.secretTape)
        assertEquals("mistral", envoi!!.cle)
        assertFalse(envoi.toString().contains("valeur-inventee"))
    }
}

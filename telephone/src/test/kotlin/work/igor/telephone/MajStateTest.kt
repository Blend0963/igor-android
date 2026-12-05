package work.igor.telephone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import work.igor.commun.LanceIgor
import work.igor.commun.LanceMaison
import work.igor.commun.LigneMaison
import work.igor.commun.MajApplication
import work.igor.commun.MajEtat
import work.igor.commun.MajIgor
import work.igor.commun.MajMaison
import work.igor.commun.MajMaisonResume
import work.igor.commun.MajMaisonVue
import work.igor.commun.MajRegles
import work.igor.commun.MajTout
import work.igor.commun.PretIgor
import work.igor.commun.PretMaison
import work.igor.commun.RefusMaison
import work.igor.commun.SuiviIgor
import java.time.ZoneId

/** L'état de « Mises à jour » : toutes les transitions et tous les refus. Rien ne part sans feuille puis verrou. Valeurs inventées. */
class MajStateTest {
    private val jeton = "0123456789abcdef0123456789abcdef"
    private val id = "0123456789abcdef"
    private val h = 1_765_000_000_000L
    private val lien = "https://github.com/Blend0963/igor-android/releases/tag/v1.0.8"

    private fun igor(installee: String? = "0.66.1", disponible: String? = "0.67.0", service: String = "pret", etat: MajEtat? = null) =
        MajIgor(installee, disponible, h - 240_000, installee != null && installee == disponible, service, etat, emptyList())
    private fun tout(igor: MajIgor = igor(), apk: MajApplication? = MajApplication("1.0.8", h, lien), maison: MajMaisonResume = MajMaisonResume(true, 4, 0)) = MajTout(h, igor, apk, maison)
    private fun ligne(nom: String, genre: String = "integration", installable: Boolean = true, enCours: Boolean = false, sauvegarde: Boolean = false, notes: Boolean = true) =
        MajMaison("update.$nom", "Nom de $nom", genre, "1.0", "1.1", enCours, if (enCours) 62 else null, null, null, installable, sauvegarde, genre == "coeur" || genre == "systeme", notes, false)
    private val lignes = listOf(ligne("module", "module", installable = false, enCours = true), ligne("coeur", "coeur", sauvegarde = true), ligne("systeme", "systeme"),
        ligne("carte"), ligne("prise", "appareil", notes = false), ligne("fige", installable = false))
    private val depart = MajUi(lockSet = true, surCeTelephone = "1.0.7").lu(tout(), 0).maisonLue(MajMaisonVue(h, 31, lignes))
    private fun etat(phase: String, code: String = "ok", retour: String = "aucun", idEtat: String = id) = MajEtat(idEtat, phase, code, "0.66.1", "0.67.0", h - 30_000, retour)

    // ── Igor : préparer → feuille → verrou → lancer ────────────────────────────

    @Test fun `updating Igor first asks the site what would be installed`() {
        val (suite, demande) = depart.demandeIgor()
        assertEquals(MajDemande.PrepareIgor, demande)
        assertTrue(suite.occupe)
        assertNull(suite.pretIgor)
        // Pendant la demande, un second toucher ne fait rien.
        assertNull(suite.demandeIgor().second)
    }

    @Test fun `the sheet shows exactly what the site gave, then the lock, then the token`() {
        val pret = PretIgor(jeton, "0.66.1", "0.67.2", 120)
        val feuille = depart.demandeIgor().first.igorPret(pret)
        assertFalse(feuille.occupe)
        // Ce que le site a rendu, pas ce que l'écran croyait (0.67.0).
        assertSame(pret, feuille.pretIgor)
        val (suite, demande) = feuille.confirmeIgor()
        assertNull(suite.pretIgor)
        assertTrue(suite.occupe)
        val geste = (demande as MajDemande.Verrou).geste as MajGeste.LanceIgor
        assertEquals(jeton, geste.jeton); assertEquals("0.66.1", geste.de); assertEquals("0.67.2", geste.vers)
        // Sans feuille, rien ne part.
        assertNull(depart.confirmeIgor().second)
        assertSame(depart, depart.confirmeIgor().first)
    }

    @Test fun `no token shows in a toString`() {
        val feuille = depart.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120))
        assertFalse(feuille.toString().contains(jeton))
        assertFalse(MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0").toString().contains(jeton))
        assertFalse(MajGeste.InstalleMaison(jeton, true, listOf("update.a")).toString().contains(jeton))
        val maison = depart.maisonPrete(PretMaison(jeton, 120, listOf(LigneMaison("update.carte", "Nom", "1", "2", false, false)), emptyList()))
        assertFalse(maison.toString().contains(jeton))
    }

    @Test fun `every refusal before preparing says why, and nothing goes`() {
        fun refus(ui: MajUi) = ui.demandeIgor().also { assertNull(it.second); assertFalse(it.first.occupe) }.first
        // Sans lecture : rien (sans verrou, la demande part : le verrou est un choix).
        assertEquals(MajDemande.PrepareIgor, MajUi(lockSet = false).lu(tout(), 0).demandeIgor().second)
        assertNull(MajUi(lockSet = true).demandeIgor().second)
        // Déjà à jour.
        assertTrue(refus(depart.lu(tout(igor(disponible = "0.66.1")), 0)).dit!!.contains("déjà à jour"))
        assertTrue(refus(depart.lu(tout(igor(disponible = "0.60.0")), 0)).dit!!.contains("déjà à jour"))
        // Version publiée inconnue.
        assertTrue(refus(depart.lu(tout(igor(disponible = null)), 0)).dit!!.contains("Vérifier"))
        // Service absent ou trop ancien : une carte, pas un message.
        assertEquals("service absent", refus(depart.lu(tout(igor(service = "absent")), 0)).refusIgor)
        assertEquals("intervention", refus(depart.lu(tout(igor(service = "ancien")), 0)).refusIgor)
        // Une mise à jour est déjà en route.
        assertTrue(refus(depart.lu(tout(igor(etat = etat("telechargement"))), 0)).dit!!.contains("déjà en cours"))
        assertTrue(refus(depart.igorLance(LanceIgor(id, "0.67.0"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)).dit!!.contains("déjà en cours"))
    }

    @Test fun `a version the phone cannot compare is still asked to the site`() {
        // La version en service est inconnue de l'écran : c'est le site qui tranche.
        assertEquals(MajDemande.PrepareIgor, depart.lu(tout(igor(installee = null)), 0).demandeIgor().second)
    }

    @Test fun `each refusal of the site closes the sheet with its message`() {
        val demande = depart.demandeIgor().first
        for ((statut, mot) in listOf(409 to "à jour", 409 to "en cours", 502 to "version illisible", 429 to "too soon", 403 to "not allowed", 403 to "jeton refusé", 404 to null, 0 to null)) {
            val message = MajRegles.refus(statut, mot)
            val ui = demande.refuse(message, mot)
            assertFalse(ui.occupe); assertNull(ui.pretIgor); assertNull(ui.suivi)
            assertEquals(message, ui.dit)
            assertNull(ui.refusIgor)
        }
        // « intervention » et « service absent » : la carte d'Igor change (croquis 66, écran 7), sans message en double.
        for (mot in listOf("intervention", "service absent")) {
            val ui = demande.refuse(MajRegles.refus(409, mot), mot)
            assertEquals(mot, ui.refusIgor); assertNull(ui.dit); assertFalse(ui.occupe)
        }
        // « Vérifier » efface la carte et relit.
        val (apres, relit) = demande.refuse("x", "intervention").verifie()
        assertNull(apres.refusIgor); assertEquals(MajDemande.Relit, relit)
        // Le lancement refusé après le verrou (jeton périmé) : rien n'est suivi.
        val lance = depart.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120)).confirmeIgor().first.refuse(MajRegles.refus(403, "jeton refusé"), "jeton refusé")
        assertNull(lance.suivi); assertTrue(lance.dit!!.contains("expiré")); assertFalse(lance.occupe)
    }

    @Test fun `a site that offers nothing newer is not believed`() {
        val ui = depart.demandeIgor().first.igorPret(PretIgor(jeton, "0.67.0", "0.66.1", 120))
        assertNull(ui.pretIgor); assertFalse(ui.occupe)
        assertTrue(ui.dit!!.contains("rien n'est lancé"))
        assertNull(depart.igorPret(PretIgor(jeton, "0.67.0", "0.67.0", 120)).pretIgor)
    }

    @Test fun `cancelling, the lock refused, the sheet expired, nothing was launched`() {
        val feuille = depart.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120))
        val annule = feuille.annule()
        assertNull(annule.pretIgor); assertEquals(MajUi.RIEN, annule.dit)
        val expire = feuille.expire()
        assertNull(expire.pretIgor); assertTrue(expire.dit!!.contains("expiré"))
        // Sans feuille, « expire » ne dit rien.
        assertSame(depart, depart.expire())
        val refuse = feuille.confirmeIgor().first.verrouRefuse()
        assertFalse(refuse.occupe); assertNull(refuse.suivi); assertNull(refuse.pretIgor); assertEquals(MajUi.RIEN, refuse.dit)
        assertEquals("Empreinte annulée.", feuille.confirmeIgor().first.verrouRefuse("Empreinte annulée.").dit)
    }

    @Test fun `once launched the screen follows the request, through the silence, to the end`() {
        val geste = MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0")
        var ui = depart.igorLance(LanceIgor(id, "0.67.0"), geste, 1_000)
        assertEquals(MajSuivi(id, "0.66.1", "0.67.0", 1_000, SuiviIgor.Demandee), ui.suivi)
        assertTrue(ui.suitIgor); assertTrue(ui.igorEnCours); assertFalse(ui.occupe)
        // L'état est encore celui d'avant : la demande n'est pas prise.
        ui = ui.suit(igor(etat = etat("fait", idEtat = "ffffffffffffffff")), 0, 4_000, h)
        assertEquals(SuiviIgor.Demandee, ui.suivi!!.etat)
        ui = ui.suit(igor(etat = etat("telechargement")), 0, 7_000, h)
        assertEquals(SuiviIgor.EnCours("telechargement"), ui.suivi!!.etat)
        // Le site se tait : il redémarre.
        ui = ui.suit(null, 3_000, 10_000)
        assertEquals(SuiviIgor.Redemarre, ui.suivi!!.etat)
        ui = ui.suit(null, 180_000, 190_000)
        assertEquals(SuiviIgor.Redemarre, ui.suivi!!.etat)
        assertTrue(ui.suitIgor)
        // Il revient : fait. L'écran porte la nouvelle version, et cesse de relire.
        ui = ui.suit(igor(installee = "0.67.0", etat = etat("fait")), 0, 193_000, h + 200_000)
        assertEquals(SuiviIgor.Fait("0.67.0"), ui.suivi!!.etat)
        assertFalse(ui.suitIgor); assertFalse(ui.igorEnCours)
        assertEquals("0.67.0", ui.tout!!.igor.installee)
        // Fini : une relecture de plus ne change rien.
        assertSame(ui, ui.suit(null, 999_999, 999_999))
        val (ferme, relit) = ui.fermeSuivi()
        assertNull(ferme.suivi); assertEquals(MajDemande.Relit, relit)
    }

    @Test fun `ten minutes of silence, the rescue message, and the screen stops asking`() {
        var ui = depart.igorLance(LanceIgor(id, "0.67.0"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)
        ui = ui.suit(null, MajRegles.MUET_MAX_MS - 1, MajRegles.MUET_MAX_MS)
        assertEquals(SuiviIgor.Redemarre, ui.suivi!!.etat)
        ui = ui.suit(null, MajRegles.MUET_MAX_MS, MajRegles.MUET_MAX_MS + 3_000)
        assertEquals(SuiviIgor.Secours, ui.suivi!!.etat)
        assertFalse(ui.suitIgor)
    }

    @Test fun `a failure with the way back done, a breakdown, a request never taken`() {
        val lance = depart.igorLance(LanceIgor(id, "0.67.0"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)
        val echec = lance.suit(igor(etat = etat("echec", "retour-fait", "fait")), 0, 200_000, h)
        assertEquals(SuiviIgor.Echec("retour-fait", "fait", "0.66.1"), echec.suivi!!.etat)
        assertFalse(echec.suitIgor)
        val retour = lance.suit(igor(etat = etat("retour", "sante")), 0, 190_000, h)
        assertEquals(SuiviIgor.RetourArriere, retour.suivi!!.etat); assertTrue(retour.suitIgor)
        assertEquals(SuiviIgor.Panne("retour-echoue"), lance.suit(igor(etat = etat("panne", "retour-echoue", "echoue")), 0, 200_000, h).suivi!!.etat)
        assertEquals(SuiviIgor.Echec("version-changee", "aucun", null), lance.suit(igor(etat = etat("echec", "version-changee")), 0, 9_000, h).suivi!!.etat)
        assertEquals(SuiviIgor.SansNouvelles, lance.suit(igor(), 0, MajRegles.MUET_MAX_MS, h).suivi!!.etat)
        // En cours, « Fermer » ne ferme rien.
        assertNull(lance.fermeSuivi().second); assertSame(lance, lance.fermeSuivi().first)
        // Le site ne veut plus de cet appareil : on cesse de relire, et on le dit.
        val refuse = lance.suiviRefuse("Ce téléphone n'est pas (ou plus) reconnu par le site.")
        assertNull(refuse.suivi); assertTrue(refuse.dit!!.contains("reconnu"))
    }

    @Test fun `an update already running when the screen opens is followed too`() {
        val ui = MajUi(lockSet = true).lu(tout(igor(etat = etat("redemarrage"))), 500)
        assertEquals(MajSuivi(id, "0.66.1", "0.67.0", 500, SuiviIgor.EnCours("redemarrage")), ui.suivi)
        assertTrue(ui.suitIgor)
        // Une mise à jour finie n'est pas « suivie » : la carte la raconte, sans relire toutes les 3 s.
        assertNull(MajUi(lockSet = true).lu(tout(igor(etat = etat("echec", "retour-fait", "fait"))), 0).suivi)
        assertNull(MajUi(lockSet = true).lu(tout(igor(etat = etat("fait"))), 0).suivi)
        // Relire l'écran ne remplace pas un suivi en route.
        val lance = depart.igorLance(LanceIgor(id, "0.67.0"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)
        assertEquals(lance.suivi, lance.lu(tout(igor(etat = etat("telechargement", idEtat = "ffffffffffffffff"))), 9).suivi)
    }

    @Test fun `the site said another version than the one confirmed, the screen says so`() {
        val ui = depart.igorLance(LanceIgor(id, "0.67.1"), MajGeste.LanceIgor(jeton, "0.66.1", "0.67.0"), 0)
        assertEquals("0.67.1", ui.suivi!!.vers)
        assertEquals("Le site a lancé 0.67.1, et non 0.67.0.", ui.dit)
    }

    // ── L'application ──────────────────────────────────────────────────────────

    @Test fun `a new APK is announced and its page opened, never installed`() {
        assertTrue(depart.apkNouveau)
        assertEquals(MajDemande.Ouvre(lien), depart.telecharge().second)
        // Aucune demande de l'écran n'installe quoi que ce soit : la liste des demandes est fermée.
        assertEquals(setOf("Relit", "RelitMaison", "PrepareIgor", "PrepareMaison", "Notes", "Ouvre", "Verrou"), MajDemande::class.sealedSubclasses.map { it.simpleName }.toSet())
        // À jour, ou plus récent que la publication : pas d'annonce, rien à ouvrir.
        for (ici in listOf("1.0.8", "1.0.10", "2.0.0")) {
            val ui = MajUi(lockSet = true, surCeTelephone = ici).lu(tout(), 0)
            assertFalse(ici, ui.apkNouveau); assertNull(ui.telecharge().second)
        }
        // Une construction locale (pas une version publiée) : l'annonce est montrée.
        assertTrue(MajUi(lockSet = true, surCeTelephone = "0.0.0-abc1234").lu(tout(), 0).apkNouveau)
        // Lien non vérifié, publication inconnue : rien à ouvrir ; sans verrou, la page s'ouvre.
        assertNull(depart.lu(tout(apk = MajApplication("1.0.8", h, null)), 0).telecharge().second)
        assertNull(depart.lu(tout(apk = null), 0).telecharge().second)
        assertFalse(depart.lu(tout(apk = null), 0).apkNouveau)
        assertNotNull(depart.copy(lockSet = false).telecharge().second)
    }

    // ── Home Assistant ─────────────────────────────────────────────────────────

    @Test fun `the house page opens and reads its list`() {
        val (ui, demande) = depart.ouvreMaison()
        assertEquals(MajEcran.Maison, ui.ecran); assertEquals(MajDemande.RelitMaison, demande)
        assertEquals(MajDemande.RelitMaison, MajUi(lockSet = false).ouvreMaison().second)
        val illisible = ui.maisonIllisible("Home Assistant ne répond pas.")
        assertEquals("Home Assistant ne répond pas.", illisible.problemeMaison)
        assertNull(illisible.maisonLue(MajMaisonVue(h, 0, emptyList())).problemeMaison)
    }

    @Test fun `one line, asked to the site, shown as given, then the lock`() {
        val (occupe, demande) = depart.demandeUne("update.coeur")
        assertEquals(MajDemande.PrepareMaison(listOf("update.coeur")), demande)
        assertTrue(occupe.occupe); assertFalse(occupe.toutDemande)
        assertNull(occupe.demandeUne("update.carte").second)
        val pret = PretMaison(jeton, 120, listOf(LigneMaison("update.coeur", "Cœur", "2026.11.3", "2026.12.0", true, true)), emptyList())
        val feuille = occupe.maisonPrete(pret)
        assertSame(pret, feuille.pretMaison); assertFalse(feuille.occupe)
        assertTrue(feuille.sauvegardeDemandee)
        assertEquals("Sauvegarde faite avant d'installer", feuille.sauvegardeDite)
        val (suite, verrou) = feuille.confirmeMaison()
        assertNull(suite.pretMaison); assertTrue(suite.occupe)
        val geste = (verrou as MajDemande.Verrou).geste as MajGeste.InstalleMaison
        assertEquals(jeton, geste.jeton); assertTrue(geste.sauvegarde); assertEquals(listOf("update.coeur"), geste.ids)
        assertNull(depart.confirmeMaison().second)
    }

    @Test fun `a line that cannot be installed is refused with its reason`() {
        val enCours = depart.demandeUne("update.module")
        assertNull(enCours.second); assertEquals("Nom de module : déjà en cours d'installation.", enCours.first.dit)
        val fige = depart.demandeUne("update.fige")
        assertNull(fige.second); assertEquals("Nom de fige : ne s'installe pas depuis Home Assistant.", fige.first.dit)
        assertNull(depart.demandeUne("update.inconnue").second)
        assertNotNull(depart.copy(lockSet = false).demandeUne("update.carte").second)
        assertNull(MajUi(lockSet = true).demandeUne("update.carte").second)
    }

    @Test fun `install all leaves the core and the system aside`() {
        assertEquals(listOf("update.carte", "update.prise"), depart.toutInstaller)
        val (ui, demande) = depart.demandeTout()
        assertEquals(MajDemande.PrepareMaison(listOf("update.carte", "update.prise")), demande)
        assertTrue(ui.toutDemande); assertTrue(ui.occupe)
        // Il ne reste que le cœur et le système : rien d'un coup, et on dit pourquoi.
        val reste = depart.maisonLue(MajMaisonVue(h, 0, listOf(ligne("coeur", "coeur"), ligne("systeme", "systeme")))).demandeTout()
        assertNull(reste.second); assertTrue(reste.first.dit!!.contains("un par un")); assertFalse(reste.first.occupe)
        assertNull(MajUi(lockSet = true).demandeTout().second)
        assertNotNull(depart.copy(lockSet = false).demandeTout().second)
    }

    @Test fun `the backup is asked only when the switch is on and a line offers it`() {
        val avec = LigneMaison("update.coeur", "Cœur", "1", "2", true, true)
        val sans = LigneMaison("update.carte", "Carte", "1", "2", false, false)
        fun feuille(vararg l: LigneMaison, ui: MajUi = depart) = ui.maisonPrete(PretMaison(jeton, 120, l.toList(), emptyList()))
        fun envoyee(ui: MajUi) = ((ui.confirmeMaison().second as MajDemande.Verrou).geste as MajGeste.InstalleMaison).sauvegarde
        assertTrue(envoyee(feuille(avec, sans)))
        assertEquals("Sauvegarde avant d'installer pour 1 sur 2 (celles qui la proposent)", feuille(avec, sans).sauvegardeDite)
        assertFalse(envoyee(feuille(sans)))
        assertEquals("Cette mise à jour ne propose pas de sauvegarde", feuille(sans).sauvegardeDite)
        assertEquals("Aucune des deux ne propose de sauvegarde", feuille(sans, sans.copy(id = "update.prise")).sauvegardeDite)
        assertEquals("Aucune ne propose de sauvegarde", feuille(sans, sans.copy(id = "update.b"), sans.copy(id = "update.c")).sauvegardeDite)
        // L'interrupteur coupé : jamais de sauvegarde, et la feuille le dit.
        val coupe = depart.basculeSauvegarde()
        assertFalse(coupe.sauvegarde)
        assertFalse(envoyee(feuille(avec, ui = coupe)))
        assertEquals("Sans sauvegarde : l'interrupteur est coupé", feuille(avec, ui = coupe).sauvegardeDite)
        assertTrue(coupe.basculeSauvegarde().sauvegarde)
    }

    @Test fun `what was launched and what was left aside is said, and the list is read again for a while`() {
        val un = depart.maisonLancee(LanceMaison(listOf("update.carte"), emptyList()), 10_000)
        assertEquals("Nom de carte : installation lancée.", un.dit); assertFalse(un.occupe)
        assertTrue(un.copy(maison = MajMaisonVue(h, 0, emptyList())).suitMaison(10_000 + MajUi.APRES_LANCEMENT_MS - 1))
        assertFalse(un.copy(maison = MajMaisonVue(h, 0, emptyList())).suitMaison(10_000 + MajUi.APRES_LANCEMENT_MS))
        val deux = depart.maisonLancee(LanceMaison(listOf("update.carte", "update.prise"), listOf(RefusMaison("update.coeur", "version changée"))), 0)
        assertEquals("2 installations lancées, l'une après l'autre. Nom de coeur : la version proposée a changé depuis la confirmation.", deux.dit)
        val rien = depart.maisonLancee(LanceMaison(emptyList(), listOf(RefusMaison("update.carte", "à jour"), RefusMaison("update.prise", "en cours"))), 0)
        assertEquals("Rien n'a été lancé. Nom de carte : déjà à jour. Nom de prise : déjà en cours d'installation.", rien.dit)
        assertNull(rien.maisonLanceeA)
        // Une installation en cours dans la liste : on relit, sans limite de temps.
        assertTrue(depart.suitMaison(999_999_999))
        assertFalse(depart.maisonLue(MajMaisonVue(h, 0, listOf(ligne("carte")))).suitMaison(0))
    }

    @Test fun `the refusals of the house`() {
        val demande = depart.demandeTout().first
        for ((statut, mot) in listOf(409 to "rien à installer", 400 to "requête refusée", 502 to "maison injoignable", 503 to "non réglé", 429 to "too soon", 403 to "jeton refusé", 403 to "not allowed")) {
            val ui = demande.refuse(MajRegles.refus(statut, mot), mot)
            assertEquals(MajRegles.refus(statut, mot), ui.dit)
            assertFalse(ui.occupe); assertNull(ui.pretMaison); assertFalse(ui.toutDemande); assertNull(ui.refusIgor)
        }
        val feuille = demande.maisonPrete(PretMaison(jeton, 120, listOf(LigneMaison("update.carte", "Carte", "1", "2", false, false)), emptyList()))
        assertEquals(MajUi.RIEN, feuille.annule().dit); assertNull(feuille.annule().pretMaison)
        assertTrue(feuille.expire().dit!!.contains("expiré")); assertNull(feuille.expire().pretMaison)
        assertEquals(MajUi.RIEN, feuille.confirmeMaison().first.verrouRefuse().dit)
    }

    @Test fun `notes are asked, shown as text, and forgotten when closed`() {
        val (ouverte, demande) = depart.demandeNotes("update.carte")
        assertEquals(MajDemande.Notes("update.carte"), demande)
        assertEquals(MajNotes("update.carte", "Nom de carte", null), ouverte.notes)
        val lues = ouverte.notesLues("update.carte", "## Titre\n<script>x</script>")
        assertEquals("## Titre\n<script>x</script>", lues.notes!!.texte)
        assertEquals("Pas de notes pour cette version.", ouverte.notesLues("update.carte", " ").notes!!.texte)
        // Des notes arrivées pour une autre feuille, ou après la fermeture : ignorées.
        assertSame(ouverte, ouverte.notesLues("update.coeur", "autre"))
        assertNull(ouverte.annule().notesLues("update.carte", "tard").notes)
        // Fermer les notes ne dit pas « rien n'a été lancé ».
        assertNull(lues.annule().dit); assertNull(lues.annule().notes)
        val illisibles = ouverte.notesIllisibles("update.carte", "Home Assistant ne répond pas.")
        assertNull(illisibles.notes); assertEquals("Home Assistant ne répond pas.", illisibles.dit)
        // Une ligne sans notes, une ligne inconnue : rien.
        assertNull(depart.demandeNotes("update.prise").second)
        assertNull(depart.demandeNotes("update.inconnue").second)
    }

    // ── Le reste ───────────────────────────────────────────────────────────────

    @Test fun `back closes the sheet, then the house page, then the screen`() {
        val maison = depart.ouvreMaison().first
        val feuille = maison.maisonPrete(PretMaison(jeton, 120, listOf(LigneMaison("update.carte", "Carte", "1", "2", false, false)), emptyList()))
        val (un, quitte1) = feuille.retour()
        assertFalse(quitte1); assertNull(un.pretMaison); assertEquals(MajEcran.Maison, un.ecran)
        val (deux, quitte2) = un.retour()
        assertFalse(quitte2); assertEquals(MajEcran.Ensemble, deux.ecran)
        assertTrue(deux.retour().second)
        assertFalse(depart.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120)).retour().second)
        assertFalse(depart.demandeNotes("update.carte").first.retour().second)
    }

    @Test fun `without a lock, everything works the same, the sheet being the confirmation`() {
        val sans = depart.copy(lockSet = false)
        assertEquals(MajDemande.Relit, sans.verifie().second)
        assertEquals(MajDemande.PrepareIgor, sans.demandeIgor().second)
        assertEquals(MajDemande.RelitMaison, sans.ouvreMaison().second)
        assertEquals(MajDemande.Notes("update.carte"), sans.demandeNotes("update.carte").second)
        // « Mettre à jour maintenant » sur la feuille : le geste part vers la garde (sans verrou : il passe, la feuille ayant confirmé).
        val feuille = sans.igorPret(PretIgor(jeton, "0.66.1", "0.67.0", 120))
        assertTrue(feuille.confirmeIgor().second is MajDemande.Verrou)
    }

    @Test fun `a reading that fails says why, and a later one clears it`() {
        val vieux = MajUi(lockSet = true).illisible(MajRegles.refus(404, null))
        assertTrue(vieux.probleme!!.contains("trop ancien")); assertNull(vieux.tout)
        assertNull(vieux.lu(tout(), 0).probleme)
        assertTrue(depart.basculeJournal().journalOuvert); assertFalse(depart.basculeJournal().basculeJournal().journalOuvert)
    }

    @Test fun `times in words`() {
        assertEquals("à l'instant", MajTemps.ilYA(h - 20_000, h))
        assertEquals("il y a 4 min", MajTemps.ilYA(h - 240_000, h))
        assertEquals("il y a 3 h", MajTemps.ilYA(h - 3 * 3_600_000L, h))
        assertEquals("il y a 2 j", MajTemps.ilYA(h - 50 * 3_600_000L, h))
        val paris = ZoneId.of("Europe/Paris")
        // 1 765 000 000 000 : le 6 décembre 2025 à 06:46:40 à Paris.
        assertEquals("aujourd'hui 6:46", MajTemps.jour(h, h + 3_600_000, paris))
        assertEquals("hier 21:40", MajTemps.jour(h - 9 * 3_600_000L - 400_000, h, paris))
        assertEquals("2 déc. 23:05", MajTemps.jour(h - (3 * 24 + 7) * 3_600_000L - 41 * 60_000L - 40_000, h, paris))
        assertEquals("6 déc. 2025 6:46", MajTemps.jour(h, h + 40L * 24 * 3_600_000, paris))
        assertEquals("dans 9 min", MajTemps.attente(h - 90_000, h))
        assertEquals("dans 1 min", MajTemps.attente(h - 9 * 60_000L - 30_000, h))
        assertNull(MajTemps.attente(h - 10 * 60_000L, h))
        assertNull(MajTemps.attente(h + 60_000, h))
        assertEquals(listOf("cœur", "système", "superviseur", "module", "intégration", "micrologiciel", "autre"),
            listOf("coeur", "systeme", "superviseur", "module", "integration", "appareil", "autre").map(MajTemps::genre))
    }
}
